package dev.ikrar.sulo.core.token

import dev.ikrar.sulo.core.account.ACCOUNT_PENDING_KEY
import dev.ikrar.sulo.core.account.markPending
import dev.ikrar.sulo.core.html.pageUserId
import dev.ikrar.sulo.core.request.sesskeyInHtml
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.MY_PAGE
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions
import dev.ikrar.sulo.core.request.onSesskeyReceived
import dev.ikrar.sulo.core.request.writeSession
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.switchUser

public enum class ArrivalKind {
    /** The account is in use; the first check may go. */
    READY,

    /** Not the account whose data is here. Nothing of it is shown or deleted until the user answers (account/Pending.kt). */
    OTHER_ACCOUNT,

    /** The cookies are not those of someone signed in. */
    SIGN_IN,

    /** No connection, or SIKOLA struggles. The cookies stay, so it can be tried again. */
    LATER,
}

/** Right after signing in on SIKOLA's own page, when the platform's network holds the new cookies. */
public class Arrival(private val tokens: SikolaToken, private val host: WebSessionHost, private val turn: StoreTurn) {
    private val gate = tokens.gate
    private val store = gate.store

    public suspend fun signedIn(): ArrivalKind {
        val since = tokens.secrets.generation()
        onSesskeyReceived(store, gate.clock)
        // Before any page: only then does SIKOLA add the private token to a token there was already.
        val token = tokens.obtain()
        var page = GateOutcome(OutcomeKind.REFUSED)
        gate.logged("arrival", tellsSession = false) { gate.page(MY_PAGE, RequestOptions()).also { page = it } }
        val html = page.html.orEmpty().takeIf { page.kind == OutcomeKind.OK }.orEmpty()
        val sesskey = sesskeyInHtml(html)
        val user = pageUserId(html).takeIf { sesskey != null } ?: token.userId.takeIf { token.kind == TokenResultKind.SAVED }
        if (user == null) return if (token.kind == TokenResultKind.SIGN_IN || page.kind == OutcomeKind.LOGIN_REQUIRED) ArrivalKind.SIGN_IN else ArrivalKind.LATER
        // Nothing comes back when everything was deleted meanwhile.
        return turn.run { tokens.secrets.ifKept(since) { settle(user, sesskey) } } ?: ArrivalKind.SIGN_IN
    }

    private suspend fun settle(user: Long, sesskey: String?): ArrivalKind {
        sesskey?.let { host.onSessionOpened(Secret(it)) }
        val current = currentUser(store)
        if (current != null && current != user) {
            markPending(store, user, gate.clock.nowSeconds())
            return ArrivalKind.OTHER_ACCOUNT
        }
        store.remove(listOf(ACCOUNT_PENDING_KEY))
        switchUser(store, user)
        if (sesskey != null) writeSession(store, gate.clock, SessionState.OK, user)
        return ArrivalKind.READY
    }
}
