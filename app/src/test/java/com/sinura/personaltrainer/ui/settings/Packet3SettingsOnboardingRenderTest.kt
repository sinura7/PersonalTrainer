package com.sinura.personaltrainer.ui.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.SettingsHomeCopy
import com.sinura.personaltrainer.ui.onboarding.OnboardingScreen
import com.sinura.personaltrainer.ui.onboarding.OnboardingViewModel
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
class Packet3SettingsOnboardingRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var settings: SettingsViewModel? = null
    private var onboarding: OnboardingViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking {
            settings?.clearAndJoinForTest()
            onboarding?.clearAndJoinForTest()
        }
        deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun settingsHomeKeepsTheSingleUserRows() {
        settings = SettingsViewModel(ApplicationProvider.getApplicationContext(), deps)
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    SettingsScreen(viewModel = checkNotNull(settings))
                }
            }
        }
        compose.onNodeWithTag(SettingsTags.HOME).assertIsDisplayed()
        compose.onNodeWithText(SettingsHomeCopy.GYMS).assertIsDisplayed()
        compose.onNodeWithText(SettingsHomeCopy.DISPLAY).assertIsDisplayed()
        compose.onNodeWithText(SettingsHomeCopy.REMINDERS).assertIsDisplayed()
        compose.onNodeWithText(SettingsHomeCopy.REST).assertIsDisplayed()
        compose.onNodeWithText("Week generator").assertDoesNotExist()
        compose.onNodeWithText(SettingsHomeCopy.SAVE_POSTURE).assertDoesNotExist()
        compose.onNodeWithText(SettingsHomeCopy.DIAGNOSTICS).assertDoesNotExist()
        capture("settings-home")
    }

    @Test
    fun firstLaunchOpensOnBodyweightThenKinobodyPreview() {
        runBlocking { deps.dbMaintenance.seedCatalog() }
        onboarding = OnboardingViewModel(
            ApplicationProvider.getApplicationContext(),
            SavedStateHandle(),
            deps,
        )
        compose.setContent {
            PersonalTrainerTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                    OnboardingScreen(onFinished = {}, viewModel = checkNotNull(onboarding))
                }
            }
        }
        compose.onNodeWithText("Roughly what do you weigh?").assertIsDisplayed()
        compose.onNodeWithText("Question 1 of 1").assertIsDisplayed()
        capture("onboarding-bodyweight")
        compose.onNodeWithText("Skip this").assertIsDisplayed()
        onboarding!!.next()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Here's your block").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Here's your block").assertIsDisplayed()
        compose.onNodeWithText("I'll build my own").assertDoesNotExist()
        capture("onboarding-preview")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Use this plan"))
        compose.onNodeWithText("Use this plan").assertIsDisplayed()
        capture("onboarding-preview-use-plan")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = compose.runOnIdle {
            val decor = compose.activity.window.decorView
            val full = Bitmap.createBitmap(
                decor.width.coerceAtLeast(1),
                decor.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            decor.draw(Canvas(full))
            full
        }
        val out = File("build/screen-renders/packet3").apply { mkdirs() }
        FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(bitmap.width > 0)
    }
}
