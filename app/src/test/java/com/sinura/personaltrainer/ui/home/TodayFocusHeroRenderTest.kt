package com.sinura.personaltrainer.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.MicroRoutineCatalog
import com.sinura.personaltrainer.domain.MicroRoutineItemsJson
import com.sinura.personaltrainer.domain.MicroRoutineSlot
import com.sinura.personaltrainer.domain.MicroRoutineStatus
import com.sinura.personaltrainer.domain.TodayFocusCopy
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.testutil.FrozenTime
import com.sinura.personaltrainer.ui.navigation.InstrumentNavBar
import com.sinura.personaltrainer.ui.navigation.Route
import com.sinura.personaltrainer.ui.navigation.shippingTabs
import com.sinura.personaltrainer.ui.theme.PersonalTrainerTheme
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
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
@Config(application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class TodayFocusHeroRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: HomeViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun saturdayMorningShowsZone2Hero() {
        showDay(LocalDate.of(2026, 8, 22), hour = 8)
        compose.onNodeWithText("Saturday, Aug 22").assertIsDisplayed()
        compose.onNodeWithText("Zone 2 cardio").assertIsDisplayed()
        compose.onNodeWithText("Start Zone 2").assertIsDisplayed()
        compose.onNodeWithText(GymDisplay.COTRELLE_NAME).assertIsDisplayed()
        compose.onNodeWithText(TodayFocusCopy.MORNING_ROUTINE).assertIsDisplayed()
        compose.onNodeWithText("Your day.").assertDoesNotExist()
        compose.onNodeWithText("No streak yet").assertDoesNotExist()
        compose.onNodeWithTag("primary-navigation").assertIsDisplayed()
        capture("saturday-morning-412")
        compose.onNodeWithText("1 earlier session open · Review").assertIsDisplayed()
    }

    @Test
    fun mondayEveningShowsLiftHeroAfterMorningDone() {
        showDay(LocalDate.of(2026, 8, 24), hour = 18, morningDone = true)
        compose.onNodeWithText("Monday, Aug 24").assertIsDisplayed()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("0 lifts").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Start Kinobody B").assertIsDisplayed()
        compose.onNodeWithText("Romanian deadlift").assertIsDisplayed()
        compose.onNodeWithText("Barbell Romanian Deadlift").assertDoesNotExist()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("Done, 6 of 6 steps").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Done, 6 of 6 steps").performScrollTo().assertIsDisplayed()
        capture("monday-evening-412")
    }

    @Test
    fun sundayRestShowsMorningRoutineHero() {
        showDay(LocalDate.of(2026, 8, 23), hour = 9)
        compose.onNodeWithText("Sunday, Aug 23").assertIsDisplayed()
        compose.onNodeWithText(TodayFocusCopy.REST_DAY).assertIsDisplayed()
        compose.onNodeWithText(TodayFocusCopy.RECOVERY_DAY).assertIsDisplayed()
        compose.onNodeWithText("Start Morning routine").assertIsDisplayed()
        compose.onNodeWithText(TodayFocusCopy.LATER_TONIGHT).performScrollTo().assertIsDisplayed()
        capture("sunday-rest-412")
    }

    @Test
    fun freeTuesdayShowsRecoveryHero() {
        showDay(LocalDate.of(2026, 8, 18), hour = 10)
        compose.onNodeWithText("Tuesday, Aug 18").assertIsDisplayed()
        compose.onNodeWithText(TodayFocusCopy.RECOVERY_DAY).assertIsDisplayed()
        compose.onNodeWithText("Start Morning routine").assertIsDisplayed()
        capture("tuesday-free-412")
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun saturdayFits360() {
        showDay(LocalDate.of(2026, 8, 22), hour = 8)
        compose.onNodeWithText(GymDisplay.COTRELLE_NAME).assertIsDisplayed()
        compose.onNodeWithText("Start Zone 2").assertIsDisplayed()
        capture("saturday-morning-360")
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi", fontScale = 1.6f)
    fun saturdayLargeFontKeepsWholeWords() {
        showDay(LocalDate.of(2026, 8, 22), hour = 8)
        compose.onNodeWithText("Start Zone 2").assertIsDisplayed()
        compose.onNodeWithText(GymDisplay.COTRELLE_NAME).assertIsDisplayed()
        capture("saturday-morning-412-font16")
    }

    private fun showDay(day: LocalDate, hour: Int, morningDone: Boolean = false) {
        val now = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            insights = MutableStateFlow(TrainingInsights()),
            scheduler = dispatcher,
            time = FrozenTime(now, "UTC"),
        )
        runBlocking {
            deps.preferencesRepository.setOnboardingComplete(true)
            deps.dbMaintenance.seedCatalog()
            val proposed = deps.programRepository.proposeKinobody(
                startEpochDay = LocalDate.of(2026, 8, 3).toEpochDay(),
                gymId = GymDisplay.COTRELLE_ID,
            )
            deps.programRepository.accept(proposed.id, sessionLive = false)
            seedWalkthroughWeek(day)
            if (morningDone) {
                val ids = MicroRoutineCatalog.MORNING.map { it.id }
                deps.phase1Repository.upsertCheckin(
                    localEpochDay = day.toEpochDay(),
                    slot = MicroRoutineSlot.MORNING,
                    status = MicroRoutineStatus.COMPLETED,
                    completedItemsJson = MicroRoutineItemsJson.encode(ids),
                    zoneId = "UTC",
                    offsetSeconds = 0,
                )
            }
        }
        viewModel = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
        compose.setContent {
            CompositionLocalProvider(LocalTodayEpochDay provides day.toEpochDay()) {
                PersonalTrainerTheme {
                    Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                HomeScreen(
                                    onResumeWorkout = {},
                                    onOpenPlan = {},
                                    viewModel = checkNotNull(viewModel),
                                )
                            }
                            InstrumentNavBar(
                                tabs = shippingTabs,
                                isSelected = { it.route == Route.Home },
                                onSelect = {},
                            )
                        }
                    }
                }
            }
        }
        compose.waitUntil(20_000) {
            viewModel?.uiState?.value?.isLoading == false &&
                compose.onAllNodesWithTag(HomeTags.BOARD).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(TodayFocusTags.HERO).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(20_000) {
            viewModel?.catalogExercises?.value?.isNotEmpty() == true
        }
    }

    private suspend fun seedWalkthroughWeek(day: LocalDate) {
        val weekStart = day.with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val friday = weekStart + 4
        val today = day.toEpochDay()
        deps.database.plannerDao().getAllOccurrences().forEach { row ->
            val resolve = row.localEpochDay < today && row.localEpochDay != friday
            if (resolve && row.status == "PLANNED") {
                deps.database.plannerDao().upsertOccurrence(row.copy(status = "DONE"))
            }
        }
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
        val out = File("build/screen-renders/today-focus").apply { mkdirs() }
        FileOutputStream(File(out, "$name.png")).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        bitmap.recycle()
    }
}
