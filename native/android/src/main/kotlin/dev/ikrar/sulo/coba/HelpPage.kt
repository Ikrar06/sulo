package dev.ikrar.sulo.coba

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.HelpEntry
import dev.ikrar.sulo.shared.HelpTexts
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.YouTexts

/** Questions with short answers, one open at a time. */
@Composable
fun HelpPage(calls: YouCalls) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    val groups = remember(query) { HelpTexts.find(query, PhoneKind.ANDROID) }
    HelpSearch(query) { query = it }
    if (groups.isEmpty()) {
        YouSection(HelpTexts.NO_MATCH)
        YouWords(HelpTexts.NO_MATCH_LINE, Modifier.padding(top = 6.dp))
    }
    groups.forEach { group ->
        key(group.title) {
            YouSection(group.title)
            group.entries.forEachIndexed { i, entry ->
                key(entry.id) { Question(entry, entry.id == open, last = i == group.entries.lastIndex) { open = if (open == entry.id) "" else entry.id } }
            }
        }
    }
    SoftButton(HelpTexts.ASK, Modifier.padding(top = 26.dp).fillMaxWidth(), Icons.external) { context.openInBrowser(YouTexts.LINK_ASK) }
    PlainButton(YouTexts.REPORT, Modifier.padding(top = 6.dp)) { calls.ask(YouSheet.REPORT) }
}

@Composable
private fun Question(entry: HelpEntry, open: Boolean, last: Boolean, onPress: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "answer")
    Column(
        Modifier.fillMaxWidth().ruled(!last).clickable(role = Role.Button, onClick = onPress).semantics(mergeDescendants = true) { stateDescription = if (open) "Terbuka" else "Tertutup" },
    ) {
        Row(Modifier.heightIn(min = 52.dp).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(entry.question, Modifier.weight(1f), style = Type.row, color = colors.text)
            Icon(Icons.down, contentDescription = null, tint = colors.muted, modifier = Modifier.size(18.dp).rotate(turn))
        }
        AnimatedVisibility(open) { YouWords(entry.answer, Modifier.padding(end = 30.dp, bottom = 14.dp)) }
    }
}

@Composable
private fun HelpSearch(query: String, onChange: (String) -> Unit) {
    BasicTextField(
        query,
        onChange,
        Modifier.fillMaxWidth().semantics { contentDescription = HelpTexts.SEARCH },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(colors.card).heightIn(min = 48.dp).padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.search, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(HelpTexts.SEARCH, style = Type.input, color = colors.muted, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { onChange("") }, contentAlignment = Alignment.Center) {
                        Icon(Icons.close, contentDescription = "Hapus pencarian", tint = colors.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        },
    )
}
