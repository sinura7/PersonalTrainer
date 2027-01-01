package com.sinura.personaltrainer.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.GymDisplay
import com.sinura.personaltrainer.domain.MissedWorkCopy
import com.sinura.personaltrainer.domain.ProgramCopy
import com.sinura.personaltrainer.domain.SessionOrderCopy
import com.sinura.personaltrainer.domain.TrainingInsights
import com.sinura.personaltrainer.testutil.FrozenTime
import com.sinura.personaltrainer.ui.components.WeekStripTags
import com.sinura.personaltrainer.ui.plan.MissedWorkTags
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
class HomeSaturdayReviewRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val dispatcher = UnconfinedTestDispatcher()
    private val saturday = LocalDate.of(2026, 8, 22)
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
    fun saturdayTodayNamesZone2AndKeepsStartAboveTheFold() {
        val noon = saturday.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        deps = FakeAppDependencies(
            context = ApplicationProvider.getApplicationContext(),
            insights = MutableStateFlow(TrainingInsights()),
            scheduler = dispatcher,
            time = FrozenTime(noon, "UTC"),
        )
        runBlocking {
            deps.preferencesRepository.setOnboardingComplete(true)
            deps.dbMaintenance.seedCatalog()
            val proposed = deps.programRepository.proposeKinobody(
                startEpochDay = LocalDate.of(2026, 8, 17).toEpochDay(),
                gymId = GymDisplay.COTRELLE_ID,
            )
            deps.programRepository.accept(proposed.id, sessionLive = false)
        }
        viewModel = HomeViewModel(ApplicationProvider.getApplicationContext(), deps)
        compose.setContent {
            CompositionLocalProvider(LocalTodayEpochDay provides saturday.toEpochDay()) {
                PersonalTrainerTheme {
                    Surface(modifier = Modifier.fillMaxSize(), color = Pit) {
                        HomeScreen(
                            onResumeWorkout = {},
                            onOpenPlan = {},
                            viewModel = checkNotNull(viewModel),
                        )
                    }
                }
            }
        }
        compose.waitUntil(20_000) {
            viewModel?.uiState?.value?.isLoading == false &&
                compose.onAllNodesWithTag(HomeTags.BOARD).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitUntil(20_000) {
            viewModel?.uiState?.value?.missedWorkPrompt == true
        }
        val overdue = checkNotNull(viewModel).uiState.value.overdueCount
        compose.onNodeWithText(MissedWorkCopy.banner(overdue)).assertIsDisplayed()
        compose.onNodeWithText(MissedWorkCopy.KEEP).assertIsDisplayed()
        compose.onNodeWithTag(MissedWorkTags.KEEP).assertIsDisplayed()
        compose.onNodeWithText(MissedWorkCopy.OTHER).assertDoesNotExist()
        compose.onNodeWithText("Still open").assertDoesNotExist()
        compose.onNodeWithText("Do it today").assertDoesNotExist()
        compose.onAllNodesWithText(ProgramCopy.ZONE2).fetchSemanticsNodes().let { nodes ->
            assertTrue("Saturday names Zone 2 on the strip and the planned row", nodes.size >= 2)
        }
        compose.onNodeWithText(SessionOrderCopy.START_ROW).assertIsDisplayed()
        compose.onNodeWithText("Walk").assertDoesNotExist()
        capture("after-today-saturday")
        compose.onNodeWithTag(WeekStripTags.caption(saturday.toEpochDay()), useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        capture("after-week-strip")
        compose.onNodeWithTag(MissedWorkTags.OTHER).performClick()
        compose.onNodeWithText(MissedWorkCopy.MOVE).assertIsDisplayed()
        compose.onNodeWithText("Still open").assertIsDisplayed()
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
        val out = File("build/screen-renders/packet2-review").apply { mkdirs() }
        FileOutputStream(File(out, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val artifacts = File("/opt/cursor/artifacts/packet2-review").apply { mkdirs() }
        FileOutputStream(File(artifacts, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(bitmap.width > 0)
    }
}
