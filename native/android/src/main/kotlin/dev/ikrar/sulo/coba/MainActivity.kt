package dev.ikrar.sulo.coba

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.SampleSend
import dev.ikrar.sulo.shared.SampleStart
import dev.ikrar.sulo.shared.SubmitStore
import dev.ikrar.sulo.shared.SuloClock
import dev.ikrar.sulo.shared.TaskListStore

data object ListPlace

data class DetailPlace(val id: String)

data class CoursePlace(val id: String)

/** "Tidak dipantau". */
data object OthersPlace

/** Outlives a rotation or a fold, so the place and the list stay as they were. */
class TrialModel(start: SampleStart, play: SampleSend, firstTab: Tab) : ViewModel() {
    private val clock = SuloClock { System.currentTimeMillis() / 1_000 }
    val store = TaskListStore.sample(clock, start)
    val submit = SubmitStore.sample(store, clock, play)
    val courses = CourseStore.sample(store, clock, start)
    val calendar = CalendarStore.sample(store, courses, clock)
    var tab by mutableStateOf(firstTab)
    val places = mutableStateListOf<Any>(ListPlace)

    fun open(id: String) = go(DetailPlace(id))

    fun openCourse(id: String) {
        courses.opened(id)
        go(CoursePlace(id))
    }

    fun openOthers() = go(OthersPlace)

    private fun go(place: Any) {
        if (places.lastOrNull() != place) places.add(place)
    }

    /** From the tab bar: always the first page of that tab. */
    fun switchTo(next: Tab) {
        while (places.size > 1) places.removeAt(places.lastIndex)
        tab = next
    }

    /** On a tablet each tab keeps one page open beside its list. */
    fun beside(place: Any) {
        places.removeAll { it != ListPlace && (it is DetailPlace) == (place is DetailPlace) }
        places.add(place)
        if (place is CoursePlace) courses.opened(place.id)
    }

    fun closeTask() {
        places.removeAll { it is DetailPlace }
    }

    /** Leaves "Terkumpul" for the list, or for the task that comes next. */
    fun leaveReceipt(next: String? = null) {
        tab = Tab.TASKS
        while (places.size > 1) places.removeAt(places.lastIndex)
        next?.let(::open)
        submit.leaveReceipt()
    }

    fun back() {
        if (places.size > 1) places.removeAt(places.lastIndex)
    }
}

class MainActivity : ComponentActivity() {
    /** `adb shell am start -n dev.ikrar.sulo.coba/.MainActivity --es keadaan kosong` opens an empty list, `--es kiriman putus` loses a file on its way, `--es tempat kuliah` or `kalender` starts there, and so on. */
    private val model: TrialModel by viewModels {
        viewModelFactory {
            initializer {
                val first = when (intent.getStringExtra("tempat")) {
                    "kuliah" -> Tab.COURSES
                    "kalender" -> Tab.CALENDAR
                    else -> Tab.TASKS
                }
                TrialModel(SampleStart.of(intent.getStringExtra("keadaan")), SampleSend.of(intent.getStringExtra("kiriman")), first)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SuloTheme { TrialApp(model) } }
    }
}
