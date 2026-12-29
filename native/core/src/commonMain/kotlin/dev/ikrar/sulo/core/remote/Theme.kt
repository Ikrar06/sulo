package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.Holiday
import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.time.addDays
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

// Another sky, told by the config's `themes`: for an occasion, or simply until the next one. The code knows no
// occasion by name: it reads dates and pictures. Only the sky changes, on every page alike; never a colour of a button,
// the layout or the mascot. A theme may also greet on a day without classes, and call its days a day off. The rules are
// those of packages/core/src/remote/theme.ts.

/** The only place a picture may come from. A theme's folder is its id. */
private const val THEME_BASE = "https://ikrar06.github.io/sulo-data/tema/"
private const val PICTURE_MAX = 300_000L
private const val MOST = 12
private const val GREETING_TITLE_MAX = 32
private const val GREETING_LINE_MAX = 45

/** A mistyped year must not hide every class and its reminders. */
private const val DAY_OFF_LONGEST = 14

/** Pictures are fetched from this many days before the first day on. */
private const val AHEAD_DAYS = 7

/** Behind a phone's page, a phone's whole screen, a tablet, the dashboard, and the popup. */
public enum class SkySurface(internal val key: String) { PAGE("hari"), WHOLE("penuh"), TABLET("tablet"), DASHBOARD("lebar"), POPUP("popup") }

/** [LIGHT] and [DARK] come together; the other two may be added for a sky that follows the hour in light mode. */
public enum class SkyLight(internal val key: String) { LIGHT("terang"), DARK("gelap"), MORNING("pagi"), AFTERNOON("sore") }

internal data class SkyPicture(val surface: SkySurface, val light: SkyLight, val size: Long, /** Lowercase hex. */ val sha256: String)

/** In place of the title and line of a day without classes. */
public data class Greeting(val title: BothLanguages, val line: BothLanguages)

/** Local dates, YYYY-MM-DD, both inclusive. Without an end: until another one begins. */
internal data class SkyTheme(
    val id: String, val start: String, val end: String?,
    /** Empty: the sky stays as it is. */
    val pictures: List<SkyPicture>,
    /** This and [holiday] need a last day. */
    val greeting: Greeting? = null,
    /** The name of the day off its days are, whatever the calendar says. */
    val holiday: String? = null,
) {
    fun isOver(today: String): Boolean = end != null && today > end

    fun picturesFor(surface: SkySurface): List<SkyPicture> = pictures.filter { it.surface == surface }

    fun urlOf(picture: SkyPicture): String = "$THEME_BASE$id/${picture.surface.key}-${picture.light.key}.webp"
}

private val SHA256 = Regex("[0-9a-f]{64}")
private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

/** Each is read by itself; one that is not entirely valid is left out and the ordinary sky stays. */
internal fun parseThemes(raw: JsonElement?): List<SkyTheme> = raw.asArray().orEmpty().take(MOST).mapNotNull(::parseOne).distinctBy { it.id }

private fun parseOne(raw: JsonElement): SkyTheme? {
    val fields = raw.asObject() ?: return null
    val id = fields["id"].asText()?.takeIf(PUBLIC_ID::matches) ?: return null
    val start = fields["start"].asText()?.takeIf(::isDate) ?: return null
    val end = if (fields["end"].let { it != null && it !is JsonNull }) fields["end"].asText()?.takeIf { isDate(it) && it >= start } ?: return null else null
    val pictures = if ("pictures" in fields) picturesIn(fields["pictures"]) ?: return null else emptyList()
    val greeting = if (end == null) null else greetingIn(fields["greeting"])
    val holiday = if (end == null || end > addDays(start, DAY_OFF_LONGEST - 1)) null else fields["holiday"].asText()?.let { publicLine(it, GREETING_LINE_MAX) }
    return SkyTheme(id, start, end, pictures, greeting, holiday).takeIf { pictures.isNotEmpty() || greeting != null || holiday != null }
}

private fun greetingIn(raw: JsonElement?): Greeting? {
    val fields = raw.asObject() ?: return null
    return Greeting(bothLanguages(fields["title"], GREETING_TITLE_MAX) ?: return null, bothLanguages(fields["line"], GREETING_LINE_MAX) ?: return null)
}

/** A day that exists: adding none to it gives the same one. */
private fun isDate(text: String): Boolean = DATE.matches(text) && try {
    addDays(text, 0) == text
} catch (_: IllegalArgumentException) {
    false
}

/** All of them, or null: a surface without its light and dark picture spoils the theme. */
private fun picturesIn(raw: JsonElement?): List<SkyPicture>? {
    val pictures = raw.asObject()?.map { (name, file) ->
        val parts = name.split('-')
        val surface = SkySurface.entries.firstOrNull { it.key == parts[0] }
        val light = SkyLight.entries.firstOrNull { it.key == parts.getOrNull(1) }
        val size = file.asObject()?.get("size").asInteger()?.takeIf { it in 1..PICTURE_MAX }
        val sha256 = file.asObject()?.get("sha256").asText()?.takeIf(SHA256::matches)
        if (parts.size != 2 || surface == null || light == null || size == null || sha256 == null) return null
        SkyPicture(surface, light, size, sha256)
    } ?: return null
    val isWhole = pictures.groupBy { it.surface }.values.all { own -> own.map { it.light }.containsAll(listOf(SkyLight.LIGHT, SkyLight.DARK)) }
    return pictures.takeIf { isWhole && it.isNotEmpty() }
}

/** Of those that hold on this day, the one that began last. */
private fun latest(all: List<SkyTheme>, today: String): SkyTheme? = all.filter { it.start <= today && !it.isOver(today) }.maxByOrNull { it.start }

/** The sky in force. An occasion interrupts a lasting sky, which comes back after it; one without pictures leaves the sky alone. */
internal fun themeOn(all: List<SkyTheme>, today: String): SkyTheme? = latest(all.filter { it.pictures.isNotEmpty() }, today)

/** Said whether or not the pictures have arrived. */
internal fun greetingOn(all: List<SkyTheme>, today: String): Greeting? = latest(all.filter { it.greeting != null }, today)?.greeting

/** For an empty "Hari ini" on this local date. */
public fun RemoteConfig.greetingOn(today: String): Greeting? = greetingOn(parseThemes(themes), today)

/** With the days off the themes name: dates move, and some are only announced the day before. */
internal fun AcademicCalendar.withFreeDays(all: List<SkyTheme>): AcademicCalendar {
    val named = all.mapNotNull { theme -> theme.holiday?.let { Holiday("sulo-${theme.id}", it, theme.start, theme.end!!) } }
    // What the file calls the same days is not said beside it.
    return if (named.isEmpty()) this else copy(holidays = named + holidays.filter { old -> named.none { it.start <= old.start && old.end <= it.end } })
}

/** Those whose pictures may be fetched now: in force, or beginning within a week. */
internal fun themesToFetch(all: List<SkyTheme>, today: String): List<SkyTheme> {
    val now = themeOn(all, today)
    val last = addDays(today, AHEAD_DAYS)
    return all.filter { it === now || it.pictures.isNotEmpty() && it.start > today && it.start <= last }
}
