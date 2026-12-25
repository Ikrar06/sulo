package dev.ikrar.sulo.shared

public enum class TaskFilter { ALL, OVERDUE, THIS_WEEK, DONE }

public data class TaskRow(
    val id: String,
    val name: String,
    val course: String,
    val due: String,
    val urgency: Urgency,
    val done: Boolean,
)

public data class TaskSection(val group: TaskGroup, val rows: List<TaskRow>)

/** What the space under the filters holds. Decided here, so no screen has to guess it from an empty list. */
public enum class ListShows {
    /** Nothing has been read yet: the skeleton, never "no tasks". */
    LOADING,
    LIST,
    /** Not one task this semester. */
    NONE_YET,
    /** There were tasks, and none is waiting. */
    ALL_CLEAR,
    NO_MATCH,
    /** Only the chosen filter is empty. */
    NOTHING_HERE,
}

public data class TaskListState(
    val openCount: Int = 0,
    val doneCount: Int = 0,
    val filter: TaskFilter = TaskFilter.ALL,
    val sections: List<TaskSection> = emptyList(),
    val shows: ListShows = ListShows.LOADING,
    /** The search field stands where the title was. */
    val searching: Boolean = false,
    val query: String = "",
    val refreshing: Boolean = false,
    /** "Diperbarui 12 menit lalu"; empty before the first read. */
    val updated: String = "",
    /** True for as long as "Urungkan" can bring back the task just ticked. */
    val canUndo: Boolean = false,
    /** The words of the short message above the tab bar; empty when there is none. */
    val notice: String = "",
    /**
     * One higher with every change to a task. A note or a step changes nothing else in here, and a state equal to the
     * last one is never sent on, so an open detail would not be drawn again.
     */
    val revision: Int = 0,
)
