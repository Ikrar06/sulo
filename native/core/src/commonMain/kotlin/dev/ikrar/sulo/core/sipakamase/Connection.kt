package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public enum class ConnectionState {
    @SerialName("off") OFF,
    @SerialName("needs_login") NEEDS_LOGIN,

    /** Something still changes there, so the session is kept. */
    @SerialName("live") LIVE,

    /** Nothing to wait for: the session may end. */
    @SerialName("resting") RESTING,

    /** Sulo was not opened for a week. */
    @SerialName("paused_idle") PAUSED_IDLE,

    /** Stopped for everyone by the public config. */
    @SerialName("paused_remote") PAUSED_REMOTE,

    /** The pages changed. The session itself still works, so it is kept. */
    @SerialName("broken") BROKEN,
}

@Serializable
public enum class ConnectionEvent {
    @SerialName("connect") CONNECT,
    @SerialName("read_ok") READ_OK,
    @SerialName("login_page") LOGIN_PAGE,
    @SerialName("read_shape") READ_CHANGED,
    @SerialName("idle_days") IDLE_DAYS,
    @SerialName("remote_off") REMOTE_OFF,
    @SerialName("remote_on") REMOTE_ON,
    @SerialName("disconnect") DISCONNECT,
}

@Serializable
public data class Connection(
    val state: ConnectionState,
    val since: Long,
    val cause: ConnectionEvent?,
    /** Where it goes on once the config allows it again. */
    val beforeRemote: ConnectionState? = null,
) {
    /** The keeper may read. */
    internal val isKept: Boolean get() = state == ConnectionState.LIVE || state == ConnectionState.BROKEN

    /** Sulo 2.0.0 also looks while nothing is waited for: a friend may add an activity. */
    internal val mayCheck: Boolean get() = isKept || state == ConnectionState.RESTING

    public companion object {
        public val OFF: Connection = Connection(ConnectionState.OFF, 0, null)
    }
}

private const val CONNECTION_KEY = "${SIPAKAMASE_DATA_PREFIX}connection"

/** [isWaiting] matters for READ_OK only. The same connection comes back when nothing changes. */
internal fun Connection.after(event: ConnectionEvent, now: Long, isWaiting: Boolean = false): Connection {
    val next = nextState(event, isWaiting)
    if (next == null || next == state) return this
    return Connection(next, now, event, beforeRemote = state.takeIf { next == ConnectionState.PAUSED_REMOTE })
}

private fun Connection.nextState(event: ConnectionEvent, isWaiting: Boolean): ConnectionState? = when {
    event == ConnectionEvent.DISCONNECT -> ConnectionState.OFF
    state == ConnectionState.OFF -> ConnectionState.NEEDS_LOGIN.takeIf { event == ConnectionEvent.CONNECT }
    event == ConnectionEvent.REMOTE_OFF -> ConnectionState.PAUSED_REMOTE
    state == ConnectionState.PAUSED_REMOTE -> (beforeRemote ?: ConnectionState.NEEDS_LOGIN).takeIf { event == ConnectionEvent.REMOTE_ON }
    state == ConnectionState.PAUSED_IDLE -> ConnectionState.NEEDS_LOGIN.takeIf { event == ConnectionEvent.CONNECT }
    event == ConnectionEvent.IDLE_DAYS -> ConnectionState.PAUSED_IDLE
    event == ConnectionEvent.LOGIN_PAGE -> ConnectionState.NEEDS_LOGIN
    event == ConnectionEvent.READ_OK -> if (isWaiting) ConnectionState.LIVE else ConnectionState.RESTING
    event == ConnectionEvent.READ_CHANGED -> ConnectionState.BROKEN
    else -> null
}

/** OFF while the module is off, whatever is stored. */
public suspend fun readConnection(store: KeyValueStore): Connection {
    if (!isSipakamaseOn(store)) return Connection.OFF
    return store.readJson<Connection>(CONNECTION_KEY) ?: Connection(ConnectionState.NEEDS_LOGIN, 0, ConnectionEvent.CONNECT)
}

internal suspend fun writeConnection(store: KeyValueStore, connection: Connection): Unit = store.writeJson(CONNECTION_KEY, connection)
