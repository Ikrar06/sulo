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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.CourseStore
import dev.ikrar.sulo.shared.CourseTexts
import dev.ikrar.sulo.shared.OtherCourse

/** "Tidak dipantau": the courses left out, each with a switch to bring it back. */
@Composable
fun OthersScreen(store: CourseStore, onBack: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box {
                Sky(R.drawable.sky_short_day, R.drawable.sky_short_night, Modifier.fillMaxWidth().height(top + 143.dp))
                Column(Modifier.padding(start = 22.dp, top = top + 75.dp, end = 22.dp, bottom = 24.dp).navigationBarsPadding()) { Others(store) }
            }
        }
        GlassButton(Icons.back, "Kembali", Modifier.statusBarsPadding().padding(start = 24.dp, top = 7.dp), onClick = onBack)
    }
}

@Composable
fun OthersPanel(store: CourseStore) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 31.dp)) { Others(store) }
}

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
            Text(course.name, style = Type.row, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (course.line.isNotEmpty()) Text(course.line, style = Type.caption, color = colors.muted)
        }
        SwitchFace(course.followed)
    }
}
