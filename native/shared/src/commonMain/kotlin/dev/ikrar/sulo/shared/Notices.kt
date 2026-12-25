package dev.ikrar.sulo.shared

/** What keeps Sulo from reading SIKOLA, the one to be told first standing first. The last data stays on every page. */
public enum class TroubleKind { STOPPED, SESSION_ENDED, OFFLINE, CHANGED, NEEDS_SIKOLA, RESTING, UNREACHABLE }

/** [words]: only when the owner stopped Sulo and said why. */
public data class Trouble(val kind: TroubleKind, val words: String = "")

/** Most pressing first. */
public enum class BroadcastLevel { IMPORTANT, TROUBLE, INFO }

public enum class BroadcastAction { NONE, OPEN_SIKOLA, OPEN_UPDATE }

/** A message from the owner, already checked, meant for this app and version, and in the student's language. Never a notification. */
public data class Broadcast(
    val id: String,
    val level: BroadcastLevel,
    val title: String,
    val line: String,
    /** Parts are kept apart by an empty line. */
    val body: String,
    val start: Long,
    /** Exclusive. */
    val end: Long,
    val action: BroadcastAction = BroadcastAction.NONE,
)

/** A newer Sulo than this one. Sulo never downloads or installs it by itself. */
public data class NewVersion(
    /** "2.1" */
    val name: String,
    val code: Int,
    /** One or two sentences, from Sulo's public data. */
    val notes: String,
    /** This version must go. */
    val required: Boolean = false,
    /** From when on. Null: at once. */
    val requiredFrom: Long? = null,
    /** The last data may still be looked at when it is too late. */
    val readOnlyAllowed: Boolean = false,
    val link: String = "",
)

/** What a button does. The first ones lead out of the store: the screen has to do them. */
public enum class NoticeAct {
    OPEN_SIKOLA, SIGN_IN, DOWNLOAD, SEND_LINK, SHOW_HOW, OPEN_COURSES, OPEN_FORM, OPEN_ALL_NEW,

    /** Opens the sheet that belongs to [NoticeButton.target]. */
    READ,
    OPEN_GATE, READ_ONLY,

    /** Gone for good; a message stays in Kabar until it ends. */
    CLOSE,

    /** Comes back after some days. */
    LATER,

    /** Only the sheet goes. */
    LEAVE,
    ;

    public val leadsOut: Boolean get() = this < READ
}

public data class NoticeButton(val label: String, val act: NoticeAct, val target: String = "", /** The orange one. */ val main: Boolean = false)

/** The one row over "Nanti hari ini". A tap anywhere on it does [open]. */
public data class NoticeRow(
    val id: String,
    val icon: TodayIcon,
    val title: String,
    val line: String,
    val open: NoticeButton?,
    /** Named on the row. Null: a cross when it [closes], else nothing. */
    val button: NoticeButton? = null,
    val closes: Boolean = false,
)

public data class NoticeSheet(
    val id: String,
    val title: String,
    /** Small, under the title. */
    val line: String,
    val body: List<String>,
    /** "Yang baru": each with its picture. */
    val things: List<NewThing>,
    val buttons: List<NoticeButton>,
)

/** "Sulo perlu diperbarui", over everything. */
public data class UpdateGate(val title: String, val line: String, val buttons: List<NoticeButton>)

public data class NoticeState(
    val gate: UpdateGate? = null,
    /** The card on the sky. */
    val trouble: TodayCard? = null,
    /** The same trouble as a row, while the card belongs to a running class. */
    val troubleRow: NoticeRow? = null,
    val row: NoticeRow? = null,
    val sheet: NoticeSheet? = null,
    /** On "Tentang Sulo", for as long as there is a newer one. */
    val newer: NoticeRow? = null,
    /** Where "Unduh versi baru" and "Kirim tautan" lead. */
    val updateLink: String = "",
)
