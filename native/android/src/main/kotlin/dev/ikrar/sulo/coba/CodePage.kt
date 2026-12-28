package dev.ikrar.sulo.coba

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup.LayoutParams
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.live.OfficialPage
import kotlinx.coroutines.CompletableDeferred

/** One visit to SIKOLA's page for a typed code, from the tap to when it is closed. */
class CodeVisit {
    /** Null while Sulo makes sure of the session. */
    var url by mutableStateOf<String?>(null)
        private set
    var cookies: Map<String, String> = emptyMap()
        private set
    private val closed = CompletableDeferred<String?>()

    /** From then on no cookie goes into the web view any more. */
    var isClosed = false
        private set

    /** The cookies the page left behind; null when SIKOLA asked to sign in. */
    suspend fun show(url: String, cookies: Map<String, String>): String? {
        if (!isClosed) {
            this.cookies = cookies
            this.url = url
        }
        return closed.await()
    }

    /** However the visit ends, given up on by the core included. Only the first call counts. */
    fun close(isStillIn: Boolean) {
        if (isClosed) return
        isClosed = true
        val now = url?.let { shown ->
            CookieManager.getInstance().getCookie(shown).orEmpty().also { forgetWebCookies() }
        }
        cookies = emptyMap()
        closed.complete(if (isStillIn) now.orEmpty() else null)
    }
}

/** The web view forgets the session, which is kept encrypted elsewhere. */
fun forgetWebCookies() {
    CookieManager.getInstance().run {
        removeAllCookies(null)
        flush()
    }
}

/**
 * "Masukkan kode": SIKOLA's own attendance page. The student types and sends the code there; Sulo adds no script, reads
 * nothing on it, and only watches which address it is on.
 */
@Composable
fun CodePage(visit: CodeVisit, page: OfficialPage, onClose: (isStillIn: Boolean) -> Unit) {
    var web by remember(visit) { mutableStateOf<WebView?>(null) }
    var failed by remember(visit) { mutableStateOf(false) }
    var loading by remember(visit) { mutableStateOf(true) }
    val url = visit.url
    DarkStatusIcons()
    BackHandler { web?.takeIf { it.canGoBack() && !failed }?.goBack() ?: onClose(true) }
    Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colors.page).safeDrawingPadding().imePadding()) {
        AddressBar(EntryTexts.address(Account.SIKOLA), page.address.startsWith("https:")) { onClose(true) }
        Box(Modifier.weight(1f)) {
            if (url != null) {
                AndroidView(
                    factory = { context ->
                        @SuppressLint("SetJavaScriptEnabled")
                        WebView(context).apply {
                            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
                            // The page's own scripts, which it needs; Sulo adds none.
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webViewClient = CodeWatcher(page, onLoading = { loading = it }, onFailed = { failed = true }, onLogin = { onClose(false) })
                            val manager = CookieManager.getInstance()
                            val ending = "; Path=/; HttpOnly" + if (url.startsWith("https:")) "; Secure" else ""
                            manager.removeAllCookies {
                                // This answers later: the page may be gone by now, and with it the reason for the cookies.
                                if (visit.isClosed) return@removeAllCookies
                                visit.cookies.forEach { (name, value) -> manager.setCookie(url, "$name=$value$ending") }
                                loadUrl(url)
                            }
                            web = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = {
                        web = null
                        it.destroy()
                    },
                )
            }
            if (failed || loading) {
                PageCover(failed) {
                    failed = false
                    loading = true
                    url?.let { web?.loadUrl(it) }
                }
            }
        }
    }
}

/** The page is white whatever lies under it; the sky's own choice comes back when it closes. */
@Composable
private fun DarkStatusIcons() {
    val window = LocalActivity.current?.window ?: return
    val isDark = colors.dark
    DisposableEffect(window, isDark) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = !isDark
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

private class CodeWatcher(
    private val page: OfficialPage,
    private val onLoading: (Boolean) -> Unit,
    private val onFailed: () -> Unit,
    private val onLogin: () -> Unit,
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        if (page.isLogin(url)) onLogin()
        return !page.isAttendance(url)
    }

    /** Asked again here, because a form that is sent does not pass the question above. */
    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        if (url != null && page.isAttendance(url)) return onLoading(true)
        view.stopLoading()
        if (url != null && page.isLogin(url)) onLogin() else onFailed()
    }

    override fun onPageFinished(view: WebView, url: String?) = onLoading(false)

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) onFailed()
    }
}
