package com.sinura.personaltrainer.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing, on a 4dp grid.
 *
 * The old token object held five values and was consumed by eleven of forty UI files;
 * roughly a hundred and ten inline padding literals sat beside the tokens they duplicated.
 * Worse, its screen padding and its section gap were both 20dp, so the scale could not
 * express hierarchy at all — the distance between two unrelated sections equalled the
 * page margin.
 *
 * Here a section owns the whitespace above it ([sectionGap] 24) and cards inside a section
 * sit close together ([cardGap] 8), so grouping is visible before a single word is read.
 * Named steps stay on the 4 / 8 / 16 / 24 / 32 / 48 grid.
 *
 * Touch sizes are floors, not suggestions. [commit] and the stepper plates exist because
 * this is used one-handed, sweating, with a bar loaded; density gains are never taken out
 * of them.
 */
object Metrics {
    val space1: Dp = 4.dp
    val space2: Dp = 8.dp
    val space3: Dp = 12.dp
    val space4: Dp = 16.dp
    val space5: Dp = 20.dp
    val space6: Dp = 24.dp
    val space7: Dp = 32.dp
    val space8: Dp = 40.dp
    val space9: Dp = 48.dp

    /** Screen margin. Tighter than the 20dp it replaces; the 4dp goes to the numerals. */
    val gutter: Dp = space4

    val cardPadding: Dp = space4

    /** Between sibling cards inside one section. */
    val cardGap: Dp = space2

    /** Between sections. */
    val sectionGap: Dp = space6

    /** Between a section's kicker and its content. */
    val kickerGap: Dp = space2

    /** Tab marks and Settings row marks. */
    val icon: Dp = 24.dp

    /** Trailing chevron on an index row. Smaller than [icon] so the title keeps the eye. */
    val chevron: Dp = 16.dp

    /** Hairline indent under a leading [icon] in an InstrumentRow. */
    val rowIconHairline: Dp = space4 + icon + space3

    val hairline: Dp = 1.dp

    /** A border that has to read as a state, not just an edge: selected, or being edited. */
    val emphasisBorder: Dp = 2.dp

    /** Absolute minimum touch target. */
    val touchMin: Dp = 48.dp

    /** Persistent chrome shares lines in short windows to leave usable content. */
    val compactWindowHeight: Dp = 400.dp
    val inputDialogMaxWidth: Dp = 560.dp

    /** Bounded, scrollable unfinished fields leave the owning receipt reachable. */
    internal val recoveryPreviewMax: Dp = 240.dp

    /**
     * One snap-wheel numeral. Rest length (Packet E still) and reminder
     * / onboarding wheels keep this row. Floor weight and reps left it.
     */
    val wheelRow: Dp = space8

    /** Packet B: left/right plates on the gym-floor weight and reps wells. */
    val stepperPlateWidth: Dp = 64.dp

    /** Weight plates. Same height as [commit]. */
    val stepperWeightHeight: Dp = 64.dp

    /** Reps / hold-draft plates. Bodyweight reps use [stepperWeightHeight]. */
    val stepperRepsHeight: Dp = 64.dp

    /** Center numeral well on the gym floor. */
    val stepperNumeralMinWidth: Dp = 152.dp

    /** A list row with a value on the trailing edge. */
    val rowMin: Dp = 56.dp

    /** v4 V4: the inline rest bar above the next set. Same floor as a list row. */
    val restBar: Dp = rowMin

    /** Refresh: left accent stripe on the RestBar (V4 grows [restBar] to 72 dp). */
    val restBarAccent: Dp = 3.dp

    /** v4 V4: the rest bar's remaining-time track. */
    val restBarProgress: Dp = 4.dp

    /** Today hero and done cards. */
    val heroCardPadding: Dp = space4

    /** Dock prelude line height matches [InstrumentType.caption]. */
    val dockPreludeGap: Dp = space2

    /** Gym plate badge size in refresh kit plates (uses [com.sinura.personaltrainer.ui.components.GymBadgeSize.Small]). */
    /** Gym plate minimum height (112 dp when the last-here line shows). */
    val gymPlateMinHeight: Dp = 96.dp

    val gymPlateGap: Dp = space2

    val gymPlatePaddingTop: Dp = space2

    val gymPlatePaddingBottom: Dp = space2

    val gymPlateCheck: Dp = space4

    val gymPlateMinCell: Dp = 56.dp

    /** Start / Add sheet tiles. */
    val startTileMin: Dp = 68.dp

    val startTileMinWidth: Dp = 156.dp

    val startTilePaddingH: Dp = space4

    val startTilePaddingV: Dp = space2

    val filterChipPaddingH: Dp = startTilePaddingH

    /** Sheet grab handle (C22). */
    val sheetGrabWidth: Dp = space8

    val sheetGrabHeight: Dp = space1

    val tileIcon: Dp = 28.dp

    /** Role tag drawn height (not a touch target). */
    val roleTagHeight: Dp = 19.dp

    val roleTagPaddingH: Dp = 7.dp

    val segmentTrackInset: Dp = 3.dp

    /** Segmented control track height; insets keep each segment at [touchMin]. */
    val segmentTarget: Dp = touchMin + segmentTrackInset * 2

    /** Filter chip drawn height (48 dp touch target via padding). */
    val filterChip: Dp = 32.dp

    val setPill: Dp = 32.dp

    /** Buttons and controls that get used mid-session. */
    val control: Dp = 56.dp

    /** Packet C: Finish / Discard in the workout header. Plan ≥ 64 × 48. */
    val headerActMin: Dp = 64.dp

    /**
     * Image-led exercise hero. Landscape uses a shorter still so the wells stay on a
     * 360 dp-tall bench phone.
     *
     * 112 dp on the active workout turned out to buy nothing: the words beside the still
     * measure 110 dp, so they, not the picture, set that row's height. 88 dp costs the row
     * about 2 dp and gives the exercise's name 24 dp more width, which is where the height
     * actually comes back — a long name wraps a line less often (ADR-027 decision 1,
     * amended).
     */
    val exerciseHeroImage: Dp = 88.dp
    /** Compact identity on the active workout; artwork remains uncropped. */
    val workoutIdentityImage: Dp = 64.dp
    val exerciseHeroImageLandscape: Dp = 88.dp
    val exerciseHeroMin: Dp = 128.dp

    /**
     * Equipment glyph beside hero copy. Never a percentage of the still,
     * and never larger than this when it does overlay a smaller thumb.
     */
    val equipmentGlyph: Dp = 24.dp

    /** Reserved dock rows so Log's bottom edge does not jump. */
    val logTimerRow: Dp = control
    val logContextRail: Dp = control

    /**
     * Live workout dock: timer companion row and Log commit, sized down modestly so Tempo
     * can sit above the bar without crowding the floor. Floors stay at [touchMin] (48 dp).
     */
    val logFloorTimerRow: Dp = touchMin
    val logFloorCommit: Dp = 64.dp

    /** Scroll clearance when Tempo is pinned above the dock (compact one-line strip). */
    val logFloorTempoCompact: Dp = 56.dp

    /** Scroll clearance when Tempo shows the full card above the dock. */
    val logFloorTempoFull: Dp = 128.dp

    /** Plan week rest day row minimum height (v3 blueprint 4.2). */
    val planRestRow: Dp = rowMin

    /** Primary commit control app-wide (recovery Keep, rest card, cardio, dock Next/Finish): 72 dp. */
    val commit: Dp = 72.dp

    /** Stat strip row minimum. */
    val statStripMin: Dp = commit

    /** Plan week training day row minimum height (v3 blueprint 4.2; a minimum, rows grow with text). */
    val planTrainingRow: Dp = commit

    /**
     * Round − / + plates beside the hero numerals on the active workout: the area a thumb
     * aims at.
     *
     * [touchMin], not [control]. This is the floor and it does not move — these are pressed
     * mid-set, one handed, with a bar loaded.
     */
    val stepperRound: Dp = touchMin

    /**
     * How far inside [stepperRound] that plate is actually drawn.
     *
     * The circle you see and the area that answers your thumb are two different boxes. The
     * owner asked for a smaller, more deliberate plate; shrinking the target would have
     * bought that at the cost of a missed tap with a loaded bar in front of you, so only the
     * drawing shrank — 48 dp pressed, 36 dp drawn. Do not "tidy" this by making them equal.
     */
    val stepperPlateInset: Dp = 6.dp

    /** The rest card's small countdown ring, and its stroke. */
    val restRingSmall: Dp = 48.dp
    /** In-workout rest floor ring (screen 09). */
    val restRingLarge: Dp = 240.dp
    val ringStroke: Dp = 4.dp
    val restRingStroke: Dp = 10.dp

    /** Segmented session progress under the workout title. */
    val progressTrack: Dp = space1

    /** Numbered marker on a set-history chip, and the ring around the current set. */
    val setMarker: Dp = 28.dp

    /** Small help affordance (the RPE question mark). Target stays [touchMin]. */
    val helpMark: Dp = 20.dp

    /**
     * The mark on a chip the coach suggests but has not selected.
     *
     * It sits in the chip's corner rather than beside the label, so five equal RPE chips
     * still fit across 360 dp at font scale 2.0: a suggestion must not cost width.
     */
    val markDot: Dp = 6.dp

    /** Bottom-of-list clearance so a floating action never covers the last row. */
    val fabClearance: Dp = 88.dp
}
