package dev.ikrar.sulo.core.practice

import dev.ikrar.sulo.core.request.MoodleCalls
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretKeeper
import dev.ikrar.sulo.core.support.MemoryVault
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.TokenResultKind
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionHost
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** Touches only its own account: no panel, no trouble switched on, nothing put back. Safe while someone else tests. */
class PracticeTokenTest {
    @Test
    fun aTokenReadsAndMakesAWebSession() = runBlocking {
        val session = PracticeSession("mahasiswa6").signIn(opensDashboard = false)
        val phone = Phone(session)
        val vault = MemoryVault()
        val tokens = SikolaToken(phone.gate, SecretKeeper(vault), { ByteArray(it).also(SecureRandom()::nextBytes) }, session.site)
        val got = tokens.obtain()
        assertEquals(TokenResultKind.SAVED, got.kind, got.why)
        assertTrue(got.makesWebSessions, "the first page after signing in gives the private token")
        phone.store.set("global:currentUser", "${got.userId}")

        session.dropCookies()
        val calls = listOf(
            MoodleCalls.calendarActionEvents(phone.clock.nowSeconds()), MoodleCalls.popupNotifications(got.userId!!), MoodleCalls.enrolledCourses(),
        )
        val read = tokens.callBatch(calls)
        assertEquals(OutcomeKind.OK, read.kind, read.logLine)
        assertEquals(listOf(null, null, null), read.results.map { it.errorcode })

        phone.store.set("global:session", """{"state":"EXPIRED","userId":${got.userId},"checkedAt":1,"expiredAt":1}""")
        val opened = WebSession(tokens, object : WebSessionHost {
        override suspend fun onSessionOpened(sesskey: Secret) { session.use(sesskey.reveal()) }
        override suspend fun onSessionDiscarded() { session.dropCookies() }
    }).open(WebSessionNeed.ATTENDANCE)
        println("web session: ${opened.kind} ${opened.why.orEmpty()}")
        assertTrue(opened.kind == WebSessionKind.OPENED || "autologinkeygenerationlockout" in opened.why.orEmpty(), opened.why)
        if (opened.kind == WebSessionKind.OPENED) {
            assertEquals(OutcomeKind.OK, phone.gate.callBatch(listOf(MoodleCalls.sessionTimeRemaining())).kind)
        }
        val secret = vault.data.values.single().reveal().split(':')[1]
        assertFalse(secret in phone.store.data.toString() || session.requests.any { secret in it })
        assertTrue(session.most.get() <= 1)
    }
}
