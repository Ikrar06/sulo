package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.prefs.Animation
import dev.ikrar.sulo.core.prefs.AppChoices
import dev.ikrar.sulo.core.prefs.CalendarNotice
import dev.ikrar.sulo.core.prefs.Language
import dev.ikrar.sulo.core.prefs.MkpkLoad
import dev.ikrar.sulo.core.prefs.NewsSettings
import dev.ikrar.sulo.core.prefs.Prefs
import dev.ikrar.sulo.core.prefs.Theme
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

private val THEMES = mapOf(ThemeChoice.LIGHT to Theme.LIGHT, ThemeChoice.DARK to Theme.DARK, ThemeChoice.PHONE to Theme.SYSTEM)
private val LANGUAGES = mapOf(LanguageChoice.INDONESIAN to Language.ID, LanguageChoice.ENGLISH to Language.EN, LanguageChoice.PHONE to null)
private val MOTIONS = mapOf(MotionChoice.AUTO to Animation.AUTO, MotionChoice.FULL to Animation.FULL, MotionChoice.LIGHT to Animation.LITE)
private val LOADS = mapOf(20 to MkpkLoad.TWENTY, 10 to MkpkLoad.TEN, null to MkpkLoad.NONE)
private val CAMPUS = mapOf(
    CampusGroup.KRS_AND_FEES to setOf(CalendarNotice.KRS, CalendarNotice.UKT),
    CampusGroup.EXAMS to setOf(CalendarNotice.UTS, CalendarNotice.UAS),
    CampusGroup.LIMITS to setOf(CalendarNotice.PEMBATALAN, CalendarNotice.PENGUNDURAN, CalendarNotice.SANGGAH),
    CampusGroup.DAYS_OFF to setOf(CalendarNotice.LIBUR),
)

private fun <A, B> Map<A, B>.chosenFor(kept: B): A? = entries.firstOrNull { it.value == kept }?.key
private val ReminderStage.minutes get() = (seconds / 60).toInt()

/** What the pages show, out of what 1.2.0 already kept and the few choices it did not have. */
internal fun settingsFrom(prefs: Prefs, choices: AppChoices): Settings = Settings(
    nickname = prefs.nickname,
    year = prefs.intakeYear,
    theme = THEMES.chosenFor(prefs.theme) ?: ThemeChoice.PHONE,
    language = LANGUAGES.chosenFor(prefs.language) ?: LanguageChoice.PHONE,
    textSize = TextSize.entries.firstOrNull { it.name == choices.textSize } ?: TextSize.USUAL,
    motion = MOTIONS.chosenFor(prefs.animation) ?: MotionChoice.AUTO,
    reminders = with(prefs.reminders) {
        ReminderSettings(
            on = enabled,
            stages = ReminderStage.entries.filter { it.minutes in stages }.toSet(),
            quiet = quiet.enabled, quietFrom = quiet.startMin, quietUntil = quiet.endMin, lastAtNight = lastStageDuringQuiet,
            morning = morning.atMin,
        )
    },
    morningSummary = prefs.reminders.morning.enabled,
    watch = choices.watch,
    sound = NoticeSound.entries.firstOrNull { it.name == choices.sound } ?: NoticeSound.ONE,
    appSounds = choices.appSounds,
    campus = CAMPUS.filterValues { dates -> dates.any { it in prefs.calendarNotices } }.keys,
    countdown = prefs.dueFormat == DueFormat.COUNTDOWN,
    lock = choices.lock,
    showsGrades = prefs.gradesShown,
    privacy = prefs.privacyMode,
    ticksOnSikola = prefs.doneToSikola,
    ownOnSikola = prefs.ownToSikolaCalendar,
    neosiaAuto = prefs.neosiaAutoVisit,
    creditsAll = prefs.creditsTarget,
    mkpkLoad = prefs.mkpkLoad.let { if (it == null) Settings().mkpkLoad else LOADS.chosenFor(it) },
    mkpkReminders = prefs.mkpkReminders,
)

/** Only what was changed. The rest stays as 1.2.0 kept it, also where it was finer than a switch here. */
internal fun Prefs.after(before: Settings, now: Settings): Prefs {
    fun <T> kept(old: T, what: (Settings) -> T): T = if (what(before) == what(now)) old else what(now)
    return copy(
        nickname = kept(nickname) { it.nickname },
        intakeYear = kept(intakeYear) { it.year },
        theme = kept(theme) { THEMES.getValue(it.theme) },
        language = kept(language) { LANGUAGES[it.language] },
        animation = kept(animation) { MOTIONS.getValue(it.motion) },
        dueFormat = kept(dueFormat) { if (it.countdown) DueFormat.COUNTDOWN else DueFormat.BOTH },
        reminders = reminders.copy(
            enabled = kept(reminders.enabled) { it.reminders.on },
            stages = kept(reminders.stages) { settings -> settings.reminders.stages.map { it.minutes }.sortedDescending() },
            quiet = kept(reminders.quiet) { with(it.reminders) { reminders.quiet.copy(enabled = quiet, startMin = quietFrom, endMin = quietUntil) } },
            lastStageDuringQuiet = kept(reminders.lastStageDuringQuiet) { it.reminders.lastAtNight },
            morning = kept(reminders.morning) { reminders.morning.copy(enabled = it.morningSummary, atMin = it.reminders.morning) },
            snoozeMorningMin = kept(reminders.snoozeMorningMin) { it.reminders.morning },
        ),
        calendarNotices = CAMPUS.entries.fold(calendarNotices) { all, (group, dates) ->
            if (group in before.campus == group in now.campus) all else if (group in now.campus) all + dates else all - dates
        },
        gradesShown = kept(gradesShown) { it.showsGrades },
        privacyMode = kept(privacyMode) { it.privacy },
        doneToSikola = kept(doneToSikola) { it.ticksOnSikola },
        ownToSikolaCalendar = kept(ownToSikolaCalendar) { it.ownOnSikola },
        neosiaAutoVisit = kept(neosiaAutoVisit) { it.neosiaAuto },
        creditsTarget = kept(creditsTarget) { it.creditsAll },
        mkpkLoad = kept(mkpkLoad) { LOADS[it.mkpkLoad] },
        mkpkReminders = kept(mkpkReminders) { it.mkpkReminders },
    )
}

internal fun choicesOf(settings: Settings): AppChoices =
    AppChoices(settings.textSize.name, settings.sound.name, settings.appSounds, settings.watch, settings.lock)

internal fun silentIn(news: NewsSettings): Set<NewsCategory> = NewsCategory.entries.filterNot { category ->
    when (category) {
        NewsCategory.GRADES -> news.grades
        NewsCategory.TASK_CHANGES -> news.deadlines
        NewsCategory.MATERIALS -> news.materials
        NewsCategory.FORUM -> news.forum
        NewsCategory.ATTENDANCE -> news.attendance
        NewsCategory.CAMPUS -> news.campus
    }
}.toSet()

internal fun newsWithout(silent: Set<NewsCategory>): NewsSettings = NewsSettings(
    materials = NewsCategory.MATERIALS !in silent, deadlines = NewsCategory.TASK_CHANGES !in silent, grades = NewsCategory.GRADES !in silent,
    forum = NewsCategory.FORUM !in silent, attendance = NewsCategory.ATTENDANCE !in silent, campus = NewsCategory.CAMPUS !in silent,
)
