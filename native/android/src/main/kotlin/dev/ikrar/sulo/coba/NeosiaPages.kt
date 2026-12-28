package dev.ikrar.sulo.coba

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup.LayoutParams
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.live.NeosiaStop
import dev.ikrar.sulo.shared.live.NeosiaWeb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long NEOSIA gets to store its own sign-in before another of its pages is opened. */
private const val SETTLE_MS = 1_500L

/** After this a page is left: the survey, for one, keeps the grades closed. */
private const val PAGE_MS = 15_000L

/**
 * NEOSIA's own sign-in page, and after it the few pages Sulo reads, one after the other. Nothing is added to the sign-in
 * page: the script that passes on what the others were told comes after it, and goes before it is ever shown again.
 */
@Composable
fun NeosiaPages(neosia: NeosiaWeb, model: TrialModel) {
    val scope = rememberCoroutineScope()
    val visit = remember { NeosiaVisit(neosia, scope) {
        model.entry.signedIn(name = "", sameStudent = true)
        model.offerAuto()
    } }
    fun close() {
        // Signed in already: what was read stays, and the rest comes another time.
        if (visit.isReading) visit.finish() else model.entry.closeSignIn()
    }
    BackHandler { visit.web?.takeIf { it.canGoBack() && !visit.failed && !visit.isReading }?.goBack() ?: close() }
    Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colors.page).safeDrawingPadding().imePadding()) {
        AddressBar(visit.address, visit.isEncrypted, ::close)
        Box(Modifier.weight(1f)) {
            AndroidView(
                factory = { context ->
                    @SuppressLint("SetJavaScriptEnabled")
                    WebView(context).apply {
                        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                        // NEOSIA is an app of its own scripts, and keeps its sign-in in the page's storage.
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = visit.Watcher()
                        visit.web = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = {
                    visit.stop()
                    // What NEOSIA answered its page is not kept beside what Sulo keeps of it.
                    it.clearCache(true)
                    it.destroy()
                    neosia.left()
                },
            )
            if (visit.failed || visit.loading || visit.isReading) {
                PageCover(visit.failed, if (visit.isReading) EntryTexts.READING_NEOSIA else "", visit::again)
            }
        }
    }
    LaunchedEffect(visit) {
        neosia.begin()
        visit.web?.loadUrl(neosia.login)
        visit.listen()
    }
}

/** One time through NEOSIA's pages. Main thread only. */
private class NeosiaVisit(private val neosia: NeosiaWeb, private val scope: CoroutineScope, private val onDone: () -> Unit) {
    var web: WebView? = null
    var loading by mutableStateOf(true)

    /** Where the page really is. */
    var address by mutableStateOf(EntryTexts.address(Account.NEOSIA))
        private set
    var isEncrypted by mutableStateOf(neosia.origin.startsWith("https:"))
        private set
    var failed by mutableStateOf(false)
        private set
    var isReading by mutableStateOf(false)
        private set

    private var isDone = false
    private var reading: Job? = null
    private var script: ScriptHandler? = null
    private var isListening = false
    private val messages = Channel<String>(Channel.UNLIMITED)
    private var stop: NeosiaStop? = null
    private var stopIsDone = Channel<Unit>(Channel.CONFLATED)

    /** Also what a page says after the next one was opened. */
    suspend fun listen() {
        for (message in messages) if (stop?.let { neosia.told(it, message) } == true) stopIsDone.trySend(Unit)
    }

    fun again() {
        failed = false
        loading = true
        web?.loadUrl(neosia.login)
    }

    /** Leaves with what was read so far. */
    fun finish() {
        if (isDone) return
        isDone = true
        reading?.cancel()
        detach()
        onDone()
    }

    fun stop() {
        reading?.cancel()
        detach()
        web = null
    }

    private fun signedIn() {
        if (isReading || isDone) return
        isReading = true
        reading = scope.launch {
            delay(SETTLE_MS)
            neosia.signedIn()
            attach()
            val opened = mutableListOf<NeosiaStop>()
            while (canRead) {
                val next = neosia.next(opened) ?: break
                opened += next
                stop = next
                stopIsDone.tryReceive()
                web?.loadUrl(next.address)
                withTimeoutOrNull(PAGE_MS) { stopIsDone.receive() }
            }
            neosia.show()
            finish()
        }
    }

    private val canRead: Boolean get() = script != null && isListening

    /** NEOSIA asks again who this is. From here on nothing of Sulo is in the page. */
    private fun wantsSignIn() {
        reading?.cancel()
        detach()
        if (!isReading) return
        isReading = false
        scope.launch { neosia.wantsSignIn() }
    }

    private fun attach() {
        val web = web ?: return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        val origins = setOf(neosia.origin)
        WebViewCompat.addWebMessageListener(web, NeosiaWeb.PORT, origins) { view, message, from, isMainFrame, _ ->
            val words = message.data
            if (words != null && neosia.accepts(from.toString(), isMainFrame, view.url, words)) messages.trySend(words)
        }
        isListening = true
        script = WebViewCompat.addDocumentStartJavaScript(web, neosia.script, origins)
    }

    private fun detach() {
        script?.remove()
        script = null
        val web = web ?: return
        if (isListening) WebViewCompat.removeWebMessageListener(web, NeosiaWeb.PORT)
        isListening = false
    }

    private fun at(url: String?) {
        if (!neosia.isHere(url)) return
        if (neosia.isLogin(url)) {
            if (script != null || isReading) wantsSignIn()
        } else {
            signedIn()
        }
    }

    inner class Watcher : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            // Before the sign-in page is loaded, not after.
            if (request.isForMainFrame && neosia.isLogin(url)) at(url)
            return !neosia.isHere(url)
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            loading = true
            url?.let(Uri::parse)?.let {
                address = it.host ?: address
                isEncrypted = it.scheme == "https"
            }
            at(url)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            loading = false
        }

        /** NEOSIA goes from page to page without loading a new one. */
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) = at(url)

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (request.isForMainFrame && !isReading) failed = true
        }
    }
}
