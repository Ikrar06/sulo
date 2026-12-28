package dev.ikrar.sulo.core.net

import dev.ikrar.sulo.core.neosia.NEOSIA_READ_PATHS
import dev.ikrar.sulo.core.platform.CachePolicy
import dev.ikrar.sulo.core.request.BACKOFF_KEY
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_ORIGIN
import dev.ikrar.sulo.core.sipakamase.SIPAKAMASE_READ_PATHS

/** The systems Sulo knows, each with its own queue, backoff and fixed rules. */
public enum class Domain(
    public val id: String,
    internal val origins: List<String>,
    internal val backoffKey: String,
    internal val sendsCookies: Boolean,
    internal val followsRedirects: Boolean,
    internal val cache: CachePolicy,
    /** When set: only these exact paths, without a query, and only GET. */
    internal val readOnlyPaths: List<String>?,
    /** The one address a password may go to, and nothing else may (owner's decision, 25 Dec 2026). */
    internal val signInUrl: String? = null,
    /** Data only for who switched "Masuk otomatis" on: without the token of that sign-in nothing is sent. */
    internal val needsBearer: Boolean = false,
) {
    SIKOLA(
        id = "sikola",
        origins = listOf(Limits.SIKOLA_ORIGIN),
        backoffKey = BACKOFF_KEY,
        sendsCookies = true,
        followsRedirects = false,
        cache = CachePolicy.DEFAULT,
        readOnlyPaths = null,
        signInUrl = "${Limits.SIKOLA_ORIGIN}/login/token.php",
    ),

    /** The public data repository: no cookies and nothing that names the user. */
    SULO_DATA(
        id = "sulo-data",
        origins = listOf("https://ikrar06.github.io"),
        backoffKey = "global:backoff:sulo-data",
        sendsCookies = false,
        followsRedirects = true,
        cache = CachePolicy.REVALIDATE,
        readOnlyPaths = null,
    ),
    SIPAKAMASE(
        id = "sipakamase",
        origins = listOf(SIPAKAMASE_ORIGIN),
        backoffKey = "global:backoff:sipakamase",
        sendsCookies = true,
        followsRedirects = false,
        cache = CachePolicy.NO_STORE,
        readOnlyPaths = SIPAKAMASE_READ_PATHS,
        signInUrl = "$SIPAKAMASE_ORIGIN/login",
    ),

    /** Read directly only with "Masuk otomatis" (owner's decision, 25 Dec 2026); else its data comes from its own pages. */
    NEOSIA(
        id = "neosia",
        origins = listOf("https://neosia.unhas.ac.id", "https://api.neosia.unhas.ac.id"),
        backoffKey = "global:backoff:neosia",
        sendsCookies = false,
        followsRedirects = false,
        cache = CachePolicy.NO_STORE,
        readOnlyPaths = NEOSIA_READ_PATHS,
        signInUrl = "https://api.neosia.unhas.ac.id/oauth/token",
        needsBearer = true,
    ),
}

/** The domain an address belongs to, or null when Sulo may not contact it at all. Exact origins, no lookalikes. */
public fun domainOf(url: String): Domain? {
    val origin = Address.parse(url)?.origin ?: return null
    return Domain.entries.firstOrNull { origin in it.origins }
}

internal fun isAllowedReadOnly(address: Address, method: String, hasBody: Boolean, paths: List<String>): Boolean =
    method == "GET" && !hasBody && address.query.isEmpty() && address.fragment.isEmpty() && address.path in paths
