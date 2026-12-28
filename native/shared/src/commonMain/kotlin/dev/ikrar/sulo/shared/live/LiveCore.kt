package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.account.WipeHost
import dev.ikrar.sulo.core.account.isWiping
import dev.ikrar.sulo.core.account.keepEarlierAccount
import dev.ikrar.sulo.core.account.readPending
import dev.ikrar.sulo.core.account.useNewAccount
import dev.ikrar.sulo.core.account.wipeAllData
import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.check.PhoneChecks
import dev.ikrar.sulo.core.check.PhoneSites
import dev.ikrar.sulo.core.materials.MaterialReads
import dev.ikrar.sulo.core.neosia.NeosiaReads
import dev.ikrar.sulo.core.neosia.setCourseLink
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.presensi.AttendanceVisit
import dev.ikrar.sulo.core.remote.PublicData
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.Arrival
import dev.ikrar.sulo.core.token.PracticeOnly
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionHost
import dev.ikrar.sulo.core.watch.isUpdateRequired
import dev.ikrar.sulo.core.write.UserWrites
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val BEFORE_ASKING_AGAIN_MS = 3_000L

/** The core, put together once for the whole app: one scheduler, one turn, one vault. */
internal class LiveCore(private val parts: PhoneParts, isWatching: suspend () -> Boolean) {
    val store = parts.store
    val clock = parts.clock
    private val turn = StoreTurn()
    private val secrets = SecretKeeper(parts.vault)

    private val gateHost = object : GateHost {
        override suspend fun sesskey(): String? = parts.sessions.sesskey()
        override suspend fun updateRequired(): Boolean = isUpdateRequired(store, clock.nowSeconds(), parts.versionCode)
        override suspend fun waitBeforeConfirming(): Unit = delay(BEFORE_ASKING_AGAIN_MS)
        override suspend fun onSessionEnded(why: String): Unit = parts.sessions.forgetSikola()
    }
    private val webHost = object : WebSessionHost {
        override suspend fun onSessionOpened(sesskey: Secret): Unit = parts.sessions.keepSesskey(sesskey)
        override suspend fun onSessionDiscarded(): Unit = parts.sessions.forgetSikola()
    }

    private val scheduler = Scheduler(parts.http, store, clock, { Random.nextDouble() })
    private val gate = SikolaGate(scheduler, store, clock, gateHost, NativeLimits.gateSettings())
    private val tokens = tokensAt(parts.practiceSite)
    private val sipakamase = SipakamaseReads(scheduler, store, clock, turn)
    private val signIn = AutoSignIn(scheduler, tokens, sipakamase, parts.neosia, store, clock, secrets)
    private val public = PublicData(scheduler, store, clock, { Random.nextDouble() }, parts.calendar, turn)
    private val neosia = NeosiaReads(scheduler, signIn, store, clock, turn) { public.calendar().events }
    private val sikola = SikolaReads(gate, store, clock, turn, { Random.nextDouble() }, ::newId, settings = NativeLimits.gateSettings(), tokens = tokens)

    private val webSession = WebSession(tokens, webHost)
    val edits = UserEdits(store, turn)
    val writes = UserWrites(SikolaWriter(gate), store, clock, turn, webSession)
    val visit = AttendanceVisit(gate, webSession)
    val arrival = Arrival(tokens, webHost, turn)
    val reads: SikolaReads get() = sikola
    val materials = MaterialReads(tokens, store, clock, turn, parts.files)
    val checks = PhoneChecks(PhoneSites(sikola, neosia, sipakamase, signIn, public), store, clock, turn, isWatching, parts.versionCode)

    /** The newer of what was downloaded and what this version was built with. */
    suspend fun calendar(): AcademicCalendar = public.calendar()

    /** The student said which course a class of NEOSIA belongs to; null: none. */
    suspend fun linkClass(key: String, courseId: Long?): Unit = setCourseLink(store, turn, key, courseId)

    suspend fun isWiping(): Boolean = isWiping(store)
    suspend fun isAsking(): Boolean = readPending(store) != null

    /** "Batal" on the same question. */
    suspend fun keepEarlier(): Boolean = keepEarlierAccount(store, clock, turn, secrets) { parts.sessions.forgetSikola() }

    /** "Pakai akun ini". */
    suspend fun useOther(): Boolean = useNewAccount(store, turn, secrets, parts.files) { parts.sessions.forgetOthers() }

    /** "Keluar dan hapus data". */
    suspend fun wipe(stopSchedules: suspend () -> Unit, clearNotifications: suspend () -> Unit): Unit =
        wipeAllData(store, clock, turn, secrets, parts.files, object : WipeHost {
            override suspend fun stopSchedules() = stopSchedules()
            override suspend fun clearNotifications() = clearNotifications()
            override suspend fun forgetSessions() = parts.sessions.forgetAll()
        })

    @OptIn(PracticeOnly::class)
    private fun tokensAt(practice: String?) =
        if (practice == null) SikolaToken(gate, secrets, parts.random) else SikolaToken(gate, secrets, parts.random, practice)

    private fun newId(): String = parts.random.bytes(8).joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
}
