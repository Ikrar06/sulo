package dev.ikrar.sulo.coba

import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.ikrar.sulo.shared.EntryMotion
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.LockShows
import dev.ikrar.sulo.shared.LockStore
import dev.ikrar.sulo.shared.LockWay
import dev.ikrar.sulo.shared.YouTexts

/** Tells the lock when Sulo is out of sight and back, and keeps its picture out of the phone's list of apps. */
@Composable
fun WatchesLock(lock: LockStore, on: Boolean) {
    LifecycleStartEffect(lock) {
        lock.back()
        onStopOrDispose { lock.away() }
    }
    val activity = LocalActivity.current
    DisposableEffect(on) {
        if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(!on)
        onDispose {}
    }
    // Before Android 13 only a secure window is left out of that list, and a secure one allows no screenshot either: so only while leaving.
    if (Build.VERSION.SDK_INT < 33 && on) {
        LifecycleResumeEffect(activity) {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onPauseOrDispose { activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
    }
}

/** True for as long as the lock covers Sulo. */
val LocalLocked = compositionLocalOf { false }

/**
 * Belongs in every sheet, dialog and menu. Each of them is a window of its own, in front of the one the lock is drawn in.
 * Hidden and not closed, so what was typed there is still there afterwards.
 */
@Composable
fun HidesWithLock() {
    val view = LocalView.current
    val locked = LocalLocked.current
    DisposableEffect(view, locked) {
        view.rootView.visibility = if (locked) View.INVISIBLE else View.VISIBLE
        onDispose {}
    }
}

/** Over everything until the phone has said yes. [asks]: the opening is over, so its question may come. */
@Composable
fun LockScreen(lock: LockStore, wide: Boolean, asks: Boolean, onLeave: () -> Unit) {
    val state by lock.state.collectAsState()
    if (state.shows == LockShows.OPEN) return
    val phone = LocalPhoneLock.current
    val activity = LocalActivity.current
    LaunchedEffect(state.asks, state.shows == LockShows.LOCKED, asks) {
        if (asks && state.shows == LockShows.LOCKED) phone?.ask(EntryTexts.LOCKED) { right -> lock.answered(right, phone.there) }
    }
    BackHandler { activity?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colorResource(R.color.opening))) {
        Sky(if (wide) SkyShape.WIDE else SkyShape.FULL, Modifier.fillMaxSize())
        // Only passing by: nothing to read, nothing to press.
        if (state.shows == LockShows.COVERED) return@Box
        val now = rememberPageClock(running = asks, lives = false)
        val gone = state.shows == LockShows.NO_LOCK
        SkyPage(
            wide,
            picture = { LockArt(now, Modifier.padding(top = if (wide) 0.dp else 116.dp)) },
            title = {
                if (gone) SkyTitle(EntryTexts.lockGone(thisPhone()), EntryTexts.lockGoneLine(thisPhone()))
                else SkyTitle(EntryTexts.LOCKED, EntryTexts.openWith(LockWay.ANDROID, thisPhone()))
            },
            buttons = {
                EmberButton(if (gone) EntryTexts.OPEN_SETTINGS else YouTexts.OPEN, Modifier.fillMaxWidth()) { if (gone) phone?.openSettings() else lock.ask() }
                if (gone) PlainButton(YouTexts.LEAVE_AND_ERASE, Modifier.padding(top = 6.dp), onClick = onLeave)
            },
        ) { Spacer(Modifier) }
    }
}

/** Once, right after NEOSIA was connected: from now on there are grades here. */
@Composable
fun LockOffer(wide: Boolean, onTurnOn: () -> Unit, onClose: () -> Unit) = SuloSheet(EntryTexts.OFFER, wide, onClose) { leave ->
    YouWords(EntryTexts.offerLine(thisPhone()))
    EmberButton(EntryTexts.OFFER_ON, Modifier.padding(top = 20.dp).fillMaxWidth()) { leave(onTurnOn) }
    PlainButton(EntryTexts.LATER, Modifier.padding(top = 6.dp)) { leave {} }
}
