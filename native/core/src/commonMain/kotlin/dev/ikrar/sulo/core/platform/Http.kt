package dev.ikrar.sulo.core.platform

import dev.ikrar.sulo.core.secret.Secret

/** How the platform's own cache may take part. */
public enum class CachePolicy { DEFAULT, REVALIDATE, NO_STORE }

/** The name Sulo gives itself. Its own name is always there and always first. */
public enum class UserAgent {
    SULO,

    /** Only for the key that turns the user's token into a web session: Moodle gives it to no other name (owner's decision, 25 Dec 2026). */
    MOODLE_COMPATIBLE,
}

/** The User-Agent header, written only here. [device] is "Android" or "iPhone". */
public fun userAgentHeader(agent: UserAgent, version: String, device: String): String = when (agent) {
    UserAgent.SULO -> "Sulo/$version ($device)"
    UserAgent.MOODLE_COMPATIBLE -> "Sulo/$version (kompatibel MoodleMobile)"
}

/** One request, complete: the platform sends it as it is and adds only its cookies and the User-Agent [agent] names. */
public data class HttpRequest(
    val url: String,
    val method: String,
    val contentType: String?,
    val body: String?,
    /** False: no cookie goes along, and none from the answer is kept. */
    val sendsCookies: Boolean,
    /** False: a redirect comes back as the answer. For SIKOLA it means the session is gone. */
    val followsRedirects: Boolean,
    val cache: CachePolicy,
    /** How long nothing at all may happen; an upload that still moves is not late. */
    val timeoutMs: Int,
    /** Over a new connection that is closed afterwards. */
    val freshConnection: Boolean,
    /** Sent as multipart/form-data instead of [body]. */
    val upload: FileUpload? = null,
    val agent: UserAgent = UserAgent.SULO,
    /** The Accept header, when the site answers differently without it. */
    val accept: String? = null,
    /** Goes into "Authorization: Bearer …", only at NEOSIA's data addresses. The platform never logs or keeps it. */
    val bearer: Secret? = null,
    /** The answer is a file to keep. */
    val save: FileSave? = null,
) {
    /** The address and the body can carry session keys, tokens and passwords, so neither is ever printed. */
    override fun toString(): String = "HttpRequest($method ${url.substringBefore('?')})"
}

/** A file the user picked. The core never holds its bytes: [reference] is what the platform opens to read them. */
public data class PickedFile(val name: String, val type: String, val size: Long, val reference: String)

public data class FormField(val name: String, val value: String) {
    override fun toString(): String = "FormField($name)"
}

/** The file goes first, under [fileField], then the fields in order. */
public data class FileUpload(val fileField: String, val file: PickedFile, val fields: List<FormField>)

public enum class HttpReplyKind {
    ANSWER,

    /** No answer at all: SIKOLA received nothing. */
    NETWORK_ERROR,

    /** No answer in time: SIKOLA may have received it. */
    TIMEOUT,

    /** The picked file cannot be opened (any more): nothing was sent. */
    FILE_UNREADABLE,

    /** The user stopped the download. */
    STOPPED,

    /** The file that came cannot be kept, most likely because the device is full. */
    FILE_NOT_KEPT,
}

public data class HttpReply(
    val kind: HttpReplyKind,
    val status: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    /** How much of [HttpRequest.save] was kept; null when the answer was no file. */
    val savedBytes: Long? = null,
) {
    public fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    public val isSuccess: Boolean get() = kind == HttpReplyKind.ANSWER && status in 200..299
    public val isRedirect: Boolean get() = kind == HttpReplyKind.ANSWER && status in 300..399

    /** Never the headers (cookies) or the body (tokens, the student's own data). */
    override fun toString(): String = "HttpReply($kind $status)"
}

/**
 * The device's network. Only the gate calls it, never two at a time for one domain. An implementation must let a
 * request finish even when nobody waits for it any more: SIKOLA ends the user's session when a request is cut off.
 * Only a download may be stopped, by its [DownloadProgress]: it is signed with the token and touches no session.
 */
public interface HttpClient {
    public suspend fun send(request: HttpRequest): HttpReply
}
