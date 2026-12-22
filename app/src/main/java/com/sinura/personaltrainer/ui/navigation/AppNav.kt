package com.sinura.personaltrainer.ui.navigation

import android.app.Application
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.sinura.personaltrainer.ui.theme.Radius
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sinura.personaltrainer.UsedReminder
import com.sinura.personaltrainer.appContainer
import com.sinura.personaltrainer.domain.LiveBarKind
import com.sinura.personaltrainer.domain.RestTimerMarkers
import com.sinura.personaltrainer.domain.CanonicalMuscle
import com.sinura.personaltrainer.domain.CustomWeekLaunch
import com.sinura.personaltrainer.domain.DataHealthCopy
import com.sinura.personaltrainer.domain.DistanceUnit
import com.sinura.personaltrainer.domain.EmptyScene
import com.sinura.personaltrainer.domain.LaunchPermissions
import com.sinura.personaltrainer.domain.MuscleNormalizer
import com.sinura.personaltrainer.ui.components.EmptyState
import com.sinura.personaltrainer.ui.components.HairlineDivider
import com.sinura.personaltrainer.ui.components.LocalExerciseMediaStore
import com.sinura.personaltrainer.ui.components.TemperIcons
import com.sinura.personaltrainer.ui.history.HistoryScreen
import com.sinura.personaltrainer.ui.exercise.ExerciseDetailScreen
import com.sinura.personaltrainer.ui.history.SessionDetailScreen
import com.sinura.personaltrainer.ui.history.SessionDetailViewModel
import com.sinura.personaltrainer.ui.home.HomeScreen
import com.sinura.personaltrainer.ui.library.ExerciseLibraryScreen
import com.sinura.personaltrainer.ui.progress.CapabilityCheckScreen
import com.sinura.personaltrainer.ui.progress.ProgressScreen
import com.sinura.personaltrainer.ui.routines.CustomWeekScreen
import com.sinura.personaltrainer.ui.routines.RoutineEditorScreen
import com.sinura.personaltrainer.ui.routines.RoutinesScreen
import com.sinura.personaltrainer.ui.routines.RoutinesViewModel
import com.sinura.personaltrainer.ui.onboarding.OnboardingGate
import com.sinura.personaltrainer.ui.onboarding.OnboardingGateViewModel
import com.sinura.personaltrainer.ui.permissions.LaunchPermissionsHost
import com.sinura.personaltrainer.ui.update.DebugUpdateRequiredHost
import com.sinura.personaltrainer.ui.onboarding.OnboardingScreen
import com.sinura.personaltrainer.ui.plan.PlanDayScreen
import com.sinura.personaltrainer.ui.plan.PlanScreen
import com.sinura.personaltrainer.ui.settings.LocalOpenPermissionsSettings
import com.sinura.personaltrainer.ui.settings.SettingsPage
import com.sinura.personaltrainer.ui.settings.SettingsScreen
import com.sinura.personaltrainer.ui.settings.SettingsViewModel
import com.sinura.personaltrainer.ui.summary.WorkoutSummaryScreen
import com.sinura.personaltrainer.ui.summary.WorkoutSummaryViewModel
import com.sinura.personaltrainer.ui.theme.Haptics
import com.sinura.personaltrainer.ui.theme.InstrumentType
import com.sinura.personaltrainer.ui.theme.LocalReducedMotion
import com.sinura.personaltrainer.ui.theme.Metrics
import com.sinura.personaltrainer.ui.theme.Motion
import com.sinura.personaltrainer.ui.theme.Pit
import com.sinura.personaltrainer.ui.theme.SurfacePressed
import com.sinura.personaltrainer.ui.theme.TextSecondary
import com.sinura.personaltrainer.ui.theme.instrumentTween
import com.sinura.personaltrainer.ui.theme.Volt
import com.sinura.personaltrainer.ui.units.LocalDistanceUnit
import com.sinura.personaltrainer.ui.units.LocalWeightUnit
import com.sinura.personaltrainer.ui.units.LocalClockFormat
import com.sinura.personaltrainer.ui.units.LocalTodayEpochDay
import com.sinura.personaltrainer.ui.units.rememberTodayEpochDay
import com.sinura.personaltrainer.ui.activity.ActivityComposerScreen
import com.sinura.personaltrainer.ui.activity.ActivityDetailScreen
import com.sinura.personaltrainer.ui.activity.LiveCardioScreen
import com.sinura.personaltrainer.ui.workout.ActiveWorkoutScreen
import com.sinura.personaltrainer.ui.workout.LocalRestAlertsAsk
import com.sinura.personaltrainer.ui.workout.LocalRestCooldownActive
import com.sinura.personaltrainer.ui.workout.LocalRestExteriorAsk
import com.sinura.personaltrainer.ui.workout.RestAlertsAsk
import com.sinura.personaltrainer.ui.workout.RestExteriorAsk
import com.sinura.personaltrainer.ui.home.HomeViewModel
import com.sinura.personaltrainer.ui.start.GymPickMode
import com.sinura.personaltrainer.ui.start.GymPickSheet
import com.sinura.personaltrainer.ui.start.StartChooser
import com.sinura.personaltrainer.ui.start.StartCommand
import com.sinura.personaltrainer.domain.GymCopy
import com.sinura.personaltrainer.R
import androidx.compose.ui.res.stringResource

private const val SUMMARY_CORRECTION_RESULT = "summary.acknowledgedCorrection.v1"

/** One-shot day for Plan to scroll to (blueprint 4.7); Plan clears it once consumed. */
internal const val PLAN_FOCUS_DAY = "plan_focus_day"

sealed class Route(val path: String) {
    data object Home : Route("home")
    data object Routines : Route("routines")
    data object History : Route("history")
    data object RoutineEditor : Route("routine/{routineId}?initialExerciseId={initialExerciseId}") {
        fun create(routineId: String, initialExerciseId: String? = null): String {
            val route = "routine/${Uri.encode(routineId)}"
            return if (routineId == "new" && initialExerciseId != null) {
                "$route?initialExerciseId=${Uri.encode(initialExerciseId)}"
            } else {
                route
            }
        }
    }
    data object ActiveWorkout : Route("session/{sessionId}") {
        fun create(sessionId: String): String = "session/$sessionId"
    }
    data object WorkoutSummary : Route("summary/{sessionId}") {
        fun create(sessionId: String) = "summary/$sessionId"
    }
    data object ExerciseDetail : Route("exercise/{exerciseId}") {
        fun create(exerciseId: String) = "exercise/$exerciseId"
    }
    data object SessionDetail : Route("history/{sessionId}") {
        fun create(sessionId: String): String = "history/$sessionId"
    }
    data object ActivityComposer : Route("log/{mode}") {
        fun create(mode: String): String = "log/$mode"
    }
    data object LiveCardio : Route("cardio/{sessionId}") {
        fun create(sessionId: String): String = "cardio/$sessionId"
    }
    data object ActivityDetail : Route("activity/{activityId}") {
        fun create(activityId: String): String = "activity/$activityId"
    }
    data object ActivitySummary : Route("activity-summary/{activityId}") {
        fun create(activityId: String): String = "activity-summary/$activityId"
    }
    data object Settings : Route("settings")
    data object Onboarding : Route("onboarding")
    data object CustomWeek : Route("custom-week")
    data object PlanDay : Route("plan-day/{epochDay}?add={add}") {
        fun create(epochDay: Long, add: Boolean = false): String =
            "plan-day/$epochDay?add=$add"
    }
    data object Progress : Route("progress")
    /** v4 V3: the routine library, pushed from Plan. Owns a RoutinesViewModel, never Plan's. */
    data object RoutineLibrary : Route(path = "routines-library") {
        fun create(): String = path
    }
    data object CapabilityCheck : Route("capability-check")
    data object Library : Route("library") {
        /**
         * The muscle filter crosses the nav boundary as an enum NAME, never as display text.
         *
         * It used to travel as `catalogLabel` — "Quads" — which meant the sending screen, the
         * URL and the receiving screen all had to agree on a human-readable string that exists
         * to be shown to humans. Renaming a label for the UI would silently break the filter,
         * and nothing would fail: the Library would simply open unfiltered. An enum name has no
         * reason to change and no other job.
         */
        fun create(muscle: CanonicalMuscle? = null): String =
            if (muscle == null) path else "$path?muscle=${Uri.encode(muscle.name)}"

        /** Reads the argument back. The rule lives in the domain so it can be tested. */
        fun parseMuscle(raw: String?): CanonicalMuscle? = MuscleNormalizer.fromRouteArgument(raw)
    }
}

internal data class Tab(
    val route: Route,
    val label: String,
    val icon: ImageVector,
) {
    /**
     * What a destination's registered route must equal for this tab to be selected.
     *
     * Plain equality, now that no tab route carries a query parameter. Library used to, which
     * forced a fuzzy prefix match everywhere a tab was identified — and that match is exactly
     * the kind of thing that keeps working while quietly selecting the wrong tab once a second
     * route shares a prefix.
     */
    val matchPattern: String get() = route.path
}

/**
 * Shipping tab order. Settings is a tab (ADR-014). Library stays pushed. Goals UI is gone (ADR-016).
 */
internal val shippingTabs = listOf(
    Tab(Route.Home, "Today", TemperIcons.Home),
    Tab(Route.Progress, "Body", TemperIcons.Body),
    Tab(Route.Routines, "Plan", TemperIcons.Plan),
    Tab(Route.History, "History", TemperIcons.History),
    Tab(Route.Settings, "Settings", TemperIcons.Settings),
)

/**
 * Where the first-open permission walk may put its dialogs up: any tab but Settings, where
 * Account or Drive setup may still be open, and no pushed screen. A null route never counts.
 * The back stack is collected with a null initial value, so after a rotation or a text-size
 * change on Settings the first frame has no route at all; treating that as Home put the walk
 * over the sign-in form. On a cold start it costs one frame.
 */
internal fun routeAllowsPermissionWalk(route: String?): Boolean =
    route != null && shippingTabs.any { it.route != Route.Settings && it.matchPattern == route }

/**
 * Where the start sheet's actions land. Body, History, and Plan share
 * one mapping so a host never invents a mode string. `past` is not
 * cardio or mixed, so the composer reads it as STRENGTH — "Log a past
 * workout".
 */
internal object StartOptionsNav {
    const val PAST = "past"
    const val CARDIO = "cardio"
    const val MIXED = "mixed"

    fun composer(mode: String): String = Route.ActivityComposer.create(mode)
    fun liveCardio(sessionId: String): String = Route.LiveCardio.create(sessionId)
    fun workout(sessionId: String): String = Route.ActiveWorkout.create(sessionId)
}

/**
 * One fade-through for every destination change.
 *
 * The host declared no transitions at all, so a lateral tab switch and a hierarchical
 * drill-down were drawn identically — the default cross-fade in both cases — and motion
 * carried no information about where you had just gone. The outgoing screen leaves quickly
 * and the incoming one arrives after it has cleared, rising the last 2% of its scale, so the
 * two never dissolve through each other into a grey frame.
 */
private val ScreenEnter: EnterTransition =
    fadeIn(tween(Motion.BASE, delayMillis = Motion.TAP, easing = Motion.Standard)) +
        scaleIn(
            animationSpec = tween(Motion.BASE, delayMillis = Motion.TAP, easing = Motion.Standard),
            initialScale = SCREEN_ENTER_SCALE,
        )

private val ScreenExit: ExitTransition = fadeOut(tween(Motion.TAP, easing = Motion.Exit))

/**
 * Routes that already own the live session, or exist to start one. The bar is visible
 * everywhere else — including pushed routes, where the tab bar is not.
 */
private val LIVE_BAR_HIDDEN_ROUTES = setOf(
    Route.ActiveWorkout.path,
    Route.WorkoutSummary.path,
    Route.LiveCardio.path,
    Route.ActivitySummary.path,
    // The start interstitial that used to be listed here is gone (amends Phase 1a's settled
    // decision 2). Its replacement, StartChooser, is a MODAL surface the user deliberately
    // opened, not ambient chrome — so the bar staying visible behind it is still exactly one
    // live-session affordance, and the sheet itself shows "Go to session" rather than any start.
)

/** Screens that ask before they are left: closing one for the lifter would lose what they typed. */
private val ASKS_BEFORE_LEAVING = setOf(
    Route.ActivityComposer.path,
    Route.RoutineEditor.path,
)

/**
 * Home in front for a reminder tap with nothing live. Its tab alone is not enough: it brings back
 * whatever was left open over Home (a workout's summary, a detail page), and Home, not drawn,
 * took the tap only once that screen was left, starting the session by itself then (audit X6,
 * R4). Those screens are closed now; one that asks before it is left is kept, and the tap is
 * held there instead.
 */
internal fun NavController.bringHomeForward(): HomeReach {
    // Already on Home's own screens: look before switching. Back from another tab to Home keeps
    // that tab's saved picture of Home, and switching would put the old picture in front and
    // file the screen being edited away where nothing brings it back.
    val onHomesTab = shippingTabs.none { it.route != Route.Home && hasEntry(it.route.path) }
    if (onHomesTab && ASKS_BEFORE_LEAVING.any { hasEntry(it) }) return HomeReach.BEHIND_AN_EDIT
    goToTab(Route.Home.path)
    // Home's tab is showing, as it was left: its back stack holds Home and what is over it.
    if (ASKS_BEFORE_LEAVING.any { hasEntry(it) }) return HomeReach.BEHIND_AN_EDIT
    if (currentBackStackEntry?.destination?.route != Route.Home.path) {
        popBackStack(Route.Home.path, inclusive = false)
    }
    return HomeReach.IN_FRONT
}

/**
 * A tab, with its own back stack: the tab left is saved, and the one reached comes back as it
 * was left.
 */
internal fun NavController.goToTab(path: String) {
    navigate(path) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavController.hasEntry(route: String): Boolean =
    try {
        getBackStackEntry(route)
        true
    } catch (_: IllegalArgumentException) {
        false
    }

@Composable
fun PersonalTrainerNav(
    openSessionId: String? = null,
    onOpenSessionConsumed: () -> Unit = {},
    openOccurrenceId: String? = null,
    /** The delivery behind a reminder's Start, handed to Home with [openOccurrenceId]. */
    openDeliveryId: String? = null,
    /** Identity of an unconsumed Start tap, preserved while Home is still waiting to read. */
    openOccurrenceRequestId: String? = null,
    onOpenOccurrenceConsumed: () -> Unit = {},
    reviewOccurrenceId: String? = null,
    onReviewOccurrenceConsumed: () -> Unit = {},
    settingsViewModel: SettingsViewModel = viewModel(),
    gateViewModel: OnboardingGateViewModel = viewModel(),
) {
    val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val weightUnit = settings.weightUnit
    val clockFormat = settings.clockFormat
    val gate by gateViewModel.gate.collectAsStateWithLifecycle()
    val application = LocalContext.current.applicationContext as Application
    val container = remember(application) { application.appContainer() }

    when (gate) {
        // Nothing, deliberately. DataStore has not spoken; flashing Home or the
        // settings-failed empty state on that frame is worse than a blank one.
        OnboardingGate.UNKNOWN -> return
        OnboardingGate.UNAVAILABLE -> {
            EmptyState(
                scene = EmptyScene.RETRY,
                title = DataHealthCopy.SETTINGS_TITLE,
                body = DataHealthCopy.SETTINGS_BODY,
                actionLabel = DataHealthCopy.RETRY,
                onAction = gateViewModel::retry,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Metrics.gutter),
            )
            return
        }
        OnboardingGate.APP -> Unit
    }

    val savePostureUi by settingsViewModel.savePostureUi.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        settingsViewModel.ensureSavePostureReady()
    }
    val launchAsked by settingsViewModel.launchPermissionsAsked.collectAsStateWithLifecycle()
    val restAlertsAsked by settingsViewModel.restAlertsAsked.collectAsStateWithLifecycle()
    val restAlertsAsk = remember(restAlertsAsked) {
        RestAlertsAsk(asked = restAlertsAsked, markAsked = settingsViewModel::markRestAlertsAsked)
    }
    val restExteriorAsked by settingsViewModel.restExteriorAsked.collectAsStateWithLifecycle()
    val restExteriorAsk = remember(restExteriorAsked) {
        RestExteriorAsk(asked = restExteriorAsked, markAsked = settingsViewModel::markRestExteriorAsked)
    }
    val pendingSettingsSubpage by settingsViewModel.pendingSettingsSubpage.collectAsStateWithLifecycle()

    val reduceMotion = LocalReducedMotion.current
    val screenEnter = if (reduceMotion) EnterTransition.None else ScreenEnter
    val screenExit = if (reduceMotion) ExitTransition.None else ScreenExit
    val barMs = if (reduceMotion) 0 else Motion.BASE
    val navController = rememberNavController()
    LaunchedEffect(pendingSettingsSubpage) {
        if (pendingSettingsSubpage == null) return@LaunchedEffect
        navController.navigate(Route.Settings.path) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    // Temper plates, not Material house/person/dumbbell/clock. The selected tab is volt
    // through tint; the drawings themselves stay monochrome so heat never sits on the chrome.
    // Library is not a tab. It is a catalog you visit to answer a question — "what could I
    // do for hamstrings" — and it was holding a fifth of the bottom bar for something
    // nobody navigates to as a destination. Every path that used to reach it as a tab now
    // pushes it with the filter already applied, which is how it was actually being used.
    // Settings *is* a tab (ADR-014): a dedicated space, not a gear on Home or Plan.
    val tabs = shippingTabs
    val liveBarViewModel: LiveSessionBarViewModel = viewModel()
    // V2: the one start gate. Activity-scoped and shared by Today and the StartChooser on
    // every tab, so each start gets the same admission (StartGate).
    val startGate: HomeViewModel = viewModel()
    val startGateUi by startGate.uiState.collectAsStateWithLifecycle()
    val gateSession by startGate.navigateToSession.collectAsStateWithLifecycle()
    val gateCardio by startGate.navigateToCardio.collectAsStateWithLifecycle()
    val gateComposer by startGate.navigateToComposer.collectAsStateWithLifecycle()
    val hasLiveSession by liveBarViewModel.hasLiveSession.collectAsStateWithLifecycle()
    val finishedNavigation by liveBarViewModel.finishedNavigation.collectAsStateWithLifecycle()
    val finishedActivityNavigation by liveBarViewModel.finishedActivityNavigation.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    var permissionWalkShowing by rememberSaveable { mutableStateOf(false) }
    val permissionWalkMayShow = LaunchPermissions.walkMayShow(
        postureChosen = savePostureUi.loaded && savePostureUi.chosen,
        onTabAwayFromSettings = routeAllowsPermissionWalk(route = currentDestination?.route),
        settingsPageOpening = pendingSettingsSubpage != null,
        alreadyShowing = permissionWalkShowing,
    )
    if (permissionWalkMayShow) {
        SideEffect { permissionWalkShowing = true }
        LaunchPermissionsHost(
            alreadyAsked = launchAsked,
            onAsked = settingsViewModel::markLaunchPermissionsAsked,
        )
    }
    DebugUpdateRequiredHost()
    // Presence only. Elapsed ticks inside LiveSessionBarHost so a 1 Hz
    // label cannot rebuild this NavHost.
    val hasLiveWorkout by liveBarViewModel.hasLiveWorkout.collectAsStateWithLifecycle()
    // Today carries its own Resume workout primary for a live strength workout (blueprint 4.1),
    // so the bar would only repeat it there.
    val hidesLiveBar = currentDestination?.route in LIVE_BAR_HIDDEN_ROUTES ||
        currentDestination?.route == Route.Home.path && hasLiveWorkout
    val showLiveBar = hasLiveSession && !hidesLiveBar
    LaunchedEffect(hidesLiveBar) {
        liveBarViewModel.setRouteHidesBar(hidesLiveBar)
    }
    // Before the back-stack flow emits, currentDestination is null. The start destination
    // is a tab, so treat that first frame as one — otherwise the bar slides up from nothing
    // on every cold start.
    val showBottomBar = navBackStackEntry == null || tabs.any { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.matchPattern } == true
    }

    LaunchedEffect(finishedNavigation) {
        val sessionId = finishedNavigation ?: return@LaunchedEffect
        navController.navigate(Route.WorkoutSummary.create(sessionId)) {
            popUpTo(Route.Home.path) { inclusive = false }
            launchSingleTop = true
        }
        liveBarViewModel.onFinishNavigationHandled()
    }

    LaunchedEffect(finishedActivityNavigation) {
        val activityId = finishedActivityNavigation ?: return@LaunchedEffect
        navController.navigate(Route.ActivitySummary.create(activityId)) {
            popUpTo(Route.Home.path) { inclusive = false }
            launchSingleTop = true
        }
        liveBarViewModel.onFinishNavigationHandled()
    }

    LaunchedEffect(openSessionId) {
        val sessionId = openSessionId ?: return@LaunchedEffect
        navController.navigate(Route.ActiveWorkout.create(sessionId)) {
            popUpTo(Route.ActiveWorkout.path) { inclusive = false }
            launchSingleTop = true
        }
        onOpenSessionConsumed()
    }

    val goToTab = remember(navController) {
        { path: String -> navController.goToTab(path) }
    }
    val openLive = remember(navController) {
        { sessionId: String, cardio: Boolean ->
            if (cardio) {
                navController.navigate(Route.LiveCardio.create(sessionId)) {
                    launchSingleTop = true
                }
            } else {
                navController.navigate(Route.ActiveWorkout.create(sessionId)) {
                    popUpTo(Route.ActiveWorkout.path) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }
    val resumeLive = remember(openLive) {
        { live: LiveSessionBarUiState -> openLive(live.sessionId, live.kind == LiveBarKind.ACTIVITY) }
    }

    var homeTap by remember { mutableStateOf<HomeTap?>(null) }
    ReminderHandoffHost(
        openStartId = openOccurrenceId,
        openDeliveryId = openDeliveryId,
        openRequestId = openOccurrenceRequestId,
        openReviewId = reviewOccurrenceId,
        verdict = { occurrenceId -> ReminderHandoff.verdict(container, occurrenceId) },
        bringHomeForward = { navController.bringHomeForward() },
        openLive = openLive,
        useReminder = { occurrenceId, deliveryId ->
            UsedReminder.markStarted(application, container, occurrenceId, deliveryId)
        },
        handToHome = { homeTap = it },
        onStartConsumed = onOpenOccurrenceConsumed,
        onReviewConsumed = onReviewOccurrenceConsumed,
    )

    val todayEpochDay = rememberTodayEpochDay(container.time)
    val restSnapshot by container.restTimerController.snapshot.collectAsStateWithLifecycle()
    val restCooldownActive = RestTimerMarkers.isCooldown(restSnapshot)
    // History's records link asks Body to scroll to its records card once.
    var focusBodyRecords by rememberSaveable { mutableStateOf(false) }
    // Leaving Body drops an unconsumed focus, so a later plain Body visit does not jump.
    val currentRoutePath = currentDestination?.route
    LaunchedEffect(currentRoutePath) {
        focusBodyRecords = BodyRecordsFocus.afterRouteChange(focus = focusBodyRecords, route = currentRoutePath)
    }
    var showStartSheet by rememberSaveable { mutableStateOf(false) }
    val pendingGymCommand by startGate.pendingGymCommand.collectAsStateWithLifecycle()
    val gateGyms by startGate.activeGyms.collectAsStateWithLifecycle()
    val gateGymVisits by startGate.gymVisits.collectAsStateWithLifecycle()
    val gateStarting by startGate.startState.collectAsStateWithLifecycle()
    // Same guard Today used: a stale attempt is released before a fresh chooser opens.
    var startsNowFrom by rememberSaveable { mutableStateOf<Long?>(null) }
    val openStartSheet = {
        startsNowFrom = null
        if (startGate.canEditStartChoice() && startGate.dismissStart()) showStartSheet = true
    }
    val openStartSheetFrom: (Long?) -> Unit = { day ->
        openStartSheet()
        if (showStartSheet) startsNowFrom = day
    }
    // Today consumes its own starts. Anywhere else the host does, so a start from Plan,
    // History or Body still lands on the workout it opened.
    val onHome = currentDestination?.route == Route.Home.path
    LaunchedEffect(gateSession, onHome) {
        val id = gateSession ?: return@LaunchedEffect
        if (onHome) return@LaunchedEffect
        navController.navigate(Route.ActiveWorkout.create(id)) { launchSingleTop = true }
        startGate.onSessionNavigationHandled()
    }
    LaunchedEffect(gateCardio, onHome) {
        val id = gateCardio ?: return@LaunchedEffect
        if (onHome) return@LaunchedEffect
        navController.navigate(Route.LiveCardio.create(id)) { launchSingleTop = true }
        startGate.onCardioNavigationHandled()
    }
    // A mixed Today start (no plannable session) opens the composer; off Home the host consumes it,
    // so it is never left queued to block the next start. On Home, HomeScreen consumes it.
    LaunchedEffect(gateComposer, onHome) {
        val mode = gateComposer ?: return@LaunchedEffect
        if (onHome) return@LaunchedEffect
        navController.navigate(Route.ActivityComposer.create(mode)) { launchSingleTop = true }
        startGate.onComposerNavigationHandled()
    }
    val openPermissionsSettings = {
        settingsViewModel.requestSettingsSubpage(SettingsPage.PERMISSIONS)
    }
    CompositionLocalProvider(
        LocalWeightUnit provides weightUnit,
        LocalDistanceUnit provides DistanceUnit.resolve(settings.storedDistanceUnit, weightUnit),
        LocalClockFormat provides clockFormat,
        LocalTodayEpochDay provides todayEpochDay,
        LocalRestAlertsAsk provides restAlertsAsk,
        LocalRestExteriorAsk provides restExteriorAsk,
        LocalRestCooldownActive provides restCooldownActive,
        LocalOpenPermissionsSettings provides openPermissionsSettings,
        LocalExerciseMediaStore provides container.exerciseMediaStore,
    ) {
        Scaffold(
            bottomBar = {
              Column {
                LiveSessionBarHost(
                    viewModel = liveBarViewModel,
                    visible = showLiveBar,
                    showBottomBar = showBottomBar,
                    barMs = barMs,
                    onResume = resumeLive,
                )
                // Slides rather than disappears: entering a workout used to delete the bar in
                // one frame and let the content jolt down into the space it had been holding.
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = slideInVertically(
                        animationSpec = tween(barMs, easing = Motion.Standard),
                    ) { it },
                    exit = slideOutVertically(
                        animationSpec = tween(barMs, easing = Motion.Exit),
                    ) { it },
                ) {
                    InstrumentNavBar(
                        tabs = tabs,
                        isSelected = { tab ->
                            currentDestination?.hierarchy?.any { it.route == tab.matchPattern } == true
                        },
                        onSelect = { tab -> goToTab(tab.route.path) },
                    )
                }
              }
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Route.Home.path,
                // consumeWindowInsets is what stops the double inset: this Scaffold has no top
                // bar, so its padding already contains the status-bar height, and without
                // consuming it every screen that mounts its own Scaffold applied that height a
                // second time — a dead strip above the title on every screen but Home.
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding),
                enterTransition = { screenEnter },
                exitTransition = { screenExit },
                popEnterTransition = { screenEnter },
                popExitTransition = { screenExit },
            ) {
                composable(Route.Home.path) {
                    HomeScreen(
                        isCurrent = onHome,
                        pendingOccurrenceStartId = homeTap?.startId,
                        pendingOccurrenceDeliveryId = homeTap?.deliveryId,
                        pendingOccurrenceRequestId = homeTap?.requestId,
                        onPendingOccurrenceConsumed = onOpenOccurrenceConsumed,
                        pendingOccurrenceReviewId = homeTap?.reviewId,
                        onPendingOccurrenceReviewConsumed = onReviewOccurrenceConsumed,
                        onResumeWorkout = { sessionId ->
                            navController.navigate(Route.ActiveWorkout.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onLogActivity = { mode ->
                            navController.navigate(Route.ActivityComposer.create(mode))
                        },
                        onOpenLiveCardio = { sessionId ->
                            navController.navigate(Route.LiveCardio.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenPlan = { goToTab(Route.Routines.path) },
                        onOpenRoutine = { navController.navigate(Route.RoutineEditor.create(it)) },
                        onOpenSession = { navController.navigate(Route.SessionDetail.create(it)) },
                        onOpenActivity = { navController.navigate(Route.ActivityDetail.create(it)) },
                        onOpenStartSheet = openStartSheet,
                        onOpenStartSheetFrom = openStartSheetFrom,
                        viewModel = startGate,
                    )
                }
                composable(Route.Progress.path) {
                    ProgressScreen(
                        onOpenExercise = { navController.navigate(Route.ExerciseDetail.create(it)) },
                        onOpenLibrary = { muscle -> navController.navigate(Route.Library.create(muscle)) },
                        onOpenRoutines = { goToTab(Route.Routines.path) },
                        onOpenStartSheet = openStartSheet,
                        onOpenCapabilityCheck = { navController.navigate(Route.CapabilityCheck.path) },
                        focusRecords = focusBodyRecords,
                        onRecordsFocused = { focusBodyRecords = false },
                    )
                }
                composable(Route.CapabilityCheck.path) {
                    CapabilityCheckScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = "library?muscle={muscle}",
                    arguments = listOf(
                        navArgument("muscle") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { entry ->
                    ExerciseLibraryScreen(
                        onBack = { navController.popBackStack() },
                        onCreateRoutine = { exerciseId ->
                            navController.navigate(Route.RoutineEditor.create("new", exerciseId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenExercise = { navController.navigate(Route.ExerciseDetail.create(it)) },
                        initialMuscle = Route.Library.parseMuscle(entry.arguments?.getString("muscle")),
                    )
                }
                composable(Route.Settings.path) {
                    SettingsScreen(
                        onOpenGuidedSetup = { navController.navigate(Route.Onboarding.path) },
                        viewModel = settingsViewModel,
                    )
                }
                composable(Route.Onboarding.path) {
                    OnboardingScreen(
                        onFinished = {
                            navController.popBackStack(Route.Home.path, inclusive = false)
                        },
                        onBuildMyOwn = { answers, unit ->
                            container.pendingCustomWeek.value = CustomWeekLaunch(answers, unit)
                            navController.navigate(Route.CustomWeek.path)
                        },
                    )
                }
                composable(Route.CustomWeek.path) {
                    val launch by container.pendingCustomWeek.collectAsStateWithLifecycle()
                    CustomWeekScreen(
                        onFinished = {
                            navController.popBackStack(Route.Home.path, inclusive = false)
                        },
                        onBack = { navController.popBackStack() },
                        preferredDays = launch?.answers?.preferredDays.orEmpty(),
                        answers = launch?.answers,
                        pendingWeightUnit = launch?.unit,
                    )
                }
                composable(
                    route = Route.PlanDay.path,
                    arguments = listOf(
                        navArgument("epochDay") { type = NavType.LongType },
                        navArgument("add") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                ) { entry ->
                    PlanDayScreen(
                        epochDay = entry.arguments?.getLong("epochDay") ?: 0L,
                        startInAdd = entry.arguments?.getBoolean("add") == true,
                        onBack = { navController.popBackStack() },
                        onOpenRoutine = { navController.navigate(Route.RoutineEditor.create(it)) },
                    )
                }
                composable(Route.Routines.path) { planEntry ->
                    val focusDay by planEntry.savedStateHandle
                        .getStateFlow<Long?>(PLAN_FOCUS_DAY, null)
                        .collectAsStateWithLifecycle()
                    PlanScreen(
                        focusDay = focusDay,
                        onFocusDayHandled = { planEntry.savedStateHandle[PLAN_FOCUS_DAY] = null },
                        onOpenRoutine = { navController.navigate(Route.RoutineEditor.create(it)) },
                        onOpenRoutines = { navController.navigate(Route.RoutineLibrary.create()) },
                        onOpenDay = { epochDay, add ->
                            navController.navigate(Route.PlanDay.create(epochDay, add))
                        },
                        onOpenStartSheet = openStartSheet,
                        onBuildWeek = {
                            container.pendingCustomWeek.value = null
                            navController.navigate(Route.CustomWeek.path)
                        },
                        onOpenLive = openLive,
                    )
                }
                routineLibraryDestination(navController)
                composable(Route.History.path) {
                    HistoryScreen(
                        onOpenSession = { navController.navigate(Route.SessionDetail.create(it)) },
                        onOpenActiveSession = { sessionId ->
                            navController.navigate(Route.ActiveWorkout.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenActivity = { navController.navigate(Route.ActivityDetail.create(it)) },
                        onOpenBodyRecords = {
                            focusBodyRecords = true
                            navController.goToTab(Route.Progress.path)
                        },
                        onOpenStartSheet = openStartSheet,
                    )
                }
                composable(
                    route = Route.RoutineEditor.path,
                    arguments = listOf(
                        navArgument("routineId") { type = NavType.StringType },
                        navArgument("initialExerciseId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) {
                    RoutineEditorScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = Route.ActiveWorkout.path,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) {
                    ActiveWorkoutScreen(
                        onExit = { navController.popBackStack() },
                        onOpenExercise = { navController.navigate(Route.ExerciseDetail.create(it)) },
                        onFinished = { sessionId ->
                            // The finished workout leaves the stack: back from the summary goes
                            // Home, never into a session that no longer accepts sets.
                            navController.navigate(Route.WorkoutSummary.create(sessionId)) {
                                popUpTo(Route.Home.path) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = Route.SessionDetail.path,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) { entry ->
                    val detail: SessionDetailViewModel = viewModel(viewModelStoreOwner = entry)
                    SessionDetailScreen(
                        viewModel = detail,
                        onBack = {
                            if (detail.summaryNeedsRefresh) {
                                val summaryEntry = try {
                                    navController.getBackStackEntry(Route.WorkoutSummary.path)
                                } catch (_: IllegalArgumentException) {
                                    null
                                }
                                if (summaryEntry?.arguments?.getString("sessionId") == entry.arguments?.getString("sessionId")) {
                                    summaryEntry?.savedStateHandle?.set(SUMMARY_CORRECTION_RESULT, true)
                                }
                            }
                            navController.popBackStack()
                        },
                        onOpenExercise = { navController.navigate(Route.ExerciseDetail.create(it)) },
                        onOpenActiveSession = { sessionId ->
                            navController.navigate(Route.ActiveWorkout.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = Route.WorkoutSummary.path,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) { entry ->
                    val summary: WorkoutSummaryViewModel = viewModel(viewModelStoreOwner = entry)
                    LaunchedEffect(entry, summary) {
                        entry.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                            entry.savedStateHandle.getStateFlow(SUMMARY_CORRECTION_RESULT, false).collect { changed ->
                                if (changed && summary.refreshAfterCorrection(entry.arguments?.getString("sessionId").orEmpty())) {
                                    entry.savedStateHandle[SUMMARY_CORRECTION_RESULT] = false
                                }
                            }
                        }
                    }
                    val summaryState by summary.uiState.collectAsStateWithLifecycle()
                    WorkoutSummaryScreen(
                        viewModel = summary,
                        onDone = {
                            navController.popBackStack(Route.Home.path, inclusive = false)
                        },
                        onOpenSession = { sessionId ->
                            navController.navigate(Route.SessionDetail.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenPlanDay = { day ->
                            navController.goToTab(Route.Routines.path)
                            if (day != null) {
                                runCatching { navController.getBackStackEntry(Route.Routines.path) }
                                    .getOrNull()?.savedStateHandle?.set(PLAN_FOCUS_DAY, day)
                            }
                        },
                        onStartToday = { start ->
                            val gymId = summaryState.sessionGymId
                            val admitted = when {
                                start.occurrenceId != null -> startGate.requestStart(
                                    StartCommand.Occurrence(
                                        occurrenceId = start.occurrenceId,
                                        gymId = gymId,
                                        needsGym = true,
                                    ),
                                )
                                start.leftover != null -> startGate.requestStart(
                                    StartCommand.Suggested(day = start.leftover, gymId = gymId, needsGym = true),
                                )
                                else -> false
                            }
                            if (admitted) {
                                navController.popBackStack(Route.Home.path, inclusive = false)
                            }
                        },
                    )
                }
                composable(
                    route = Route.ActivityComposer.path,
                    arguments = listOf(navArgument("mode") { type = NavType.StringType }),
                ) {
                    ActivityComposerScreen(
                        onBack = { navController.popBackStack() },
                        onSaved = { activityId ->
                            navController.navigate(Route.ActivitySummary.create(activityId)) {
                                popUpTo(Route.Home.path) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = Route.LiveCardio.path,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) {
                    LiveCardioScreen(
                        onExit = { navController.popBackStack() },
                        onFinished = { activityId ->
                            navController.navigate(Route.ActivitySummary.create(activityId)) {
                                popUpTo(Route.Home.path) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = Route.ActivityDetail.path,
                    arguments = listOf(navArgument("activityId") { type = NavType.StringType }),
                ) {
                    ActivityDetailScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(
                    route = Route.ActivitySummary.path,
                    arguments = listOf(navArgument("activityId") { type = NavType.StringType }),
                ) {
                    ActivityDetailScreen(
                        celebration = true,
                        onBack = {
                            navController.popBackStack(Route.Home.path, inclusive = false)
                        },
                    )
                }
                composable(
                    route = Route.ExerciseDetail.path,
                    arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
                ) {
                    ExerciseDetailScreen(
                        onBack = { navController.popBackStack() },
                        // launchSingleTop so bouncing between a session and one of its lifts does
                        // not stack a new copy of the same screen on every hop.
                        onOpenSession = { sessionId ->
                            navController.navigate(Route.SessionDetail.create(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenActivity = { activityId ->
                            navController.navigate(Route.ActivityDetail.create(activityId)) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
        }
        pendingGymCommand?.let { command ->
            val caption = when (command) {
                is StartCommand.Occurrence -> GymCopy.startsOnPick("This workout")
                is StartCommand.Free -> GymCopy.startsOnPick("Empty workout")
                is StartCommand.Routine -> GymCopy.startsOnPick("This routine")
                is StartCommand.Suggested -> GymCopy.startsOnPick(command.day.focusTitle)
                is StartCommand.Aux -> GymCopy.startsOnPick("Extra workout")
                is StartCommand.Cardio, is StartCommand.Discard -> null
            }
            GymPickSheet(
                visible = true,
                mode = GymPickMode.START,
                title = stringResource(R.string.gym_pick_sheet_title),
                caption = caption,
                gyms = gateGyms,
                visits = gateGymVisits,
                selectedId = null,
                pendingGymId = null,
                loading = false,
                error = null,
                onRetry = {},
                onPick = { gymId ->
                    startGate.fulfillGymPick(gymId, expectedAttemptId = gateStarting.attemptId)
                },
                onCancel = startGate::clearPendingGymPick,
            )
        }
        if (showStartSheet) {
            var gymsSeen by rememberSaveable { mutableStateOf(false) }
            if (gateGyms.isNotEmpty() && !gymsSeen) gymsSeen = true
            StartChooser(
                onDismiss = { showStartSheet = false },
                gate = startGate,
                startsNowFrom = startsNowFrom,
                suggestedKit = startGateUi.suggestedExtraEquipment,
                gyms = gateGyms,
                gymVisits = gateGymVisits,
                gymsLoading = !gymsSeen && gateGyms.isEmpty(),
                onEditRoutine = { navController.navigate(Route.RoutineEditor.create(it)) },
                onOpenPlan = { goToTab(Route.Routines.path) },
                onOpenRoutines = { navController.navigate(Route.RoutineLibrary.create()) },
                onWorkoutStarted = { sessionId ->
                    navController.navigate(StartOptionsNav.workout(sessionId)) {
                        launchSingleTop = true
                    }
                },
                onLogPast = {
                    navController.navigate(StartOptionsNav.composer(StartOptionsNav.PAST))
                },
                onLogCardio = {
                    navController.navigate(StartOptionsNav.composer(StartOptionsNav.CARDIO))
                },
                onLogMixed = {
                    navController.navigate(StartOptionsNav.composer(StartOptionsNav.MIXED))
                },
                onOpenLiveActivity = { sessionId ->
                    navController.navigate(StartOptionsNav.liveCardio(sessionId)) {
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}

/**
 * The bottom bar, hand-rolled.
 *
 * Material's `NavigationBar` was the loudest stock-template signal left in the product: a
 * lavender pill sliding under the active icon, on a container a step lighter than the window
 * it sits on. Here the bar *is* the window colour, separated by one hairline, and the active
 * destination is marked the way an instrument marks a live channel — a volt tick over the
 * icon, with the icon and its label in the accent and every other tab in [TextSecondary].
 *
 * No ripple: a bloom spreading out of a 24dp icon is Material's own signature, and on a
 * near-black field a pressed fill says the same thing without the animation.
 */
@Composable
internal fun InstrumentNavBar(
    tabs: List<Tab>,
    isSelected: (Tab) -> Boolean,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Pit),
    ) {
        HairlineDivider(startIndent = 0.dp)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                // Material's NavigationBar applied this; without it the tabs are five
                // unrelated controls to a screen reader rather than "tab 2 of 5".
                .selectableGroup()
                // The inset sits below the row rather than inside it, so the 64dp of touch
                // target survives on a phone with gesture navigation.
                .navigationBarsPadding()
                .testTag("primary-navigation"),
        ) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val widthPixels = with(density) { maxWidth.toPx() }
            val labelWidths = tabs.associateWith { tab ->
                measurer.measure(
                    text = AnnotatedString(tab.label.uppercase()),
                    style = InstrumentType.kicker,
                    softWrap = false,
                ).size.width
            }
            val compactPadding = with(density) { (NAV_ICON_SIZE + Metrics.space8 + Metrics.hairline).toPx() }
            val cellPixels = widthPixels / tabs.size
            val labelPadding = with(density) { Metrics.space2.toPx() }
            val fits = maxWidth >= Metrics.touchMin * tabs.size && tabs.all { tab ->
                labelWidths.getValue(tab) + labelPadding <= cellPixels
            }
            val rows = tabs.chunked(if (fits) tabs.size else 3)
            // Preserve a fitting five-item row. Inline icons are only a height
            // optimization; they must never force an otherwise needless row.
            val compact = maxHeight < Metrics.compactWindowHeight && rows.all { row ->
                row.all { tab -> labelWidths.getValue(tab) + compactPadding <= widthPixels / row.size }
            }
            Column {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { tab ->
                            NavTab(
                                tab = tab,
                                selected = isSelected(tab),
                                onClick = { onSelect(tab) },
                                modifier = Modifier.weight(1f),
                                compact = compact,
                                labelWidth = with(density) { labelWidths.getValue(tab).toDp() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTab(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    labelWidth: Dp = 0.dp,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val content by animateColorAsState(
        targetValue = if (selected) Volt else TextSecondary,
        animationSpec = instrumentTween(Motion.FAST),
        label = "nav-tab-content",
    )
    val tick by animateColorAsState(
        targetValue = if (selected) Volt else Color.Transparent,
        animationSpec = instrumentTween(Motion.FAST),
        label = "nav-tab-tick",
    )
    val background by animateColorAsState(
        targetValue = if (pressed) SurfacePressed else Pit,
        animationSpec = instrumentTween(Motion.TAP),
        label = "nav-tab-press",
    )

    Column(
        modifier = modifier
            .heightIn(min = if (compact) Metrics.touchMin else NAV_BAR_HEIGHT)
            .background(background)
            .then(if (focused) Modifier.border(Metrics.emphasisBorder, Volt, RoundedCornerShape(Radius.xs)) else Modifier)
            .testTag("navigation-${tab.route.path}")
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    Haptics.tick(view)
                    onClick()
                },
            )
            .padding(vertical = Metrics.space1),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Metrics.space1, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(width = NAV_TICK_WIDTH, height = NAV_TICK_HEIGHT)
                .background(tick, Radius.full),
        )
        val icon: @Composable () -> Unit = {
            Icon(tab.icon, contentDescription = null, tint = content, modifier = Modifier.size(NAV_ICON_SIZE))
        }
        val label: @Composable (Modifier) -> Unit = { labelModifier ->
            Text(
                text = tab.label.uppercase(), style = InstrumentType.kicker,
                color = content, textAlign = TextAlign.Center,
                modifier = labelModifier.padding(horizontal = Metrics.space1),
            )
        }
        if (compact) {
            // Keep all labels and targets, but share the icon/label line in
            // short windows so system bars and a live error cannot consume
            // the entire scrolling viewport.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Metrics.space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space2, Alignment.CenterHorizontally),
            ) {
                icon()
                label(Modifier.width(labelWidth + Metrics.space2 + Metrics.hairline))
            }
        } else {
            icon()
            label(Modifier.fillMaxWidth())
        }
    }
}

private const val SCREEN_ENTER_SCALE = 0.98f
private val NAV_BAR_HEIGHT = 64.dp
private val NAV_ICON_SIZE = 24.dp
private val NAV_TICK_WIDTH = 16.dp
private val NAV_TICK_HEIGHT = 3.dp

/**
 * v4 V3: the Routines destination. Its RoutinesViewModel is scoped to this entry, so opening
 * Routines never builds a second PlanViewModel (which would consume Plan's one-shot flags).
 */
internal fun NavGraphBuilder.routineLibraryDestination(
    navController: NavController,
    factory: ViewModelProvider.Factory? = null,
) {
    composable(Route.RoutineLibrary.path) {
        RoutinesScreen(
            onBack = { navController.popBackStack() },
            onOpenRoutine = { navController.navigate(Route.RoutineEditor.create(it)) },
            onOpenLibrary = { navController.navigate(Route.Library.create(null)) },
            viewModel = viewModel<RoutinesViewModel>(factory = factory),
        )
    }
}

/** History's one-shot "scroll Body to its records" flag survives only while Body is showing. */
internal object BodyRecordsFocus {
    fun afterRouteChange(focus: Boolean, route: String?): Boolean =
        focus && (route == null || route == Route.Progress.path)
}
