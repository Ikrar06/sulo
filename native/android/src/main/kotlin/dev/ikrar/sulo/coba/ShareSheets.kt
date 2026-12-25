package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.ikrar.sulo.shared.FileKind
import dev.ikrar.sulo.shared.ShareRow
import dev.ikrar.sulo.shared.ShareSheet
import dev.ikrar.sulo.shared.ShareStage
import dev.ikrar.sulo.shared.ShareStore
import dev.ikrar.sulo.shared.ShareTexts
import dev.ikrar.sulo.shared.Texts

private val RowHeight = 62.dp
private val StackStep = 13.dp

/** Half a row shows that there is more below, and the button stays in sight. */
private const val ROWS_SEEN = 3.5f

/** Files another app shared to Sulo: which task are they for? What follows is the usual sheet of that task. */
@Composable
fun ShareSheets(store: ShareStore, wide: Boolean, onProceed: () -> Unit) {
    val state by store.state.collectAsState()
    val sheet = state ?: return
    // The sheet tells that it has closed before it does what was asked, and the files are still needed then.
    val going = remember { booleanArrayOf(false) }
    SuloSheet(sheet.title, wide, onClose = { if (!going[0]) store.close() }) { leave ->
        val reading = sheet.stage == ShareStage.READING
        if (reading || sheet.fileTitle.isNotEmpty()) SharedFiles(sheet)
        if (sheet.hint.isNotEmpty()) {
            Text(
                sheet.hint,
                Modifier.padding(top = if (sheet.fileTitle.isEmpty()) 0.dp else 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = Type.emptyHint,
                color = colors.muted,
            )
        }
        when (sheet.stage) {
            ShareStage.READING -> {
                RowBones()
                BusyButton(ShareTexts.READING, Modifier.padding(top = 14.dp))
            }
            ShareStage.CHOOSE -> {
                Choices(sheet.rows, store::choose)
                EmberButton(ShareTexts.NEXT, Modifier.padding(top = 14.dp).fillMaxWidth()) {
                    going[0] = true
                    leave(onProceed)
                }
            }
            ShareStage.NO_TASK, ShareStage.NO_FILE, ShareStage.OFF -> Unit
        }
        val label = if (reading || sheet.stage == ShareStage.CHOOSE) Texts.CANCEL else Texts.CLOSE
        PlainButton(label, Modifier.padding(top = 4.dp)) { leave {} }
    }
}

@Composable
private fun SharedFiles(sheet: ShareSheet) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.input).heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sheet.fileTitle.isEmpty()) {
            val sheen = rememberSheen()
            val tones = listOf(colors.bone, colors.boneLight, colors.bone)
            Bone(44.dp, 44.dp, sheen, tones, radius = 12.dp)
            Column(Modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Bone(168.dp, 12.dp, sheen, tones)
                Bone(84.dp, 10.dp, sheen, tones)
            }
        } else {
            Stack(sheet.looks)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                NameText(sheet.fileTitle, style = Type.row, color = colors.text, maxLines = 2)
                NameText(sheet.fileLine, style = Type.caption, color = colors.muted, maxLines = 2)
            }
        }
    }
}

/** One icon for each of the first few files, so several never look like one. */
@Composable
private fun Stack(looks: List<FileKind>) {
    Box(Modifier.width(44.dp + StackStep * (looks.size - 1))) {
        looks.withIndex().reversed().forEach { (i, look) -> FileIcon(Modifier.padding(start = StackStep * i), iconOf(look)) }
    }
}

@Composable
private fun Choices(rows: List<ShareRow>, onChoose: (String) -> Unit) {
    val scrolls = if (rows.size > ROWS_SEEN) Modifier.heightIn(max = RowHeight * ROWS_SEEN).verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.padding(top = 12.dp).reaching(8.dp).then(scrolls).selectableGroup()) {
        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (row.chosen) colors.rowChosen else Color.Transparent)
                    .selectable(row.chosen, role = Role.RadioButton) { onChoose(row.id) }
                    .heightIn(min = RowHeight)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp).border(if (row.chosen) 7.dp else 2.dp, if (row.chosen) colors.radio else colors.ring, CircleShape))
                Column(Modifier.weight(1f)) {
                    NameText(row.name, style = Type.row, color = colors.text, maxLines = 2)
                    NameText(row.line, style = Type.caption, color = colors.muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RowBones() {
    val sheen = rememberSheen()
    val tones = listOf(colors.bone, colors.boneLight, colors.bone)
    Column(Modifier.padding(top = 12.dp).clearAndSetSemantics {}) {
        listOf(196.dp, 118.dp, 152.dp).forEach { width ->
            Row(Modifier.heightIn(min = RowHeight).padding(start = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Bone(24.dp, 24.dp, sheen, tones)
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Bone(width, 12.dp, sheen, tones)
                    Bone(132.dp, 10.dp, sheen, tones)
                }
            }
        }
    }
}

/** Reaches this far out of the sheet's margins at both sides, so the words inside keep in line with the rest. */
private fun Modifier.reaching(out: Dp) = layout { measurable, limits ->
    val extra = out.roundToPx() * 2
    val placed = measurable.measure(limits.offset(horizontal = extra))
    layout(placed.width - extra, placed.height) { placed.place(-extra / 2, 0) }
}
