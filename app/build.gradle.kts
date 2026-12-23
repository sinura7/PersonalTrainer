<cursor_untrusted_data_1337 source="CallDynamicTool">

import java.util.Properties
import org.gradle.process.CommandLineArgumentProvider

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    jacoco
}

// Bump both values for every signed GitHub Release (gym-floor Temper).
// versionCode must increase so Android and Obtainium treat the APK as an update.
val appVersionCode = 1
val appVersionName = "1.0.0"
// Bump this for every Temper Debug Obtainium drop. Gym-floor stays on
// appVersionCode. The two apps are different ids, so they do not share
// Android's upgrade counter. Obtainium will not offer an update if this
// stays put — both previous debug-live APKs were versionCode 1.
val debugLiveCode = 135

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
val releaseStoreFile = if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
    val storePath = keystoreProperties.getProperty("storeFile").orEmpty()
    if (storePath.isNotBlank()) rootProject.file(storePath) else null
} else {
    null
}
// A release is signed only when a release task was asked for by its full name
// (assembleRelease, installRelease, ...), or signingReport, which SETUP.md §5 uses to read
// the release key's SHA-1. The push gate builds the release too (see "The release build,
// run by the gate" below). On a machine holding keystore.properties that would otherwise
// sign a release on every gate run, overwrite the PersonalTrainer-<version>.apk SETUP.md §6
// says to upload with whatever branch happened to be checked out, and carry the release
// passwords into the configuration cache (the reason release.yml deletes it). The requested
// task names are part of the configuration cache key, so reading them here is safe. Android
// Studio's Run on the release variant names no task this way and gets an unsigned build;
// Build > Generate Signed APK signs with its own settings and is unaffected.
val releaseRequested = gradle.startParameter.taskNames.any { "Release" in it || it.endsWith("signingReport") }
val releaseSigningReady = releaseStoreFile != null && releaseStoreFile.exists() && releaseRequested

// Temper Debug's distribution signer. Two drops signed by two different keys cannot
// update each other — Android refuses the install and the Drive OAuth client's SHA-1
// stops matching — and a fresh hosted runner mints a fresh debug keystore every run.
// debug-live.yml restores one stable keystore from repository secrets into this
// gitignored file; a developer machine without the file keeps AGP's default debug
// keystore exactly as before. Release signing is a separate key in a separate file.
val debugKeystorePropertiesFile = rootProject.file("debug-keystore.properties")
val debugKeystoreProperties = Properties()
val debugStoreFile = if (debugKeystorePropertiesFile.exists()) {
    debugKeystorePropertiesFile.inputStream().use { debugKeystoreProperties.load(it) }
    val storePath = debugKeystoreProperties.getProperty("storeFile").orEmpty()
    if (storePath.isNotBlank()) rootProject.file(storePath) else null
} else {
    null
}
val debugSigningReady = debugStoreFile != null && debugStoreFile.exists()

// Optional Temper Account (Supabase Auth). Empty in CI and for builds that skip cloud sign-in.
val supabasePropertiesFile = rootProject.file("supabase.properties")
val supabaseProperties = Properties()
if (supabasePropertiesFile.exists()) {
    supabasePropertiesFile.inputStream().use { supabaseProperties.load(it) }
}
fun supabaseBuildString(key: String): String {
    val raw = supabaseProperties.getProperty(key).orEmpty().trim()
    return if (raw.isEmpty()) "" else raw.replace("\\", "\\\\").replace("\"", "\\\"")
}

// Optional read-only GitHub token for Temper Debug in-app update checks (rate limits).
val githubPropertiesFile = rootProject.file("github.properties")
val githubProperties = Properties()
if (githubPropertiesFile.exists()) {
    githubPropertiesFile.inputStream().use { githubProperties.load(it) }
}
fun githubBuildString(key: String): String {
    val raw = githubProperties.getProperty(key).orEmpty().trim()
    return if (raw.isEmpty()) "" else raw.replace("\\", "\\\\").replace("\"", "\\\"")
}

android {
    namespace = "com.sinura.personaltrainer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sinura.personaltrainer"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        setProperty("archivesBaseName", "PersonalTrainer-$appVersionName")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", "\"${supabaseBuildString("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${supabaseBuildString("SUPABASE_ANON_KEY")}\"")
        buildConfigField("String", "GITHUB_API_TOKEN", "\"${githubBuildString("GITHUB_API_TOKEN")}\"")
    }

    sourceSets {
        getByName("main") {
            kotlin.srcDir("${rootProject.projectDir}/tempo/src/main/kotlin")
        }
        getByName("test") {
            kotlin.srcDir("${rootProject.projectDir}/tempo/src/test/kotlin")
        }
        // Lets MigrationTestHelper read the exported schemas as test assets.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
        getByName("androidTest").java.srcDir("$projectDir/src/sharedTest/java")
        // Same substrate for the JVM (Robolectric) migration lane.
        getByName("test").assets.srcDir("$projectDir/schemas")
        getByName("test").java.srcDir("$projectDir/src/sharedTest/java")
    }

    lint {
        // Existing findings live in lint-baseline.xml. A new warning is an
        // error. P4.6 still owns cleaning the baseline to zero.
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        abortOnError = true
        checkReleaseBuilds = true
        // AGP 8.9.2 is the official compileSdk-36 pair (P4.1). The "newer
        // stable is 9.x" nag is not a defect; check-sdk-target.py is the
        // ratchet. UseKtx is a style detector: the KTX edit() inline
        // inflates Robolectric-blind timer bytecode and would drop the
        // 18% floor. P4.6 owns zero-warning cleanup.
        disable += setOf("AndroidGradlePluginVersion", "UseKtx", "GradleDependency")
        // Print every finding, not just the first. Without this AGP names one issue and
        // then points at a build intermediate that no uploaded artifact carries, so a run
        // whose report host is unreachable costs a round trip per issue. Same reason the
        // test task logs failures in full. No textOutput: it is a real path, not a console
        // alias, and pointing it at "stdout" only drops a stray app/stdout in the tree.
        textReport = true
    }

    testOptions {
        unitTests {
            // Robolectric: serves the app's (and test source set's) assets —
            // MigrationTestHelper reads app/schemas from there.
            isIncludeAndroidResources = true
            all {
                // JDK 21's C2 compiler segfaults while compiling Room's
                // SupportSQLiteConnection.prepare (SIGSEGV in Node::uncast).
                // The test process then exits 134 and Gradle reports only the
                // tests that had already finished. C1 still runs the method.
                it.jvmArgs(
                    "-XX:CompileCommand=exclude,androidx/room/driver/SupportSQLiteConnection.prepare",
                )
                // Compose render evidence can retain large bitmaps; several capture helpers
                // recycle them. Single-JVM runs stay under the hosted 20-minute unit-test step.
                it.maxHeapSize = "2048m"
            }
        }
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = keystoreProperties.getProperty("storePassword").orEmpty()
                keyAlias = keystoreProperties.getProperty("keyAlias").orEmpty()
                keyPassword = keystoreProperties.getProperty("keyPassword").orEmpty()
            }
        }
        if (debugSigningReady) {
            create("debugLive") {
                storeFile = debugStoreFile
                storePassword = debugKeystoreProperties.getProperty("storePassword").orEmpty()
                keyAlias = debugKeystoreProperties.getProperty("keyAlias").orEmpty()
                keyPassword = debugKeystoreProperties.getProperty("keyPassword").orEmpty()
            }
        }
    }

    buildTypes {
        debug {
            // Debug signing stays on the default debug keystore unless
            // debug-keystore.properties names the distribution signer (see the
            // comment on debugSigningReady). A different id so Run ▶ cannot open
            // the release history. The next debug install is a new app; uninstall
            // the old debug (same id as release, debug-signed) when you see two
            // Temper icons.
            applicationIdSuffix = ".debug"
            enableUnitTestCoverage = true
            if (debugSigningReady) {
                signingConfig = signingConfigs.getByName("debugLive")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += "en"
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(debugLiveCode)
            output.versionName.set("$appVersionName+debug.$debugLiveCode")
        }
    }
}

// Room exports a JSON schema per database version into app/schemas/.
// These files are committed: they are the substrate for hand-written migrations and
// for MigrationTestHelper, and the only record of what shipped on the owner's phone.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val robolectricAndroidAll: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isVisible = false
}

// The static gate's Kotlin parse check (tools/syntax-check.sh) runs this compiler, and finds
// it in the Gradle cache. Resolving it here puts it there before :app:staticChecks starts, so
// the gate never skips the check for want of a jar (tools/preflight.sh).
val syntaxCheckCompiler: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    isVisible = false
    // syntax-check.sh looks for the stdlib of the catalog's Kotlin; newer coroutines would
    // otherwise pull a newer one into this configuration and leave that jar out of the cache.
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}")
}

// Copy the release APK to PersonalTrainer-<version>.apk for GitHub / Obtainium.
// No ABI or density splits — this stays a single standard APK.
//
// Configuration-cache safety: the doLast action must not capture the build script
// object or the Project. Everything it needs is hoisted into locals of this run{}
// scope first — a Provider<Directory> and a String, both serializable — so the
// action closes over values only. Referencing `layout` or a script-level `val`
// directly inside doLast fails the build with "cannot serialize Gradle script
// object references".
run {
    val releaseApkDir = layout.buildDirectory.dir("outputs/apk/release")
    val releaseApkFileName = "PersonalTrainer-$appVersionName.apk"
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            val apkDir = releaseApkDir.get().asFile
            val produced = apkDir.listFiles()
                ?.filter { it.isFile && it.extension == "apk" && "unsigned" !in it.name }
                ?.maxByOrNull { it.lastModified() }
                ?: return@doLast
            val named = apkDir.resolve(releaseApkFileName)
            if (produced.canonicalPath != named.canonicalPath) {
                produced.copyTo(named, overwrite = true)
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.gson)
    implementation(libs.play.services.auth)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.gotrue.kt)
    implementation(libs.ktor.client.android)
    implementation(libs.androidx.work.runtime.ktx)
    ksp(libs.androidx.room.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    // Compose UI tests on the JVM: Robolectric's native graphics render the redesigned
    // workout floor to PNG (see ui/workout/WorkoutFloorRenderTest) where no emulator exists.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.room.testing)
    add(robolectricAndroidAll.name, libs.robolectric.android.all.instrumented)
    add(syntaxCheckCompiler.name, libs.kotlin.compiler.embeddable)
    // syntax-check.sh starts the compiler with the catalog's coroutines, not the older one the
    // compiler itself names; without this line a cold cache holds only the older one.
    add(syntaxCheckCompiler.name, libs.kotlinx.coroutines.core)
}

val jacocoExcludes = listOf(
    "**/R.class",
    "**/R$*.class",
    "**/BuildConfig.*",
    "**/Manifest*.*",
    "**/*_Impl.class",
    "**/*_Impl$*.class",
    "**/*_Factory.class",
    "**/*ComposableSingletons*.*",
    "**/databinding/**",
)

tasks.register<JacocoReport>("jacocoTestReport") {
    group = "verification"
    description = "Unit-test coverage XML/HTML for tools/check-coverage.py"
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    val javaTree = fileTree(layout.buildDirectory.dir("intermediates/javac/debug")) {
        exclude(jacocoExcludes)
    }
    val kotlinTree = fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) {
        exclude(jacocoExcludes)
    }
    classDirectories.setFrom(javaTree, kotlinTree)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(
        layout.buildDirectory.file("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec"),
        layout.buildDirectory.file("jacoco/testDebugUnitTest.exec"),
    )
}

val unpackRobolectricAndroidAll by tasks.registering(Copy::class) {
    from(robolectricAndroidAll)
    into(layout.buildDirectory.dir("robolectric-android-all"))
}

// The ratchets, run by the build rather than by memory.
//
// tools/preflight.sh holds every static check this repo has: the domain seams, the
// design-token ceilings, the unbounded-wait and swallowed-cancellation counts, the
// supply-chain ledger, the version floor, and the fixture proofs that each of those
// checkers still fails on a finding. None of it was wired into Gradle, so
// `./gradlew testDebugUnitTest assembleDebug` — the push gate — could go green on a
// branch that broke all of them. The only thing standing between a broken ratchet
// and trunk was whether somebody remembered to type tools/preflight.sh.
//
// PT_STATIC_ONLY=1 is preflight's own switch for exactly this: it runs the checks and
// returns before the JVM test lane, which Gradle is already doing in its own task. So
// there is one checker list, in the shell script, and no copy of it here to drift.
//
// No declared outputs, so this runs every time. That is deliberate. This repo has
// already shipped one gate that reported clean while sitting on ten findings (see the
// summary() comment in preflight.sh), and an up-to-date check keyed on source files
// would go stale on the inputs that are not files — git tags for the version floor,
// the Gradle module cache for the supply-chain ledger. Thirty seconds of certainty
// beats a cache that can lie. `-PskipStaticChecks` exists for tightening an inner
// loop in the IDE; it is not a way through the gate.
//
// Same configuration-cache rule as the assembleRelease rename below: nothing the task
// carries into execution may reference this script. isEnabled is resolved here, at
// configuration time, into a Boolean — an onlyIf {} spec would close over `providers`
// and fail the build with "cannot serialize Gradle script object references".
val staticChecks = run {
    val repoRoot = rootDir
    val skip = providers.gradleProperty("skipStaticChecks").isPresent
    // The compiler tools/syntax-check.sh parses with, copied to the one place it looks
    // besides the module cache — so the gate works whatever Gradle user home or IDE
    // filled that cache. Skipped with the checks: a disabled task's dependencies still run.
    val syntaxCheckJars = tasks.register<Sync>("syntaxCheckJars") {
        description = "Fetches the Kotlin compiler tools/syntax-check.sh runs"
        from(syntaxCheckCompiler)
        into(layout.buildDirectory.dir("syntax-check-jars"))
        isEnabled = !skip
    }
    tasks.register<Exec>("staticChecks") {
        group = "verification"
        description = "Runs the tools/preflight.sh static ratchets (no JVM tests)"
        workingDir = repoRoot
        commandLine("sh", "tools/preflight.sh")
        environment("PT_STATIC_ONLY", "1")
        // preflight.sh must not start a second Gradle build from inside this one.
        environment("PT_IN_GRADLE", "1")
        dependsOn(syntaxCheckJars)
        isEnabled = !skip
    }
}

tasks.named("check") { dependsOn(staticChecks) }

// The release build, run by the gate rather than by nobody.
//
// Nothing day to day builds the release variant: Temper Debug is unminified, and
// release.yml runs only on a `v*` tag, of which there has never been one. So when
// Temper Account's sign-in library brought in slf4j on 21 September, R8 stopped the
// release build at minifyReleaseWithR8 and nobody saw it until audit X6 built it four
// days later (BR-1). A keep rule missing, a library that R8 cannot see through, a
// resource the shrinker refuses: each is invisible until the day a signed Temper is
// wanted, and then it is the only thing in the way.
//
// So `assembleDebug`, the build half of the push gate (`./gradlew testDebugUnitTest
// assembleDebug`), builds the release too: compile, lint-vital, R8, resource
// shrinking, packaging, exactly what release.yml runs. It is always unsigned here
// (releaseRequested above), so it lands as app/build/outputs/apk/release/
// *-release-unsigned.apk and goes nowhere: ci.yml checks that it exists and uploads only
// the debug APK; debug-live.yml leaves it out (-x assembleRelease), the gate having
// proved it at merge. From scratch it costs about three minutes; with an unchanged
// release it comes from the build cache.
//
// `-PskipStaticChecks` skips this with the ratchets, for the same IDE inner loop, and
// is no more a way through the gate for this than for them. The property is read here,
// at configuration time, for the configuration-cache reason staticChecks gives above.
// tools/check-release-lane.py fails the static gate if this wiring goes missing.
run {
    val skip = providers.gradleProperty("skipStaticChecks").isPresent
    if (!skip) {
        tasks.matching { it.name == "assembleDebug" }.configureEach {
            dependsOn("assembleRelease")
        }
    }
}

// A failing unit test must say why in the console, not only in an HTML report.
// ci.yml uploads app/build/reports/tests/, but that artifact lives on a host some
// environments cannot reach, and Gradle's default console output prints only
// "ClassName > method FAILED" with a bare exception line naming the enclosing
// `= runBlocking {` declaration rather than the assertion that actually failed.
// Two never-executed tests were diagnosed blind this way on 2 Sep 2026. The log
// is the one artifact everyone can always read; make it carry the message.
tasks.withType<Test>().configureEach {
    dependsOn(unpackRobolectricAndroidAll)
    // The push gate is `testDebugUnitTest` + `assembleDebug`, not `check`, so hanging the
    // ratchets off `check` alone would have left them exactly as unenforced as before.
    dependsOn(staticChecks)
    systemProperty("robolectric.offline", "true")
    val robolectricJars = layout.buildDirectory.dir("robolectric-android-all")
    jvmArgumentProviders.add(
        CommandLineArgumentProvider {
            val dir = robolectricJars.get().asFile.absolutePath
            listOf("-Drobolectric.dependency.dir=$dir")
        },
    )
    // Robolectric loads the app's classes through its own class loader, which gives them no
    // code-source location, and JaCoCo leaves such classes out unless told to count them. Code
    // that only Robolectric tests ran therefore counted as never run: ui.workout read 2.6 %,
    // and the timer and workout floors failed on numbers that measured the loader, not the
    // tests (audit X5). `includes` limits instrumentation to the app's own classes: the
    // Android framework Robolectric loads the same way is left alone, and so is jdk.internal,
    // which JaCoCo cannot instrument once no-location classes are counted.
    extensions.configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        includes = listOf("com.sinura.personaltrainer.*")
    }
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
        showCauses = true
        showExceptions = true
    }
}


</cursor_untrusted_data_1337>