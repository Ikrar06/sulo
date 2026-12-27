package dev.ikrar.sulo.core.notify

/** The user's choice in the settings. [file] is the sound's name in the app, "default" the phone's own, null none. */
public enum class NotifySound(public val key: String, internal val tag: String, public val file: String?) {
    SOUND_1("sound1", "suara1", "sulo_notif_1"),
    SOUND_2("sound2", "suara2", "sulo_notif_2"),
    SOUND_3("sound3", "suara3", "sulo_notif_3"),
    SOUND_4("sound4", "suara4", "sulo_notif_4"),
    DEVICE("device", "bawaan", "default"),
    SILENT("silent", "senyap", null),
}

public val DEFAULT_NOTIFY_SOUND: NotifySound = NotifySound.SOUND_1

/** Kinds of notification the user can set apart in the phone's settings. Only [isSounded] ones follow the sound. */
public enum class ChannelKind(internal val id: String, internal val isSounded: Boolean = false) {
    /** Deadlines, the academic calendar and KRS. */
    DUE("sulo_tenggat", isSounded = true),

    /** What background watching found. */
    NEWS("sulo_kabar", isSounded = true),
    MORNING("sulo_pagi"),
    SESSION("sulo_sesi"),

    /** Watching stopped by itself. */
    PAUSED("sulo_jeda"),

    /** Has an id, but no channel until such a notification exists. */
    RELEASE("sulo_versi"),
}

public data class Channel(
    val id: String,
    val kind: ChannelKind,
    val sound: String?,
    /** False: never a sound and never a vibration. */
    val isLoud: Boolean,
)

public data class ChannelChanges(val create: List<Channel>, val remove: List<String>)

private const val OWN_PREFIX = "sulo_"

/** From the notification plugin of 1.x. */
private const val OLD_CATCH_ALL = "default"

/** The sound is part of the id, because Android never changes the sound of a channel that exists. */
public fun channelId(kind: ChannelKind, sound: NotifySound): String = if (kind.isSounded) "${kind.id}_${sound.tag}" else kind.id

public fun channelsFor(sound: NotifySound): List<Channel> = (ChannelKind.entries - ChannelKind.RELEASE).map { kind ->
    Channel(channelId(kind, sound), kind, sound.file.takeIf { kind.isSounded }, isLoud = kind.isSounded && sound.file != null)
}

/** By the id's first part (see notificationId). An id nobody knows is a reminder. */
public fun channelKindOf(notificationId: String): ChannelKind = when (notificationId.substringBefore('|')) {
    "changes", "changes_summary" -> ChannelKind.NEWS
    "morning" -> ChannelKind.MORNING
    "session" -> ChannelKind.SESSION
    "watch" -> ChannelKind.PAUSED
    "release" -> ChannelKind.RELEASE
    else -> ChannelKind.DUE
}

/** A channel that exists is left alone, whatever the user set for it; Sulo's others are removed. */
public fun channelChanges(existing: List<String>, sound: NotifySound): ChannelChanges {
    val wanted = channelsFor(sound)
    val ids = wanted.map { it.id }.toSet()
    val old = existing.distinct().filter { it !in ids && (it.startsWith(OWN_PREFIX) || it == OLD_CATCH_ALL) }
    return ChannelChanges(wanted.filter { it.id !in existing }, old.sorted())
}

private const val MOST_NUMERIC_IDS = 2_000_000_000L

/** Android wants a number; the same id always gives the same one. */
public fun numericId(notificationId: String): Int {
    val hash = notificationId.fold(0) { hash, char -> 31 * hash + char.code }
    val size = if (hash < 0) -hash.toLong() else hash.toLong()
    return (size % MOST_NUMERIC_IDS).toInt()
}
