package dev.ikrar.sulo.core.watch

import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.platform.HttpReplyKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.KeepAlive
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.remote.parseKeepAlive
import dev.ikrar.sulo.core.remote.parseRelease
import dev.ikrar.sulo.core.remote.parseRemoteConfig
import dev.ikrar.sulo.core.remote.parseSources
import dev.ikrar.sulo.core.remote.readRemoteConfig
import kotlinx.serialization.Serializable

private const val HOUR = 3600L
private const val READ_GAP_SEC = 6 * HOUR
private const val CONFIG_MAX_AGE_SEC = 72 * HOUR
private const val APP_PAUSE_SEC = 7 * 24 * HOUR

/** While held, the worker wakes only to read the config again. */
public const val HOLD_INTERVAL_MIN: Int = 360

/** The part of the public config that background watching obeys. */
@Serializable
public data class WorkerConfig(
    val globalEnabled: Boolean,
    val keepAlive: KeepAlive,
    /** Null without a required update. */
    val minVersionCode: Int? = null,
    /** When it becomes required; null for at once. */
    val minVersionFrom: Long? = null,
    val sipakamaseKeep: Boolean = true,
)

internal fun workerConfig(config: RemoteConfig): WorkerConfig {
    val release = parseRelease(config.mobile)?.takeIf { it.minVersionCode > 0 }
    val sipakamase = parseSources(config.sources).sipakamase
    return WorkerConfig(
        config.enabled, parseKeepAlive(config.mobile), release?.minVersionCode, release?.requiredFrom,
        sipakamaseKeep = sipakamase.enabled && sipakamase.keep,
    )
}

public enum class ConfigReadKind {
    OK,

    /** The last good one still holds. */
    NOT_MODIFIED,

    /** Never permission: the last good one ages. */
    FAILED,
}

public class ConfigRead internal constructor(public val kind: ConfigReadKind, public val config: WorkerConfig? = null)

public fun readWorkerConfig(reply: HttpReply): ConfigRead {
    if (reply.kind != HttpReplyKind.ANSWER) return ConfigRead(ConfigReadKind.FAILED)
    if (reply.status == 304) return ConfigRead(ConfigReadKind.NOT_MODIFIED)
    val config = if (reply.status == 200) parseRemoteConfig(reply.body, readAt = 0) else null
    return if (config == null) ConfigRead(ConfigReadKind.FAILED) else ConfigRead(ConfigReadKind.OK, workerConfig(config))
}

/** The app's own reads count too. */
public fun isConfigReadDue(lastReadAt: Long, now: Long): Boolean = now - lastReadAt >= READ_GAP_SEC

public class RemoteState(
    public val now: Long,
    /** When the app last wrote a plan, which it does whenever it is open. */
    public val lastAppAt: Long,
    /** The last good read, the worker's or the app's; 0 for never. */
    public val configOkAt: Long,
    public val config: WorkerConfig?,
    /** Null: not compared. */
    public val installedCode: Int? = null,
)

public enum class HoldReason { NO_CONFIG, STALE_CONFIG, UPDATE_REQUIRED, GLOBAL_OFF, KEEPALIVE_OFF }

public enum class WatchAction {
    /** The app was not opened for a week: stop, with one notification. */
    PAUSE,

    /** Nothing to SIKOLA; read the config again in [HOLD_INTERVAL_MIN]. */
    HOLD,
    CHECK,
}

public data class WatchDecision(val action: WatchAction, val reason: HoldReason? = null, /** CHECK. */ val pace: KeepAlive? = null)

/** What the worker may do now, after a read of the config that was due. */
public fun decideWatch(state: RemoteState): WatchDecision {
    if (state.now - state.lastAppAt >= APP_PAUSE_SEC) return WatchDecision(WatchAction.PAUSE)
    val reason = holdReason(state)
    if (reason != null) return WatchDecision(WatchAction.HOLD, reason)
    return WatchDecision(WatchAction.CHECK, pace = state.config?.keepAlive)
}

internal fun holdReason(state: RemoteState): HoldReason? {
    val config = state.config
    return when {
        config == null || state.configOkAt <= 0 -> HoldReason.NO_CONFIG
        state.now - state.configOkAt >= CONFIG_MAX_AGE_SEC -> HoldReason.STALE_CONFIG
        isUpdateRequired(config, state) -> HoldReason.UPDATE_REQUIRED
        !config.globalEnabled -> HoldReason.GLOBAL_OFF
        !config.keepAlive.enabled -> HoldReason.KEEPALIVE_OFF
        else -> null
    }
}

private fun isUpdateRequired(config: WorkerConfig, state: RemoteState): Boolean {
    if (config.minVersionCode == null || state.installedCode == null) return false
    return state.installedCode < config.minVersionCode && state.now >= (config.minVersionFrom ?: 0)
}

/** True once a newer app is required: then nothing leaves for SIKOLA until the student has it. */
public suspend fun isUpdateRequired(store: KeyValueStore, now: Long, installedCode: Int): Boolean =
    isUpdateRequired(workerConfig(readRemoteConfig(store)), RemoteState(now, now, now, config = null, installedCode))
