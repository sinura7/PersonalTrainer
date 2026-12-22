package com.sinura.personaltrainer.ui.start

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import com.sinura.personaltrainer.domain.Gym
import com.sinura.personaltrainer.domain.GymMapLayout
import com.sinura.personaltrainer.domain.GymMapSelection
import com.sinura.personaltrainer.domain.GymVisit
import com.sinura.personaltrainer.domain.Phase1Copy
import com.sinura.personaltrainer.ui.components.Kicker
import com.sinura.personaltrainer.ui.theme.Hairline
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Radius
import com.sinura.personaltrainer.ui.theme.Surface2
import com.sinura.personaltrainer.ui.theme.TextPrimary
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.Volt

object GymMapTags {
    const val MAP = "gym-map-selector"
    fun pin(gymId: String): String = "gym-map-pin-$gymId"
}

@Composable
fun GymMapSelector(
    gyms: List<Gym>,
    visits: Map<String?, GymVisit>,
    selectedId: String?,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val ownerGyms = gyms.filter { it.id in GymMapLayout.OWNER_IDS && !it.archived }
    if (ownerGyms.isEmpty()) return
    var selection by remember(selectedId) {
        mutableStateOf(GymMapSelection(selectedId = selectedId, previewId = selectedId))
    }
    val active = ownerGyms.firstOrNull { it.id == selection.activeId }
    val hitRadius = with(LocalDensity.current) { Metrics.touchMin.toPx() }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Metrics.space2),
    ) {
        Kicker(text = Phase1Copy.MAP_KICKER, asHeading = false)
        val shape = RoundedCornerShape(Radius.sm)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(Metrics.space8 + Metrics.space8 + Metrics.space8 + Metrics.space8)
                .clip(shape)
                .background(Surface2)
                .border(Metrics.hairline, Hairline, shape)
                .testTag(GymMapTags.MAP)
                .semantics { contentDescription = "Gym map" }
                .pointerInput(ownerGyms, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { tap ->
                        val hit = GymMapLayout.PINS.minByOrNull { pin ->
                            val dx = tap.x - pin.x * size.width
                            val dy = tap.y - pin.y * size.height
                            dx * dx + dy * dy
                        } ?: return@detectTapGestures
                        val dx = tap.x - hit.x * size.width
                        val dy = tap.y - hit.y * size.height
                        if (dx * dx + dy * dy <= hitRadius * hitRadius && ownerGyms.any { it.id == hit.gymId }) {
                            selection = selection.confirm(hit.gymId)
                            onPick(hit.gymId)
                        }
                    }
                },
        ) {
            GymMapLayout.PINS.forEach { pin ->
                if (ownerGyms.none { it.id == pin.gymId }) return@forEach
                val center = Offset(pin.x * size.width, pin.y * size.height)
                val selected = pin.gymId == selection.activeId
                drawCircle(
                    color = if (selected) Volt else TextSecondary,
                    radius = if (selected) 14f else 10f,
                    center = center,
                )
            }
        }
        ownerGyms.forEach { gym ->
            val visit = visits[gym.id]
            Text(
                text = "${gym.shortName}: ${GymMapLayout.historyBadge(visit?.sessions ?: 0)}",
                style = InstrumentType.caption,
                color = if (gym.id == selection.activeId) TextPrimary else TextSecondary,
                modifier = Modifier
                    .padding(horizontal = Metrics.space1)
                    .testTag(GymMapTags.pin(gym.id))
                    .semantics { contentDescription = "${gym.name}. ${GymMapLayout.roleOf(gym.id)}" },
            )
        }
        if (active != null) {
            Text(
                GymMapLayout.roleOf(active.id),
                style = InstrumentType.caption,
                color = TextSecondary,
            )
        }
    }
}
