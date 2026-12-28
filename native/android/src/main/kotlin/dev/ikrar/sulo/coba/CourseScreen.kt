package dev.ikrar.sulo.coba

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseDetail
import dev.ikrar.sulo.shared.isLongTitle
import dev.ikrar.sulo.shared.CourseFile
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTab
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.FileEnd
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts

/** What a course page can ask for; the screen and the tablet's panel answer it in the same way. */
class CourseCalls(
    val store: CourseStore,
    val course: CourseDetail,
    val missing: (String) -> Unit,
    /** Opens a page of SIKOLA's, or says that there is none in the trial. */
    val toSikola: (String) -> Unit,
    private val openSaved: (CourseFile) -> Unit,
) {
    /** The whole row does what its end says; while a file is on its way only its button does something. */
    fun openFile(file: CourseFile) = when (file.end) {
        FileEnd.OPEN_PAGE -> toSikola(file.link)
        FileEnd.SAVED -> openSaved(file)
        FileEnd.SAVE -> store.save(course.id, file.id)
        FileEnd.CANCEL, FileEnd.WAIT -> Unit
    }

    fun look(tab: CourseTab) = store.look(course.id, tab)
}

@Composable
private fun rememberCourse(store: CourseStore, id: String, onMissing: (String) -> Unit): CourseCalls? {
    val state by store.state.collectAsState()
    val context = LocalContext.current
    val course = remember(state, id) { store.detail(id) } ?: return null
    val scope = rememberCoroutineScope()
    val saved = LocalSavedFile.current
    return CourseCalls(
        store,
        course,
        onMissing,
        toSikola = { if (it.isEmpty() || !context.openPage(it)) onMissing(Texts.OPEN_SIKOLA) },
        openSaved = { file ->
            if (saved == null) onMissing("Membuka materi")
            else scope.launch { if (saved(file.id)?.let { context.openSaved(it, file.name) } != true) store.cannotOpen() }
        },
    )
}

@Composable
fun CourseScreen(store: CourseStore, tasks: TaskListStore, id: String, first: CourseTab, onBack: () -> Unit, onTask: (String) -> Unit, onMissing: (String) -> Unit) {
    val calls = rememberCourse(store, id, onMissing) ?: return
    val course = calls.course
    var setting by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    var skyHeight by remember { mutableIntStateOf(0) }
    val bar = with(LocalDensity.current) { (SheetRound + PageBarHeight).roundToPx() } + WindowInsets.statusBars.getTop(LocalDensity.current)
    val covered by remember(bar) { derivedStateOf { skyHeight > 0 && scroll.value > skyHeight - bar } }
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().onSizeChanged { skyHeight = it.height }) {
                Sky(SkyShape.TALL, Modifier.matchParentSize())
                // The last 34 lie behind the sheet's round corners.
                Column(Modifier.statusBarsPadding().padding(start = 24.dp, top = 82.dp, end = 24.dp, bottom = 10.dp + SheetRound)) {
                    OnSky { Column { CourseHead(course) } }
                }
            }
            val sheet = RoundedCornerShape(topStart = SheetRound, topEnd = SheetRound)
            Column(
                Modifier
                    .offset(y = -SheetRound)
                    .fillMaxWidth()
                    .shade(RoundedCornerShape(SheetRound), Fixed.pageShade, 0.4f, (-18).dp, 40.dp, (-22).dp)
                    .clip(sheet)
                    .background(colors.page)
                    .navigationBarsPadding()
                    .padding(start = 22.dp, top = 20.dp, end = 22.dp, bottom = 86.dp),
            ) { CourseBody(calls, tasks, first, onTask) }
        }
        PageBar(course.name, CourseTexts.SETTINGS, covered, onBack) { setting = true }
        CourseNotice(store, tasks, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 22.dp, end = 22.dp, bottom = 80.dp))
    }
    if (setting) CourseSettingsSheet(calls, wide = false) { setting = false }
    LargeFileQuestion(store)
}

private val SheetRound = 34.dp

/** The tablet's right panel: no sky of its own. */
@Composable
fun CoursePanel(store: CourseStore, tasks: TaskListStore, id: String, first: CourseTab, onTask: (String) -> Unit, onMissing: (String) -> Unit) = key(id, first) {
    CoursePanelBody(store, tasks, id, first, onTask, onMissing)
}

/** The body is a function of its own: Kotlin 2.5.0 leaves a marker behind for "return@key", and R8 stops on it. */
@Composable
private fun CoursePanelBody(store: CourseStore, tasks: TaskListStore, id: String, first: CourseTab, onTask: (String) -> Unit, onMissing: (String) -> Unit) {
    val calls = rememberCourse(store, id, onMissing) ?: return
    var setting by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 32.dp, top = 31.dp, end = 32.dp, bottom = 24.dp)) {
            CourseHead(calls.course, Modifier.padding(end = 60.dp))
            Box(Modifier.padding(top = 26.dp)) { Column { CourseBody(calls, tasks, first, onTask) } }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 32.dp)) {
            RoundButton(Icons.more, CourseTexts.SETTINGS, colors.card) { setting = true }
        }
        CourseNotice(store, tasks, Modifier.align(Alignment.BottomCenter).padding(20.dp))
    }
    if (setting) CourseSettingsSheet(calls, wide = true) { setting = false }
    LargeFileQuestion(store)
}

@Composable
private fun CourseHead(course: CourseDetail, modifier: Modifier = Modifier) {
    Text(course.name, modifier.semantics { heading() }, style = if (isLongTitle(course.name)) Type.title else Type.course, color = colors.text)
    if (course.line.isNotEmpty()) Text(course.line, Modifier.padding(top = 8.dp), style = Type.courseLine, color = colors.text)
    if (course.lecturer.isNotEmpty()) Text(course.lecturer, Modifier.padding(top = 2.dp).alpha(0.85f), style = Type.fact, color = colors.text)
}

@Composable
private fun CourseBody(calls: CourseCalls, tasks: TaskListStore, first: CourseTab, onTask: (String) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(first) }
    val id = calls.course.id
    val state by calls.store.state.collectAsState()
    CourseTabBar(tab, { tab = it })
    LaunchedEffect(id, tab) { calls.look(tab) }
    // Another tab is there at once; only bones fade into what they stood for.
    key(tab) {
        when (tab) {
            CourseTab.MATERIALS -> MaterialsTab(calls)
            CourseTab.TASKS -> {
                val list by tasks.state.collectAsState()
                TasksTab(remember(list, state, id) { calls.store.tasksOf(id) }, tasks::toggleDone, onTask)
            }
            CourseTab.ATTENDANCE -> AttendanceTab(calls, state.scanOn)
            CourseTab.GRADES -> GradesTab(id, calls.course.gradesShow, calls.course.grades) { calls.look(CourseTab.GRADES) }
        }
    }
}

/** One message at a time: a ticked task's can be undone, so it goes first. */
@Composable
private fun CourseNotice(store: CourseStore, tasks: TaskListStore, modifier: Modifier) {
    val list by tasks.state.collectAsState()
    val state by store.state.collectAsState()
    Box(modifier) { NoticeBar(list.notice.ifEmpty { state.notice }, list.canUndo, tasks::undo) }
}
