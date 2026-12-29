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
import dev.ikrar.sulo.core.courses.newInProgressIds
import dev.ikrar.sulo.core.materials.MaterialReads
import dev.ikrar.sulo.core.neosia.NeosiaModule
import dev.ikrar.sulo.core.sipakamase.isSipakamaseOn
import dev.ikrar.sulo.core.sipakamase.ReadKind
import dev.ikrar.sulo.core.signin.SignInSite
import dev.ikrar.sulo.core.neosia.recordNeosiaNews
import dev.ikrar.sulo.core.neosia.isNeosiaOn
import dev.ikrar.sulo.core.neosia.SeenBy
import dev.ikrar.sulo.core.neosia.PageResult
import dev.ikrar.sulo.core.neosia.NeosiaInbox
import dev.ikrar.sulo.core.neosia.NeosiaReads
import dev.ikrar.sulo.core.neosia.setCourseLink
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.prefs.changeAppChoices
import dev.ikrar.sulo.core.prefs.changePrefs
import dev.ikrar.sulo.core.prefs.readAppChoices
import dev.ikrar.sulo.core.prefs.readPrefs
import dev.ikrar.sulo.core.presensi.AttendanceVisit
import dev.ikrar.sulo.core.remote.PublicData
import dev.ikrar.sulo.core.remote.SkyPictures
import dev.ikrar.sulo.core.remote.SkySurface
import dev.ikrar.sulo.core.request.GateHost
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.request.SikolaGate
import dev.ikrar.sulo.core.request.SikolaWriter
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.signin.AutoSignIn
import dev.ikrar.sulo.core.sipakamase.SipakamaseModule
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.UserEdits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.SikolaReads
import dev.ikrar.sulo.core.token.Arrival
import dev.ikrar.sulo.core.token.PracticeOnly
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionHost
import dev.ikrar.sulo.core.watch.isUpdateRequired
import dev.ikrar.sulo.core.write.UserWrites
import dev.ikrar.sulo.shared.Account
import dev.ikrar.sulo.shared.NewsCategory
import dev.ikrar.sulo.shared.Settings
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

private const val BEFORE_ASKING_AGAIN_MS = 3_000L

private val SKIES = setOf(SkySurface.PAGE, SkySurface.WHOLE)

/** The core, put together once for the whole app: one scheduler, one turn, one vault. */
internal class LiveCore(private val parts: PhoneParts) {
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
    val signIn = AutoSignIn(scheduler, tokens, sipakamase, parts.neosia, store, clock, secrets)
    private val public = PublicData(scheduler, store, clock, { Random.nextDouble() }, parts.calendar, turn)
    private val neosia = NeosiaReads(scheduler, signIn, store, clock, turn) { public.calendar().events }
    private val sikola = SikolaReads(gate, store, clock, turn, { Random.nextDouble() }, ::newId, settings = NativeLimits.gateSettings(), tokens = tokens)

    private val webSession = WebSession(tokens, webHost)
    val edits = UserEdits(store, turn)
    val reminding = Reminding(this, turn, parts.thinking) { TimeZone.of(clock.timeZone()) }
    val writes = UserWrites(SikolaWriter(gate), store, clock, turn, webSession)
    val visit = AttendanceVisit(gate, webSession)
    val arrival = Arrival(tokens, webHost, turn)
    val reads: SikolaReads get() = sikola
    val materials = MaterialReads(tokens, store, clock, turn, parts.files)
    val skies = SkyPictures(scheduler, store, clock, parts.files, if (parts.isTablet) SKIES + SkySurface.TABLET else SKIES)
    val checks = PhoneChecks(PhoneSites(sikola, neosia, sipakamase, signIn, public, skies), store, clock, turn, { readAppChoices(store).watch }, parts.versionCode)

    /** The newer of what was downloaded and what this version was built with. */
    suspend fun calendar(): AcademicCalendar = public.calendar()

    /** The student said which course a class of NEOSIA belongs to; null: none. */
    suspend fun linkClass(key: String, courseId: Long?): Unit = setCourseLink(store, turn, key, courseId)

    suspend fun settings(): Settings = settingsFrom(readPrefs(store), readAppChoices(store))

    suspend fun keepSettings(before: Settings, now: Settings) {
        changePrefs(store, turn) { it.after(before, now) }
        if (choicesOf(before) != choicesOf(now)) changeAppChoices(store, turn) { choicesOf(now) }
    }

    suspend fun silence(categories: Set<NewsCategory>) {
        changePrefs(store, turn) { it.copy(news = newsWithout(categories)) }
    }

    /** The courses of now are known: only later ones are "mata kuliah baru". */
    suspend fun confirmCourses() {
        val user = currentUser(store) ?: return
        val courses = readUser(store, user, UserKeys.courses)
        edits.onboarding {
            it.copy(
                completedAt = it.completedAt ?: clock.nowSeconds(),
                confirmedInProgress = it.confirmedInProgress + newInProgressIds(courses, it.confirmedInProgress), reviewSuggested = emptyList(),
            )
        }
    }

    /** The first good look after the way in. Someone who is here already is asked about new ones instead. */
    suspend fun confirmFirstCourses() {
        val user = currentUser(store) ?: return
        if (readUser(store, user, UserKeys.onboarding).completedAt == null) confirmCourses()
    }

    fun notices(isAndroid: Boolean) = LiveNotices(store, clock, parts.versionCode, isAndroid)

    private val inbox = NeosiaInbox(store, clock, turn)

    suspend fun isNeosiaConnected(): Boolean = isNeosiaOn(store)

    /** NEOSIA's own page let the student in. Only from here on is anything of it kept. */
    suspend fun connectNeosia() {
        val module = NeosiaModule(store, clock, turn)
        module.connect()
        module.note(PageResult.SIGNED_IN, SeenBy.TAP)
    }

    suspend fun neosiaWantsSignIn(): Unit = NeosiaModule(store, clock, turn).note(PageResult.NEEDS_LOGIN, SeenBy.TAP)

    /** What a page of NEOSIA was told, already cut down to what is kept. */
    suspend fun takeNeosia(message: String) {
        val stored = inbox.take(listOf(message))
        if (stored.isNotEmpty()) recordNeosiaNews(store, turn, stored, clock.nowSeconds())
    }

    /** True: SIPAKAMASE shows the student's own page. Null: no answer. */
    suspend fun connectSipakamase(): Boolean? {
        SipakamaseModule(store, clock, turn).connect()
        return when (sipakamase.signedIn()) {
            ReadKind.OK, ReadKind.CHANGED -> true
            ReadKind.LOGIN -> false
            else -> null
        }
    }

    /** "Putuskan": the data, the password and the session of that site. */
    suspend fun drop(account: Account) {
        when (account) {
            Account.SIKOLA -> return
            Account.NEOSIA -> try {
                NeosiaModule(store, clock, turn).disconnect(secrets)
            } finally {
                parts.sessions.forgetNeosia()
            }
            Account.SIPAKAMASE -> try {
                SipakamaseModule(store, clock, turn).disconnect(secrets)
            } finally {
                parts.sessions.forgetSipakamase()
            }
        }
    }

    /** A disconnection that could not delete the password is done over; until then nothing signs in with it. */
    suspend fun finishDrops() {
        if (!isNeosiaOn(store) && signIn.username(SignInSite.NEOSIA) != null) drop(Account.NEOSIA)
        if (!isSipakamaseOn(store) && signIn.username(SignInSite.SIPAKAMASE) != null) drop(Account.SIPAKAMASE)
    }

    suspend fun isWiping(): Boolean = isWiping(store)
    suspend fun isAsking(): Boolean = readPending(store) != null

    /** "Batal" on the same question. */
    suspend fun keepEarlier(): Boolean = keepEarlierAccount(store, clock, turn, secrets) { parts.sessions.forgetSikola() }

    /** "Pakai akun ini". */
    suspend fun useOther(): Boolean = useNewAccount(store, turn, secrets, parts.files) {
        try {
            parts.sessions.forgetNeosia()
        } finally {
            parts.sessions.forgetSipakamase()
        }
    }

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
