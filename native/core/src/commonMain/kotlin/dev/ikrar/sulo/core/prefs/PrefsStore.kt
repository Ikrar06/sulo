package dev.ikrar.sulo.core.prefs

import dev.ikrar.sulo.core.account.isWiping
import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asBoolean
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.storage.StoreTurn
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

public const val PREFS_KEY: String = "global:prefs"

private const val LAST_MINUTE = 1439
private val STANDARD = Prefs()

/** A setting that cannot be read falls back alone; the others stay as the user chose them. */
public suspend fun readPrefs(store: KeyValueStore): Prefs = prefsFrom(store.get(PREFS_KEY)?.let(::parseJson))

/** Nothing is stored while everything is being deleted. */
public suspend fun changePrefs(store: KeyValueStore, turn: StoreTurn, change: (Prefs) -> Prefs): Prefs = turn.run {
    change(readPrefs(store)).also { if (!isWiping(store)) store.set(PREFS_KEY, it.toJson().toString()) }
}

private inline fun <reified T : Enum<T>> named(value: JsonElement?): T? =
    value.asText()?.let { text -> enumValues<T>().firstOrNull { it.name.lowercase() == text } }

private fun within(value: JsonElement?, range: IntRange): Int? = value.asInteger()?.takeIf { it in range.first..range.last }?.toInt()

private fun minute(value: JsonElement?): Int? = within(value, 0..LAST_MINUTE)

internal fun prefsFrom(stored: JsonElement?): Prefs {
    val fields = stored.asObject() ?: return STANDARD
    fun flag(name: String, standard: Boolean) = fields[name].asBoolean() ?: standard
    return Prefs(
        language = named<Language>(fields["locale"]),
        dueFormat = named(fields["dueFormat"]) ?: STANDARD.dueFormat,
        reminders = fields["reminders"].asObject()?.let(::remindersFrom) ?: DEFAULT_REMINDERS,
        news = fields["updates"].asObject()?.let(::newsFrom) ?: STANDARD.news,
        theme = named(fields["theme"]) ?: STANDARD.theme,
        nickname = fields["nickname"].asText()?.let(::normalizeNickname).orEmpty(),
        intakeYear = within(fields["angkatan"], 1990..2100),
        calendarNotices = chosen(fields["calendar"], STANDARD.calendarNotices),
        calendarGroups = chosen(fields["calendarFilter"], STANDARD.calendarGroups),
        calendarClasses = flag("calendarClasses", STANDARD.calendarClasses),
        privacyMode = flag("privacyMode", STANDARD.privacyMode),
        creditsTarget = within(fields["sksTarget"], 100..200) ?: STANDARD.creditsTarget,
        mkpkLoad = mkpkFrom(fields["mkpkLoad"]),
        mkpkReminders = flag("mkpkReminders", STANDARD.mkpkReminders),
        neosiaAutoVisit = flag("neosiaAutoVisit", STANDARD.neosiaAutoVisit),
        refreshReminder = flag("refreshReminder", STANDARD.refreshReminder),
        gradesShown = flag("gradesShown", STANDARD.gradesShown),
        animation = named(fields["animation"]) ?: STANDARD.animation,
        doneToSikola = flag("doneToSikola", STANDARD.doneToSikola),
        ownToSikolaCalendar = flag("ownToSikolaCalendar", STANDARD.ownToSikolaCalendar),
    )
}

private fun remindersFrom(fields: JsonObject): ReminderSettings {
    val quiet = fields["quiet"].asObject()?.let { QuietHours(it["enabled"].asBoolean() ?: return@let null, minute(it["startMin"]) ?: return@let null, minute(it["endMin"]) ?: return@let null) }
    val morning = fields["morning"].asObject()?.let { MorningSummary(it["enabled"].asBoolean() ?: return@let null, minute(it["atMin"]) ?: return@let null) }
    return ReminderSettings(
        enabled = fields["enabled"].asBoolean() ?: DEFAULT_REMINDERS.enabled,
        stages = stagesFrom(fields["stages"]) ?: DEFAULT_REMINDERS.stages,
        quiet = quiet ?: DEFAULT_REMINDERS.quiet,
        lastStageDuringQuiet = fields["lastStageDuringQuiet"].asBoolean() ?: DEFAULT_REMINDERS.lastStageDuringQuiet,
        morning = morning ?: DEFAULT_REMINDERS.morning,
        snoozeMorningMin = minute(fields["snoozeMorningMin"]) ?: DEFAULT_REMINDERS.snoozeMorningMin,
    )
}

/** One stage Sulo does not offer makes the whole list unreadable. */
private fun stagesFrom(value: JsonElement?): List<Int>? {
    val stages = value.asArray()?.map { it.asInteger()?.toInt() }.orEmpty()
    return if (stages.isEmpty() || stages.any { it !in REMINDER_STAGES }) null else stages.filterNotNull().distinct().sortedDescending()
}

private fun newsFrom(fields: JsonObject): NewsSettings? {
    fun flag(name: String) = fields[name].asBoolean()
    return NewsSettings(flag("materials") ?: return null, flag("deadlines") ?: return null, flag("grades") ?: return null, flag("forum") ?: return null,
        // These two came with 2.0.0: without them, what was chosen for the others stays.
        flag("attendance") ?: STANDARD.news.attendance, flag("campus") ?: STANDARD.news.campus)
}

/** Stored as one switch per name; a switch that is not there keeps its standard. */
private inline fun <reified T : Enum<T>> chosen(value: JsonElement?, standard: Set<T>): Set<T> {
    val switches = value.asObject() ?: return standard
    return enumValues<T>().filter { switches[it.name.lowercase()].asBoolean() ?: (it in standard) }.toSet()
}

private fun mkpkFrom(value: JsonElement?): MkpkLoad? = when {
    value.asInteger() == 20L -> MkpkLoad.TWENTY
    value.asInteger() == 10L -> MkpkLoad.TEN
    value.asText() == "none" -> MkpkLoad.NONE
    else -> null
}

private fun Enum<*>.stored() = JsonPrimitive(name.lowercase())

private inline fun <reified T : Enum<T>> switches(chosen: Set<T>) =
    JsonObject(enumValues<T>().associate { it.name.lowercase() to JsonPrimitive(it in chosen) })

/** The shape 1.2.0 stores. */
internal fun Prefs.toJson(): JsonObject = buildJsonObject {
    put("locale", language?.stored() ?: JsonNull)
    put("dueFormat", dueFormat.stored())
    put("reminders", reminders.toJson())
    put("updates", JsonObject(mapOf("materials" to news.materials, "deadlines" to news.deadlines, "grades" to news.grades, "forum" to news.forum, "attendance" to news.attendance, "campus" to news.campus).mapValues { JsonPrimitive(it.value) }))
    put("theme", theme.stored())
    put("nickname", nickname)
    put("angkatan", intakeYear)
    put("calendar", switches(calendarNotices))
    put("calendarFilter", switches(calendarGroups))
    put("calendarClasses", calendarClasses)
    put("privacyMode", privacyMode)
    put("sksTarget", creditsTarget)
    put("mkpkLoad", mkpkJson(mkpkLoad))
    put("mkpkReminders", mkpkReminders)
    put("neosiaAutoVisit", neosiaAutoVisit)
    put("refreshReminder", refreshReminder)
    put("gradesShown", gradesShown)
    put("animation", animation.stored())
    put("doneToSikola", doneToSikola)
    put("ownToSikolaCalendar", ownToSikolaCalendar)
}

private fun mkpkJson(load: MkpkLoad?): JsonElement = when (load) {
    MkpkLoad.TWENTY -> JsonPrimitive(20)
    MkpkLoad.TEN -> JsonPrimitive(10)
    MkpkLoad.NONE -> JsonPrimitive("none")
    null -> JsonNull
}

private fun ReminderSettings.toJson(): JsonObject = buildJsonObject {
    put("enabled", enabled)
    put("stages", JsonArray(stages.map(::JsonPrimitive)))
    put("quiet", buildJsonObject { put("enabled", quiet.enabled); put("startMin", quiet.startMin); put("endMin", quiet.endMin) })
    put("lastStageDuringQuiet", lastStageDuringQuiet)
    put("morning", buildJsonObject { put("enabled", morning.enabled); put("atMin", morning.atMin) })
    put("snoozeMorningMin", snoozeMorningMin)
}
