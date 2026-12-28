package dev.ikrar.sulo.shared

public enum class Account(public val title: String, public val letter: String) {
    SIKOLA("SIKOLA", "S"),
    NEOSIA("NEOSIA", "N"),
    SIPAKAMASE("SIPAKAMASE", "M"),
}

/** [ENDED]: connected, but its page asks to sign in again. */
public enum class AccountStatus { CONNECTED, ENDED, NOT_CONNECTED }

/** Some sentences are true on one kind of phone only. */
/** [yours]: "HP-mu". An Android with a wide screen can be a tablet or an open foldable, so it is called neither. */
public enum class PhoneKind(internal val title: String, internal val yours: String, public val android: Boolean = false) {
    ANDROID("HP", "HP-mu", android = true),
    ANDROID_WIDE("perangkat", "perangkatmu", android = true),
    IPHONE("iPhone", "iPhone-mu"),
    IPAD("iPad", "iPad-mu"),
}

/** What the phone itself asks for. An iPhone without Face ID or Touch ID set up still has its passcode; Sulo never has a code of its own. */
public enum class LockWay { ANDROID, FACE_ID, TOUCH_ID, PASSCODE }

/** A request that went wrong: codes only, never an address, an argument or an answer. */
public data class Failure(val at: Long, val what: String, val how: String)

/** [button] empty: nothing to press, the pill "Terhubung" stands there. */
public data class AccountRow(
    val account: Account,
    val status: AccountStatus,
    val line: String,
    val button: String,
    /** The card on its own page: "Terhubung" with when it was read. */
    val head: String,
    val headLine: String,
    val headButton: String,
)

/** What the pages behind "Kamu" show; [settings] says how every switch stands. */
public data class YouState(
    val settings: Settings,
    val name: String,
    val initial: String,
    val updated: String,
    val accounts: List<AccountRow>,
    val remindersLine: String,
    val lockLine: String,
    val watchLine: String,
    val kindsLine: String,
    val morningLine: String,
    val quietLine: String,
    /** "14 berkas, 48 MB di HP ini". */
    val savedLine: String,
    val hasSaved: Boolean,
    /** Behind Sulo's own switch each: without it the row is not there. */
    val canTick: Boolean,
    val canOwn: Boolean,
    /** The phone lets nothing of Sulo through. */
    val noticesOff: Boolean,
    val refreshing: Boolean,
    /** The student has left and everything is gone. */
    val signedOut: Boolean,
    /** A short message, gone by itself. */
    val notice: String,
) {
    public fun row(account: Account): AccountRow = accounts.first { it.account == account }
}
