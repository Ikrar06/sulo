package dev.ikrar.sulo.core.check

import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.platform.coreJson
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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private val HTTP_DATE = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

class Module(val id: Long, val name: String, var changedAt: Long = 0, var isListed: Boolean = true, val type: String = "resource", var isComplete: Boolean = false, var intro: String? = "<p>Baca bab dua.</p>", var settings: String = "")

/** [mark]: when SIKOLA last noted a grade. [raw] null: none yet. */
class Mark(val cmId: Long, var raw: Double?, var at: Long = 0, var isHidden: Boolean = false, var comment: String = "", val row: String = """"itemtype":"mod","itemmodule":"assign","itemnumber":0,"cmid":$cmId""")

/** An assignment in the calendar. [at]: when the student's own hand-in moved; [tickedAt]: when what counts as done moved. */
class Work(var isHandedIn: Boolean = false, val isGroup: Boolean = false, var at: Long = 0, var tickedAt: Long = 0, val hasOwnTick: Boolean = false)

class Forum(val cmId: Long, val type: String = "news", val settings: String = "", val posts: MutableList<Pair<Long, String>> = mutableListOf(), var at: Long = 0)

class Course(val id: Long, val modules: MutableList<Module>, val marks: MutableList<Mark> = mutableListOf()) {
    val forums = mutableListOf<Forum>()

    /** Function to error code. */
    val refuses = mutableMapOf<String, String>()
}

/** The user follows all three courses, and they were looked at once. */
fun inWorld(prepare: CheckWorld.() -> Unit = {}, test: suspend CheckWorld.() -> Unit): Unit = runBlocking {
    with(CheckWorld()) {
        prepare()
        sikola.tokens.obtain()
        check()
        follow(1, 2, 3)
        later(3600)
        check(check(CheckCause.OPENED).status == SyncResult.OK)
        sikola.endWeb()
        later(3600)
        test()
        sikola.assertNothingLeaked(news())
    }
}

/** SIKOLA with three courses of one student, read with the token. */
class CheckWorld {
    val sikola = TokenWorld()
    val courses = (1L..3L).map { id -> Course(id, mutableListOf(Module(id * 10, "Kontrak"), Module(id * 10 + 1, "Tugas", type = "assign")), mutableListOf(Mark(id * 10 + 1, null))) }
    val notifications = mutableListOf<String>()

    /** By cmId. */
    val work = mutableMapOf<Long, Work>()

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
            "core_calendar_get_action_events_by_timesort" -> """{"events":[${events()}],"firstid":null,"lastid":null}"""
            "message_popup_get_popup_notifications" -> """{"notifications":[${notifications.joinToString(",")}],"unreadcount":0}"""
            "core_course_get_enrolled_courses_by_timeline_classification" -> """{"courses":[${courses.joinToString(",") { listed(it) }}],"nextoffset":3}"""
            "core_course_get_updates_since" -> updates(course(id!!), args.getValue("since").let { it as JsonPrimitive }.long)
            "core_course_get_contents" -> contents(course(id!!))
            "gradereport_user_get_grade_items" -> grades(course(id!!))
            "mod_forum_get_forums_by_courses" -> args.getValue("courseids").jsonArray.flatMap { asked -> forums(course(asked.jsonPrimitive.long)) }.joinToString(",", "[", "]")
            "mod_forum_get_forum_discussions" -> announcements(args.getValue("forumid").jsonPrimitive.long - 1000)
            "mod_assign_get_assignments" -> args.getValue("courseids").jsonArray.joinToString(",", """{"courses":[""", """],"warnings":[]}""") { assignments(course(it.jsonPrimitive.long)) }
            // Moodle writes an empty hand-in down when it is asked for this.
            "mod_assign_get_submission_status" -> error("never a read")
            else -> error("Sulo never asks $function")
        }
    }

    private fun listed(it: Course) =
        """{"id":${it.id},"fullname":"Mata Kuliah ${it.id}","shortname":"MK${it.id}","startdate":0,"enddate":0,"isfavourite":false,"hidden":false,"viewurl":"x"}"""

    /** Only what the student may see now, and only by the activity's own time: showing it leaves no mark. */
    private fun updates(course: Course, since: Long): String {
        val moved = course.modules.filter { it.isListed && it.changedAt > since }.map { """{"contextlevel":"module","id":${it.id},"updates":[{"name":"configuration","timeupdated":${it.changedAt}}]}""" }
        val graded = course.marks.filter { it.at > since }.map { """{"contextlevel":"module","id":${it.cmId},"updates":[{"name":"gradeitems","itemids":[${it.cmId}]}]}""" }
        val handed = course.modules.filter { (work[it.id]?.at ?: 0) > since }.map { """{"contextlevel":"module","id":${it.id},"updates":[{"name":"submissions","itemids":[1]}]}""" }
        val posted = course.forums.filter { it.at > since }.map { """{"contextlevel":"module","id":${it.cmId},"updates":[{"name":"discussions","itemids":[1]}]}""" }
        val ticked = course.modules.filter { (work[it.id]?.tickedAt ?: 0) > since }.map { """{"contextlevel":"module","id":${it.id},"updates":[{"name":"completion","timeupdated":${work.getValue(it.id).tickedAt}}]}""" }
        return """{"instances":[${(moved + graded + handed + posted + ticked).joinToString(",")}],"warnings":[]}"""
    }

    private fun forums(course: Course) = course.forums.map {
        """{"id":${it.cmId + 1000},"cmid":${it.cmId},"course":${course.id},"type":"${it.type}","name":"Forum ${it.cmId}","intro":"JEBAKAN pengantar","duedate":0${it.settings}}"""
    }

    private fun announcements(cmId: Long): String {
        val forum = courses.flatMap { it.forums }.single { it.cmId == cmId }
        check(forum.type == "news") { "other students write here" }
        return forum.posts.reversed().joinToString(",", """{"discussions":[""", """],"warnings":[]}""") { (id, subject) ->
            """{"id":${id + 5000},"discussion":$id,"name":"$subject","subject":"$subject","message":"<p>Kelas pindah.</p><script>x()</script><p>Ruang&nbsp;<b>204</b></p>","userfullname":"Dosen Contoh"}"""
        }
    }

    private val dueAt = sikola.clock.now + 40 * 86_400

    /** Moodle leaves out what is handed in, also by someone else of the group. */
    private fun events() = work.filterValues { !it.isHandedIn }.keys.joinToString(",") {
        val address = "https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=$it"
        """{"id":${it + 2000},"name":"Tugas","activityname":"Tugas","modulename":"assign","instance":${it + 1000},"timesort":$dueAt,"overdue":false,"course":{"id":${it / 10}},"url":"$address","action":null}"""
    }

    private fun assignments(course: Course) = course.modules.filter { it.type == "assign" }.joinToString(",", """{"id":${course.id},"fullname":"x","assignments":[""", "]}") {
        """{"id":${it.id + 1000},"cmid":${it.id},"name":"Tugas",${it.intro?.let { text -> "\"intro\":${JsonPrimitive(text)}," }.orEmpty()}"message":"JEBAKAN","teamsubmission":${if (work[it.id]?.isGroup == true) 1 else 0}${it.settings}}"""
    }

    private fun contents(course: Course) = course.modules.filter { it.isListed }.joinToString(",", """[{"id":${course.id}00,"name":"Pekan 1","visible":1,"summary":"JEBAKAN ringkasan","section":1,"modules":[""", "]}]") {
        """{"id":${it.id},"name":"${it.name}","modname":"${it.type}","completiondata":{"state":${if (it.isComplete) 1 else 0},"isautomatic":${work[it.id]?.hasOwnTick != true}},"visible":1,"uservisible":true,"url":"https://sikola-v2.unhas.ac.id/mod/${it.type}/view.php?id=${it.id}","description":"JEBAKAN isi"}"""
    }

    private fun grades(course: Course) = course.marks.joinToString(",", """{"usergrades":[{"courseid":${course.id},"userid":7,"userfullname":"JEBAKAN Nama","gradeitems":[""", """,{"id":9,"itemtype":"course","itemmodule":null,"graderaw":55.5,"gradeformatted":"55,50"}]}],"warnings":[]}""") {
        val shown = it.raw?.takeIf { _ -> !it.isHidden }
        """{"id":${it.cmId},"itemname":"Tugas",${it.row},"graderaw":${it.raw},"gradeishidden":${it.isHidden},"gradehiddenbydate":false,"gradeformatted":"${shown?.toString()?.replace('.', ',') ?: "-"}","grademax":100,"feedback":"${it.comment}"}"""
    }

    suspend fun check(cause: CheckCause = CheckCause.BACKGROUND): SyncOutcome {
        sikola.asked.clear()
        sikola.sent.clear()
        return reads.check(cause)
    }

    suspend fun follow(vararg ids: Long) {
        val all = readUser(sikola.store, 7, UserKeys.courses).map { it.copy(activePin = it.id in ids) }
        sikola.store.set("u:7:courses", coreJson.encodeToString(all))
    }

    fun later(seconds: Long) { sikola.clock.now += seconds }

    fun askedAbout(function: String): List<Long> = sikola.asked.filter { it.first == function }.map { (it.second.getValue("courseid") as JsonPrimitive).long }
    val contentsAsked get() = askedAbout("core_course_get_contents")
    val gradesAsked get() = askedAbout("gradereport_user_get_grade_items")

    suspend fun news(): List<ChangeLogEntry> = readUser(sikola.store, 7, UserKeys.changes)
}
