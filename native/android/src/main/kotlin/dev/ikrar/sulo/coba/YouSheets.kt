package dev.ikrar.sulo.coba

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.NoticeSound
import dev.ikrar.sulo.shared.TextSize
import dev.ikrar.sulo.shared.Texts
import dev.ikrar.sulo.shared.TodayIcon
import dev.ikrar.sulo.shared.YouState
import dev.ikrar.sulo.shared.YouStore
import dev.ikrar.sulo.shared.YouTexts
import dev.ikrar.sulo.shared.clockLabel

enum class YouSheet {
    PROFILE, TEXT_SIZE, WATCH, KINDS, MORNING, QUIET, SOUND, SUBSCRIBE, ERASE_SAVED, NEOSIA_AUTO, TARGET, LOAD, DROP_NEOSIA, DROP_SIPAKAMASE, LEAVE, REPORT, WHATS_NEW,
}

@Composable
fun YouSheetOf(sheet: YouSheet, calls: YouCalls, onClose: () -> Unit) {
    val store = calls.store
    val wide = calls.wide
    val state by store.state.collectAsState()
    when (sheet) {
        YouSheet.PROFILE -> ProfileSheet(state, store, wide, onClose)
        YouSheet.TEXT_SIZE -> TextSizeSheet(state, store, wide, onClose)
        YouSheet.WATCH -> SuloSheet(YouTexts.WATCH, wide, onClose) { leave ->
            Points(YouTexts.watchPoints(thisPhone()))
            EmberButton(YouTexts.GOT_IT, Modifier.padding(top = 20.dp, bottom = 14.dp).fillMaxWidth()) { leave {} }
        }
        YouSheet.KINDS -> NewsNoticesSheet(calls.model.news.state.collectAsState().value, calls.model.news, wide, onClose)
        YouSheet.MORNING -> TimesSheet(
            YouTexts.MORNING, listOf(YouTexts.MORNING_AT to state.settings.reminders.morning), wide, onClose, YouTexts.MORNING_HINT,
        ) { store.morningAt(it.single()) }
        YouSheet.QUIET -> TimesSheet(
            YouTexts.QUIET, state.settings.reminders.run { listOf(YouTexts.FROM to quietFrom, YouTexts.UNTIL to quietUntil) }, wide, onClose,
        ) { (from, until) -> store.quietTimes(from, until) }
        YouSheet.SOUND -> SoundSheet(state, store, wide, onClose)
        YouSheet.SUBSCRIBE -> AcademicSheet(calls.model.calendar, wide, onClose)
        YouSheet.ERASE_SAVED -> EraseSheet(YouTexts.ERASE_SAVED, YouTexts.ERASE_SAVED_LINE, YouTexts.ERASE, wide, onClose, store::forgetSaved)
        YouSheet.NEOSIA_AUTO -> SuloSheet(YouTexts.NEOSIA_AUTO_TITLE, wide, onClose) { leave ->
            YouWords(YouTexts.NEOSIA_AUTO_INTRO, Modifier.padding(bottom = 16.dp))
            Points(YouTexts.neosiaPoints)
            EmberButton(YouTexts.TURN_ON, Modifier.padding(top = 20.dp).fillMaxWidth()) { leave { store.neosiaAuto(true) } }
            PlainButton(YouTexts.LATER, Modifier.padding(top = 6.dp)) { leave {} }
        }
        YouSheet.TARGET -> TargetSheet(state, store, wide, onClose)
        YouSheet.LOAD -> SuloSheet(YouTexts.LOAD, wide, onClose) { leave ->
            Column(Modifier.selectableGroup()) {
                YouTexts.loads.forEach { load -> RadioLine(YouTexts.loadChoice(load), "", load == state.settings.mkpkLoad) { store.mkpkLoad(load) } }
            }
            PlainButton(YouTexts.DONE, Modifier.padding(top = 10.dp)) { leave {} }
        }
        YouSheet.DROP_NEOSIA -> DropSheet(Account.NEOSIA, store, wide, onClose)
        YouSheet.DROP_SIPAKAMASE -> DropSheet(Account.SIPAKAMASE, store, wide, onClose)
        YouSheet.LEAVE -> EraseSheet(YouTexts.LEAVE_TITLE, YouTexts.LEAVE_LINE, YouTexts.LEAVE_AND_ERASE, wide, onClose, calls.model::leaveSulo)
        YouSheet.REPORT -> ReportSheet(store, wide, onClose)
        YouSheet.WHATS_NEW -> WhatsNewSheet(wide, onClose)
    }
}

@Composable
private fun DropSheet(account: Account, store: YouStore, wide: Boolean, onClose: () -> Unit) =
    EraseSheet("${YouTexts.disconnect(account)}?", YouTexts.disconnectLine(account), YouTexts.DISCONNECT_AND_ERASE, wide, onClose) { store.disconnect(account) }

/** Says what goes and what stays, before anything goes. */
@Composable
private fun EraseSheet(title: String, line: String, button: String, wide: Boolean, onClose: () -> Unit, onErase: () -> Unit) {
    SuloSheet(title, wide, onClose) { leave ->
        YouWords(line)
        EraseButton(button) { leave(onErase) }
        PlainButton(YouTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

@Composable
private fun ProfileSheet(state: YouState, store: YouStore, wide: Boolean, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(state.settings.nickname) }
    var year by rememberSaveable { mutableStateOf(state.settings.year) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    SuloSheet(YouTexts.EDIT, wide, onClose) { leave ->
        Labelled(YouTexts.NAME) {
            LineField(name, YouTexts.NAME, state.name, KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)) { name = it.take(YouStore.MOST_NAME) }
        }
        Labelled(YouTexts.YEAR, Modifier.padding(top = 16.dp)) {
            Box {
                ChoiceField(YouTexts.YEAR, year?.toString() ?: YouTexts.NO_YEAR, onPress = { choosing = true }) {
                    Icon(Icons.down, contentDescription = null, tint = colors.muted, modifier = Modifier.padding(horizontal = 16.dp).size(20.dp))
                }
                DropdownMenu(choosing, { choosing = false }, shape = FieldShape, containerColor = colors.sheet) {
                    OwnTextSize {
                        Column {
                            (listOf(null) + store.years()).forEach { one ->
                                DropdownMenuItem(
                                    text = { Text(one?.toString() ?: YouTexts.NO_YEAR, style = if (one == year) Type.row else Type.input, color = colors.text) },
                                    onClick = {
                                        choosing = false
                                        year = one
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        YouWords(YouTexts.PROFILE_HINT, Modifier.padding(top = 12.dp))
        EmberButton(YouTexts.SAVE, Modifier.padding(top = 18.dp).fillMaxWidth()) { leave { store.saveProfile(name, year) } }
        PlainButton(YouTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

@Composable
fun LineField(text: String, label: String, example: String, keyboard: KeyboardOptions, onChange: (String) -> Unit) {
    BasicTextField(
        text,
        onChange,
        Modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = Type.input.copy(color = colors.text),
        singleLine = true,
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = keyboard,
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().clip(FieldShape).background(colors.input).heightIn(min = 52.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) Text(example, style = Type.input, color = colors.muted, maxLines = 1)
                field()
            }
        },
    )
}

/** A sample, and the four sizes under it. */
@Composable
fun TextSizeChoice(state: YouState, store: YouStore, ground: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ground).padding(16.dp)) {
        Text(YouTexts.SAMPLE_TITLE, style = Type.row, color = colors.text)
        Text(YouTexts.SAMPLE_LINE, style = Type.caption, color = colors.muted)
    }
    Column(Modifier.padding(top = 10.dp).selectableGroup()) {
        TextSize.entries.forEach { size -> RadioLine(size.label, YouTexts.sizeHint(size), size == state.settings.textSize) { store.textSize(size) } }
    }
}

/** Every tap counts at once: the words above, this sheet and the page behind it show what it does. */
@Composable
private fun TextSizeSheet(state: YouState, store: YouStore, wide: Boolean, onClose: () -> Unit) {
    SuloSheet(YouTexts.TEXT_SIZE, wide, onClose) { leave ->
        TextSizeChoice(state, store, colors.sheetCard)
        SoftButton(YouTexts.DONE, Modifier.padding(top = 12.dp).fillMaxWidth(), ground = colors.sheetCard) { leave {} }
    }
}

/** One time or two, chosen with the phone's own clock and counted only after "Simpan". */
@Composable
private fun TimesSheet(title: String, times: List<Pair<String, Int>>, wide: Boolean, onClose: () -> Unit, hint: String = "", onSave: (List<Int>) -> Unit) {
    var first by rememberSaveable { mutableIntStateOf(times.first().second) }
    var last by rememberSaveable { mutableIntStateOf(times.last().second) }
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    val chosen = listOf(first, last).take(times.size)
    SuloSheet(title, wide, onClose) { leave ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            times.forEachIndexed { i, (label, _) ->
                Labelled(label, Modifier.weight(1f)) { ChoiceField(label, clockLabel(chosen[i]), onPress = { picking = i }) }
            }
        }
        if (hint.isNotEmpty()) YouWords(hint, Modifier.padding(top = 12.dp))
        EmberButton(YouTexts.SAVE, Modifier.padding(top = 18.dp).fillMaxWidth()) { leave { onSave(chosen) } }
        PlainButton(YouTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
        picking?.let { i -> PickClock(chosen[i], { picking = null }) { if (i == 0) first = it else last = it } }
    }
}

@Composable
private fun TargetSheet(state: YouState, store: YouStore, wide: Boolean, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("${state.settings.creditsAll}") }
    SuloSheet(YouTexts.TARGET, wide, onClose) { leave ->
        Labelled(YouTexts.TARGET_FIELD) {
            LineField(text, YouTexts.TARGET_FIELD, "144", KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)) { typed -> text = typed.filter(Char::isDigit).take(3) }
        }
        YouWords(YouTexts.TARGET_HINT, Modifier.padding(top = 12.dp))
        EmberButton(YouTexts.SAVE, Modifier.padding(top = 18.dp).fillMaxWidth(), enabled = store.targetReady(text)) { leave { store.target(text) } }
        PlainButton(YouTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

/** Plays each one as it is tapped, and stays open so they can be compared. */
@Composable
private fun SoundSheet(state: YouState, store: YouStore, wide: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val ear = remember { NoticeEar(context) }
    DisposableEffect(ear) { onDispose(ear::hush) }
    SuloSheet(YouTexts.SOUND, wide, onClose) { leave ->
        Column(Modifier.selectableGroup()) {
            NoticeSound.entries.forEach { sound ->
                RadioLine(sound.label, "", sound == state.settings.sound) {
                    store.sound(sound)
                    ear.play(sound)
                }
            }
        }
        SoftButton(YouTexts.DONE, Modifier.padding(top = 12.dp).fillMaxWidth(), ground = colors.sheetCard) { leave {} }
    }
}

/** A notification's sound, heard the way the notification itself would be: a silent phone stays silent. */
private class NoticeEar(private val context: Context) {
    private val asNotice = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null

    fun play(sound: NoticeSound) {
        hush()
        val file = when (sound) {
            NoticeSound.ONE -> R.raw.notif_1
            NoticeSound.TWO -> R.raw.notif_2
            NoticeSound.THREE -> R.raw.notif_3
            NoticeSound.FOUR -> R.raw.notif_4
            NoticeSound.DEVICE -> {
                ringtone = RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.also {
                    // By itself it would follow the volume of calls.
                    it.audioAttributes = asNotice
                    it.play()
                }
                return
            }
            NoticeSound.SILENT -> return
        }
        player = MediaPlayer.create(context, file, asNotice, 0)?.also { it.start() }
    }

    fun hush() {
        player?.release()
        player = null
        ringtone?.stop()
        ringtone = null
    }
}

@Composable
private fun ReportSheet(store: YouStore, wide: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val lines = remember { store.report("Android ${Build.VERSION.RELEASE}") }
    SuloSheet(YouTexts.REPORT, wide, onClose) { leave ->
        YouWords(YouTexts.REPORT_INTRO, Modifier.padding(bottom = 14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.input).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            lines.forEach { Text(it, style = Type.fact, color = colors.text) }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.shield, contentDescription = null, tint = Fixed.done, modifier = Modifier.size(21.dp))
            Text(YouTexts.REPORT_SAFE, Modifier.weight(1f), style = Type.point, color = colors.text)
        }
        EmberButton(YouTexts.REPORT_SEND, Modifier.padding(top = 18.dp).fillMaxWidth()) {
            leave {
                context.copy(lines.joinToString("\n"))
                context.openInBrowser(YouTexts.LINK_ASK)
            }
        }
        PlainButton(YouTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

@Composable
private fun WhatsNewSheet(wide: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    SuloSheet(YouTexts.NEW_TITLE, wide, onClose) { leave ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            YouTexts.newThings.forEach {
                Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPicture(
                        when (it.icon) {
                            TodayIcon.CLOCK -> R.drawable.clock_glass
                            TodayIcon.TASK -> R.drawable.send_glass
                            else -> R.drawable.attendance_glass
                        },
                    )
                    TwoLines(it.title, it.line, Modifier.weight(1f))
                }
            }
        }
        EmberButton(YouTexts.GOT_IT, Modifier.padding(top = 20.dp).fillMaxWidth()) { leave {} }
        PlainButton(YouTexts.ALL_NEW, Modifier.padding(top = 6.dp)) { leave { context.openInBrowser(YouTexts.LINK_NEW) } }
    }
}
