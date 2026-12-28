package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.html.TextRun
import dev.ikrar.sulo.core.html.buildTree
import dev.ikrar.sulo.core.html.elements
import dev.ikrar.sulo.core.html.paragraphsOf
import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.materials.SikolaFile
import dev.ikrar.sulo.core.materials.fileIn
import dev.ikrar.sulo.core.materials.lecturersFilePath
import dev.ikrar.sulo.core.materials.safeLink
import dev.ikrar.sulo.core.model.Change
import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.moodle.idOf
import dev.ikrar.sulo.core.net.decodeForm
import dev.ikrar.sulo.core.news.modulePage
import dev.ikrar.sulo.core.request.CallResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** What may be handed in. The form itself is asked again before anything is sent. */
@Serializable
public data class HandInLimits(
    val maxFiles: Int,
    /** Of one file. Null: SIKOLA does not say. */
    val maxBytes: Long?,
    /** Endings such as ".pdf"; empty: any. Null: SIKOLA names a kind and not the endings. */
    val accepted: List<String>?,
)

/** What the lecturer wrote about an assignment and what may be handed in, from the checks: no request of its own. */
@Serializable
public data class TaskDetails(
    val courseId: Long,
    val at: Long,
    /** How it was read. After an update that reads better, the difference is no news. */
    internal val reading: Int,
    /** False while SIKOLA keeps the description back until the assignment opens. */
    val isShown: Boolean,
    val text: List<List<TextRun>>,
    /** The files that come with it, the pictures in the text too. */
    val files: List<SikolaFile>,
    /** The text shows pictures from elsewhere: only SIKOLA's page has them. */
    val hasOutsidePictures: Boolean = false,
    /** Null when no files can be handed in. */
    val limits: HandInLimits? = null,
    /** Handed in on SIKOLA only: text to type, a time limit, or a way Sulo does not know. */
    val isElsewhere: Boolean = false,
    /** Nothing is handed in at all, such as a presentation in class. */
    val takesNothing: Boolean = false,
    val opensAt: Long? = null,
    /** After this SIKOLA takes nothing any more, also when the due time was earlier. */
    val closesAt: Long? = null,
)

private const val READING = 1
private const val TEXT_MAX = 8_000
private const val FILES_MAX = 20
private const val HAND_IN = "assignsubmission"

/** By cmId, or null when the answer is not what it should be. An assignment that cannot be read is left out. */
internal fun parseTaskDetails(result: CallResult, now: Long): Map<Long, NamedDetails>? {
    val courses = result.data.asObject()?.get("courses").asArray()?.takeIf { result.isOk } ?: return null
    return courses.mapNotNull { it.asObject() }.flatMap { course ->
        val courseId = idOf(course["id"]) ?: return@flatMap emptyList()
        course["assignments"].asArray().orEmpty().mapNotNull { it.asObject() }.mapNotNull { fields ->
            idOf(fields["cmid"])?.let { it to NamedDetails(fields["name"].asText().orEmpty(), detailsIn(fields, courseId, now)) }
        }
    }.toMap()
}

internal class NamedDetails(val name: String, val details: TaskDetails)

private fun detailsIn(fields: JsonObject, courseId: Long, now: Long): TaskDetails {
    val intro = fields["intro"].asText().orEmpty()
    val pictures = buildTree(intro).elements("img").mapNotNull { it.attributes["src"] }
    val listed = listOf("introattachments", "introfiles").flatMap { fields[it].asArray().orEmpty() }.mapNotNull { it.asObject()?.let(::fileIn) }
    val takesNothing = fields.flag("nosubmissions")
    val ways = waysIn(fields)
    val files = ways["file"]
    val hasClock = (fields["timelimit"].asInteger() ?: 0) > 0
    return TaskDetails(
        courseId, now, READING,
        isShown = "intro" in fields,
        text = capped(paragraphsOf(intro, ::linkIn)),
        files = (listed + linkedFiles(intro)).distinctBy { decodeForm(it.path) }.take(FILES_MAX),
        hasOutsidePictures = pictures.any { lecturersFilePath(it) == null },
        limits = files?.let(::limitsIn),
        isElsewhere = !takesNothing && (hasClock || files == null || ways.keys.any { it != "file" && it != "comments" }),
        takesNothing = takesNothing,
        opensAt = fields.time("allowsubmissionsfromdate"),
        closesAt = fields.time("cutoffdate"),
    )
}

private fun JsonObject.time(name: String): Long? = this[name].asInteger()?.takeIf { it > 0 }

/** Moodle writes these as 1 or 0. */
private fun JsonObject.flag(name: String): Boolean = (this[name].asInteger() ?: 0) != 0L

/** The ways to hand in that are switched on, each with its settings. "comments" is a talk with the lecturer. */
private fun waysIn(fields: JsonObject): Map<String, Map<String, String>> = fields["configs"].asArray().orEmpty().mapNotNull { it.asObject() }
    .filter { it["subtype"].asText() == HAND_IN }
    .groupBy({ it["plugin"].asText().orEmpty() }, { it["name"].asText().orEmpty() to it["value"].asText().orEmpty() })
    .mapValues { it.value.toMap() }
    .filterValues { it["enabled"] != "0" }

private fun limitsIn(settings: Map<String, String>): HandInLimits? {
    val most = settings["maxfilesubmissions"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val kinds = settings["filetypeslist"].orEmpty().split(',', ';', ' ', '\n').filter { it.isNotBlank() }.map { it.trim().lowercase() }
    val accepted = if ("*" in kinds) emptyList() else kinds.takeIf { all -> all.all { it.startsWith('.') } }
    return HandInLimits(most, settings["maxsubmissionsizebytes"]?.toLongOrNull()?.takeIf { it > 0 }, accepted)
}

/** A link to a file is not kept as one: the file is in the list below the text. */
private fun linkIn(href: String?): String? = safeLink(href)?.takeIf { lecturersFilePath(it) == null }

private fun linkedFiles(intro: String): List<SikolaFile> = buildTree(intro).elements("a").mapNotNull { link ->
    val path = link.attributes["href"]?.let(::lecturersFilePath) ?: return@mapNotNull null
    SikolaFile(decodeForm(path.substringAfterLast('/').replace("+", "%2B")), path)
}

/** Whole paragraphs up to the most Sulo keeps. */
private fun capped(text: List<List<TextRun>>): List<List<TextRun>> {
    var room = TEXT_MAX
    return text.takeWhile { paragraph ->
        room -= paragraph.sumOf { it.text.length }
        room >= 0
    }
}

/** What was kept, with these courses read again, and only of courses that are still there. */
internal fun withDetails(kept: Map<String, TaskDetails>, read: Map<Long, NamedDetails>, courseIds: Set<Long>, known: Set<Long>): Map<String, TaskDetails> =
    kept.filterValues { it.courseId !in courseIds && it.courseId in known } + read.map { (cmId, found) -> cmId.toString() to found.details }

/** Another text or other files than last time. What was never shown before, or was read another way, is no news. */
internal fun compareTaskTexts(before: Map<String, TaskDetails>, read: Map<Long, NamedDetails>, tasks: List<Task>): List<Change> = read.mapNotNull { (cmId, found) ->
    val old = before[cmId.toString()] ?: return@mapNotNull null
    val new = found.details
    if (!old.isShown || !new.isShown || old.reading != new.reading || old.text == new.text && old.files.toSet() == new.files.toSet()) return@mapNotNull null
    val task = tasks.firstOrNull { it.cmId == cmId }
    Change(
        ChangeKind.TASK_TEXT, new.courseId, cmId, ASSIGN_MODULE, found.name, modulePage(ASSIGN_MODULE, cmId), since = old.at,
        isHandedIn = task != null && task.missingSince != null,
    )
}
