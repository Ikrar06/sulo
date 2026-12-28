package dev.ikrar.sulo.coba

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup.LayoutParams
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.live.OfficialPage

/**
 * SIKOLA's or SIPAKAMASE's own sign-in page. Sulo only watches which address it is on: nothing is added to the page, and
 * what is typed there stays between the student and the site.
 */
@Composable
fun OfficialPage(account: Account, page: OfficialPage, model: TrialModel) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var address by remember { mutableStateOf(EntryTexts.address(account)) }
    var isEncrypted by remember { mutableStateOf(page.address.startsWith("https:")) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    fun close() {
        if (!model.arriving) model.entry.closeSignIn()
    }
    BackHandler { web?.takeIf { it.canGoBack() && !failed && !model.arriving }?.goBack() ?: close() }
    Column(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }.background(colors.page).safeDrawingPadding().imePadding()) {
        AddressBar(address, isEncrypted, ::close)
        Box(Modifier.weight(1f)) {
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
                        webViewClient = Watcher(
                            page,
                            onAt = { at ->
                                address = at.host ?: address
                                isEncrypted = at.scheme == "https"
                            },
                            onLoading = { on -> loading = on },
                            onFailed = { failed = true },
                            onSignedIn = { cookies -> model.arrived(account, cookies) },
                        )
                        // Nobody is signed in here from the time before.
                        CookieManager.getInstance().removeAllCookies { loadUrl(page.address) }
                        web = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = {
                    web = null
                    it.destroy()
                    // Left halfway, it may hold a session nobody took over.
                    forgetWebCookies()
                },
            )
            // Over the page, so that its own error page or the one after signing in is not looked at.
            if (failed || loading || model.arriving) {
                PageCover(failed) {
                    failed = false
                    loading = true
                    web?.loadUrl(page.address)
                }
            }
        }
    }
}

/** While a page is on its way, or when it did not come. */
@Composable
fun PageCover(failed: Boolean, words: String = "", onAgain: () -> Unit) {
    Column(Modifier.fillMaxSize().background(colors.page).padding(22.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (failed) {
            Text(EntryTexts.NO_PAGE, style = Type.emptyHint, color = colors.muted, textAlign = TextAlign.Center)
            PlainButton(EntryTexts.AGAIN, Modifier.padding(top = 10.dp), onClick = onAgain)
        } else {
            CircularProgressIndicator(color = colors.text, strokeWidth = 2.5.dp)
            if (words.isNotEmpty()) Text(words, Modifier.padding(top = 18.dp), style = Type.emptyHint, color = colors.muted, textAlign = TextAlign.Center)
        }
    }
}

private class Watcher(
    private val page: OfficialPage,
    private val onAt: (Uri) -> Unit,
    private val onLoading: (Boolean) -> Unit,
    private val onFailed: () -> Unit,
    private val onSignedIn: (String) -> Unit,
) : WebViewClient() {
    private var isDone = false

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = !page.isHere(request.url.toString())

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        url?.let(Uri::parse)?.let(onAt)
        if (!isDone && page.isSignedIn(url)) take(view) else onLoading(true)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        if (!isDone) onLoading(false)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame && !isDone) onFailed()
    }

    /**
     * Before that page is loaded: Sulo's own first request must come first (token/Arrival.kt), and the site must not see two
     * at once. The web view then forgets the session, which from here on is kept encrypted.
     */
    private fun take(view: WebView) {
        val cookies = CookieManager.getInstance().getCookie(page.address) ?: return
        isDone = true
        onLoading(true)
        view.stopLoading()
        forgetWebCookies()
        onSignedIn(cookies)
    }
}
