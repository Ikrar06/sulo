package dev.ikrar.sulo.core.signin

import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.NetResult
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.net.isServerFailure
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.request.GateOutcome
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.sipakamase.ReadKind
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.core.sipakamase.SipakamaseReads
import dev.ikrar.sulo.core.sipakamase.isLoginPage
import dev.ikrar.sulo.core.sipakamase.isOwnLoginPage
import dev.ikrar.sulo.core.token.FORM_TYPE
import dev.ikrar.sulo.core.token.SikolaToken
import dev.ikrar.sulo.core.token.TokenResultKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

public enum class SignInKind {
    SIGNED_IN,

    /** The site said that the name or the password is wrong. */
    REFUSED,

    /** No connection, or the site is in trouble. That says nothing about the password. */
    NOT_REACHED,

    /** An answer Sulo does not know. It counts as failed and is never tried again without a tap. */
    UNCLEAR,

    /** SIKOLA only: the password is right, but of another account than the one in use. */
    OTHER_ACCOUNT,

    /** Nothing was asked: switched off, not connected, or too soon. */
    CLOSED,
}

/** [why] is a code for the technical log, never a word from the site. */
internal class Attempt(
    val kind: SignInKind,
    val why: String? = null,
    /** Something did answer, just not the site as Sulo knows it, so trying again at once would meet it again. */
    val isOdd: Boolean = false,
    val token: NeosiaToken? = null,
)

/** The way NEOSIA's own page names itself. The app gets the values when it is built; they are never in the repository. */
public class NeosiaClient(public val id: String, public val secret: Secret) {
    internal val isKnown: Boolean get() = id.isNotBlank() && secret.reveal().isNotBlank()
}

private const val MAX_TOKEN = 8_192

/** NEOSIA's token as the vault keeps it. */
internal class NeosiaToken(val value: Secret, val givenAt: Long, val endsAt: Long) {
    fun packed(): Secret = Secret(
        JsonObject(mapOf("token" to JsonPrimitive(value.reveal()), "at" to JsonPrimitive(givenAt), "ends" to JsonPrimitive(endsAt))).toString(),
    )

    companion object {
        fun unpack(entry: Secret?): NeosiaToken? {
            val fields = entry?.let { parseJson(it.reveal()) }.asObject() ?: return null
            return NeosiaToken(Secret(fields["token"].asText() ?: return null), fields["at"].asInteger() ?: return null, fields["ends"].asInteger() ?: return null)
        }
    }
}

/** Null when the site itself answered; otherwise it was not reached. */
private fun notReached(result: NetResult): Attempt? {
    val reply = result.reply
    return when {
        result.refusal == ClientRefusal.BACKING_OFF -> Attempt(SignInKind.NOT_REACHED, "backing off")
        reply == null -> Attempt(SignInKind.CLOSED, result.refusal?.name)
        reply.kind != HttpReplyKind.ANSWER -> Attempt(SignInKind.NOT_REACHED, reply.kind.name)
        isServerFailure(reply) -> Attempt(SignInKind.NOT_REACHED, "http ${reply.status}")
        else -> null
    }
}

internal suspend fun signInToNeosia(scheduler: Scheduler, client: NeosiaClient, username: String, password: Secret, source: RequestSource, now: () -> Long): Attempt {
    if (!client.isKnown) return Attempt(SignInKind.CLOSED, "no client")
    val fields = mapOf(
        "grant_type" to "password", "client_id" to client.id, "client_secret" to client.secret.reveal(),
        "username" to username, "password" to password.reveal(), "scope" to "",
    )
    val result = scheduler.request(
        Domain.NEOSIA,
        Outgoing(
            url = checkNotNull(Domain.NEOSIA.signInUrl), method = "POST", contentType = JSON_TYPE, body = JsonObject(fields.mapValues { JsonPrimitive(it.value) }).toString(),
            trigger = source.key, isSignIn = true, accept = JSON_TYPE,
        ),
    )
    return notReached(result) ?: readNeosiaAnswer(checkNotNull(result.reply), now())
}

private const val JSON_TYPE = "application/json"

/** The address decides what a 401 means: here it is the password, at a data address the session. */
internal fun readNeosiaAnswer(reply: HttpReply, now: Long): Attempt {
    val fields = parseJson(reply.body).asObject() ?: return Attempt(SignInKind.NOT_REACHED, "http ${reply.status}, no json", isOdd = true)
    if (reply.status == 401) {
        // OAuth's own code for an app that is no longer known. That is about Sulo, and no reason to delete a password.
        if (fields["error"].asText() == "invalid_client") return Attempt(SignInKind.UNCLEAR, "invalid_client")
        return Attempt(SignInKind.REFUSED, "http 401")
    }
    val token = fields["access_token"].asText()?.takeIf { text -> text.length in 16..MAX_TOKEN && text.all { it in '!'..'~' } }
    val lasts = fields["expires_in"].asInteger()?.takeIf { it > 0 }
    if (!reply.isSuccess || token == null || lasts == null) return Attempt(SignInKind.UNCLEAR, "http ${reply.status}")
    return Attempt(SignInKind.SIGNED_IN, token = NeosiaToken(Secret(token), now, now + lasts))
}

/**
 * How the real SIPAKAMASE answers a sign-in is not known yet. Its form again is a refusal; anything that may be a yes
 * counts only when a page of the student can be read; the rest is unclear.
 */
internal suspend fun signInToSipakamase(scheduler: Scheduler, reads: SipakamaseReads, username: String, password: Secret, source: RequestSource): Attempt {
    val body = formBody(listOf(FormField("username", username), FormField("password", password.reveal())))
    val outgoing = Outgoing(checkNotNull(Domain.SIPAKAMASE.signInUrl), "POST", FORM_TYPE, body, trigger = source.key, isSignIn = true)
    val result = scheduler.request(Domain.SIPAKAMASE, outgoing)
    notReached(result)?.let { return it }
    val reply = checkNotNull(result.reply)
    return when {
        reply.status == 401 || reply.isSuccess && isOwnLoginPage(reply.body) -> Attempt(SignInKind.REFUSED, "http ${reply.status}")
        reply.isSuccess && isLoginPage(reply.body) -> Attempt(SignInKind.NOT_REACHED, "another sign-in page", isOdd = true)
        reply.isSuccess || reply.isRedirect && leadsInside(reply.header("location").orEmpty()) -> when (val seen = reads.confirmSession()) {
            // A page that reads differently is still one for someone signed in.
            ReadKind.OK, ReadKind.CHANGED -> Attempt(SignInKind.SIGNED_IN)
            ReadKind.LOGIN -> Attempt(SignInKind.UNCLEAR, "still signed out")
            ReadKind.FAILED -> Attempt(SignInKind.NOT_REACHED, "$seen")
        }
        else -> Attempt(SignInKind.UNCLEAR, "http ${reply.status}")
    }
}

/** The redirect is only looked at, never followed: it leads to /home, which Sulo does not ask. */
private fun leadsInside(location: String): Boolean {
    val target = Address.parse(if (location.startsWith('/') && !location.startsWith("//")) SIPAKAMASE_ORIGIN + location else location) ?: return false
    return target.origin == SIPAKAMASE_ORIGIN && target.path.trimEnd('/') != "/login"
}

private const val WRONG_PASSWORD = "invalidlogin"

internal suspend fun signInToSikola(tokens: SikolaToken, username: String, password: Secret, source: RequestSource): Attempt {
    val (outcome, result) = tokens.signIn(username, password, source)
    return when {
        result.kind == TokenResultKind.SAVED -> Attempt(SignInKind.SIGNED_IN)
        result.kind == TokenResultKind.OTHER_ACCOUNT -> Attempt(SignInKind.OTHER_ACCOUNT)
        outcome.errorcode == WRONG_PASSWORD -> Attempt(SignInKind.REFUSED, outcome.errorcode)
        outcome.errorcode == "sitemaintenance" -> Attempt(SignInKind.NOT_REACHED, outcome.errorcode, isOdd = true)
        outcome.errorcode != null -> Attempt(SignInKind.UNCLEAR, outcome.errorcode)
        outcome.refusal == ClientRefusal.BACKING_OFF || isLineOrServer(outcome) -> Attempt(SignInKind.NOT_REACHED, outcome.logLine)
        outcome.kind == OutcomeKind.REFUSED -> Attempt(SignInKind.CLOSED, outcome.logLine)
        else -> Attempt(SignInKind.NOT_REACHED, outcome.logLine, isOdd = true)
    }
}

private fun isLineOrServer(outcome: GateOutcome): Boolean = when (outcome.kind) {
    OutcomeKind.NETWORK_ERROR, OutcomeKind.TIMEOUT -> true
    OutcomeKind.HTTP_ERROR -> outcome.status.let { it != null && (it == 429 || it >= 500) }
    else -> false
}
