package dev.ikrar.sulo.coba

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.TaskAction
import dev.ikrar.sulo.shared.Texts

enum class DetailSheet { MENU, SNOOZE, PERSONAL_DUE, EDIT, ADD }

/** The sheet that is open over a detail, if any. A tablet's menu hangs from its button instead: [WideMenu]. */
@Composable
fun DetailSheets(sheet: DetailSheet?, calls: DetailCalls, wide: Boolean, onSheet: (DetailSheet?) -> Unit, onRemoved: () -> Unit) {
    val close = { onSheet(null) }
    when (sheet) {
        null -> Unit
        DetailSheet.MENU -> if (!wide) {
            SuloSheet(Texts.MORE, wide = false, close) { leave ->
                MenuRows(calls, wide = false) { action -> leave(action) }
                PlainButton(Texts.CLOSE, Modifier.padding(top = 12.dp)) { leave {} }
            }
        }
        DetailSheet.SNOOZE -> SnoozeSheet(calls, wide, close)
        DetailSheet.PERSONAL_DUE -> PersonalDueSheet(calls, wide, close)
        DetailSheet.ADD -> calls.store.addQuestion(calls.task.id)?.let { AddSheet(it, wide, close) }
        DetailSheet.EDIT -> OwnTaskSheet(calls.store, calls.task.id, wide, close, onRemoved)
    }
}

@Composable
fun WideMenu(open: Boolean, calls: DetailCalls, onSheet: (DetailSheet?) -> Unit) {
    DropdownMenu(
        open,
        { onSheet(null) },
        offset = DpOffset(0.dp, 10.dp),
        shape = RoundedCornerShape(26.dp),
        containerColor = colors.sheet,
        shadowElevation = 14.dp,
    ) {
        HidesWithLock()
        OwnTextSize {
            Column(Modifier.width(388.dp).padding(horizontal = 24.dp, vertical = 10.dp)) {
                MenuRows(calls, wide = true) { action ->
                    onSheet(null)
                    action()
                }
            }
        }
    }
}

/** [run] closes the menu before it does what the row says. */
@Composable
private fun MenuRows(calls: DetailCalls, wide: Boolean, run: (() -> Unit) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        calls.task.menu.forEach { action ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(role = Role.Button) {
                        run {
                            when (action) {
                                TaskAction.OPEN_SIKOLA -> calls.toSikola()
                                TaskAction.EDIT -> calls.open(DetailSheet.EDIT)
                                TaskAction.CALENDAR -> calls.open(DetailSheet.ADD)
                                TaskAction.SNOOZE -> calls.open(DetailSheet.SNOOZE)
                            }
                        }
                    }
                    .heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(colors.sheetCard), contentAlignment = Alignment.Center) {
                    Icon(icon(action), contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
                }
                TwoLines(Texts.action(action), Texts.actionHint(action, wide), Modifier.weight(1f))
            }
        }
    }
}

private fun icon(action: TaskAction) = when (action) {
    TaskAction.OPEN_SIKOLA -> Icons.external
    TaskAction.EDIT -> Icons.edit
    TaskAction.CALENDAR -> Icons.calendarAdd
    TaskAction.SNOOZE -> Icons.clock
}

@Composable
private fun SnoozeSheet(calls: DetailCalls, wide: Boolean, onClose: () -> Unit) {
    val id = calls.task.id
    SuloSheet(Texts.SNOOZE, wide, onClose) { leave ->
        Text(calls.store.snoozeQuestion(id), style = Type.emptyHint, color = colors.muted)
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            calls.store.snoozeOptions(id).forEach { option ->
                SoftButton(option.label, Modifier.fillMaxWidth(), ground = colors.sheetCard) { leave { calls.store.snooze(id, option.until) } }
            }
            if (calls.task.snoozed) {
                SoftButton(Texts.SNOOZE_CANCEL, Modifier.fillMaxWidth(), ground = colors.sheetCard) { leave { calls.store.snooze(id, null) } }
            }
        }
        PlainButton(Texts.CANCEL, Modifier.padding(top = 12.dp)) { leave {} }
    }
}

@Composable
private fun PersonalDueSheet(calls: DetailCalls, wide: Boolean, onClose: () -> Unit) {
    val saved = calls.task.dueAt
    var due by rememberSaveable { mutableStateOf(saved) }
    SuloSheet(Texts.PERSONAL_DUE, wide, onClose) { leave ->
        DueFields(due) { due = it }
        Text(Texts.personalHint(wide), Modifier.padding(top = 16.dp), style = Type.emptyHint, color = colors.muted)
        EmberButton(Texts.SAVE, Modifier.padding(top = 16.dp).fillMaxWidth(), enabled = due != saved) {
            leave { calls.store.setPersonalDue(calls.task.id, due) }
        }
        if (saved != null) {
            PlainButton(Texts.PERSONAL_DUE_REMOVE, Modifier.padding(top = 6.dp), colors.late) { leave { calls.store.setPersonalDue(calls.task.id, null) } }
        }
        PlainButton(Texts.CANCEL, Modifier.padding(top = 4.dp)) { leave {} }
    }
}
