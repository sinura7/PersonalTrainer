package com.sinura.personaltrainer.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.ui.components.ExerciseSearchField
import com.sinura.personaltrainer.ui.components.ExerciseThumb
import com.sinura.personaltrainer.ui.components.GroupedList
import com.sinura.personaltrainer.ui.components.GymBadge
import com.sinura.personaltrainer.ui.components.GymBadgeSize
import com.sinura.personaltrainer.ui.components.GymBadgeVisual
import com.sinura.personaltrainer.ui.components.GymSettingsTags
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.InstrumentRow
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.theme.Metrics

@Composable
internal fun GymDetailSection(
    gymId: String,
    onEditGym: () -> Unit,
    viewModel: GymDetailViewModel = viewModel(),
) {
    LaunchedEffect(gymId) { viewModel.bind(gymId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gym = state.gym
    var photoExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    val photoRow = photoExerciseId?.let { id -> state.rows.firstOrNull { it.exercise.id == id } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(GymSettingsTags.DETAIL),
        verticalArrangement = Arrangement.spacedBy(Metrics.sectionGap),
    ) {
        if (gym != null) {
            GroupedList {
                InstrumentRow(
                    title = stringResource(R.string.gym_detail_name_badge),
                    subtitle = "${gym.shortName}, ${gym.badge}",
                    onClick = onEditGym,
                    modifier = Modifier.testTag(GymSettingsTags.DETAIL_NAME_BADGE),
                    leading = {
                        GymBadge(
                            badge = gym.badge,
                            size = GymBadgeSize.Large,
                            visual = if (gym.archived) GymBadgeVisual.Archived else GymBadgeVisual.Normal,
                        )
                    },
                )
            }
        }
        Kicker(text = stringResource(R.string.gym_detail_photos_kicker))
        ExerciseSearchField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            placeholder = stringResource(R.string.gym_detail_search),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GymSettingsTags.DETAIL_SEARCH),
        )
        GroupedList {
            state.rows.forEachIndexed { index, row ->
                InstrumentRow(
                    title = row.exercise.name,
                    subtitle = if (row.hasCustomPhoto) {
                        stringResource(R.string.gym_detail_your_photo)
                    } else {
                        stringResource(R.string.gym_detail_default_still)
                    },
                    onClick = { photoExerciseId = row.exercise.id },
                    modifier = Modifier.testTag(GymSettingsTags.detailPhotoRow(row.exercise.id)),
                    leading = { ExerciseThumb(exercise = row.exercise, gymId = gymId) },
                )
                if (index < state.rows.lastIndex) HairlineDivider()
            }
        }
    }

    if (photoRow != null && gym != null) {
        GymPhotoSheet(
            gym = gym,
            exercise = photoRow.exercise,
            hasCustomPhoto = photoRow.hasCustomPhoto,
            onSaveBytes = { bytes -> viewModel.savePhoto(photoRow.exercise.id, bytes) },
            onRemove = { viewModel.removePhoto(photoRow.exercise.id) },
            onDismiss = { photoExerciseId = null },
        )
    }
}
