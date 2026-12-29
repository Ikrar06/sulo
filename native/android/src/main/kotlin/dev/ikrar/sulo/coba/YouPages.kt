package dev.ikrar.sulo.coba

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.AccountStatus
import dev.ikrar.sulo.shared.AutoTexts
import dev.ikrar.sulo.shared.CampusGroup
import dev.ikrar.sulo.shared.MotionChoice
import dev.ikrar.sulo.shared.LockWay
import dev.ikrar.sulo.shared.YouState
import dev.ikrar.sulo.shared.YouTexts

fun titleOf(page: YouPage): String = when (page) {
    YouPage.REMINDERS -> YouTexts.REMINDERS_TITLE
    YouPage.LOCK -> YouTexts.LOCK
    YouPage.SEND -> YouTexts.SEND
    YouPage.CAMPUS -> YouTexts.CAMPUS
    YouPage.MORE -> YouTexts.MORE
    YouPage.HELP -> YouTexts.HELP_SECTION
    YouPage.ABOUT -> YouTexts.ABOUT
    YouPage.PRIVACY -> YouTexts.POLICY
    YouPage.SIKOLA -> Account.SIKOLA.title
    YouPage.NEOSIA -> Account.NEOSIA.title
    YouPage.SIPAKAMASE -> Account.SIPAKAMASE.title
    YouPage.AUTO -> AutoTexts.TITLE
}

@Composable
fun YouPageOf(page: YouPage, calls: YouCalls) {
    val state by calls.store.state.collectAsState()
    YouTitle(titleOf(page))
    when (page) {
        YouPage.REMINDERS -> Reminders(state, calls)
        YouPage.LOCK -> Lock(state, calls)
        YouPage.SEND -> Send(state, calls)
        YouPage.CAMPUS -> Campus(state, calls)
        YouPage.MORE -> More(state, calls)
        YouPage.HELP -> HelpPage(calls)
        YouPage.ABOUT -> About(calls)
        YouPage.PRIVACY -> Privacy()
        YouPage.SIKOLA -> AccountPage(Account.SIKOLA, state, calls)
        YouPage.NEOSIA -> AccountPage(Account.NEOSIA, state, calls)
        YouPage.SIPAKAMASE -> AccountPage(Account.SIPAKAMASE, state, calls)
        YouPage.AUTO -> AutoPage(calls)
    }
}

/** Checks in the background are held back by the phone. Closed with the cross, it stays away until Sulo starts again. */
@Composable
fun HeldCard(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    StatusCard(
        YouTexts.heldTitle(thisPhone()), YouTexts.HELD_LINE, YouTexts.heldButton(thisPhone()), ember = false, modifier,
        colors.lateGround, colors.lateInk, colors.lateInk, onClose, context::openAppSettings,
    )
}

/** The phone's own page for Sulo's notifications, and the one where it may be allowed to run in the background. */
fun Context.openNoticeSettings() = startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, packageName))
fun Context.openAppSettings() = startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

/** False before the first question, and again once the phone would not show it any more. */
private fun Context.mayAskAgain() = Build.VERSION.SDK_INT >= 33 && (this as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true

/** The phone's own question, where it has one. Answered before, it comes back at once. */
@Composable
fun rememberNoticeAsk(onAnswer: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val answer by rememberUpdatedState(onAnswer)
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { answer(it) }
    return { if (Build.VERSION.SDK_INT < 33 || context.mayNotify()) answer(context.mayNotify()) else asking.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
private fun Reminders(state: YouState, calls: YouCalls) {
    val context = LocalContext.current
    val store = calls.store
    val by = state.settings.reminders
    var couldAsk by remember { mutableStateOf(false) }
    val phone = rememberNoticeAsk { isAllowed ->
        // Whoever has just said no is not sent on to the settings as well.
        if (!isAllowed && !couldAsk && !context.mayAskAgain()) context.openNoticeSettings() else calls.model.answeredNotices(context)
    }
    val ask = {
        couldAsk = context.mayAskAgain()
        phone()
    }
    if (state.noticesOff) {
        StatusCard(
            YouTexts.NOTICES_OFF, YouTexts.NOTICES_OFF_LINE, YouTexts.TURN_ON, ember = false, Modifier.padding(bottom = 14.dp),
            colors.lateGround, colors.lateInk, colors.lateInk, onButton = ask,
        )
    }
    SwitchCard(YouTexts.REMIND_ME, by.on, store::remind)
    if (by.on) {
        YouSection(YouTexts.WHEN, top = 20.dp)
        StageChips(by.stages, store::toggleStage)
    }
    YouSection(YouTexts.NEWS)
    SwitchLine(YouTexts.WATCH, state.watchLine, state.settings.watch, { calls.ask(YouSheet.WATCH) }, store::watch)
    OpenLine(YouTexts.KINDS, state.kindsLine) { calls.ask(YouSheet.KINDS) }
    YouSection(YouTexts.TIMES)
    SwitchLine(YouTexts.MORNING, state.morningLine, state.settings.morningSummary, { calls.ask(YouSheet.MORNING) }, store::morningSummary)
    SwitchLine(YouTexts.QUIET, state.quietLine, by.quiet, { calls.ask(YouSheet.QUIET) }, store::quiet)
    if (by.quiet) SwitchLine(YouTexts.AT_NIGHT, YouTexts.AT_NIGHT_LINE, by.lastAtNight, onChange = store::lastAtNight)
    OpenLine(YouTexts.SOUND, state.settings.sound.label) { calls.ask(YouSheet.SOUND) }
}

@Composable
private fun Lock(state: YouState, calls: YouCalls) {
    val store = calls.store
    SwitchLine(YouTexts.APP_LOCK, YouTexts.lockLine(LockWay.ANDROID), state.settings.lock, onChange = rememberLockSwitch(store))
    SwitchLine(YouTexts.SHOW_GRADES, YouTexts.SHOW_GRADES_LINE, state.settings.showsGrades, onChange = store::showGrades)
    SwitchLine(YouTexts.PRIVACY_MODE, YouTexts.PRIVACY_MODE_LINE, state.settings.privacy, onChange = store::privacy)
    YouSection(YouTexts.DATA_HERE)
    if (calls.model.auto.state.collectAsState().value.isThere) ValueRow(AutoTexts.TITLE, "") { calls.open(YouPage.AUTO) }
    ValueRow(YouTexts.POLICY, "") { calls.open(YouPage.PRIVACY) }
    RedLine(YouTexts.LEAVE_AND_ERASE) { calls.ask(YouSheet.LEAVE) }
}

@Composable
private fun Send(state: YouState, calls: YouCalls) {
    val store = calls.store
    YouWords(YouTexts.SEND_INTRO)
    YouSection(YouTexts.ALWAYS, top = 20.dp)
    TellLine(YouTexts.HAND_IN, YouTexts.HAND_IN_LINE)
    TellLine(YouTexts.ATTEND, YouTexts.ATTEND_LINE)
    if (state.canTick || state.canOwn) YouSection(YouTexts.ALSO, top = 16.dp)
    if (state.canTick) SwitchLine(YouTexts.TICKS, YouTexts.TICKS_LINE, state.settings.ticksOnSikola, onChange = store::ticksOnSikola)
    if (state.canOwn) SwitchLine(YouTexts.OWN, YouTexts.OWN_LINE, state.settings.ownOnSikola, onChange = store::ownOnSikola)
}

@Composable
private fun Campus(state: YouState, calls: YouCalls) {
    YouWords(YouTexts.CAMPUS_INTRO, Modifier.padding(bottom = 8.dp))
    CampusGroup.entries.forEach { group -> SwitchLine(group.title, group.hint, group in state.settings.campus) { calls.store.campus(group, it) } }
    YouSection(YouTexts.IN_CALENDAR)
    OpenLine(YouTexts.SUBSCRIBE, YouTexts.SUBSCRIBE_LINE) { calls.ask(YouSheet.SUBSCRIBE) }
}

@Composable
private fun More(state: YouState, calls: YouCalls) {
    val store = calls.store
    YouSection(YouTexts.DUE_STYLE, top = 4.dp)
    SlidingTabs(YouTexts.dueStyles, if (state.settings.countdown) 1 else 0, { store.countdown(it == 1) }, Modifier.padding(top = 10.dp))
    YouSection(YouTexts.MOTION)
    ChoiceTabs(MotionChoice.entries, state.settings.motion, onChoose = store::motion)
    YouWords(YouTexts.MOTION_HINT, Modifier.padding(top = 10.dp, bottom = 8.dp))
    SwitchLine(YouTexts.APP_SOUNDS, YouTexts.APP_SOUNDS_LINE, state.settings.appSounds, onChange = store::appSounds)
    YouSection(YouTexts.SAVED)
    StatusCard(state.savedLine, "", if (state.hasSaved) YouTexts.ERASE else "", ember = false, Modifier.padding(top = 10.dp)) { calls.ask(YouSheet.ERASE_SAVED) }
}

@Composable
private fun AccountPage(account: Account, state: YouState, calls: YouCalls) {
    val row = state.row(account)
    val settings = state.settings
    val connected = row.status != AccountStatus.NOT_CONNECTED
    StatusCard(row.head, row.headLine, row.headButton, ember = row.status != AccountStatus.CONNECTED) { calls.press(row) }
    if (connected) {
        AutoLines(account, calls)
        when (account) {
            Account.SIKOLA -> SwitchLine(YouTexts.WATCH, YouTexts.WATCH_ACCOUNT_LINE, settings.watch, onChange = calls.store::watch)
            Account.NEOSIA -> {
                // Read with its own sign-in, its pages need not be opened any more.
                if (!calls.model.auto.state.collectAsState().value.row(account).isAllowed) SwitchLine(YouTexts.NEOSIA_AUTO, YouTexts.NEOSIA_AUTO_LINE, settings.neosiaAuto) { if (it) calls.ask(YouSheet.NEOSIA_AUTO) else calls.store.neosiaAuto(false) }
                YouSection(YouTexts.FOR_STUDY, top = 16.dp)
                ValueRow(YouTexts.TARGET, YouTexts.credits(settings.creditsAll)) { calls.ask(YouSheet.TARGET) }
                ValueRow(YouTexts.LOAD, YouTexts.load(settings.mkpkLoad)) { calls.ask(YouSheet.LOAD) }
            }
            Account.SIPAKAMASE -> SwitchLine(YouTexts.MKPK_REMINDERS, YouTexts.MKPK_REMINDERS_LINE, settings.mkpkReminders, onChange = calls.store::mkpkReminders)
        }
    }
    YouSection(YouTexts.WHAT_IS_READ, top = if (connected) 16.dp else 26.dp)
    YouWords(YouTexts.whatIsRead(account), Modifier.padding(top = 8.dp))
    if (connected) {
        RedLine(YouTexts.disconnect(account)) {
            calls.ask(
                when (account) {
                    Account.SIKOLA -> YouSheet.LEAVE
                    Account.NEOSIA -> YouSheet.DROP_NEOSIA
                    Account.SIPAKAMASE -> YouSheet.DROP_SIPAKAMASE
                },
            )
        }
    }
}

@Composable
private fun About(calls: YouCalls) {
    val context = LocalContext.current
    val notices by calls.model.notices.state.collectAsState()
    val press = rememberNoticePress(calls.model, calls.wide)
    val newer = notices.newer
    StatusCard(newer?.title ?: YouTexts.VERSION_LINE, newer?.line ?: YouTexts.NEWEST, newer?.button?.label.orEmpty(), ember = true) { newer?.button?.let(press) }
    YouSection(YouTexts.WHAT_IS, top = 22.dp)
    YouWords(YouTexts.WHAT_IS_TEXT, Modifier.padding(top = 8.dp))
    YouSection(YouTexts.MORE_ABOUT)
    ValueRow(YouTexts.WHATS_NEW, "") { calls.ask(YouSheet.WHATS_NEW) }
    ValueRow(YouTexts.POLICY, "") { calls.open(YouPage.PRIVACY) }
    ValueRow(YouTexts.SOURCE, "") { context.openInBrowser(YouTexts.LINK_SOURCE) }
    ValueRow(YouTexts.TREAT, "") { context.openInBrowser(YouTexts.LINK_TREAT) }
    ValueRow(YouTexts.MAKER, YouTexts.MAKER_NAME) { context.openInBrowser(YouTexts.LINK_MAKER) }
}

@Composable
fun Privacy() {
    Points(YouTexts.privacyPoints, Modifier.padding(top = 4.dp))
    YouTexts.privacyParts.forEach { (title, text) ->
        YouSection(title)
        YouWords(text, Modifier.padding(top = 8.dp))
    }
}
