package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.TokenWorld
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.long

private val HTTP_DATE = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

class Module(val id: Long, val name: String, var changedAt: Long = 0, var isListed: Boolean = true, val type: String = "resource")

/** [mark]: when SIKOLA last noted a grade. [raw] null: none yet. */
class Mark(val cmId: Long, var raw: Double?, var at: Long = 0, var isHidden: Boolean = false)

class Course(val id: Long, val modules: MutableList<Module>, val marks: MutableList<Mark> = mutableListOf()) {
    /** Function to error code. */
    val refuses = mutableMapOf<String, String>()
}

/** SIKOLA with three courses of one student, read with the token. */
class CheckWorld {
    val sikola = TokenWorld()
    val courses = (1L..3L).map { id -> Course(id, mutableListOf(Module(id * 10, "Kontrak"), Module(id * 10 + 1, "Tugas", type = "assign")), mutableListOf(Mark(id * 10 + 1, null))) }
    val notifications = mutableListOf<String>()

    /** How far the phone's clock is ahead of SIKOLA's. */
    var phoneAhead = 0L
    val turn = StoreTurn()
    val reads = SikolaReads(
        sikola.gate, sikola.store, sikola.clock, turn, { 1.0 }, { "satu" }, Dispatchers.Unconfined, NativeLimits.gateSettings(), sikola.tokens,
    )
    val serverNow: Long get() = sikola.clock.now - phoneAhead

    init {
        sikola.answers = ::answer
        sikola.servedAt = { HTTP_DATE.format(Instant.ofEpochSecond(serverNow)) }
    }

    fun course(id: Long) = courses.single { it.id == id }

    private fun answer(function: String, args: JsonObject): String {
        val id = (args["courseid"] as? JsonPrimitive)?.long
        id?.let { course(it).refuses[function] }?.let { return "!$it" }
        return when (function) {
            "core_calendar_get_action_events_by_timesort" -> """{"events":[],"firstid":null,"lastid":null}"""
            "message_popup_get_popup_notifications" -> """{"notifications":[${notifications.joinToString(",")}],"unreadcount":0}"""
            "core_course_get_enrolled_courses_by_timeline_classification" -> """{"courses":[${courses.joinToString(",") { listed(it) }}],"nextoffset":3}"""
            "core_course_get_updates_since" -> updates(course(id!!), args.getValue("since").let { it as JsonPrimitive }.long)
            "core_course_get_contents" -> contents(course(id!!))
            "gradereport_user_get_grade_items" -> grades(course(id!!))
            else -> error("Sulo never asks $function")
        }
    }

    private fun listed(it: Course) =
        """{"id":${it.id},"fullname":"Mata Kuliah ${it.id}","shortname":"MK${it.id}","startdate":0,"enddate":0,"isfavourite":false,"hidden":false,"viewurl":"x"}"""

    /** Only what the student may see now, and only by the activity's own time: showing it leaves no mark. */
    private fun updates(course: Course, since: Long): String {
        val moved = course.modules.filter { it.isListed && it.changedAt > since }.map { """{"contextlevel":"module","id":${it.id},"updates":[{"name":"configuration","timeupdated":${it.changedAt}}]}""" }
        val graded = course.marks.filter { it.at > since }.map { """{"contextlevel":"module","id":${it.cmId},"updates":[{"name":"gradeitems","itemids":[${it.cmId}]}]}""" }
        return """{"instances":[${(moved + graded).joinToString(",")}],"warnings":[]}"""
    }

    private fun contents(course: Course) = course.modules.filter { it.isListed }.joinToString(",", """[{"id":${course.id}00,"name":"Pekan 1","visible":1,"summary":"JEBAKAN ringkasan","section":1,"modules":[""", "]}]") {
        """{"id":${it.id},"name":"${it.name}","modname":"${it.type}","visible":1,"uservisible":true,"url":"https://sikola-v2.unhas.ac.id/mod/${it.type}/view.php?id=${it.id}","description":"JEBAKAN isi"}"""
    }

    private fun grades(course: Course) = course.marks.joinToString(",", """{"usergrades":[{"courseid":${course.id},"userid":7,"userfullname":"JEBAKAN Nama","gradeitems":[""", """,{"id":9,"itemtype":"course","itemmodule":null,"graderaw":55.5,"gradeformatted":"55,50"}]}],"warnings":[]}""") {
        val shown = it.raw?.takeIf { _ -> !it.isHidden }
        """{"id":${it.cmId},"itemname":"Tugas","itemtype":"mod","itemmodule":"assign","itemnumber":0,"cmid":${it.cmId},"graderaw":${it.raw},"gradeishidden":${it.isHidden},"gradehiddenbydate":false,"gradeformatted":"${shown?.toString()?.replace('.', ',') ?: "-"}","grademax":100,"feedback":"JEBAKAN komentar"}"""
    }

    suspend fun check(cause: CheckCause = CheckCause.BACKGROUND): SyncOutcome {
        sikola.asked.clear()
        sikola.sent.clear()
        return reads.check(cause)
    }

    fun later(seconds: Long) { sikola.clock.now += seconds }

    fun askedAbout(function: String): List<Long> = sikola.asked.filter { it.first == function }.map { (it.second.getValue("courseid") as JsonPrimitive).long }
    val contentsAsked get() = askedAbout("core_course_get_contents")
    val gradesAsked get() = askedAbout("gradereport_user_get_grade_items")

    suspend fun news(): List<ChangeLogEntry> = readUser(sikola.store, 7, UserKeys.changes)
}
