package dev.ikrar.sulo.shared.live

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.webkit.CookieManager
import android.webkit.WebStorage
import dev.ikrar.sulo.core.device.FileStore
import dev.ikrar.sulo.core.device.FolderShelf
import dev.ikrar.sulo.core.device.PracticeAddresses
import dev.ikrar.sulo.core.device.SealedCookies
import dev.ikrar.sulo.core.device.SealedFiles
import dev.ikrar.sulo.core.device.SealedStore
import dev.ikrar.sulo.core.device.SealedVault
import dev.ikrar.sulo.core.device.SiteCookies
import dev.ikrar.sulo.core.device.SiteHttp
import dev.ikrar.sulo.core.device.SplitStore
import dev.ikrar.sulo.core.neosia.NEOSIA_DATA_PREFIX
import dev.ikrar.sulo.core.neosia.NEOSIA_ORIGIN
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.presensi.AttendanceVisit
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_DATA_PREFIX
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.Settings
import dev.ikrar.sulo.core.time.Clock
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.time.LocalTime
import java.util.TimeZone
import kotlin.coroutines.resume
import dev.ikrar.sulo.core.check.PhoneState
import dev.ikrar.sulo.shared.NoticeStore
import dev.ikrar.sulo.shared.PhoneKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Whoever plans the look also waits for the connection, so here there always is one. Without it the core waits by itself. */
private fun Context.phoneNow(isOpen: Boolean): PhoneState {
    val battery = getSystemService(BatteryManager::class.java)
    return PhoneState(
        isOpen = isOpen,
        isOnline = true,
        isUnmetered = !getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered,
        isCharging = battery.isCharging, isSavingPower = getSystemService(PowerManager::class.java).isPowerSaveMode,
        batteryPercent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 },
        minuteOfDay = LocalTime.now().let { it.hour * 60 + it.minute },
    )
}

private const val SESSKEY = "sesskey"
private const val TABLET_DP = 600
private val SIKOLA_HOST = Limits.SIKOLA_ORIGIN.substringAfter("://")
private val SIPAKAMASE_HOST = SIPAKAMASE_ORIGIN.substringAfter("://")

private object PhoneClock : Clock {
    override fun nowSeconds(): Long = System.currentTimeMillis() / 1_000
    override fun timeZone(): String = TimeZone.getDefault().id
}

private class SealedSessions(private val files: SealedFiles, private val cookies: SiteCookies) : SiteSessions {
    override suspend fun sesskey(): String? = quietly { files.read(SESSKEY) }
    override suspend fun keepSesskey(sesskey: Secret): Unit = quietly { files.write(SESSKEY, sesskey.reveal()) }

    override suspend fun forgetSikola(): Unit = quietly {
        cookies.forget(SIKOLA_HOST)
        files.write(SESSKEY, null)
    }

    /** Its page keeps the session in its own storage, which only the web view can empty. Nothing else Sulo needs lies there. */
    override suspend fun forgetNeosia(): Unit = withContext(Dispatchers.Main) {
        WebStorage.getInstance().deleteAllData()
        val jar = CookieManager.getInstance()
        suspendCancellableCoroutine { done -> jar.removeAllCookies { done.resume(Unit) } }
        jar.flush()
    }
    override suspend fun forgetSipakamase(): Unit = quietly { cookies.forget(SIPAKAMASE_HOST) }

    override suspend fun forgetAll() {
        try {
            forgetNeosia()
        } finally {
            try {
                forgetSipakamase()
            } finally {
                forgetSikola()
            }
        }
    }

    private suspend fun <T> quietly(task: () -> T): T = withContext(Dispatchers.IO) { task() }
}

/** What NEOSIA and SIPAKAMASE told lies encrypted, each with a key of its own. */
private fun storeIn(root: File): KeyValueStore {
    fun sealed(site: String) = SealedStore(SealedFiles(File(root, site), KeystoreKey("sulo.$site")))
    val plain = FileStore(File(root, "data"))
    return SplitStore(SplitStore(plain, sealed("sipakamase"), SIPAKAMASE_DATA_PREFIX), sealed("neosia"), NEOSIA_DATA_PREFIX)
}

/** SIKOLA's or SIPAKAMASE's own page, for the app's web view. */
public class OfficialPage(private val origin: String, private val account: Account) {
    public val address: String get() = if (account == Account.SIKOLA) "$origin/login/index.php" else "$origin/login"

    /** Nothing else is followed inside Sulo. */
    public fun isHere(url: String?): Boolean = url != null && url.startsWith("$origin/")

    /** The attendance pages a typed code may lead to, and no others. */
    public fun isAttendance(url: String): Boolean = AttendanceVisit.mayOpen(url, origin)
    public fun isLogin(url: String): Boolean = AttendanceVisit.isLogin(url, origin)
    internal fun at(path: String): String = origin + path

    /** Any page there that is not part of signing in. */
    public fun isSignedIn(url: String?): Boolean {
        if (url == null || !isHere(url)) return false
        val path = url.removePrefix(origin).substringBefore('?').substringBefore('#')
        return path != "/login" && !path.startsWith("/login/")
    }
}

/** Sulo on Android with the real sites behind it. One per process. */
public class AndroidSulo private constructor(public val live: LiveSulo, public val page: OfficialPage, public val sipakamase: OfficialPage, public val neosia: NeosiaWeb,
    private val cookies: SiteCookies, private val shelf: FolderShelf,
) {
    /**
     * Somebody is signed in here. Asked anew for every screen that is built, because that can change while the app runs.
     * A few small files, read before the first picture: they decide whether that is the way in or the pages.
     */
    public fun isKnown(): Boolean = runBlocking { live.isKnown() }

    /** The look and the lock, before the first picture too. */
    public fun settings(): Settings = runBlocking { live.settings() }

    /** Another sky's pictures by name. Asked whenever Sulo comes to the screen, so that a sky never changes under someone's eyes. */
    public fun skies(): Map<String, File> = runBlocking { live.skies().mapValues { shelf.fileOf(FileFolder.SKY, it.value) } }

    /** Before anything else: where Sulo's notifications go. */
    public fun remindOn(board: NoticeBoard) {
        live.board = board
    }

    /** What is due now, and the next alarm. Asks nothing of any site. */
    public suspend fun remind(): Unit = live.remind()

    /** All of them go, and nothing is waited for. */
    public fun forgetNotices() {
        live.board?.wakeAt(null)
        live.board?.remove { true }
    }

    /** The buttons of a notification. */
    public suspend fun snooze(taskId: Long): Unit = live.snoozeTask(taskId)
    public suspend fun tick(taskId: Long): Unit = live.tickTask(taskId)

    public fun notices(phone: PhoneKind): NoticeStore = runBlocking { live.notices(phone, live.isKnown()) }

    /** Looks again and again while Sulo is on the screen, until it is cancelled. */
    public suspend fun whileOpen(context: Context, isIn: () -> Boolean) {
        live.whileOpen(isIn) { context.phoneNow(isOpen = true) }
    }

    /** Sulo left the screen. [plan] is told in how many seconds to look for the first time, or null for never. */
    public fun left(context: Context, plan: (Int?) -> Unit): Unit = live.left({ context.phoneNow(isOpen = false) }, plan)

    /** One look while Sulo is closed. Gives the seconds until the next, or null when there is none until Sulo is opened. */
    public suspend fun inBackground(context: Context): Int? = live.inBackground { context.phoneNow(isOpen = false) }

    /** Read once, before Sulo marks this opening. */
    public fun lastOpened(): Long? = runBlocking { live.lastOpened() }

    /** A material that is on this phone, for the app that opens it. */
    public suspend fun savedFile(fileId: String): File? = live.savedName(fileId)?.let { shelf.fileOf(FileFolder.MATERIALS, it) }

    /** The official page let the student in. [webCookies]: what the web view holds for SIKOLA, as "a=b; c=d". */
    public suspend fun arrived(webCookies: String): SignedIn {
        if (!live.isReady()) return SignedIn.LATER
        try {
            withContext(Dispatchers.IO) { cookies.replace(SIKOLA_HOST, webCookies) }
        } catch (_: IOException) {
            return SignedIn.LATER
        }
        return live.signedIn().also { if (it == SignedIn.AGAIN) withContext(Dispatchers.IO) { cookies.forget(SIKOLA_HOST) } }
    }

    /** The same for SIPAKAMASE. */
    public suspend fun arrivedAtSipakamase(webCookies: String): SignedIn {
        if (!live.isReady()) return SignedIn.LATER
        try {
            withContext(Dispatchers.IO) { cookies.replace(SIPAKAMASE_HOST, webCookies) }
        } catch (_: IOException) {
            return SignedIn.LATER
        }
        return live.sipakamaseSignedIn().also { if (it == SignedIn.AGAIN) withContext(Dispatchers.IO) { cookies.forget(SIPAKAMASE_HOST) } }
    }

    /**
     * "Masukkan kode". [show] is given the page and the cookies to open it with, and comes back with those of the web view
     * when the page is closed; null when SIKOLA asked to sign in.
     */
    public suspend fun typeCode(courseId: String, show: suspend (url: String, cookies: Map<String, String>) -> String?): Unit =
        live.typeCode(courseId) { path ->
            val lent = withContext(Dispatchers.IO) { cookies.forWebView(SIKOLA_HOST) }
            val back = withContext(Dispatchers.Main) { show(page.at(path), lent) }
            if (back != null) withContext(Dispatchers.IO) { cookies.takeBack(SIKOLA_HOST, lent, back) }
            back != null
        }

    public companion object {
        /** [neosiaScript]: goes into NEOSIA's pages. [practice] and [practiceSites]: only in an app built to try things out on practice servers. */
        public fun open(
            context: Context,
            versionName: String,
            versionCode: Int,
            calendar: String,
            neosiaClient: Pair<String, String>,
            neosiaScript: String,
            practice: PracticeAddresses? = null,
            practiceSites: Map<Account, String> = emptyMap(),
        ): AndroidSulo {
            val app = context.applicationContext
            // Outside every backup, whatever the manifest says.
            val root = File(app.noBackupFilesDir, "sulo")
            val sealed = SealedFiles(File(root, "sealed"), KeystoreKey("sulo.sealed"))
            val cookies = SiteCookies(SealedCookies(sealed))
            val shelf = FolderShelf(File(root, "files"))
            val random = SecureRandom()
            val neosia = practiceSites[Account.NEOSIA] ?: NEOSIA_ORIGIN
            val sessions = SealedSessions(sealed, cookies)
            val live = LiveSulo(
                PhoneParts(
                    http = SiteHttp(cookies, shelf, versionName, "Android ${Build.VERSION.RELEASE}", { app.contentResolver.openInputStream(android.net.Uri.parse(it)) }, practice),
                    store = storeIn(root),
                    vault = SealedVault(sealed),
                    files = shelf,
                    sessions = sessions,
                    clock = PhoneClock,
                    random = { count -> ByteArray(count).also(random::nextBytes) },
                    calendar = calendar,
                    neosia = NeosiaClient(neosiaClient.first, Secret(neosiaClient.second)),
                    versionCode = versionCode,
                    practiceSite = practiceSites[Account.SIKOLA],
                    isTablet = app.resources.configuration.smallestScreenWidthDp >= TABLET_DP,
                ),
                CoroutineScope(SupervisorJob() + Dispatchers.Main),
            )
            return AndroidSulo(
                live, OfficialPage(practiceSites[Account.SIKOLA] ?: Limits.SIKOLA_ORIGIN, Account.SIKOLA),
                OfficialPage(practiceSites[Account.SIPAKAMASE] ?: SIPAKAMASE_ORIGIN, Account.SIPAKAMASE),
                NeosiaWeb(live, neosia, neosiaScript, sessions::forgetNeosia), cookies, shelf,
            )
        }
    }
}
