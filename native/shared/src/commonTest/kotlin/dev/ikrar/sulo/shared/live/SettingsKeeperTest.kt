package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.prefs.AppChoices
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.prefs.MkpkLoad
import dev.ikrar.sulo.core.prefs.Prefs
import dev.ikrar.sulo.core.time.DueFormat
import dev.ikrar.sulo.shared.CampusGroup
import dev.ikrar.sulo.shared.LanguageChoice
import dev.ikrar.sulo.shared.MotionChoice
import dev.ikrar.sulo.shared.NewsCategory
import dev.ikrar.sulo.shared.NoticeSound
import dev.ikrar.sulo.shared.ReminderSettings
import dev.ikrar.sulo.shared.ReminderStage
import dev.ikrar.sulo.shared.Settings
import dev.ikrar.sulo.shared.TextSize
import dev.ikrar.sulo.shared.ThemeChoice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsKeeperTest {
    private val fresh = settingsFrom(Prefs(), AppChoices())

    @Test
    fun aNewPhoneStartsTheWayThePagesDo() = assertEquals(Settings(), fresh)

    @Test
    fun everyChoiceComesBack() {
        val chosen = Settings(
            "Ikrar", 2023, ThemeChoice.DARK, LanguageChoice.ENGLISH, TextSize.LARGE, MotionChoice.LIGHT,
            ReminderSettings(on = false, stages = setOf(ReminderStage.HOUR_1, ReminderStage.DAY_1), quiet = false, quietFrom = 60, quietUntil = 300, lastAtNight = false, morning = 330),
            morningSummary = true, watch = true, sound = NoticeSound.SILENT, appSounds = false, campus = setOf(CampusGroup.EXAMS), countdown = true, lock = true,
            showsGrades = true, privacy = true, ticksOnSikola = true, ownOnSikola = true, neosiaAuto = true, creditsAll = 150, mkpkLoad = null, mkpkReminders = false,
        )
        assertEquals(chosen, settingsFrom(Prefs().after(Settings(), chosen), choicesOf(chosen)))
        assertEquals(Settings(), settingsFrom(Prefs().after(Settings(), chosen).after(chosen, Settings()), choicesOf(Settings())))
    }

    /** 1.2.0 had finer choices than the switches here. Nobody loses theirs by turning on something else. */
    @Test
    fun whatHasNoSwitchHereStaysAsItWas() {
        val old = Prefs(dueFormat = DueFormat.REMAINING, calendarNotices = setOf(CalendarNotice.KRS))
        val now = old.after(settingsFrom(old, AppChoices()), settingsFrom(old, AppChoices()).copy(theme = ThemeChoice.DARK))
        assertEquals(DueFormat.REMAINING, now.dueFormat)
        assertEquals(setOf(CalendarNotice.KRS), now.calendarNotices)
        assertNull(now.mkpkLoad, "never confirmed")
        assertEquals(MkpkLoad.TEN, now.after(fresh, fresh.copy(mkpkLoad = 10)).mkpkLoad)
    }

    @Test
    fun everyKindOfNewsHasItsOwnSwitch() {
        for (one in NewsCategory.entries) assertEquals(setOf(one), silentIn(newsWithout(setOf(one))))
    }
}
