package com.sinura.personaltrainer.ui.onboarding

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.OnboardingAnswers
import com.sinura.personaltrainer.domain.TrainingFocus
import com.sinura.personaltrainer.testutil.TestWaits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnboardingFocusTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: OnboardingViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun firstLaunchAsksBodyweightThenPreviewAndWritesNothingUntilApply() = runBlocking {
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        val first = withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.step == OnboardingStep.BODYWEIGHT } }
        assertEquals(OnboardingStep.BODYWEIGHT, first.step)
        assertEquals(1, first.questionCount)
        viewModel!!.next()
        val preview = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.step == OnboardingStep.PREVIEW }
        }
        assertEquals(OnboardingStep.PREVIEW, preview.step)
        assertTrue(deps.activityRepository.all().isEmpty())
        assertEquals(false, deps.preferencesRepository.onboardingComplete.first())
        assertEquals(0, deps.routineRepository.count())
    }

    @Test
    fun draftRoundTripCarriesFocus() {
        val original = OnboardingAnswers(focus = TrainingFocus.BOTH)
        val restored = OnboardingAnswers.decodeDraft(OnboardingAnswers.encodeDraft(original))!!
        assertEquals(TrainingFocus.BOTH, restored.focus)
        val beforeKit = OnboardingAnswers.encodeDraft(OnboardingAnswers()).substringBeforeLast("|")
        assertEquals(TrainingFocus.STRENGTH, OnboardingAnswers.decodeDraft(beforeKit)!!.focus)
        val old = OnboardingAnswers.encodeDraft(OnboardingAnswers()).split("|").take(7).joinToString("|")
        assertEquals(TrainingFocus.STRENGTH, OnboardingAnswers.decodeDraft(old)!!.focus)
    }

    @Test
    fun previewDoesNotRaiseACatalogErrorAfterSeed() = runBlocking {
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        deps.dbMaintenance.seedCatalog()
        viewModel!!.next()
        val preview = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.step == OnboardingStep.PREVIEW && it.catalogReady }
        }
        assertEquals(OnboardingStep.PREVIEW, preview.step)
        assertTrue(preview.error == null)
        assertFalse(preview.preparingPlan)
    }
}
