package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.OtherCourse

/** "Tidak dipantau": the courses left out, each with a switch to bring it back. */
@Composable
fun OthersScreen(store: CourseStore, onBack: () -> Unit) = HeadPage(CourseTexts.OTHERS, onBack) { Others(store) }

@Composable
fun OthersPanel(store: CourseStore) = SidePage { Others(store) }

@Composable
private fun Others(store: CourseStore) {
    DisposableEffect(store) {
        store.openOthers()
        onDispose(store::closeOthers)
    }
    val state by store.state.collectAsState()
    Text(CourseTexts.OTHERS, Modifier.semantics { heading() }, style = Type.large, color = colors.text)
    Text(CourseTexts.OTHERS_HINT, Modifier.padding(top = 12.dp, bottom = 10.dp), style = Type.emptyHint, color = colors.muted)
    state.others.forEach { course -> key(course.id) { OtherRow(course) { store.follow(course.id, it) } } }
}

@Composable
private fun OtherRow(course: OtherCourse, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().switchRow(course.followed, onChange).heightIn(min = 64.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlainTile(course.initials)
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            NameText(course.name, style = Type.row, color = colors.text, maxLines = 2)
            if (course.line.isNotEmpty()) Text(course.line, style = Type.caption, color = colors.muted)
        }
        SwitchFace(course.followed)
    }
}
