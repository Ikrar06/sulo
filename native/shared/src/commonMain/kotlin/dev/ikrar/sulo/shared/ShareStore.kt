package dev.ikrar.sulo.shared

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.datetime.TimeZone

/**
 * "Bagikan ke Sulo": files from another app, waiting to be told which task they are for. After that they go the same way as
 * files chosen in Sulo, with every check and question of [SubmitStore]. Nothing is sent from here. Main thread only.
 */
public class ShareStore(
    private val tasks: TaskListStore,
    private val submit: SubmitStore,
    private val clock: SuloClock,
    private val zone: TimeZone,
    private val scope: CoroutineScope,
) {
    /** Null: nothing was shared. */
    private var files: List<PickedFile>? = null
    private var reading = false

    /** Null until the student taps one; the first row stands in for it. */
    private var chosen: String? = null

    private val mutable = MutableStateFlow<ShareSheet?>(null)
    public val state: StateFlow<ShareSheet?> = mutable.asStateFlow()

    init {
        tasks.state.onEach { publish() }.launchIn(scope)
        submit.state.onEach { publish() }.launchIn(scope)
    }

    /** For Swift, which needs something to draw before the first [observe] call comes back. */
    public fun current(): ShareSheet? = state.value

    /** For Swift, which cannot collect a flow by itself. */
    public fun observe(onState: (ShareSheet?) -> Unit): Subscription {
        val job = state.onEach { onState(it) }.launchIn(scope)
        return Subscription { job.cancel() }
    }

    /** Something was shared; its names and sizes are being asked for, which a file in the cloud can make slow. */
    public fun coming() {
        submit.giveWay()
        files = emptyList()
        reading = true
        chosen = null
        publish()
    }

    /** They are here, in place of any shared before. Empty when what came was not a file. */
    public fun receive(files: List<PickedFile>) {
        this.files = files
        reading = false
        publish()
    }

    public fun choose(id: String) {
        if (state.value?.rows?.any { it.id == id } != true) return
        chosen = id
        publish()
    }

    /** "Lanjut": hands them over to the usual sheet of the chosen task, and says which page to open. */
    public fun proceed(): String? {
        val sheet = state.value?.takeIf { it.stage == ShareStage.CHOOSE } ?: return null
        val id = sheet.rows.first { it.chosen }.id
        val going = files.orEmpty()
        close()
        submit.pick(id, going)
        return id
    }

    /** Forgets them; in the app they came from nothing changes. */
    public fun close() {
        files = null
        reading = false
        chosen = null
        publish()
    }

    private fun publish() {
        mutable.value = sheet()
    }

    private fun sheet(): ShareSheet? {
        val files = files ?: return null
        // A send that is under way, or its result, is never covered. This comes after it.
        if (submit.state.value.let { it.sheet != null || it.receipt != null }) return null
        val now = clock.now()
        val open = forSharing(tasks.open().filter { tasks.canSubmit(it.id) }, now)
        val stage = when {
            reading -> ShareStage.READING
            files.isEmpty() -> ShareStage.NO_FILE
            !tasks.takesFiles -> ShareStage.OFF
            tasks.isLoading() -> ShareStage.READING
            open.isEmpty() -> ShareStage.NO_TASK
            else -> ShareStage.CHOOSE
        }
        val on = open.firstOrNull { it.id == chosen } ?: open.firstOrNull()
        val rows = if (stage == ShareStage.CHOOSE) open.map { ShareRow(it.id, it.name, shareLine(it, now, zone), it.id == on?.id) } else emptyList()
        return ShareSheet(
            stage, ShareTexts.title(stage), files.take(MOST_ICONS).map { it.asTaskFile().look },
            fileTitle = if (files.isEmpty()) "" else filesTitle(files), fileLine = if (files.isEmpty()) "" else filesLine(files), rows, ShareTexts.hint(stage),
        )
    }

    public companion object {
        private const val MOST_ICONS = 3

        public fun sample(tasks: TaskListStore, submit: SubmitStore, clock: SuloClock): ShareStore =
            ShareStore(tasks, submit, clock, TimeZone.currentSystemDefault(), MainScope())
    }
}
