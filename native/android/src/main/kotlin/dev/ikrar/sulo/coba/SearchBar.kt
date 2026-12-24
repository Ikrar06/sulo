package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.TaskListStore
import dev.ikrar.sulo.shared.Texts

/** Stands where the title was. Back closes it, as "Batal" does. */
@Composable
fun SearchBar(store: TaskListStore, modifier: Modifier = Modifier) {
    // The field owns its text: typing must never wait for the list to be filtered.
    var text by rememberSaveable { mutableStateOf(store.state.value.query) }
    val change = { next: String ->
        text = next
        store.search(next)
    }
    BackHandler { store.closeSearch() }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(colors.field).heightIn(min = 48.dp).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.search, contentDescription = null, tint = colors.text, modifier = Modifier.size(20.dp))
            Input(text, change, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp))
            if (text.isNotEmpty()) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { change("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.close, contentDescription = Texts.SEARCH_CLEAR, tint = colors.text, modifier = Modifier.size(18.dp))
                }
            }
        }
        Box(
            Modifier
                .padding(start = 8.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) { store.closeSearch() }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(Texts.SEARCH_CLOSE, style = Type.field, color = colors.text)
        }
    }
}

@Composable
private fun Input(text: String, onChange: (String) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Not when coming back from a task: the results are what they came back for, not the keyboard.
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    BasicTextField(
        text,
        onChange,
        modifier.focusRequester(focus).semantics { contentDescription = Texts.SEARCH },
        textStyle = Type.field.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text(Texts.SEARCH, style = Type.field, color = colors.muted, maxLines = 1)
                field()
            }
        },
    )
}
