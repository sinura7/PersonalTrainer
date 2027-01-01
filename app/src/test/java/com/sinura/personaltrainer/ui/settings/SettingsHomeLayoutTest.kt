package com.sinura.personaltrainer.ui.settings

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHomeLayoutTest {
    @Test
    fun settingsRootIsAnIndexNotAFilingCabinet() {
        val home = readOwned("ui/settings/SettingsHome.kt")
        assertTrue(home.contains("SettingsHomeCopy.DISPLAY"))
        assertTrue(home.contains("SettingsHomeCopy.REMINDERS"))
        assertFalse(home.contains("SettingsHomeCopy.GENERATOR"))
        assertFalse(home.contains("SettingsHomeCopy.SAVE_POSTURE"))
        assertTrue(home.contains("SettingsHomeCopy.ACCOUNT"))
        assertTrue(home.contains("SettingsHomeCopy.BACKUP"))
        assertFalse(home.contains("SettingsTags.ROW_SAVE_POSTURE"))
        assertTrue(home.contains("TemperIcons.Display"))
        assertTrue(home.contains("TemperIcons.Reminders"))
        assertFalse(home.contains("TemperIcons.Generator"))
        assertTrue(home.contains("TemperIcons.Rest"))
        assertTrue(home.contains("SettingsHomeCopy.PERMISSIONS_TITLE"))
        assertTrue(home.contains("SettingsTags.ROW_PERMISSIONS"))
        assertTrue(home.contains("TemperIcons.Bodyweight"))
        assertTrue(home.contains("TemperIcons.Backup"))
        assertFalse(home.contains("TemperIcons.YourPlan"))
        assertFalse(home.contains("TemperIcons.Plan"))
        assertFalse(home.contains("TemperIcons.Diagnostics"))
        assertTrue(home.contains("TemperIcons.About"))
        assertTrue(home.contains("TemperIcons.Check"))
        assertTrue(home.contains("TemperIcons.Chevron"))
        assertTrue(home.contains("SettingsHomeCopy.UPDATE"))
        assertTrue(home.contains("SettingsTags.ROW_UPDATE"))
        assertFalse(home.contains("SchedulePrefsSection"))
        assertFalse(home.contains("CoachingSection"))
        assertFalse(home.contains("BackupRestoreSection"))
        assertFalse(home.contains("Generate a week"))
        assertFalse(home.contains("ReminderPrefsSection"))
        assertFalse(home.contains("ReminderTimeWheel"))
        assertFalse(home.contains("SettingsHomeCopy.LOG"))
        assertFalse(home.contains("SettingsHomeCopy.FOUNDATION"))
        assertFalse(home.contains("SettingsTags.ROW_LOG"))
        assertFalse(home.contains("SettingsTags.ROW_FOUNDATION"))

        val screen = readOwned("ui/settings/SettingsScreen.kt")
        assertTrue(screen.contains("SettingsHome("))
        assertTrue(screen.contains("SettingsPage.SAVE_POSTURE"))
        assertTrue(screen.contains("SavePostureSection("))
        assertTrue(screen.contains("SettingsPage.ACCOUNT"))
        assertTrue(screen.contains("AccountSection("))
        assertTrue(screen.contains("SettingsPage.HOME"))
        assertFalse(screen.contains("SettingsPage.GENERATOR"))
        assertTrue(screen.contains("SettingsPage.REMINDERS"))
        assertTrue(screen.contains("SettingsPage.PERMISSIONS"))
        assertTrue(screen.contains("PermissionsSection("))
        assertTrue(screen.contains("BackupRestoreSection("))
        assertFalse(screen.contains("Generate a week"))
        assertFalse(screen.contains("viewModel::requestGenerateWeek"))
        val homeBranch = screen.substringAfter("SettingsPage.HOME").substringBefore("SettingsPage.DISPLAY")
        assertFalse(homeBranch.contains("SchedulePrefsSection"))
        assertFalse(homeBranch.contains("BackupRestoreSection"))
        assertFalse(homeBranch.contains("Generate a week"))
        val backupPane = screen.substringAfter("private fun SettingsBackupPane")
        assertTrue(backupPane.contains("SettingsTags.ROW_SAVE_POSTURE"))
    }

    @Test
    fun debugLogAndFoundationSitUnderAboutNotTheRoot() {
        val home = readOwned("ui/settings/SettingsHome.kt")
        assertFalse(home.contains("BuildConfig.DEBUG"))
        val about = readOwned("ui/settings/AboutSections.kt")
        assertTrue(about.contains("SettingsHomeCopy.DEVELOPER"))
        assertTrue(about.contains("SettingsHomeCopy.LOG"))
        assertTrue(about.contains("SettingsHomeCopy.FOUNDATION"))
        assertTrue(about.contains("SettingsTags.ROW_LOG"))
        assertTrue(about.contains("SettingsTags.ROW_FOUNDATION"))
        assertTrue(about.contains("BuildConfig.DEBUG"))
        assertTrue(about.contains("SettingsTags.ROW_DIAGNOSTICS"))
        assertTrue(about.contains("SettingsTags.ROW_PLAN"))
        val screen = readOwned("ui/settings/SettingsScreen.kt")
        assertTrue(screen.contains("onOpenLog"))
        assertTrue(screen.contains("onOpenFoundation"))
        assertTrue(screen.contains("onOpenDiagnostics"))
        assertTrue(screen.contains("onOpenPlan"))
        assertTrue(screen.contains("SettingsPage.LOG"))
        assertTrue(screen.contains("SettingsPage.FOUNDATION"))
        assertTrue(screen.contains("SettingsPage.DIAGNOSTICS"))
    }

    @Test
    fun reminderTimeIsAScrollWheelNotHourChips() {
        val reminders = readOwned("ui/reminders/ReminderPrefsSection.kt")
        assertTrue(reminders.contains("ReminderTimeWheel"))
        assertTrue(reminders.contains("GymCard"))
        assertFalse(reminders.contains("(1..12).forEach"))
        assertFalse(reminders.contains("ReminderCopy.minuteChoices"))
        assertFalse(reminders.contains("FlowRow"))

        val wheel = readOwned("ui/reminders/ReminderTimeWheel.kt")
        assertTrue(wheel.contains("SnapWheelColumn"))
        assertTrue(wheel.contains("periodLabels"))
        assertFalse(wheel.contains("InstrumentChip"))
        val snap = readOwned("ui/components/SnapWheel.kt")
        assertTrue(snap.contains("VerticalPager"))
        assertTrue(snap.contains("PageSize.Fixed"))
    }

    @Test
    fun getStartedSheetStaysGone() {
        val roots = listOf(
            File("app/src/main/java/com/sinura/personaltrainer/ui/home/GetStartedSheet.kt"),
            File("../app/src/main/java/com/sinura/personaltrainer/ui/home/GetStartedSheet.kt"),
        )
        assertFalse(roots.any { it.isFile })
        val home = readOwned("ui/home/HomeScreen.kt")
        assertFalse(home.contains("GetStartedSheet"))
        assertFalse(home.contains("Get started"))
        assertTrue(home.contains("DebugUpdateBanner"))
        assertTrue(home.contains("rememberDebugUpdatePort"))
        assertTrue(home.contains("debugUpdate::install"))
        val screen = readOwned("ui/settings/SettingsScreen.kt")
        assertTrue(screen.contains("DebugUpdateBanner"))
        assertTrue(screen.contains("BuildConfig.DEBUG"))
        assertTrue(screen.contains("debugUpdate::install"))
        assertFalse(screen.contains("Get started"))
    }

    private fun readOwned(relative: String): String {
        val roots = listOf(
            File("app/src/main/java/com/sinura/personaltrainer"),
            File("../app/src/main/java/com/sinura/personaltrainer"),
        )
        val file = roots.map { File(it, relative) }.first { it.isFile }
        return file.readText()
    }
}
