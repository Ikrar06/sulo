@file:OptIn(ExperimentalForeignApi::class)

package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.check.PhoneState
import dev.ikrar.sulo.core.device.FileStore
import dev.ikrar.sulo.core.device.FolderShelf
import dev.ikrar.sulo.core.device.KeychainTexts
import dev.ikrar.sulo.core.device.PhoneKeychain
import dev.ikrar.sulo.core.device.PracticeAddresses
import dev.ikrar.sulo.core.device.SealedCookies
import dev.ikrar.sulo.core.device.SealedFolder
import dev.ikrar.sulo.core.device.SealedStore
import dev.ikrar.sulo.core.device.SealedVault
import dev.ikrar.sulo.core.device.SiteCookies
import dev.ikrar.sulo.core.device.SiteHttp
import dev.ikrar.sulo.core.device.SplitStore
import dev.ikrar.sulo.core.neosia.NEOSIA_DATA_PREFIX
import dev.ikrar.sulo.core.neosia.NEOSIA_ORIGIN
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.signin.NeosiaClient
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_DATA_PREFIX
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.NoticeStore
import dev.ikrar.sulo.shared.Settings
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUserDomainMask
import platform.Foundation.distantPast
import platform.Foundation.isLowPowerModeEnabled
import platform.Foundation.localTimeZone
import platform.Foundation.timeIntervalSince1970
import platform.Security.SecRandomCopyBytes
import platform.Security.kSecRandomDefault
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIDevice
import platform.UIKit.UIDeviceBatteryState
import platform.UIKit.UIUserInterfaceIdiomPad
import platform.WebKit.WKWebsiteDataStore

private const val SESSKEY = "sesskey"
private val SIKOLA_HOST = Limits.SIKOLA_ORIGIN.substringAfter("://")
private val SIPAKAMASE_HOST = SIPAKAMASE_ORIGIN.substringAfter("://")

private object PhoneClock : Clock {
    override fun nowSeconds(): Long = NSDate().timeIntervalSince1970.toLong()
    override fun timeZone(): String = NSTimeZone.localTimeZone.name
}

private class KeychainSessions(private val texts: KeychainTexts, private val cookies: SiteCookies) : SiteSessions {
    override suspend fun sesskey(): String? = quietly { texts.read(SESSKEY) }
    override suspend fun keepSesskey(sesskey: Secret): Unit = quietly { texts.write(SESSKEY, sesskey.reveal()) }

    override suspend fun forgetSikola(): Unit = quietly {
        cookies.forget(SIKOLA_HOST)
        texts.write(SESSKEY, null)
    }

    /** Its page keeps the session in its own storage, which only the web view can empty. Nothing else Sulo needs lies there. */
    override suspend fun forgetNeosia(): Unit = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { done ->
            WKWebsiteDataStore.defaultDataStore().removeDataOfTypes(WKWebsiteDataStore.allWebsiteDataTypes(), NSDate.distantPast) { done.resume(Unit) }
        }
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
private fun storeIn(root: String, texts: KeychainTexts, keychain: PhoneKeychain): KeyValueStore {
    fun sealed(site: String) = SealedStore(SealedFolder("$root/$site", "key-$site", texts, keychain))
    return SplitStore(SplitStore(FileStore("$root/data"), sealed("sipakamase"), SIPAKAMASE_DATA_PREFIX), sealed("neosia"), NEOSIA_DATA_PREFIX)
}

private fun randomBytes(count: Int): ByteArray = ByteArray(count).also { bytes ->
    if (count > 0) check(bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.convert(), it.addressOf(0)) } == 0) { "no random bytes" }
}

/** iOS stops an app that left the screen within seconds, and SIKOLA ends the session when a request is cut off. */
private fun stayAwake(): () -> Unit {
    val app = UIApplication.sharedApplication
    var task = UIBackgroundTaskInvalid
    fun rest() {
        app.endBackgroundTask(task)
        task = UIBackgroundTaskInvalid
    }
    task = app.beginBackgroundTaskWithExpirationHandler(::rest)
    return ::rest
}

/** What Swift brings along. */
public class PhoneSuloParts(
    public val keychain: PhoneKeychain,
    /** Wi-Fi, and nothing that is counted. */
    public val isUnmetered: () -> Boolean,
    public val versionName: String,
    public val versionCode: Int,
    /** The academic calendar this version was built with. */
    public val calendar: String,
    public val neosiaClient: Pair<String, String>,
    /** Goes into NEOSIA's pages, but never into its sign-in. */
    public val neosiaScript: String,
    /** Only in an app built to try things out on practice servers. */
    public val practice: PracticeAddresses? = null,
    public val practiceSites: Map<Account, String> = emptyMap(),
)

/** Sulo on iPhone and iPad with the real sites behind it. One per process. */
public class PhoneSulo private constructor(
    public val live: LiveSulo, public val page: OfficialPage, public val sipakamase: OfficialPage, public val neosia: NeosiaWeb,
    private val cookies: SiteCookies, private val shelf: FolderShelf, private val isUnmetered: () -> Boolean,
) {
    /**
     * Somebody is signed in here. Asked anew for every screen that is built, because that can change while the app runs.
     * A few small files, read before the first picture: they decide whether that is the way in or the pages.
     */
    public fun isKnown(): Boolean = runBlocking { live.isKnown() }

    /** The look and the lock, before the first picture too. */
    public fun settings(): Settings = runBlocking { live.settings() }

    public fun notices(phone: PhoneKind): NoticeStore = runBlocking { live.notices(phone, live.isKnown()) }

    /** Another sky's pictures by name, as paths. */
    public fun skies(): Map<String, String> = runBlocking { live.skies().mapValues { shelf.pathOf(FileFolder.SKY, it.value) } }

    /** Read once, before Sulo marks this opening. */
    public fun lastOpened(): Long? = runBlocking { live.lastOpened() }

    /** Kotlin goes on wherever it was woken when Swift calls it, and the pages belong to the main thread. So Swift comes in through here. */
    private suspend fun <T> onMain(task: suspend () -> T): T = withContext(Dispatchers.Main) { task() }

    /** First what the phone holds. */
    public suspend fun start(): Unit = onMain { live.start() }

    /** Then what is new. */
    public suspend fun opened(): Unit = onMain { live.opened() }

    /** "Pakai akun ini" and "Batal", once SIKOLA let another student in. */
    public suspend fun useOther(): Boolean = onMain { live.useOther() }
    public suspend fun keepEarlier(): Boolean = onMain { live.keepEarlier() }

    private var looking: Job? = null

    /** Looks again and again while Sulo is on the screen, until [left]: a task cancelled in Swift goes on in Kotlin. */
    public suspend fun whileOpen(isIn: () -> Boolean): Unit = onMain {
        looking?.cancelAndJoin()
        coroutineScope { looking = launch { live.whileOpen(isIn) { phoneNow(isOpen = true) } } }
    }

    /** A material that is on this phone, for the app that opens it. */
    public suspend fun savedFile(fileId: String): String? = onMain { live.savedName(fileId)?.let { shelf.pathOf(FileFolder.MATERIALS, it) } }

    /** Before anything else: where Sulo's notifications go. */
    public fun remindOn(board: PlanningBoard) {
        live.board = board
    }

    private var planLook: (Int?) -> Unit = {}

    /** Before anything else: who asks iOS to wake Sulo in so many seconds; null: not any more. */
    public fun watchWith(plan: (Int?) -> Unit) {
        planLook = plan
    }

    /** Sulo left the screen. */
    public fun left() {
        looking?.cancel()
        live.left({ phoneNow(isOpen = false) }, planLook)
    }

    /** One look while Sulo is closed, which plans the next. */
    public suspend fun lookInBackground(): Unit = onMain { planLook(live.inBackground { phoneNow(isOpen = false) }) }

    /** What is due now, and all that comes. Asks nothing of any site. */
    public suspend fun remind(): Unit = onMain { live.remind() }

    /** The buttons of a notification. */
    public suspend fun snooze(taskId: Long): Unit = onMain { live.snoozeTask(taskId) }
    public suspend fun tick(taskId: Long): Unit = onMain { live.tickTask(taskId) }

    /** "Keluar" and "Hapus semua data". True when all of it is gone; what is left goes when Sulo is opened again. */
    public suspend fun wipe(): Boolean = onMain {
        live.wipe(
            stopSchedules = { onMain { planLook(null) } },
            clearNotifications = {
                onMain {
                    (live.board as? PlanningBoard)?.plan(emptyList())
                    live.board?.remove { true }
                }
            },
        )
    }

    /** The official page let the student in. [webCookies]: what the web view holds for SIKOLA, as "a=b; c=d". */
    public suspend fun arrived(webCookies: String): SignedIn = arrivedAt(SIKOLA_HOST, webCookies) { live.signedIn() }

    /** The same for SIPAKAMASE. */
    public suspend fun arrivedAtSipakamase(webCookies: String): SignedIn = arrivedAt(SIPAKAMASE_HOST, webCookies) { live.sipakamaseSignedIn() }

    private suspend fun arrivedAt(host: String, webCookies: String, signedIn: suspend () -> SignedIn): SignedIn = onMain {
        if (!live.isReady()) return@onMain SignedIn.LATER
        try {
            withContext(Dispatchers.IO) { cookies.replace(host, webCookies) }
        } catch (_: IllegalStateException) {
            return@onMain SignedIn.LATER
        }
        signedIn().also { if (it == SignedIn.AGAIN) withContext(Dispatchers.IO) { cookies.forget(host) } }
    }

    /** "Masukkan kode": comes back when the page is closed. */
    public suspend fun typeCode(courseId: String, visit: CodeVisit): Unit = onMain {
        live.typeCode(courseId) { path ->
            val lent = withContext(Dispatchers.IO) { cookies.forWebView(SIKOLA_HOST) }
            val back = onMain { visit.show(page.at(path), lent) }
            if (back != null) withContext(Dispatchers.IO) { cookies.takeBack(SIKOLA_HOST, lent, back) }
            back != null
        }
    }

    /** Whoever plans the look also waits for the connection, so here there always is one. Without it the core waits by itself. */
    private fun phoneNow(isOpen: Boolean): PhoneState {
        val device = UIDevice.currentDevice.apply { batteryMonitoringEnabled = true }
        val now = NSCalendar.currentCalendar.components(NSCalendarUnitHour or NSCalendarUnitMinute, NSDate())
        return PhoneState(
            isOpen = isOpen, isOnline = true, isUnmetered = isUnmetered(),
            isCharging = device.batteryState == UIDeviceBatteryState.UIDeviceBatteryStateCharging || device.batteryState == UIDeviceBatteryState.UIDeviceBatteryStateFull,
            isSavingPower = NSProcessInfo.processInfo.isLowPowerModeEnabled(),
            batteryPercent = (device.batteryLevel * 100).toInt().takeIf { it in 0..100 && device.batteryLevel >= 0 },
            minuteOfDay = (now.hour * 60 + now.minute).toInt(),
        )
    }

    public companion object {
        public fun open(parts: PhoneSuloParts): PhoneSulo {
            val support = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
            val root = "$support/sulo"
            val texts = KeychainTexts(parts.keychain, root)
            val cookies = SiteCookies(SealedCookies(texts))
            val shelf = FolderShelf("$root/files")
            val device = UIDevice.currentDevice
            val sessions = KeychainSessions(texts, cookies)
            val live = LiveSulo(
                PhoneParts(
                    http = SiteHttp(cookies, shelf, parts.versionName, "iPhone ${device.systemVersion}", { it }, parts.practice, ::stayAwake),
                    store = storeIn(root, texts, parts.keychain),
                    vault = SealedVault(texts),
                    files = shelf,
                    sessions = sessions,
                    clock = PhoneClock,
                    random = ::randomBytes,
                    calendar = parts.calendar,
                    neosia = NeosiaClient(parts.neosiaClient.first, Secret(parts.neosiaClient.second)),
                    versionCode = parts.versionCode,
                    practiceSite = parts.practiceSites[Account.SIKOLA],
                    isTablet = device.userInterfaceIdiom == UIUserInterfaceIdiomPad,
                    thinking = Dispatchers.Default,
                ),
                CoroutineScope(SupervisorJob() + Dispatchers.Main),
            )
            return PhoneSulo(
                live, OfficialPage(parts.practiceSites[Account.SIKOLA] ?: Limits.SIKOLA_ORIGIN, Account.SIKOLA),
                OfficialPage(parts.practiceSites[Account.SIPAKAMASE] ?: SIPAKAMASE_ORIGIN, Account.SIPAKAMASE),
                NeosiaWeb(live, parts.practiceSites[Account.NEOSIA] ?: NEOSIA_ORIGIN, parts.neosiaScript, sessions::forgetNeosia, Dispatchers.Main), cookies, shelf, parts.isUnmetered,
            )
        }
    }
}
