package com.sinura.personaltrainer.ui.history

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.testutil.TestGymIds
import com.sinura.personaltrainer.testutil.TestSetInput
import com.sinura.personaltrainer.testutil.awaitFirst
import com.sinura.personaltrainer.testutil.seedTestWorkout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
class SessionGymEditTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: SessionDetailViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        deps = FakeAppDependencies(ApplicationProvider.getApplicationContext(), scheduler = dispatcher)
    }

    @After
    fun tearDown() {
        runBlocking { viewModel?.clearAndJoinForTest() }
        viewModel = null
        deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun effectiveGymIdHonoursPendingUnassignedSelection() {
        assertEquals(
            TestGymIds.WESTON,
            effectiveSessionGymId(TestGymIds.WESTON, PendingGymEdit.Unchanged),
        )
        assertNull(
            effectiveSessionGymId(TestGymIds.WESTON, PendingGymEdit.Selected(gymId = null)),
        )
    }

    @Test
    fun gymTestTagsAreStable() {
        assertEquals("session-detail-gym", SessionDetailTestTags.GYM_ROW)
        assertEquals("session-detail-gym-change", SessionDetailTestTags.GYM_CHANGE)
    }

    @Test
    fun savedWestonSessionDoesNotResolveAsUnassigned() = runBlocking {
        val fixture = seedTestWorkout(
            deps = deps,
            loggedSets = listOf(TestSetInput(100.0, 5)),
            finish = true,
            gymId = TestGymIds.WESTON,
        )
        val stored = checkNotNull(deps.workoutRepository.getSession(fixture.session.id))
        assertEquals(TestGymIds.WESTON, stored.gymId)
        val gyms = deps.gymRepository.observeGyms().awaitFirst { it.isNotEmpty() }
        val gym = resolvedSessionGym(stored.gymId, gyms)
        assertEquals("Anytime Fitness Weston", gym?.name)
        assertEquals(
            "Anytime Fitness Weston",
            sessionGymDisplayName(stored.gymId, gym, "Unassigned"),
        )
        assertEquals(
            "Unassigned",
            sessionGymDisplayName(null, null, "Unassigned"),
        )
        // A catalog miss is not Unassigned: the session still names a gym id.
        assertEquals(
            TestGymIds.WESTON,
            sessionGymDisplayName(TestGymIds.WESTON, gym = null, unassignedLabel = "Unassigned"),
        )
    }

    @Test
    fun commitPendingGymMovesFinishedSessionToUnassigned() = runBlocking {
        val fixture = seedTestWorkout(
            deps = deps,
            loggedSets = listOf(TestSetInput(100.0, 5)),
            finish = true,
            gymId = TestGymIds.WESTON,
        )
        val vm = SessionDetailViewModel(
            ApplicationProvider.getApplicationContext(),
            SavedStateHandle(mapOf("sessionId" to fixture.session.id)),
            deps,
        ).also { viewModel = it }
        vm.uiState.awaitFirst { it.session != null }
        vm.pickGym(null)
        assertTrue(vm.uiState.value.pendingGymEdit is PendingGymEdit.Selected)
        vm.commitPendingGym()
        val session = deps.workoutRepository.getSession(fixture.session.id)
        assertNull(session?.gymId)
    }

    @Test
    fun unchangedPendingGymDoesNotCommit() = runBlocking {
        val fixture = seedTestWorkout(
            deps = deps,
            loggedSets = listOf(TestSetInput(100.0, 5)),
            finish = true,
            gymId = TestGymIds.WESTON,
        )
        val vm = SessionDetailViewModel(
            ApplicationProvider.getApplicationContext(),
            SavedStateHandle(mapOf("sessionId" to fixture.session.id)),
            deps,
        ).also { viewModel = it }
        vm.uiState.awaitFirst { it.session != null }
        vm.commitPendingGym()
        assertEquals(TestGymIds.WESTON, deps.workoutRepository.getSession(fixture.session.id)?.gymId)
    }
}