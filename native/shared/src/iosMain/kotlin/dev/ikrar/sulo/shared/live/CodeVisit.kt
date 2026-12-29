package dev.ikrar.sulo.shared.live

import kotlinx.coroutines.CompletableDeferred

/**
 * One visit to SIKOLA's page for a typed code, from the tap to when it is closed. [onOpen] is given the page and the cookies
 * to open it with; it is not called any more once the visit was closed. Main thread only.
 */
public class CodeVisit(private val onOpen: (url: String, cookies: Map<String, String>) -> Unit) {
    private val closed = CompletableDeferred<String?>()

    /** From then on no cookie goes into the web view any more. */
    public val isClosed: Boolean get() = closed.isCompleted

    internal suspend fun show(url: String, cookies: Map<String, String>): String? {
        if (!isClosed) onOpen(url, cookies)
        return closed.await()
    }

    /** However the visit ends, given up on by the core included. [cookies]: those of the web view, null when SIKOLA asked to sign in. Only the first call counts. */
    public fun close(cookies: String?) {
        closed.complete(cookies)
    }
}
