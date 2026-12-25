package dev.ikrar.sulo.coba

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.WelcomeAct
import dev.ikrar.sulo.shared.WelcomeLook
import dev.ikrar.sulo.shared.WelcomeMotion
import dev.ikrar.sulo.shared.WelcomeState
import dev.ikrar.sulo.shared.WelcomeTexts

private const val LEAVE_MS = 260

/** Puts the screen away and goes where its button says. */
private fun TrialModel.leaveWelcome(act: WelcomeAct?, wide: Boolean) {
    welcome.leave()
    when (act) {
        WelcomeAct.NEWS -> openNews()
        WelcomeAct.TASKS -> if (wide) showTab(Tab.TASKS) else switchTo(Tab.TASKS)
        WelcomeAct.SIGN_IN -> entry.openSignIn(Account.SIKOLA)
        WelcomeAct.START, null -> Unit
    }
}

/** "Selamat datang kembali", over Sulo and under the lock. [seen]: nothing covers it, so Sulo may wake. */
@Composable
fun WelcomeLayer(model: TrialModel, state: WelcomeState?, wide: Boolean, seen: Boolean) {
    // Kept for as long as the page fades away.
    val last = remember { arrayOfNulls<WelcomeState>(1) }.also { if (state != null) it[0] = state }
    AnimatedVisibility(state != null, enter = EnterTransition.None, exit = fadeOut(tween(LEAVE_MS))) {
        last[0]?.let { WelcomeScreen(it, wide, seen, model.welcome::seen) { act -> model.leaveWelcome(act, wide) } }
    }
}

@Composable
private fun WelcomeScreen(state: WelcomeState, wide: Boolean, seen: Boolean, onSeen: () -> Unit, onLeave: (WelcomeAct?) -> Unit) {
    val now = rememberPageClock(running = seen, lives = true)
    val haptics = LocalHapticFeedback.current
    val told = state.look != WelcomeLook.READING
    var toldAt by remember { mutableDoubleStateOf(Double.POSITIVE_INFINITY) }
    // It hops once, and not again because the phone was turned.
    var hopped by rememberSaveable { mutableStateOf(false) }
    val hops = remember { !hopped }
    // The Sulo of the opening goes first: never two of them.
    val here by animateFloatAsState(if (seen) 1f else 0f, tween(200), label = "here")
    LaunchedEffect(seen) { if (seen) onSeen() }
    LaunchedEffect(told) {
        if (!told) return@LaunchedEffect
        toldAt = now()
        if (hops && state.look == WelcomeLook.GLAD) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        hopped = true
    }
    BackHandler { onLeave(null) }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }) {
        Sky(if (wide) SkyShape.WIDE else SkyShape.FULL, Modifier.fillMaxSize())
        SkyPage(
            wide,
            picture = {
                Box(Modifier.padding(top = if (wide) 0.dp else 104.dp).graphicsLayer {
                    alpha = here
                    // Else the hop, which leaves its own room, is cut off.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }) {
                    LiveSulo(0.86f) { now().let { WelcomeMotion.mascot(it, if (toldAt.isInfinite()) -1.0 else it - toldAt, hops && state.look == WelcomeLook.GLAD) } }
                }
            },
            title = {
                SkyTitle(WelcomeTexts.TITLE, "")
                AnimatedContent(state, Modifier.padding(top = 6.dp).fillMaxWidth(), transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) }, contentKey = { it.line }, label = "found") { shown ->
                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                        for (line in listOf(shown.line, shown.late)) if (line.isNotEmpty()) Text(line, style = Type.courseLine, color = colors.text, textAlign = TextAlign.Center)
                    }
                }
            },
            buttons = {
                AnimatedContent(state.act, transitionSpec = { fadeIn(tween(220, 80)) togetherWith fadeOut(tween(120)) }, label = "way on") { act ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 55.dp), contentAlignment = Alignment.Center) {
                        if (act != null) EmberButton(act.label, Modifier.fillMaxWidth()) { onLeave(act) }
                        else CircularProgressIndicator(Modifier.size(26.dp).semantics { contentDescription = WelcomeTexts.READING }, color = colors.text, strokeWidth = 2.5.dp, trackColor = Color.Transparent)
                    }
                }
            },
        ) { Spacer(Modifier) }
        OnSky { Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 8.dp), contentAlignment = Alignment.TopEnd) { GlassButton(Icons.close, WelcomeTexts.CLOSE) { onLeave(null) } } }
    }
}
