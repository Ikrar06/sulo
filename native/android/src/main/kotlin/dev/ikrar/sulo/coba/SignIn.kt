package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.EntryState
import dev.ikrar.sulo.shared.EntryStore
import dev.ikrar.sulo.shared.EntryTexts

private const val RISE_MS = 340

/** Everything about signing in that lies over the pages: what Sulo will read, the official page, and another student's account. */
@Composable
fun SignIn(model: TrialModel, state: EntryState, wide: Boolean) {
    val account = state.signIn
    // Of the two that are optional it is said first what is read. SIKOLA's own page comes at once, and so does
    // that of a site which is connected already.
    var agreed by rememberSaveable(account) { mutableStateOf(account == null || account == Account.SIKOLA || model.hasConnected(account)) }
    val last = remember { arrayOf(Account.SIKOLA) }.also { if (account != null) it[0] = account }
    val slide = tween<androidx.compose.ui.unit.IntOffset>(RISE_MS, easing = FastOutSlowInEasing)
    AnimatedVisibility(account != null && agreed, enter = slideInVertically(slide) { it }, exit = slideOutVertically(slide) { it }) {
        val page = model.officialPage(last[0])
        val neosia = model.neosiaWeb.takeIf { last[0] == Account.NEOSIA }
        when {
            neosia != null -> NeosiaPages(neosia, model)
            page != null -> OfficialPage(last[0], page, model)
            else -> SamplePage(last[0], again = state.open, model)
        }
    }
    if (account != null && !agreed) {
        key(account) { Consent(account, wide, onAgree = { agreed = true }) { if (!agreed) model.entry.closeSignIn() } }
    }
    if (state.other) OtherAccount(model, wide)
}

@Composable
private fun Consent(account: Account, wide: Boolean, onAgree: () -> Unit, onClose: () -> Unit) {
    var agrees by remember { mutableStateOf(false) }
    SuloSheet(account.title, wide, { if (!agrees) onClose() }) { leave ->
        YouWords(EntryTexts.consentLine(account), Modifier.padding(bottom = 16.dp))
        Points(EntryTexts.consentPoints(account, thisPhone()))
        EmberButton(EntryTexts.signInAt(account), Modifier.padding(top = 20.dp).fillMaxWidth()) {
            agrees = true
            leave(onAgree)
        }
        PlainButton(EntryTexts.LATER, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

/**
 * Where the official page will stand. The trial opens none: it only shows the frame around it, and never anything to
 * type into, so that nobody writes their password here.
 */
@Composable
private fun SamplePage(account: Account, again: Boolean, model: TrialModel) {
    val entry = model.entry
    BackHandler { entry.closeSignIn() }
    Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colors.page).safeDrawingPadding()) {
        AddressBar(EntryTexts.address(account)) { entry.closeSignIn() }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AccountTile(account)
            Text(EntryTexts.officialPage(account), Modifier.padding(top = 18.dp).semantics { heading() }, style = Type.emptyTitle, color = colors.text, textAlign = TextAlign.Center)
            Text(EntryTexts.SAMPLE_PAGE, Modifier.padding(top = 6.dp), style = Type.emptyHint, color = colors.muted, textAlign = TextAlign.Center)
            Column(Modifier.padding(top = 26.dp).widthIn(max = 346.dp)) {
                EmberButton(EntryTexts.SAMPLE_SIGN_IN, Modifier.fillMaxWidth()) { model.signedIn(account, sameStudent = true) }
                // Only who has data here already can find another's in its place.
                if (again && account == Account.SIKOLA) PlainButton(EntryTexts.SAMPLE_OTHER, Modifier.padding(top = 6.dp)) { model.signedIn(account, sameStudent = false) }
            }
        }
    }
}

@Composable
private fun OtherAccount(model: TrialModel, wide: Boolean) {
    var uses by remember { mutableStateOf(false) }
    SuloSheet(EntryTexts.OTHER, wide, { if (!uses) model.keepEarlier() }) { leave ->
        YouWords(EntryTexts.otherLine(thisPhone()))
        EraseButton(EntryTexts.USE_OTHER) {
            uses = true
            leave { model.useOther() }
        }
        PlainButton(EntryTexts.CANCEL, Modifier.padding(top = 6.dp)) { leave {} }
    }
}

/** Where the page below really is. No address can be typed here, and only an encrypted one gets the lock. */
@Composable
fun AddressBar(address: String, isEncrypted: Boolean = true, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.close, EntryTexts.CLOSE, colors.card, onClick = onClose)
        Row(
            Modifier.weight(1f).clip(CircleShape).background(colors.card).heightIn(min = 44.dp).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isEncrypted) Icon(Icons.lock, contentDescription = null, Modifier.size(17.dp), tint = colors.onTime)
            Text(address, style = Type.time, color = colors.text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
    }
}
