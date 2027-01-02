package com.sinura.personaltrainer.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sinura.personaltrainer.data.repository.ExercisePhotoEncoder
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.WorkoutGuideCatalog
import com.sinura.personaltrainer.domain.WorkoutGuidePhoto
import com.sinura.personaltrainer.domain.WorkoutGuidePhotoMode
import com.sinura.personaltrainer.ui.components.CatalogStillThumb
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.keyedArtwork
import com.sinura.personaltrainer.ui.components.GymCard
import com.sinura.personaltrainer.ui.components.LocalExerciseGymId
import com.sinura.personaltrainer.ui.components.LocalExerciseMediaStore
import com.sinura.personaltrainer.ui.components.SegmentOption
import com.sinura.personaltrainer.ui.components.SegmentedControl
import com.sinura.personaltrainer.ui.components.TextAction
import com.sinura.personaltrainer.ui.components.ThumbSize
import com.sinura.personaltrainer.ui.settings.GymPhotoSheet
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.MoveKitStudio
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.SectionEdge
import com.sinura.personaltrainer.ui.theme.Surface3
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object WorkoutGuideTags {
    const val TOGGLE = "workout-guide-toggle"
    const val DRAWER = "workout-guide-drawer"
    const val PHOTO_MODE = "workout-guide-photo-mode"
    const val PHOTO_ACTION = "workout-guide-photo-action"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutGuideDrawer(
    exercise: Exercise,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    gym: Gym? = null,
    showCard: Boolean = true,
) {
    val guide = WorkoutGuideCatalog.guideFor(exercise)
    val gymId = gym?.id ?: LocalExerciseGymId.current
    val media = LocalExerciseMediaStore.current
    val revision = media?.revision?.collectAsStateWithLifecycle()?.value ?: 0L
    val hasGymPhoto = gymId != null && media?.hasGymImage(exercise.id, gymId) == true
    var photoMode by rememberSaveable(exercise.id, gymId) {
        mutableStateOf(WorkoutGuidePhoto.defaultMode(hasGymPhoto).name)
    }
    var photoSheetOpen by rememberSaveable { mutableStateOf(false) }
    val mode = runCatching { WorkoutGuidePhotoMode.valueOf(photoMode) }
        .getOrDefault(WorkoutGuidePhoto.defaultMode(hasGymPhoto))
    val showFormGuide = !hasGymPhoto || mode == WorkoutGuidePhotoMode.FORM_GUIDE
    val scope = rememberCoroutineScope()

    LaunchedEffect(exercise.id, gymId, hasGymPhoto, revision) {
        if (!hasGymPhoto) {
            photoMode = WorkoutGuidePhotoMode.FORM_GUIDE.name
        }
    }

    if (showCard) {
        GymCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag(WorkoutGuideTags.TOGGLE),
            onClick = onToggle,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Metrics.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (keyedArtwork(exercise.imageKey) != null) {
                    Box(
                        modifier = Modifier
                            .size(ThumbSize.row)
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(MoveKitStudio),
                        contentAlignment = Alignment.Center,
                    ) {
                        CatalogStillThumb(
                            imageKey = exercise.imageKey,
                            exerciseId = exercise.id,
                            modifier = Modifier.fillMaxSize(),
                            framed = false,
                            fill = true,
                            contentScale = ContentScale.Fit,
                            trimLetterbox = true,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Workout guide", style = InstrumentType.bodyStrong, color = TextPrimary)
                    Text("Setup, form cues, tempo", style = InstrumentType.caption, color = TextSecondary)
                }
                Text(
                    if (expanded) "Hide" else "Show",
                    style = InstrumentType.caption,
                    color = TextSecondary,
                )
            }
        }
    }
    if (expanded) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetShape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)
        ModalBottomSheet(
            onDismissRequest = onToggle,
            sheetState = sheetState,
            containerColor = Surface3,
            tonalElevation = 0.dp,
            shape = sheetShape,
            modifier = Modifier.testTag(WorkoutGuideTags.DRAWER),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(Metrics.hairline, SectionEdge, sheetShape)
                    .clip(sheetShape)
                    .padding(horizontal = Metrics.gutter)
                    .padding(bottom = Metrics.space7),
                verticalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showFormGuide || keyedArtwork(exercise.imageKey) != null) {
                        Box(
                            modifier = Modifier
                                .size(ThumbSize.header)
                                .clip(RoundedCornerShape(Radius.xs))
                                .background(MoveKitStudio),
                            contentAlignment = Alignment.Center,
                        ) {
                            CatalogStillThumb(
                                imageKey = exercise.imageKey,
                                exerciseId = exercise.id,
                                modifier = Modifier.fillMaxSize(),
                                framed = false,
                                fill = true,
                                contentScale = ContentScale.Fit,
                                trimLetterbox = true,
                                forceCatalog = showFormGuide,
                                playPreview = showFormGuide,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                        Text("Workout guide", style = InstrumentType.caption, color = TextSecondary)
                        Text(exercise.name, style = InstrumentType.heroTitle, color = TextPrimary)
                    }
                }
                if (hasGymPhoto) {
                    SegmentedControl(
                        options = listOf(
                            SegmentOption("your-photo", WorkoutGuidePhoto.YOUR_PHOTO),
                            SegmentOption("form-guide", WorkoutGuidePhoto.FORM_GUIDE),
                        ),
                        selectedKey = if (mode == WorkoutGuidePhotoMode.YOUR_PHOTO) {
                            "your-photo"
                        } else {
                            "form-guide"
                        },
                        onSelect = { key ->
                            photoMode = if (key == "your-photo") {
                                WorkoutGuidePhotoMode.YOUR_PHOTO.name
                            } else {
                                WorkoutGuidePhotoMode.FORM_GUIDE.name
                            }
                        },
                        modifier = Modifier.testTag(WorkoutGuideTags.PHOTO_MODE),
                    )
                }
                if (gym != null) {
                    TextAction(
                        label = if (hasGymPhoto) {
                            WorkoutGuidePhoto.UPDATE_PHOTO
                        } else {
                            WorkoutGuidePhoto.addPhotoLabel(gym.shortName)
                        },
                        onClick = { photoSheetOpen = true },
                        subdued = true,
                        modifier = Modifier.testTag(WorkoutGuideTags.PHOTO_ACTION),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Setup", style = InstrumentType.caption, color = TextSecondary)
                    Text(guide.setup, style = InstrumentType.body, color = TextPrimary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Form cues", style = InstrumentType.caption, color = TextSecondary)
                    guide.cues.forEachIndexed { index, cue ->
                        Text("${index + 1}. $cue", style = InstrumentType.body, color = TextPrimary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space1)) {
                    Text("Tempo and breathing", style = InstrumentType.caption, color = TextSecondary)
                    Text(guide.tempo, style = InstrumentType.body, color = TextPrimary)
                }
                GhostButton(label = "Hide workout guide", onClick = onToggle)
            }
        }
    }
    if (photoSheetOpen && gym != null && gymId != null) {
        GymPhotoSheet(
            gym = gym,
            exercise = exercise,
            hasCustomPhoto = hasGymPhoto,
            onSaveBytes = { bytes ->
                scope.launch {
                    val encoded = withContext(Dispatchers.IO) {
                        ExercisePhotoEncoder.encode(bytes)
                    } ?: return@launch
                    withContext(Dispatchers.IO) {
                        media?.writeGymImage(exercise.id, gymId, encoded)
                    }
                    photoMode = WorkoutGuidePhotoMode.YOUR_PHOTO.name
                }
            },
            onRemove = {
                media?.deleteGymImage(exercise.id, gymId)
                photoMode = WorkoutGuidePhotoMode.FORM_GUIDE.name
            },
            onDismiss = { photoSheetOpen = false },
        )
    }
}
