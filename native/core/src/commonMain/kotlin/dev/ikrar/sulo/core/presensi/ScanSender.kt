package dev.ikrar.sulo.core.presensi

import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MoodleWriter
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.token.WebSession
import dev.ikrar.sulo.core.token.WebSessionKind
import dev.ikrar.sulo.core.token.WebSessionNeed
import dev.ikrar.sulo.core.write.WriteFeature
import dev.ikrar.sulo.core.write.writeAllowed

/** Hands in one code the student has just scanned, once. The code is in no log, no store and no answer. */
internal class ScanSender(private val writer: MoodleWriter, private val store: KeyValueStore, private val webSession: WebSession?) {
    suspend fun send(link: ScanLink): ScanAnswer {
        val user = currentUser(store) ?: return ScanAnswer(ScanResult.SIGN_IN)
        if (!writeAllowed(readRemoteConfig(store), WriteFeature.ATTENDANCE)) return ScanAnswer(ScanResult.OFF)
        openSession()?.let { return ScanAnswer(it) }
        var hasLeft = false
        var outcome = writer.sendScan(link, user) { hasLeft = true }
        // The session turned out to be over before the code went out, so this is still its first and only time.
        if (outcome.needsSignIn && !hasLeft && webSession != null) {
            openSession()?.let { return ScanAnswer(it) }
            outcome = writer.sendScan(link, user) { hasLeft = true }
        }
        return answerOf(outcome, user)
    }

    /** Null when there is one now. */
    private suspend fun openSession(): ScanResult? = when (webSession?.open(WebSessionNeed.ATTENDANCE)?.kind) {
        null, WebSessionKind.ALIVE, WebSessionKind.OPENED -> null
        WebSessionKind.SIGN_IN -> ScanResult.SIGN_IN
        WebSessionKind.LATER -> ScanResult.LATER
    }

    private suspend fun answerOf(outcome: GateOutcome, user: Long): ScanAnswer = when (outcome.kind) {
        OutcomeKind.REDIRECTED -> ScanAnswer(ScanResult.SENT, courseOf(outcome.data.asText()?.toLongOrNull(), user))
        OutcomeKind.WRITE_ERROR -> ScanAnswer(resultOfError(outcome.errorcode))
        OutcomeKind.NETWORK_ERROR -> ScanAnswer(ScanResult.OFFLINE)
        OutcomeKind.REFUSED -> ScanAnswer(ofRefusal(outcome.refusal))
        OutcomeKind.LOGIN_REQUIRED, OutcomeKind.ACCOUNT_MISMATCH -> ScanAnswer(ScanResult.SIGN_IN)
        else -> ScanAnswer(ScanResult.UNSURE)
    }

    private fun ofRefusal(refusal: ClientRefusal?): ScanResult = when (refusal) {
        ClientRefusal.SESSION_EXPIRED, ClientRefusal.NO_SESSKEY -> ScanResult.SIGN_IN
        ClientRefusal.DISABLED_REMOTELY, ClientRefusal.UPDATE_REQUIRED, ClientRefusal.NOT_ALLOWLISTED -> ScanResult.OFF
        else -> ScanResult.LATER
    }

    private suspend fun courseOf(cmId: Long?, user: Long): Long? {
        if (cmId == null) return null
        return readAttendance(store, user).recap?.rows?.firstOrNull { it.cmid == cmId }?.courseId
            ?: readUser(store, user, UserKeys.snapshots).values.firstOrNull { snapshot -> snapshot.items.values.any { it.cmId == cmId } }?.courseId
    }
}

private val GateOutcome.needsSignIn: Boolean
    get() = kind == OutcomeKind.LOGIN_REQUIRED || refusal == ClientRefusal.SESSION_EXPIRED || refusal == ClientRefusal.NO_SESSKEY
