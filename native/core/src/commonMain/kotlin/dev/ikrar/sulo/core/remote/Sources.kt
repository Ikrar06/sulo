package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.signin.SignInSite
import kotlinx.serialization.json.JsonElement

/** The keeper's pace: never faster than every three hours. */
private val KEEP_RANGE = 180..720

public data class SipakamaseSwitches(
    /** False: no request to SIPAKAMASE at all, not even the user's own refresh. */
    val enabled: Boolean,
    /** False: only the keeper stops. */
    val keep: Boolean,
    val keepIntervalMinutes: Int,
)

public data class SourceSwitches(val sipakamase: SipakamaseSwitches, /** The phone's scheduled NEOSIA visit. */ val neosiaVisit: Boolean)

internal fun parseSources(sources: JsonElement?): SourceSwitches {
    val sipakamase = sources.child("sipakamase")
    return SourceSwitches(
        SipakamaseSwitches(
            sipakamase.switch("enabled", default = true),
            sipakamase.switch("keep", default = true),
            sipakamase.numberIn("keepIntervalMinutes", KEEP_RANGE, KEEP_RANGE.first),
        ),
        neosiaVisit = sources.child("neosia").switch("scheduledVisit", default = true),
    )
}

/** What is in force: the global switch stops every source too. */
public fun sourcesOf(config: RemoteConfig): SourceSwitches {
    val parsed = parseSources(config.sources)
    if (config.enabled) return parsed
    return SourceSwitches(parsed.sipakamase.copy(enabled = false, keep = false), neosiaVisit = false)
}

/** The same for the screens: without it nothing of "Masuk otomatis" is shown for that site. */
public fun isAutoSignInAllowed(config: RemoteConfig, site: SignInSite): Boolean = mayAutoSignIn(config, site.id)

/** Whether Sulo may sign in to a site by itself. [site] is its name in the config. */
internal fun mayAutoSignIn(config: RemoteConfig, site: String): Boolean =
    config.enabled && config.sources.child(site).switch("autoSignIn", default = true) && (site != "sipakamase" || sourcesOf(config).sipakamase.enabled)
