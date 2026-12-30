package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.neosia.CAPTURE_TYPE
import dev.ikrar.sulo.core.neosia.MAX_CAPTURE_CHARS
import dev.ikrar.sulo.core.neosia.NeosiaPage
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.withContext

/** One of NEOSIA's pages that is opened to be read. */
public class NeosiaStop internal constructor(internal val page: NeosiaPage, public val address: String)

/**
 * NEOSIA's own pages in the app's web view: first signing in, then the few that hold what Sulo shows. Sulo asks NEOSIA
 * for nothing: [script] passes on, already cut down to what is kept, what those pages asked for themselves. It never goes
 * into the sign-in page.
 */
public class NeosiaWeb internal constructor(
    private val live: LiveSulo,
    public val origin: String,
    public val script: String,
    private val forget: suspend () -> Unit,
    /** Where the pages live. Swift may come from any thread. */
    private val main: CoroutineContext = EmptyCoroutineContext,
) {
    public val login: String get() = at(NeosiaPage.LOGIN)

    /** Nothing else is followed inside Sulo. */
    public fun isHere(url: String?): Boolean = url != null && (url == origin || url.startsWith("$origin/"))

    public fun isLogin(url: String?): Boolean {
        if (url == null || !isHere(url)) return false
        val path = url.removePrefix(origin).substringBefore('?').substringBefore('#')
        return path == "/login" || path.startsWith("/login/")
    }

    /** Only the script's own words, from NEOSIA's page itself, and never while that is the sign-in. */
    public fun accepts(from: String, isMainFrame: Boolean, pageUrl: String?, message: String?): Boolean =
        from.trimEnd('/') == origin && isMainFrame && isHere(pageUrl) && !isLogin(pageUrl) &&
            message != null && message.length <= MAX_CAPTURE_CHARS && message.startsWith("{") && "\"$CAPTURE_TYPE\"" in message

    /** Before the sign-in page: a session left by someone before is not taken for this student's. */
    public suspend fun begin(): Unit = withContext(main) { live.neosiaBegins(forget) }

    /** The pages were closed. Who did not get as far as [signedIn] leaves no session behind, and this outlives the screen. */
    public fun left(): Unit = live.neosiaLeft(forget)

    public suspend fun signedIn(): Unit = withContext(main) { live.neosiaSignedIn() }
    public suspend fun wantsSignIn(): Unit = withContext(main) { live.neosiaWantsSignIn() }

    /** Null: everything that can be there is. */
    public suspend fun next(opened: List<NeosiaStop>): NeosiaStop? =
        withContext(main) { live.neosiaPage(opened.map { it.page }.toSet())?.let { NeosiaStop(it, at(it)) } }

    /** True: nothing more is expected of [stop]. */
    public suspend fun told(stop: NeosiaStop, message: String): Boolean = withContext(main) { live.neosiaTold(stop.page, message) }

    public suspend fun show(): Unit = withContext(main) { live.showRead() }

    private fun at(page: NeosiaPage): String = origin + page.url.removePrefix(dev.ikrar.sulo.core.neosia.NEOSIA_ORIGIN)

    public companion object {
        /** What the script calls to pass something on. */
        public const val PORT: String = "SuloNeosia"
    }
}
