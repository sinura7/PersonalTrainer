package com.sinura.personaltrainer.ui.settings

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.data.repository.ExerciseMediaStore
import com.sinura.personaltrainer.data.repository.ExercisePhotoEncoder
import com.sinura.personaltrainer.data.repository.ExerciseRepository
import com.sinura.personaltrainer.data.repository.GymRepository
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymPhotoList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GymPhotoListRow(
    val exercise: Exercise,
    val hasCustomPhoto: Boolean,
    val inPlan: Boolean,
)

data class GymDetailUiState(
    val gym: Gym? = null,
    val query: String = "",
    val rows: List<GymPhotoListRow> = emptyList(),
    val error: String? = null,
)

class GymDetailViewModel @JvmOverloads constructor(
    application: Application,
    container: AppDependencies = application.appContainer(),
    private val gymRepository: GymRepository = container.gymRepository,
    private val exerciseRepository: ExerciseRepository = container.exerciseRepository,
    private val mediaStore: ExerciseMediaStore = container.exerciseMediaStore,
) : AppViewModel(application = application, container = container) {

    private val gymId = MutableStateFlow<String?>(null)
    private val query = MutableStateFlow("")
    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<GymDetailUiState> = combine(
        gymId,
        query,
        error,
        gymRepository.observeGyms(),
        combine(
            exerciseRepository.observeAll(),
            mediaStore.revision,
        ) { exercises, _ -> exercises },
    ) { id, search, message, gyms, exercises ->
        val gym = gyms.firstOrNull { it.id == id }
        val planIds = id?.let { GymPhotoList.planExerciseIds(it) }.orEmpty()
        val ordered = GymPhotoList.ordered(exercises, planIds, search)
        val planSet = planIds.toSet()
        GymDetailUiState(
            gym = gym,
            query = search,
            rows = ordered.map { exercise ->
                GymPhotoListRow(
                    exercise = exercise,
                    hasCustomPhoto = id != null && mediaStore.hasGymImage(exercise.id, id),
                    inPlan = exercise.id in planSet,
                )
            },
            error = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GymDetailUiState())

    fun bind(id: String) {
        if (gymId.value != id) {
            gymId.value = id
            query.value = ""
            error.value = null
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun savePhoto(exerciseId: String, sourceBytes: ByteArray) {
        val id = gymId.value ?: return
        viewModelScope.launch {
            val encoded = withContext(container.ioDispatcher) {
                ExercisePhotoEncoder.encode(sourceBytes)
            }
            if (encoded == null) {
                error.value = "Could not save that photo"
                return@launch
            }
            withContext(container.ioDispatcher) {
                mediaStore.writeGymImage(exerciseId, id, encoded)
            }
            error.value = null
        }
    }

    fun removePhoto(exerciseId: String) {
        val id = gymId.value ?: return
        viewModelScope.launch {
            withContext(container.ioDispatcher) {
                mediaStore.deleteGymImage(exerciseId, id)
            }
            error.value = null
        }
    }
}
