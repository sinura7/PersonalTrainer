package com.sinura.personaltrainer.ui.onboarding

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.KinobodyProgram
import com.sinura.personaltrainer.domain.WeightUnit
import com.sinura.personaltrainer.testutil.TestWaits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnboardingViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: OnboardingViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        dispatcher.scheduler.advanceUntilIdle()
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun previewWaitsForTheCatalogThenBecomesReady() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = OnboardingViewModel(
            ApplicationProvider.getApplicationContext<Application>(),
            SavedStateHandle(),
            deps,
        )
        assertFalse(viewModel!!.uiState.value.catalogReady)

        deps.dbMaintenance.seedCatalog()
        viewModel!!.next()
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.step == OnboardingStep.PREVIEW && it.catalogReady }
        }
        assertFalse(viewModel!!.uiState.value.preparingPlan)
    }

    @Test
    fun retryCatalogFillsAPreviewThatWasWaiting() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        assertFalse(viewModel!!.uiState.value.catalogReady)

        viewModel!!.retryCatalog()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        assertNull(viewModel!!.uiState.value.error)
        assertEquals("Couldn't load the lift catalog. Try again.", CATALOG_MISSING_MESSAGE)
    }

    @Test
    fun backOnFirstQuestionWithAnExistingProgramRestoresComplete() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.routineRepository.create("Upper")
        deps.preferencesRepository.setOnboardingComplete(false)
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)

        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.existingProgram } }
        assertFalse(viewModel!!.back())
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        withTimeout(TestWaits.FLOW_MS) { deps.preferencesRepository.onboardingComplete.first { it } }
        Unit
    }

    @Test
    fun backOnFirstQuestionWithNoProgramDoesNotMarkComplete() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)

        assertFalse(viewModel!!.back())
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { !it.existingProgram } }
        assertFalse(viewModel!!.finished.value)
        assertFalse(deps.preferencesRepository.onboardingComplete.first())
    }

    @Test
    fun togglingWeightUnitDoesNotWriteUntilThePlanIsApplied() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        deps.dbMaintenance.seedCatalog()
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)

        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        assertEquals(WeightUnit.LBS, deps.preferencesRepository.weightUnit.first())

        viewModel!!.setWeightUnit(WeightUnit.KG)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.weightUnit == WeightUnit.KG } }
        assertEquals(WeightUnit.LBS, deps.preferencesRepository.weightUnit.first())

        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        withTimeout(TestWaits.FLOW_MS) { deps.preferencesRepository.weightUnit.first { it == WeightUnit.KG } }
        assertFalse(deps.preferencesRepository.restAlarmEligible.first())
        Unit
    }

    @Test
    fun processRecreationRestoresTheStepAndAnswersWithoutWritingAPlan() = runBlocking {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        val handle = SavedStateHandle()
        val first = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), handle, deps)
        first.setBodyweight(80.0)
        first.setWeightUnit(WeightUnit.KG)
        first.next()
        val before = withTimeout(5_000) {
            first.uiState.first { it.step == OnboardingStep.PREVIEW && it.answers.bodyweightKg == 80.0 }
        }
        assertEquals(OnboardingStep.PREVIEW, before.step)
        first.clearAndJoinForTest()

        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), handle, deps)
        val restored = withTimeout(5_000) {
            viewModel!!.uiState.first { it.answers.bodyweightKg == 80.0 && it.weightUnit == WeightUnit.KG }
        }
        assertEquals(OnboardingStep.PREVIEW, restored.step)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(80.0, viewModel!!.uiState.value.answers.bodyweightKg!!, 0.0)

        assertFalse(deps.onboardingApplier.hasExistingProgram())
        assertEquals(0, deps.routineRepository.count())
        assertFalse(deps.preferencesRepository.onboardingComplete.first())
        assertEquals(WeightUnit.LBS, deps.preferencesRepository.weightUnit.first())
    }

    @Test
    fun backKeepsTheBodyweightThatWasChosen() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        viewModel!!.setBodyweight(80.0)
        viewModel!!.next()
        assertTrue(viewModel!!.back())
        val returned = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.step == OnboardingStep.BODYWEIGHT && it.answers.bodyweightKg == 80.0 }
        }
        assertEquals(OnboardingStep.BODYWEIGHT, returned.step)
        assertFalse(deps.onboardingApplier.hasExistingProgram())
    }

    @Test
    fun changingTheUnitDoesNotRewriteTheStoredKilograms() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        viewModel!!.setBodyweight(80.0)
        viewModel!!.setWeightUnit(WeightUnit.LBS)
        val pounds = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.answers.bodyweightKg == 80.0 && it.weightUnit == WeightUnit.LBS }
        }
        assertEquals(80.0, pounds.answers.bodyweightKg!!, 0.0)
        viewModel!!.setWeightUnit(WeightUnit.KG)
        val kilograms = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.weightUnit == WeightUnit.KG && it.answers.bodyweightKg == 80.0 }
        }
        assertEquals(80.0, kilograms.answers.bodyweightKg!!, 0.0)
    }

    @Test
    fun aThrownAcceptClearsBuildingSoThePlanCanBeTriedAgain() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        deps.dbMaintenance.seedCatalog()
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        viewModel!!.throwBeforeAccept = true
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        viewModel!!.applyPlan()
        val refused = withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { !it.applying && it.error != null }
        }
        assertEquals(
            "Couldn't start that plan. Your answers are saved. Try again.",
            refused.error,
        )
        assertFalse(viewModel!!.finished.value)
        assertEquals(0, deps.routineRepository.count())

        viewModel!!.throwBeforeAccept = false
        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { !it.applying } }
        assertTrue(deps.routineRepository.count() > 0)
    }

    @Test
    fun skippingBodyweightLeavesTheWeighInUnset() {
        deps = FakeAppDependencies(
            ApplicationProvider.getApplicationContext(),
            scheduler = dispatcher,
        )
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        assertNull(viewModel!!.uiState.value.answers.bodyweightKg)
        viewModel!!.setBodyweight(80.0)
        viewModel!!.setBodyweight(null)
        assertNull(viewModel!!.uiState.value.answers.bodyweightKg)
    }

    @Test
    fun theSameVisitAcceptsThePlanOnce() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        deps.dbMaintenance.seedCatalog()
        val handle = SavedStateHandle()
        val first = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), handle, deps)
        withTimeout(TestWaits.FLOW_MS) { first.uiState.first { it.catalogReady } }
        first.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { first.finished.first { it } }
        withTimeout(TestWaits.FLOW_MS) { first.uiState.first { !it.applying } }
        val routines = deps.routineRepository.count()
        assertTrue(routines > 0)
        assertNotNull(deps.programRepository.active())
        assertNotNull(deps.routineRepository.getById(KinobodyProgram.ROUTINE_A_ID))
        assertNotNull(deps.routineRepository.getById(KinobodyProgram.ROUTINE_B_ID))

        first.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { first.uiState.first { !it.applying } }
        assertEquals(routines, deps.routineRepository.count())
        first.clearAndJoinForTest()

        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), handle, deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { !it.applying } }
        assertEquals(routines, deps.routineRepository.count())
    }

    @Test
    fun aNewSetupVisitDoesNotMintASecondKinobodyCycle() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        deps.dbMaintenance.seedCatalog()
        val first = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        withTimeout(TestWaits.FLOW_MS) { first.uiState.first { it.catalogReady } }
        first.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { first.finished.first { it } }
        val afterFirst = deps.routineRepository.count()
        val cycleId = deps.programRepository.active()!!.id
        first.clearAndJoinForTest()

        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        assertEquals(afterFirst, deps.routineRepository.count())
        assertEquals(cycleId, deps.programRepository.active()!!.id)
    }

    @Test
    fun leavingThePreviewWithoutAcceptingWritesNothing() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        deps.dbMaintenance.seedCatalog()
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle(), deps)
        viewModel!!.next()
        withTimeout(TestWaits.FLOW_MS) {
            viewModel!!.uiState.first { it.step == OnboardingStep.PREVIEW && it.catalogReady }
        }
        while (viewModel!!.back()) Unit
        assertFalse(deps.preferencesRepository.onboardingComplete.first())
        assertEquals(0, deps.routineRepository.count())
        assertEquals(0, deps.scheduleRepository.slots().size)
    }

    @Test
    fun acceptingTwiceDoesNotStartASecondBlock() = runBlocking {
        deps = FakeAppDependencies(context = ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
        deps.dbMaintenance.seedCatalog()
        val handle = SavedStateHandle()
        viewModel = OnboardingViewModel(ApplicationProvider.getApplicationContext<Application>(), handle, deps)
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { it.catalogReady } }
        viewModel!!.setBodyweight(70.0)
        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.finished.first { it } }
        val cycle = deps.programRepository.active()
        assertEquals(1, deps.preferencesRepository.bodyweightLog.first().size)

        viewModel!!.applyPlan()
        withTimeout(TestWaits.FLOW_MS) { viewModel!!.uiState.first { !it.applying } }
        assertEquals(cycle?.id, deps.programRepository.active()?.id)
        assertEquals(1, deps.preferencesRepository.bodyweightLog.first().size)
    }
}
