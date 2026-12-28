package dev.ikrar.sulo.coba

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.AutoTexts

/** The keyboard neither learns nor corrects either of the two. */
@Composable
fun SignInFields(name: String, password: String, isWrong: Boolean, onName: (String) -> Unit, onPassword: (String) -> Unit, onDone: () -> Unit) {
    var isShown by remember { mutableStateOf(false) }
    val nameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    // Where there is something to type, also again after a refusal.
    LaunchedEffect(isWrong) {
        if (name.isEmpty()) nameFocus.requestFocus() else if (password.isEmpty()) passwordFocus.requestFocus()
    }
    Labelled(AutoTexts.USERNAME, Modifier.padding(top = 18.dp)) {
        SecretField(
            name, AutoTexts.USERNAME, isWrong = false, isHidden = false,
            KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Email, ImeAction.Next), KeyboardActions(onNext = { passwordFocus.requestFocus() }), nameFocus, onName,
        )
    }
    Labelled(AutoTexts.PASSWORD, Modifier.padding(top = 16.dp)) {
        SecretField(
            password, AutoTexts.PASSWORD, isWrong, isHidden = !isShown,
            KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Password, ImeAction.Done), KeyboardActions(onDone = { onDone() }), passwordFocus, onPassword,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { isShown = !isShown }, contentAlignment = Alignment.Center) {
                Icon(if (isShown) Icons.hide else Icons.show, contentDescription = if (isShown) AutoTexts.HIDE else AutoTexts.SHOW, Modifier.size(21.dp), tint = colors.link)
            }
        }
    }
}

@Composable
private fun SecretField(
    text: String, label: String, isWrong: Boolean, isHidden: Boolean, keyboard: KeyboardOptions, actions: KeyboardActions, focus: FocusRequester, onChange: (String) -> Unit,
    end: (@Composable () -> Unit)? = null,
) {
    BasicTextField(
        text,
        onChange,
        Modifier.fillMaxWidth().focusRequester(focus).semantics {
            contentDescription = label
            if (isHidden) password()
        },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = keyboard,
        keyboardActions = actions,
        visualTransformation = if (isHidden) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().clip(FieldShape).background(colors.input).border(if (isWrong) 1.5.dp else 0.dp, if (isWrong) colors.late else Color.Transparent, FieldShape)
                    .heightIn(min = 52.dp).padding(start = 16.dp, end = if (end == null) 16.dp else 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { field() }
                end?.invoke()
            }
        },
    )
}
