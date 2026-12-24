package dev.ikrar.sulo.coba

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.AcademicFeed
import dev.ikrar.sulo.shared.AddQuestion
import dev.ikrar.sulo.shared.CalendarStore
import dev.ikrar.sulo.shared.CalendarTexts
import dev.ikrar.sulo.shared.Texts

sealed interface CalendarSheet {
    /** The campus's own dates, as a subscription. */
    data object Academic : CalendarSheet

    /** One deadline. */
    data class Add(val taskId: String) : CalendarSheet

    /** Which SIKOLA course a class is. */
    data class Link(val classId: String) : CalendarSheet

    companion object {
        /** An open sheet stays open through a rotation. */
        val Saver = Saver<CalendarSheet?, String>(
            save = { sheet ->
                when (sheet) {
                    null -> ""
                    Academic -> "academic"
                    is Add -> "add ${sheet.taskId}"
                    is Link -> "link ${sheet.classId}"
                }
            },
            restore = { word ->
                val id = word.substringAfter(' ')
                when (word.substringBefore(' ')) {
                    "academic" -> Academic
                    "add" -> Add(id)
                    "link" -> Link(id)
                    else -> null
                }
            },
        )
    }
}

/** The same sheet from the calendar and from a task's menu. */
@Composable
fun AddSheet(question: AddQuestion, wide: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    SuloSheet(CalendarTexts.ADD, wide, onClose) { leave ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.input).heightIn(min = 74.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.clock_glass), contentDescription = null, modifier = Modifier.size(46.dp))
            TwoLines(question.name, question.due, Modifier.weight(1f))
        }
        Column(Modifier.padding(top = 14.dp)) {
            SheetRow(Icons.calendar, CalendarTexts.device(wide)) { leave { context.addToCalendar(question.event) } }
            SheetRow(Icons.external, CalendarTexts.GOOGLE) { leave { context.openPage(question.event.google) } }
        }
        Text(CalendarTexts.ADD_NOTE, Modifier.padding(top = 10.dp), style = Type.caption, color = colors.muted)
        PlainButton(Texts.CANCEL, Modifier.padding(top = 12.dp)) { leave {} }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, hint: String = "", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(colors.sheetCard, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
        }
        if (hint.isEmpty()) Text(title, Modifier.weight(1f), style = Type.row, color = colors.text)
        else TwoLines(title, hint, Modifier.weight(1f).padding(vertical = 6.dp))
        Icon(Icons.next, contentDescription = null, tint = colors.muted, modifier = Modifier.size(17.dp))
    }
}

/** Sulo only opens the subscription's address. The calendar app reads it, and asks before it adds anything. */
@Composable
fun AcademicSheet(store: CalendarStore, wide: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val state = store.state.value
    var chosen by rememberSaveable { mutableStateOf(AcademicFeed.LECTURES) }
    SuloSheet(CalendarTexts.ACADEMIC, wide, onClose) { leave ->
        Text(CalendarTexts.ACADEMIC_HINT, style = Type.emptyHint, color = colors.muted)
        Column(Modifier.padding(top = 10.dp).selectableGroup()) {
            AcademicFeed.entries.forEach { feed ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .selectable(feed == chosen, role = Role.RadioButton) { chosen = feed }
                        .heightIn(min = 66.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TwoLines(CalendarTexts.title(feed), CalendarTexts.hint(feed), Modifier.weight(1f).padding(vertical = 8.dp))
                    if (feed == chosen) Mark(CalendarTexts.CHOSEN, colors.goodGround, colors.goodInk, ticked = true) else Choose()
                }
            }
        }
        EmberButton(CalendarTexts.ADD_GOOGLE, Modifier.padding(top = 14.dp).fillMaxWidth()) { leave { context.openInBrowser(chosen.google) } }
        PlainButton(CalendarTexts.OTHER_APP, Modifier.padding(top = 6.dp)) {
            leave {
                context.copy(chosen.address)
                Toast.makeText(context, CalendarTexts.COPIED, Toast.LENGTH_LONG).show()
            }
        }
        if (state.source.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).clickable(role = Role.Button) { leave { context.openPage(state.official) } }.heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.source, Modifier.weight(1f, fill = false), style = Type.momentHint, color = colors.muted)
                Icon(Icons.external, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun Choose() {
    Box(Modifier.clip(CircleShape).background(colors.sheetCard).heightIn(min = 42.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(CalendarTexts.CHOOSE, style = Type.change, color = colors.text, maxLines = 1)
    }
}

@Composable
fun LinkSheet(store: CalendarStore, classId: String, wide: Boolean, onClose: () -> Unit) {
    // Kept while the sheet leaves: by then the class has already found its course.
    val question = remember(classId) { store.linkQuestion(classId) } ?: return
    SuloSheet(question.title, wide, onClose) { leave ->
        Text(question.line, style = Type.emptyHint, color = colors.muted)
        Text(CalendarTexts.LINK_HINT, Modifier.padding(top = 14.dp), style = Type.row, color = colors.text)
        Column(Modifier.padding(top = 6.dp)) {
            question.choices.forEach { choice ->
                SheetRow(Icons.courses, choice.name, choice.line) { leave { store.link(classId, choice.courseId) } }
            }
        }
        PlainButton(CalendarTexts.LINK_NONE, Modifier.padding(top = 12.dp)) { leave { store.link(classId, null) } }
    }
}
