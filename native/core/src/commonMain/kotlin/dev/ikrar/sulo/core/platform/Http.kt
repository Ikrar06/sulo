package dev.ikrar.sulo.core.platform

/** How the platform's own cache may take part. */
public enum class CachePolicy { DEFAULT, REVALIDATE, NO_STORE }

/** One request, complete: the platform sends it as it is and adds only its cookies and Sulo's own User-Agent. */
public data class HttpRequest(
    val url: String,
    val method: String,
    val contentType: String?,
    val body: String?,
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
)

/** A file the user picked. The core never holds its bytes: [reference] is what the platform opens to read them. */
public data class PickedFile(val name: String, val type: String, val size: Long, val reference: String)

public data class FormField(val name: String, val value: String)

/** The file goes first, under [fileField], then the fields in order. */
public data class FileUpload(val fileField: String, val file: PickedFile, val fields: List<FormField>)

public enum class HttpReplyKind {
    ANSWER,

    /** No answer at all: SIKOLA received nothing. */
    NETWORK_ERROR,

    /** No answer in time: SIKOLA may have received it. */
    TIMEOUT,
}

public data class HttpReply(
    val kind: HttpReplyKind,
    val status: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
) {
    public fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    public val isSuccess: Boolean get() = kind == HttpReplyKind.ANSWER && status in 200..299
    public val isRedirect: Boolean get() = kind == HttpReplyKind.ANSWER && status in 300..399
}

/**
 * The device's network. Only the gate calls it, never two at a time for one domain. An implementation must let a
 * request finish even when nobody waits for it any more: SIKOLA ends the user's session when a request is cut off.
 */
public interface HttpClient {
    public suspend fun send(request: HttpRequest): HttpReply
}
