package com.sinura.personaltrainer.ui.settings

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.sinura.personaltrainer.FakeAppDependencies
import com.sinura.personaltrainer.clearAndJoinForTest
import com.sinura.personaltrainer.domain.GymPhotoList
import com.sinura.personaltrainer.testutil.awaitFirst
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GymDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var deps: FakeAppDependencies
    private var viewModel: GymDetailViewModel? = null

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
        dispatcher.scheduler.advanceUntilIdle()
        if (::deps.isInitialized) deps.close()
        Dispatchers.resetMain()
    }

    @Test
    fun planLiftsLeadTheListAndSearchFindsCatalogLifts() = runBlocking {
        deps.dbMaintenance.seedCatalog()
        val vm = GymDetailViewModel(ApplicationProvider.getApplicationContext(), deps)
            .also { viewModel = it }
        vm.bind("gym-af-contrelle")
        val loaded = vm.uiState.awaitFirst { it.gym != null && it.rows.size >= 157 }
        assertEquals("Anytime Fitness Cotrelle", loaded.gym?.name)
        assertEquals("Cotrelle", loaded.gym?.shortName)
        val planIds = GymPhotoList.planExerciseIds("gym-af-contrelle")
        val firstPlanIndex = loaded.rows.indexOfFirst { it.inPlan }
        val firstRestIndex = loaded.rows.indexOfFirst { !it.inPlan }
        assertTrue(firstPlanIndex >= 0)
        assertTrue(firstRestIndex > firstPlanIndex)
        assertTrue(loaded.rows.takeWhile { it.inPlan }.all { it.exercise.id in planIds })

        vm.setQuery("incline bench")
        val searched = vm.uiState.awaitFirst { state ->
            state.query == "incline bench" &&
                state.rows.any { it.exercise.id == "ex-incline-bench-press" }
        }
        assertTrue(searched.rows.all { it.exercise.name.contains("incline", ignoreCase = true) })
    }

    @Test
    fun addReplaceAndRemoveGymPhoto() = runBlocking {
        deps.dbMaintenance.seedCatalog()
        val vm = GymDetailViewModel(ApplicationProvider.getApplicationContext(), deps)
            .also { viewModel = it }
        vm.bind("gym-af-contrelle")
        vm.uiState.awaitFirst { it.rows.any { row -> row.exercise.id == "ex-incline-bench-press" } }

        vm.savePhoto("ex-incline-bench-press", jpegBytes(32, 24))
        val added = vm.uiState.awaitFirst { state ->
            state.rows.any { it.exercise.id == "ex-incline-bench-press" && it.hasCustomPhoto }
        }
        assertTrue(added.rows.first { it.exercise.id == "ex-incline-bench-press" }.hasCustomPhoto)
        val firstBytes = deps.exerciseMediaStore.gymFile("ex-incline-bench-press", "gym-af-contrelle").readBytes()

        vm.savePhoto("ex-incline-bench-press", jpegBytes(48, 36))
        vm.uiState.awaitFirst {
            deps.exerciseMediaStore.hasGymImage("ex-incline-bench-press", "gym-af-contrelle") &&
                !deps.exerciseMediaStore.gymFile("ex-incline-bench-press", "gym-af-contrelle")
                    .readBytes()
                    .contentEquals(firstBytes)
        }

        vm.removePhoto("ex-incline-bench-press")
        val removed = vm.uiState.awaitFirst { state ->
            state.rows.any { it.exercise.id == "ex-incline-bench-press" && !it.hasCustomPhoto }
        }
        assertFalse(removed.rows.first { it.exercise.id == "ex-incline-bench-press" }.hasCustomPhoto)
    }

    private fun jpegBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray().also { bitmap.recycle() }
    }
}
