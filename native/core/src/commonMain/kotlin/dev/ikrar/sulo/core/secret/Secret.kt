package dev.ikrar.sulo.core.secret

/**
 * A password, a token or a session key. It prints as "***" wherever it ends up, and it has no serializer, so it cannot
 * slip into a log, an error or the store. Call [reveal] only where it is sent or put in the vault.
 */
public class Secret(private val value: String) {
    public fun reveal(): String = value

    public fun isSameAs(other: Secret?): Boolean = other != null && value == other.value

    override fun toString(): String = "***"
}
