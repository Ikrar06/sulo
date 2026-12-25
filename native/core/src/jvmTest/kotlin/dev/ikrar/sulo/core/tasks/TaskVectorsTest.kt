package dev.ikrar.sulo.core.tasks

import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.moodle.CalendarEvent
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.request.NOW
import dev.ikrar.sulo.core.support.NAMES
import dev.ikrar.sulo.core.support.assertSame
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.int
import dev.ikrar.sulo.core.support.long
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.read
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class TaskVectorsTest {
    private val vectors = coreVectors("tasks")

    private fun event(it: JsonElement) = CalendarEvent(
        it["id"].long, it["name"].text, it["activityname"].textOrNull, it["modulename"].textOrNull, it["instance"].longOrNull, it["timesort"].long,
        it["overdue"].bool, it["course"]["id"].long, it["url"].text,
        actionUrl = ((it["action"] as? JsonObject)?.get("url") as? JsonPrimitive)?.takeIf { url -> url.isString }?.content,
    )

    @Test
    fun aCalendarAnswerMeetsTheStoredTasks() = vectors.checkEach("merge") { input, out ->
        val ends = input["ends"].jsonArray.associate { it[0].long to it[1].long }
        val tasks = mergeTasks(input["previous"].read(), input["events"].jsonArray.map(::event), NOW, Limits.CALENDAR_LOOKBACK_DAYS, ends)
        assertSame(out["tasks"], tasks)
        assertSame(out["upcoming"], upcomingCourseIds(tasks, NOW).sorted())
    }

    @Test
    fun aTaskThatLeftIsKeptForItsGrade() = vectors.checkEach("keep") { input, out ->
        assertEquals(out.long, keepUntil(input["task"].read(), input["end"].longOrNull))
    }

    @Test
    fun listsAreGroupedAndCounted() = vectors.checkEach("lists2") { input, out ->
        val tasks = input["tasks"].read<List<Task>>()
        val states = input["states"].read<Map<String, TaskLocalState>>()
        assertSame(out["pending"], pendingTasks(tasks, states, input["active"].jsonArray.map { it.long }.toSet()).map { it.eventId })
        for ((name, zone) in listOf("makassar" to "Asia/Makassar", "newYork" to "America/New_York")) {
            val groups = groupTasks(tasks, NOW, zone, NAMES)
            assertEquals(TaskGroup.entries, groups.keys.toList())
            assertSame(out[name], groups.entries.associate { it.key.name.lowercase() to it.value.map { task -> task.eventId } })
        }
        val words = mapOf(Urgency.OVERDUE to "overdue", Urgency.DAY to "day", Urgency.THREE_DAYS to "threeDays", Urgency.NORMAL to "normal")
        assertSame(out["urgency"], tasks.map { words.getValue(urgencyOf(it.dueAt, NOW)) })
        assertEquals(out["badge"].int, badgeCount(tasks, NOW))
        val mine = applyPersonalDue(tasks, states)
        assertSame(out["personal"]["tasks"], mine.tasks)
        assertSame(out["personal"]["ids"], mine.personal.toList())
        assertSame(out["pruned"], pruneTaskState(states, tasks.map { it.eventId }.toSet()).keys.toList())
    }

    @Test
    fun theStudentsOwnNotesAreKept() = vectors.checkEach("state") { input, out ->
        val states = input["states"].read<Map<String, TaskLocalState>>()
        val id = input["id"].long
        val answers = mapOf(
            "done" to setDone(states, id, true), "undone" to setDone(states, id, false), "snooze" to setSnooze(states, id, NOW), "awake" to setSnooze(states, id, null),
            "due" to setCustomDue(states, id, NOW), "noDue" to setCustomDue(states, id, null), "note" to setNote(states, id, " " + "n".repeat(2005)),
            "step" to addStep(states, id, "  " + "langkah ".repeat(30), "baru"), "blank" to addStep(states, id, " \n", "baru"),
            "toggled" to toggleStep(states, id, "b"), "removed" to removeStep(states, id, "a"),
        )
        assertEquals(out.jsonObject.keys, answers.keys)
        for ((name, answer) in answers) assertSame(out[name], answer, name)
    }

    @Test
    fun ownTasksAreAddedAndChanged() = vectors.checkEach("own") { input, out ->
        val list = input["list"].read<List<OwnTask>>()
        val id = list.firstOrNull()?.id ?: -1
        val title = input["title"].text
        val course = input["courseId"].longOrNull
        val due = input["dueAt"].longOrNull
        assertEquals(out["title"].textOrNull, cleanTitle(title))
        assertSame(out["added"], addOwnTask(list, title, course, due, NOW))
        assertSame(out["updated"], updateOwnTask(list, id, title, course, due))
        assertSame(out["removed"], removeOwnTask(list, id))
        assertSame(out["tasks"], withOwnTasks(emptyList(), list))
    }

    @Test
    fun undoFollowsTheLastMark() = vectors.checkEach("undo") { input, out ->
        var state = UndoState()
        input.jsonArray.zip(out.jsonArray).forEach { (action, expected) ->
            state = when (action["kind"].text) {
                "mark" -> state.marked(action["eventId"].long)
                "undo" -> state.undone()
                else -> state.expired(action["eventId"].long)
            }
            assertEquals(expected["toast"].longOrNull, state.toast)
            assertSame(expected["lingering"], state.lingering)
        }
    }
}
