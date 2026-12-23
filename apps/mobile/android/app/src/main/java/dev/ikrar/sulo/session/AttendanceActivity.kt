package dev.ikrar.sulo.session

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowInsets
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import dev.ikrar.sulo.BuildConfig
import dev.ikrar.sulo.R
import dev.ikrar.sulo.ui.Palette
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * "Pindai presensi" (1.2.0): the lecturer's QR code is read from the live
 * camera, and SIKOLA's own attendance page is opened here with the session
 * Sulo already holds, so the student does not sign in again while a rotating
 * code runs out.
 *
 * What Sulo does and does not do here:
 * - Only the live camera is read: no picture from the gallery, no pasted or
 *   received link. The camera runs only while this screen scans.
 * - Only SIKOLA's attendance link is accepted ([AttendanceLink]); the address
 *   is rebuilt from its checked parts. Anything else: one calm line, and the
 *   camera keeps looking.
 * - The page is SIKOLA's own, in a plain WebView: no evaluateJavascript, no
 *   addJavascriptInterface, no script or style of any kind added. Sulo never
 *   chooses a status and never presses anything; when the page records at
 *   once, it is SIKOLA recording on the student's scan. Sulo does not read
 *   the page: it only watches where it goes ([AttendanceVisit]).
 * - The scanned code goes from the camera straight to the page. It never
 *   reaches JavaScript, storage, an Intent or a log.
 * - The session cookie is put into the WebView's cookie store natively and
 *   taken back afterwards (a cookie SIKOLA replaced during the visit goes to
 *   the vault). [SikolaLock] is held while the screen is open, so no sync or
 *   background check runs beside the page.
 *
 * With EXTRA_CMID the camera is skipped and the attendance page of that
 * activity opens ("Masukkan kode": the student types the code on SIKOLA's
 * own form).
 */
class AttendanceActivity : ComponentActivity() {
    private lateinit var c: Palette
    private lateinit var root: LinearLayout
    private lateinit var hostText: TextView
    private lateinit var body: FrameLayout
    private var preview: PreviewView? = null
    private var hint: TextView? = null
    private var zoomPill: TextView? = null
    private var webView: WebView? = null
    private var camera: Camera? = null
    private var provider: ProcessCameraProvider? = null
    private val analysis = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)

    /** Set once a link was accepted or the screen is closing: later frames are ignored. */
    @Volatile private var settled = false
    private var torchOn = false
    private var landed: String? = null
    private var loginSeen = false
    private var pageShown = false
    private var lastRefusalAt = 0L

    // The lock and the session, taken on their own thread when the screen opens and given back when it closes.
    private val release = CountDownLatch(1)
    private val ready = CountDownLatch(1)
    @Volatile private var cookie: String? = null
    @Volatile private var lockHeld = false
    @Volatile private var keepCookie = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.sulo_slide_up, R.anim.sulo_stay)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.sulo_stay, R.anim.sulo_slide_down)
        }
        AttendanceResult.clear()
        c = Palette.of(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(c.screen) }
        root.addView(bar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
        root.addView(View(this).apply { setBackgroundColor(c.line) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        body = FrameLayout(this)
        root.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = if (Build.VERSION.SDK_INT >= 30) insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()) else null
            @Suppress("DEPRECATION")
            v.setPadding(0, bars?.top ?: insets.systemWindowInsetTop, 0, bars?.bottom ?: insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
        c.applyTo(this, root)
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { close() }
        holdSession()

        val byHand = AttendanceVisit.viewUrl(intent.getStringExtra(EXTRA_CMID))
        when {
            intent.hasExtra(EXTRA_CMID) -> if (byHand != null) openPage(byHand) else finishWith(STATUS_CANCELLED)
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> startScanner()
            else -> requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        }
    }

    /**
     * One thread holds [SikolaLock] for the whole visit and reads the session
     * from the vault; at the end it hands a replaced cookie back, then lets go.
     */
    private fun holdSession() {
        Thread({
            val held = SikolaLock.hold(applicationContext, LOCK_WAIT_MS) {
                lockHeld = true
                val vault = SessionVault.of(applicationContext)
                cookie = vault.load()?.moodleSession
                ready.countDown()
                release.await(MAX_VISIT_MS, TimeUnit.MILLISECONDS)
                if (keepCookie) takeCookieBack(vault)
                true
            }
            if (held == null) ready.countDown()
            lockHeld = false
        }, "sulo-attendance").start()
    }

    /**
     * After a visit that ended on a signed-in SIKOLA page: a session cookie
     * SIKOLA replaced meanwhile becomes the vault's, through the same
     * candidate path the client uses. Anything else leaves the vault alone.
     */
    private fun takeCookieBack(vault: SessionVault) {
        val sent = cookie ?: return
        val now = runCatching {
            CookieManager.getInstance().flush()
            SikolaText.cookieValue(CookieManager.getInstance().getCookie(Sikola.ORIGIN), Sikola.SESSION_COOKIE)
        }.getOrNull() ?: return
        if (now == sent) return
        vault.saveCandidate(now)
        vault.promoteCandidate()
    }

    // ---------- Scanner ----------

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startScanner() else finishWith(STATUS_NO_CAMERA)
    }

    private fun startScanner() {
        hostText.text = word(EXTRA_SCAN_TITLE, "Scan attendance")
        val view = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        preview = view
        body.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // The frame: a plain rounded outline, where the code should sit.
        val side = (resources.displayMetrics.widthPixels * 0.68f).toInt()
        body.addView(View(this).apply {
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setStroke(dp(3), Color.WHITE); setColor(Color.TRANSPARENT) }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
        hint = pill(word(EXTRA_HINT, "Point the camera at the attendance QR code")).also {
            body.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = dp(96); leftMargin = dp(24); rightMargin = dp(24) })
        }
        val torch = pill(word(EXTRA_TORCH_ON, "Turn on the light")).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener {
                val cam = camera ?: return@setOnClickListener
                if (!cam.cameraInfo.hasFlashUnit()) return@setOnClickListener
                torchOn = !torchOn
                cam.cameraControl.enableTorch(torchOn)
                text = if (torchOn) word(EXTRA_TORCH_OFF, "Turn off the light") else word(EXTRA_TORCH_ON, "Turn on the light")
            }
        }
        body.addView(torch, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = dp(32) })
        // A code far away (the back of a lecture hall): the pill steps the zoom, a pinch sets anything between.
        val zoom = pill(zoomTitle(1f)).apply {
            isClickable = true
            isFocusable = true
            contentDescription = "Zoom"
            setOnClickListener {
                val now = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: return@setOnClickListener
                setZoom(ZOOM_STEPS.firstOrNull { it > now + 0.05f && it <= maxZoom() + 0.01f } ?: 1f)
            }
        }
        zoomPill = zoom
        body.addView(zoom, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = dp(160) })
        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val now = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: return true
                setZoom(now * detector.scaleFactor)
                return true
            }
        })
        view.setOnTouchListener { v, event ->
            pinch.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
            true
        }

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener finishWith(STATUS_NO_CAMERA)
            provider = p
            val shown = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            frames.setAnalyzer(analysis) { image -> image.use { read(it) } }
            runCatching {
                p.unbindAll()
                camera = p.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, shown, frames)
                if (camera?.cameraInfo?.hasFlashUnit() != true) torch.visibility = View.GONE
                if (maxZoom() < 2f) zoom.visibility = View.GONE
            }.onFailure { finishWith(STATUS_NO_CAMERA) }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun zoomTitle(ratio: Float): String {
        val rounded = Math.round(ratio * 10f) / 10f
        return if (rounded == Math.round(rounded).toFloat()) "${rounded.toInt()}×" else "$rounded×"
    }

    /** As far as the pill and a pinch go on this camera. */
    private fun maxZoom(): Float = minOf(camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f, ZOOM_STEPS.last())

    private fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val to = ratio.coerceIn(1f, maxZoom())
        cam.cameraControl.setZoomRatio(to)
        zoomPill?.text = zoomTitle(to)
    }

    /** One camera frame: its brightness plane, read for a QR code on the phone itself. */
    private fun read(image: ImageProxy) {
        if (settled) return
        val text = runCatching {
            val plane = image.planes[0]
            val w = image.width
            val h = image.height
            val data = ByteArray(w * h)
            val buffer = plane.buffer
            val stride = plane.rowStride
            for (row in 0 until h) {
                buffer.position(row * stride)
                buffer.get(data, row * w, w)
            }
            val source = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
            runCatching { reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text }
                .recoverCatching { reader.reset(); reader.decode(BinaryBitmap(HybridBinarizer(source.invert())), hints).text }
                .getOrNull()
        }.getOrNull().also { reader.reset() } ?: return
        val url = AttendanceLink.urlFor(text)
        main.post { if (url != null) accept(url) else refuse() }
    }

    private fun refuse() {
        if (settled) return
        val now = System.currentTimeMillis()
        if (now - lastRefusalAt < REFUSAL_SHOWN_MS) return
        lastRefusalAt = now
        hint?.text = word(EXTRA_NOT_SIKOLA, "This is not a SIKOLA attendance code")
        main.postDelayed({ if (!settled) hint?.text = word(EXTRA_HINT, "Point the camera at the attendance QR code") }, REFUSAL_SHOWN_MS)
    }

    private fun accept(url: String) {
        if (settled) return
        settled = true
        root.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        stopCamera()
        if (intent.getBooleanExtra(EXTRA_DIRECT, false)) openDirect(url) else openPage(url)
    }

    /**
     * "Presensi langsung" (owner decision, 9 Dec 2026; only while the config
     * opens write.attendance): the scanned code goes to SIKOLA as one request
     * from here, with the session cookie, and only the answer's status and
     * address are read ([AttendanceVisit.direct]). A redirect to the
     * activity's page closes the screen; anything else (SIKOLA asks for a
     * status, an error) opens SIKOLA's own page as before. The code never
     * leaves this screen.
     */
    private fun openDirect(url: String) {
        settled = true
        pageShown = true
        hostText.text = Sikola.HOST
        val status = TextView(this).apply {
            text = word(EXTRA_OPENING, "Opening SIKOLA")
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
        }
        body.addView(status, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        Thread({
            val ok = ready.await(LOCK_WAIT_MS, TimeUnit.MILLISECONDS) && lockHeld
            val session = cookie
            if (!ok || session == null) {
                main.post { if (!isFinishing && !isDestroyed) finishWith(if (!ok) STATUS_BUSY else STATUS_LOGIN) }
                return@Thread
            }
            val vault = SessionVault.of(applicationContext)
            val keeper = CookieKeeper(SikolaSession(session, null), vault, null, null)
            val outcome = runCatching {
                val reply = SikolaHttp("Sulo/${BuildConfig.VERSION_NAME} (Android)", strict = BuildConfig.DEBUG).get(url, session, keeper)
                AttendanceVisit.direct(reply.status, reply.location)
            }.getOrNull()
            // A replaced cookie becomes the vault's when SIKOLA still knew the student; dropped when it sent them to sign in.
            keeper.settle(outcome != null && outcome !is AttendanceVisit.Direct.Login)
            val current = keeper.session.moodleSession
            cookie = current
            main.post {
                if (isFinishing || isDestroyed) return@post
                when (outcome) {
                    is AttendanceVisit.Direct.Landed -> { landed = outcome.cmid; finishWith(STATUS_VISITED) }
                    AttendanceVisit.Direct.Login -> { loginSeen = true; finishWith(STATUS_LOGIN) }
                    // SIKOLA's page, or no answer at all: the page screen as before (it shows "no connection" itself).
                    else -> load(url, current, status)
                }
            }
        }, "sulo-attendance-direct").start()
    }

    private fun stopCamera() {
        runCatching { camera?.cameraControl?.enableTorch(false) }
        runCatching { provider?.unbindAll() }
        camera = null
        body.removeAllViews()
        preview = null
        hint = null
        zoomPill = null
    }

    // ---------- SIKOLA's page ----------

    @SuppressLint("SetJavaScriptEnabled")
    private fun openPage(url: String) {
        settled = true
        pageShown = true
        hostText.text = Sikola.HOST
        val status = TextView(this).apply {
            text = word(EXTRA_OPENING, "Opening SIKOLA")
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            gravity = Gravity.CENTER
        }
        body.addView(status, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // The session is being read on the lock's thread; a rotating code leaves no time to spare, so the page
        // loads the moment it is there.
        Thread({
            val ok = ready.await(LOCK_WAIT_MS, TimeUnit.MILLISECONDS) && lockHeld
            val session = cookie
            main.post {
                if (isFinishing || isDestroyed) return@post
                if (!ok) return@post finishWith(STATUS_BUSY)
                if (session == null) return@post finishWith(STATUS_LOGIN)
                load(url, session, status)
            }
        }, "sulo-attendance-open").start()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun load(url: String, session: String, status: TextView) {
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        // Natively, into the WebView's own store: the page's scripts cannot read an HttpOnly cookie.
        cookies.setCookie(Sikola.ORIGIN, "${Sikola.SESSION_COOKIE}=$session; Path=/; Secure; HttpOnly")
        val view = WebView(this)
        webView = view
        // SIKOLA's own scripts may run (its form needs them); Sulo adds none.
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.webViewClient = object : WebViewClient() {
            // Only the attendance pages stay in this screen. The login page means the session ended: closed, not followed.
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val to = request.url.toString()
                if (AttendanceVisit.isLogin(to)) {
                    loginSeen = true
                    main.post { finishWith(STATUS_LOGIN) }
                    return true
                }
                return !AttendanceVisit.mayOpen(to)
            }

            override fun onPageStarted(v: WebView, started: String?, favicon: android.graphics.Bitmap?) {
                if (AttendanceVisit.isLogin(started)) {
                    loginSeen = true
                    v.stopLoading()
                    main.post { finishWith(STATUS_LOGIN) }
                }
            }

            override fun onPageFinished(v: WebView, finished: String?) {
                status.visibility = View.GONE
                AttendanceVisit.landedOn(finished)?.let { landed = it }
            }

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    status.text = word(EXTRA_OFFLINE, "No connection.")
                    status.visibility = View.VISIBLE
                    v.visibility = View.GONE
                }
            }
        }
        body.addView(view, 0, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        view.loadUrl(url)
    }

    // ---------- Shared ----------

    private fun bar(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(c.card)
        setPadding(dp(16), 0, dp(4), 0)
        addView(ImageView(context).apply { setImageResource(R.drawable.sulo_ic_lock); setColorFilter(c.muted); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(dp(16), dp(16)))
        hostText = TextView(context).apply {
            setTextColor(c.text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
        }
        addView(hostText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageButton(context).apply {
            setImageResource(R.drawable.sulo_ic_close)
            setColorFilter(c.text)
            background = null
            contentDescription = word(EXTRA_CLOSE, "Close")
            setOnClickListener { close() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
    }

    /** A dark pill of text over the camera picture (white on near black, readable on any scene). */
    private fun pill(words: String): TextView = TextView(this).apply {
        text = words
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setPadding(dp(20), dp(10), dp(20), dp(10))
        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(204, 17, 17, 20)) }
    }

    private fun word(key: String, fallback: String): String = intent.getStringExtra(key) ?: fallback

    /** Closed by the student: after a page, the app is told where it ended (never what the page said). */
    private fun close() = finishWith(if (pageShown) STATUS_VISITED else STATUS_CANCELLED)

    private fun finishWith(status: String) {
        if (isFinishing) return
        settled = true
        // A cookie comes back to the vault only from a visit that stayed signed in.
        keepCookie = status == STATUS_VISITED && !loginSeen
        AttendanceResult.set(status, if (status == STATUS_VISITED) landed else null)
        setResult(RESULT_OK)
        finish()
    }

    @Deprecated("Superseded by the dispatcher above where the system uses it")
    override fun onBackPressed() = close()

    override fun onPause() {
        runCatching { CookieManager.getInstance().flush() }
        super.onPause()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 34) overridePendingTransition(R.anim.sulo_stay, R.anim.sulo_slide_down)
    }

    override fun onDestroy() {
        settled = true
        main.removeCallbacksAndMessages(null)
        runCatching { provider?.unbindAll() }
        analysis.shutdown()
        webView?.let { it.stopLoading(); it.destroy() }
        webView = null
        // The lock's thread takes a replaced cookie back, then lets go.
        release.countDown()
        cookie = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_CMID = "sulo.cmid"
        const val EXTRA_CLOSE = "sulo.close"
        const val EXTRA_OFFLINE = "sulo.offline"
        const val EXTRA_SCAN_TITLE = "sulo.scanTitle"
        const val EXTRA_HINT = "sulo.hint"
        const val EXTRA_NOT_SIKOLA = "sulo.notSikola"
        const val EXTRA_TORCH_ON = "sulo.torchOn"
        const val EXTRA_TORCH_OFF = "sulo.torchOff"
        const val EXTRA_OPENING = "sulo.opening"
        /** Set by the app only while the config opens write.attendance: a scanned code goes straight to SIKOLA. */
        const val EXTRA_DIRECT = "sulo.direct"
        const val STATUS_VISITED = "visited"
        const val STATUS_CANCELLED = "cancelled"
        const val STATUS_NO_CAMERA = "no_camera"
        const val STATUS_LOGIN = "login_required"
        const val STATUS_BUSY = "busy"
        private const val REQUEST_CAMERA = 41
        private const val REFUSAL_SHOWN_MS = 2_000L
        /** The zoom steps the pill walks through; a pinch reaches anything between, up to the last. */
        private val ZOOM_STEPS = listOf(1f, 2f, 3f, 5f)
        /** A sync in flight ends within seconds; a rotating code does not wait longer than this anyway. */
        private const val LOCK_WAIT_MS = 10_000L
        /** The lock is never kept longer than this, whatever the screen does. */
        private const val MAX_VISIT_MS = 5 * 60_000L
    }
}

/** Hand-over from the attendance screen to the plugin inside this process: how it ended and on which activity, nothing of the page or the code. */
internal object AttendanceResult {
    @Volatile private var status: String? = null
    @Volatile private var cmid: String? = null

    fun set(s: String, activity: String?) {
        status = s
        cmid = activity
    }

    fun clear() {
        status = null
        cmid = null
    }

    fun take(): Pair<String, String?> = (status ?: AttendanceActivity.STATUS_CANCELLED) to cmid.also { clear() }
}
