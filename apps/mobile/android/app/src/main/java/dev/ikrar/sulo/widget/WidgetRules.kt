package dev.ikrar.sulo.widget

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One task for the widgets: what the app sent (src/widget-native.ts), checked. `color` is the course's 1..8 token, 0 none. */
data class WidgetTask(val eventId: Long, val title: String, val course: String, val dueAt: Long?, val color: Int = 0)

/** The list widget's words in the app's language, sent with the tasks; Indonesian until the app first sends them. */
data class WidgetWords(
    val title: String,
    val empty: String,
    val signedOut: String,
    val overdue: String,
    val minutes: String,
    val hours: String,
    val days: String,
    val noDue: String,
) {
    companion object {
        val DEFAULT = WidgetWords(
            title = "Tugas terdekat",
            empty = "Tidak ada tugas yang menunggu.",
            signedOut = "Buka Sulo untuk memuat tugas.",
            overdue = "Terlambat",
            minutes = "{n} mnt",
            hours = "{n} jam",
            days = "{n} hari",
            noDue = "Tanpa tenggat",
        )
    }
}

/**
 * The focus widget's words: its button, its empty title, the language of its date, and the app's own phrases for
 * time left and late (core i18n time.left / time.late), one and other for each unit, "{n}" for the number.
 */
data class FocusWords(val open: String, val allClear: String, val locale: String, val phrases: Map<String, String>) {
    /** "terlambat 9 hari", "2 hari lagi", "1 day late": `unit` is m, h or d. */
    fun phrase(late: Boolean, unit: Char, n: Long): String {
        val key = "${if (late) "late" else "left"}.$unit.${if (n == 1L) "one" else "other"}"
        return (phrases[key] ?: DEFAULT.phrases.getValue(key)).replace("{n}", n.toString())
    }

    companion object {
        val KEYS: List<String> = listOf("late", "left").flatMap { k -> listOf("m", "h", "d").flatMap { u -> listOf("one", "other").map { "$k.$u.$it" } } }
        private val ID_PHRASES = mapOf("late.m" to "terlambat {n} menit", "late.h" to "terlambat {n} jam", "late.d" to "terlambat {n} hari", "left.m" to "{n} menit lagi", "left.h" to "{n} jam lagi", "left.d" to "{n} hari lagi")
        val DEFAULT = FocusWords("Buka", "Semua beres", "id", KEYS.associateWith { ID_PHRASES.getValue(it.substringBeforeLast('.')) })
    }
}

data class WidgetData(val tasks: List<WidgetTask>, val words: WidgetWords, val focus: FocusWords = FocusWords.DEFAULT)

/** The widgets' urgency, the same steps as core's urgencyOf (tasks/group.ts). */
enum class WidgetUrgency { OVERDUE, DAY, THREE_DAYS, NORMAL }

/**
 * The widgets' rules apart from Android, so they are tested on the JVM: what the app may send, how it is kept,
 * the time left (worked out on the phone at each redraw, so it stays true between openings) and how much fits.
 */
object WidgetRules {
    const val MAX_TASKS = 5
    const val MAX_TITLE = 200
    const val MAX_COURSE = 80
    const val MAX_WORD = 60
    private const val MINUTE = 60L
    private const val HOUR = 3_600L
    private const val DAY = 86_400L

    /** The header and the padding around the rows, and one row (two lines), in dp: see layout/widget_tasks.xml. */
    const val HEADER_DP = 56
    const val ROW_DP = 46

    /** Below this height (dp) the focus widget drops its chip and its date row (layout/widget_focus.xml). */
    const val FOCUS_FULL_DP = 160

    /** What the app sent ({ tasks, words, focus }), checked; null when it is not that shape. Extra tasks are dropped. */
    fun from(o: JSONObject?): WidgetData? {
        if (o == null) return null
        val list = o.optJSONArray("tasks") ?: return null
        val tasks = (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::task) }.take(MAX_TASKS)
        return WidgetData(tasks, words(o.optJSONObject("words")), focus(o.optJSONObject("focusWords")))
    }

    fun parse(json: String?): WidgetData? = json?.let { runCatching { from(JSONObject(it)) }.getOrNull() }

    fun toJson(data: WidgetData): String {
        val tasks = JSONArray()
        data.tasks.forEach { t ->
            tasks.put(JSONObject().put("eventId", t.eventId).put("title", t.title).put("course", t.course).put("dueAt", t.dueAt ?: JSONObject.NULL).put("color", t.color))
        }
        val w = data.words
        val words = JSONObject()
            .put("title", w.title).put("empty", w.empty).put("signedOut", w.signedOut).put("overdue", w.overdue)
            .put("minutes", w.minutes).put("hours", w.hours).put("days", w.days).put("noDue", w.noDue)
        val f = data.focus
        val focus = JSONObject().put("open", f.open).put("allClear", f.allClear).put("locale", f.locale).put("phrases", JSONObject(f.phrases))
        return JSONObject().put("tasks", tasks).put("words", words).put("focusWords", focus).toString()
    }

    private fun task(o: JSONObject): WidgetTask? {
        if (!o.has("eventId") || o.isNull("eventId")) return null
        val id = o.optLong("eventId", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE } ?: return null
        val title = o.optString("title", "").trim().takeIf { it.isNotEmpty() } ?: return null
        val course = o.optString("course", "").trim()
        val due = if (!o.has("dueAt") || o.isNull("dueAt")) null else o.optLong("dueAt", 0).takeIf { it > 0 } ?: return null
        val color = o.optInt("color", 0).takeIf { it in 1..8 } ?: 0
        return WidgetTask(id, title.take(MAX_TITLE), course.take(MAX_COURSE), due, color)
    }

    private fun word(o: JSONObject, key: String, fallback: String): String = o.optString(key, "").trim().take(MAX_WORD).ifEmpty { fallback }

    private fun words(o: JSONObject?): WidgetWords {
        val d = WidgetWords.DEFAULT
        if (o == null) return d
        fun count(key: String, fallback: String): String = word(o, key, fallback).takeIf { "{n}" in it } ?: fallback
        return WidgetWords(
            title = word(o, "title", d.title),
            empty = word(o, "empty", d.empty),
            signedOut = word(o, "signedOut", d.signedOut),
            overdue = word(o, "overdue", d.overdue),
            minutes = count("minutes", d.minutes),
            hours = count("hours", d.hours),
            days = count("days", d.days),
            noDue = word(o, "noDue", d.noDue),
        )
    }

    private fun focus(o: JSONObject?): FocusWords {
        val d = FocusWords.DEFAULT
        if (o == null) return d
        val sent = o.optJSONObject("phrases")
        val phrases = FocusWords.KEYS.associateWith { key -> sent?.let { word(it, key, "") }?.takeIf { "{n}" in it } ?: d.phrases.getValue(key) }
        val locale = o.optString("locale", "").takeIf { it == "id" || it == "en" } ?: d.locale
        return FocusWords(word(o, "open", d.open), word(o, "allClear", d.allClear), locale, phrases)
    }

    fun urgency(dueAt: Long?, now: Long): WidgetUrgency = when {
        dueAt == null -> WidgetUrgency.NORMAL
        dueAt < now -> WidgetUrgency.OVERDUE
        dueAt - now < 24 * HOUR -> WidgetUrgency.DAY
        dueAt - now < 72 * HOUR -> WidgetUrgency.THREE_DAYS
        else -> WidgetUrgency.NORMAL
    }

    /** "Terlambat", "25 mnt", "5 jam", "3 hari" or "Tanpa tenggat": rounded down, never "0 mnt". */
    fun left(dueAt: Long?, now: Long, w: WidgetWords): String {
        if (dueAt == null) return w.noDue
        val gap = dueAt - now
        return when {
            gap < 0 -> w.overdue
            gap < HOUR -> w.minutes.replace("{n}", (gap / MINUTE).coerceAtLeast(1).toString())
            gap < DAY -> w.hours.replace("{n}", (gap / HOUR).toString())
            else -> w.days.replace("{n}", (gap / DAY).toString())
        }
    }

    /** Calendar days from `from` to `to` in `zone` (core's calendarDaysBetween): 23.00 to 01.00 the next day is 1. */
    fun calendarDays(from: Long, to: Long, zone: ZoneId): Long =
        ChronoUnit.DAYS.between(Instant.ofEpochSecond(from).atZone(zone).toLocalDate(), Instant.ofEpochSecond(to).atZone(zone).toLocalDate())

    /**
     * The focus widget's big line, the same as the app's (core formatLeft / formatLate): "45 menit lagi",
     * "5 jam lagi", "3 hari lagi" (calendar days), "terlambat 2 jam", "terlambat 9 hari"; null without a due date.
     */
    fun focusLeft(dueAt: Long?, now: Long, zone: ZoneId, f: FocusWords): String? {
        if (dueAt == null) return null
        val gap = dueAt - now
        if (gap < 0) {
            val late = -gap
            if (late < HOUR) return f.phrase(true, 'm', (late / MINUTE).coerceAtLeast(1))
            val days = calendarDays(dueAt, now, zone)
            return if (days < 1) f.phrase(true, 'h', late / HOUR) else f.phrase(true, 'd', days)
        }
        return when {
            gap < HOUR -> f.phrase(false, 'm', (gap / MINUTE).coerceAtLeast(1))
            gap < DAY -> f.phrase(false, 'h', gap / HOUR)
            else -> f.phrase(false, 'd', calendarDays(now, dueAt, zone).coerceAtLeast(1))
        }
    }

    /** The due date under it, like the app's: "Min, 29 Nov, 14.22" or "Sun, 29 Nov, 2:22 PM". */
    fun focusDate(dueAt: Long, zone: ZoneId, locale: String): String {
        val pattern = if (locale == "en") "EEE, d MMM, h:mm a" else "EEE, d MMM, HH.mm"
        return DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag(locale)).format(Instant.ofEpochSecond(dueAt).atZone(zone))
    }

    /** How many rows fit a widget this tall (dp); three before the launcher says (0). */
    fun rowsFor(heightDp: Int): Int = if (heightDp <= 0) 3 else ((heightDp - HEADER_DP) / ROW_DP).coerceIn(1, MAX_TASKS)

    /** Whether the focus widget has room for its chip and date row; yes before the launcher says (0). */
    fun focusFull(heightDp: Int): Boolean = heightDp <= 0 || heightDp >= FOCUS_FULL_DP
}
