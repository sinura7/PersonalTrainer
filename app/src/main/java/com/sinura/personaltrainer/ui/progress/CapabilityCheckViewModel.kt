package com.sinura.personaltrainer.ui.progress

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.sinura.personaltrainer.AppDependencies
import com.sinura.personaltrainer.AppViewModel
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.data.local.entity.CapabilityBenchmarkEntity
import com.sinura.personaltrainer.domain.CapabilityComparison
import com.sinura.personaltrainer.domain.CapabilityCompareResult
import com.sinura.personaltrainer.domain.CapabilityScores
import com.sinura.personaltrainer.domain.CapabilityWeekKind
import com.sinura.personaltrainer.domain.Phase1Copy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class CapabilityCheckUi(
    val cycleId: String,
    val baseline: CapabilityScores?,
    val week12: CapabilityScores?,
    val comparison: CapabilityCompareResult,
    val saving: Boolean = false,
    val error: String? = null,
    val ready: Boolean = false,
)

class CapabilityCheckViewModel @JvmOverloads constructor(
    application: Application,
    container: AppDependencies = application.appContainer(),
) : AppViewModel(application = application, container = container) {
    private val cycleId = MutableStateFlow(Phase1Copy.LOCAL_CYCLE_ID)
    private val saving = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    val ui: StateFlow<CapabilityCheckUi> = combine(
        container.phase1Repository.observeBenchmarks(),
        cycleId,
        saving,
        error,
    ) { rows, cycle, busy, message ->
        val baseline = rows.score(cycle, CapabilityWeekKind.BASELINE)
        val week12 = rows.score(cycle, CapabilityWeekKind.WEEK_12)
        CapabilityCheckUi(
            cycleId = cycle,
            baseline = baseline,
            week12 = week12,
            comparison = CapabilityComparison.compare(baseline, week12),
            saving = busy,
            error = message,
            ready = true,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CapabilityCheckUi(
            cycleId = Phase1Copy.LOCAL_CYCLE_ID,
            baseline = null,
            week12 = null,
            comparison = CapabilityComparison.compare(null, null),
            ready = false,
        ),
    )

    init {
        viewModelScope.launch {
            val active = container.phase1Repository.activeCycleId()
            if (active != null) cycleId.value = active
        }
    }

    fun save(kind: CapabilityWeekKind, scores: CapabilityScores) {
        viewModelScope.launch {
            saving.value = true
            error.value = null
            try {
                container.phase1Repository.upsertBenchmark(
                    cycleId = cycleId.value,
                    weekKind = kind,
                    localEpochDay = todayEpochDay(),
                    squatDepthControl = CapabilityComparison.clampScore(scores.squatDepthControl),
                    kneeComfortUnderLoad = CapabilityComparison.clampScore(scores.kneeComfortUnderLoad),
                    lowerBackHoldLoad = CapabilityComparison.clampScore(scores.lowerBackHoldLoad),
                    singleLegRdlBalance = CapabilityComparison.clampScore(scores.singleLegRdlBalance),
                    deadHangSeconds = scores.deadHangSeconds.coerceAtLeast(0),
                    coreHoldSeconds = scores.coreHoldSeconds.coerceAtLeast(0),
                    rptTopSetKg = scores.rptTopSetKg.coerceAtLeast(0.0),
                    rptTopSetReps = scores.rptTopSetReps.coerceAtLeast(0),
                )
            } catch (thrown: CancellationException) {
                throw thrown
            } catch (thrown: Exception) {
                error.value = "Could not save the capability check."
            } finally {
                saving.value = false
            }
        }
    }
}

private fun List<CapabilityBenchmarkEntity>.score(
    cycleId: String,
    kind: CapabilityWeekKind,
): CapabilityScores? {
    val row = firstOrNull { it.cycleId == cycleId && it.weekKind == kind.name } ?: return null
    return CapabilityScores(
        squatDepthControl = row.squatDepthControl,
        kneeComfortUnderLoad = row.kneeComfortUnderLoad,
        lowerBackHoldLoad = row.lowerBackHoldLoad,
        singleLegRdlBalance = row.singleLegRdlBalance,
        deadHangSeconds = row.deadHangSeconds,
        coreHoldSeconds = row.coreHoldSeconds,
        rptTopSetKg = row.rptTopSetKg,
        rptTopSetReps = row.rptTopSetReps,
    )
}
