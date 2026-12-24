package com.sinura.personaltrainer.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import com.sinura.personaltrainer.R
import com.sinura.personaltrainer.domain.Exercise
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.ui.components.DangerGymButton
import com.sinura.personaltrainer.ui.components.GhostButton
import com.sinura.personaltrainer.ui.components.GymSettingsTags
import com.sinura.personaltrainer.ui.components.SecondaryGymButton
import com.sinura.personaltrainer.ui.theme.Danger
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val GYM_PHOTO_FILE_PROVIDER_SUFFIX = ".fileprovider"
internal const val GYM_PHOTO_CAPTURE_DIR = "camera-capture"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GymPhotoSheet(
    gym: Gym,
    exercise: Exercise,
    hasCustomPhoto: Boolean,
    onSaveBytes: (ByteArray) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var captureFile by remember { mutableStateOf<File?>(null) }
    var captureUri by remember { mutableStateOf<Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.gym_photo_failed)

    fun clearCapture() {
        captureFile?.delete()
        captureFile = null
        captureUri = null
    }

    fun importUri(uri: Uri) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            clearCapture()
            if (bytes == null || bytes.isEmpty()) {
                localError = failed
            } else {
                localError = null
                onSaveBytes(bytes)
                onDismiss()
            }
        }
    }

    val takePicture = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { captured ->
        val uri = captureUri
        if (captured && uri != null) {
            importUri(uri)
        } else {
            clearCapture()
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) importUri(uri)
    }

    ModalBottomSheet(
        onDismissRequest = {
            clearCapture()
            onDismiss()
        },
        sheetState = sheetState,
        modifier = Modifier.testTag(GymSettingsTags.PHOTO_SHEET),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Metrics.gutter)
                .padding(bottom = Metrics.space9),
            verticalArrangement = Arrangement.spacedBy(Metrics.space4),
        ) {
            Text(
                text = exercise.name,
                style = InstrumentType.title,
                color = TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = gym.name,
                style = InstrumentType.caption,
                color = TextSecondary,
            )
            SecondaryGymButton(
                text = stringResource(R.string.gym_photo_take),
                onClick = {
                    val dir = File(context.cacheDir, GYM_PHOTO_CAPTURE_DIR).also { it.mkdirs() }
                    val file = File(dir, "capture-${System.nanoTime()}.jpg").also { it.createNewFile() }
                    val uri = FileProvider.getUriForFile(
                        context,
                        context.packageName + GYM_PHOTO_FILE_PROVIDER_SUFFIX,
                        file,
                    )
                    captureFile = file
                    captureUri = uri
                    takePicture.launch(uri)
                },
                modifier = Modifier.testTag(GymSettingsTags.PHOTO_TAKE),
            )
            SecondaryGymButton(
                text = stringResource(R.string.gym_photo_choose),
                onClick = {
                    pickPhoto.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                modifier = Modifier.testTag(GymSettingsTags.PHOTO_CHOOSE),
            )
            if (hasCustomPhoto) {
                DangerGymButton(
                    text = stringResource(R.string.gym_photo_remove),
                    onClick = {
                        onRemove()
                        onDismiss()
                    },
                    modifier = Modifier.testTag(GymSettingsTags.PHOTO_REMOVE),
                )
            }
            localError?.let { message ->
                Text(message, style = InstrumentType.caption, color = Danger)
            }
            GhostButton(
                label = "Cancel",
                onClick = {
                    clearCapture()
                    onDismiss()
                },
            )
        }
    }
}
