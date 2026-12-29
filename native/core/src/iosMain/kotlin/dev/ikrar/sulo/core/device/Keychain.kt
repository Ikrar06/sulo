package dev.ikrar.sulo.core.device

import platform.Foundation.NSData

/** What the Keychain said: [status] is its own number, and [data] only comes with 0. */
public class KeychainAnswer(public val status: Int, public val data: NSData?)

/**
 * The Keychain and AES-GCM. Written in Swift, because CryptoKit speaks nothing else; what the numbers mean is decided
 * here. Every entry must be for this device only, never synchronised, and readable after the first unlock.
 */
public interface PhoneKeychain {
    public fun read(name: String): KeychainAnswer
    public fun write(name: String, data: NSData): Int
    public fun delete(name: String): Int

    /** Everything Sulo has there. */
    public fun deleteAll(): Int
    public fun freshKey(): NSData

    /** Bound to [name], so that one text cannot stand in for another. */
    public fun seal(text: NSData, key: NSData, name: String): NSData?

    /** Null when it is not what was sealed with this key and name. */
    public fun open(sealed: NSData, key: NSData, name: String): NSData?
}

private const val DONE = 0
private const val NOT_THERE = -25300

/**
 * Small secrets, each an entry of its own. The Keychain outlives the app: what an earlier installation left goes before
 * anything is read, and [marker] in the app's own space, which is deleted with it, says that this was done.
 */
public class KeychainTexts(private val keychain: PhoneKeychain, private val root: String) : SealedTexts {
    private val turn = newTurn()
    private val marker = "$root/installed"
    private var isOwn = false

    override fun read(name: String): String? = turn.hold { bytes(name)?.decodeToString() }

    override fun write(name: String, value: String?): Unit = turn.hold {
        if (value == null) delete(name) else keep(name, value.encodeToByteArray().toData())
    }

    /** The key for one kind of data. Only one that is really gone is replaced, never one that cannot be read now. */
    internal fun key(name: String, isNeeded: Boolean): NSData? = turn.hold {
        bytes(name)?.toData() ?: if (isNeeded) keychain.freshKey().also { keep(name, it) } else null
    }

    private fun bytes(name: String): ByteArray? {
        clean()
        val answer = keychain.read(name)
        return when (answer.status) {
            DONE -> answer.data?.toBytes() ?: throw PhoneTrouble("keychain: empty")
            NOT_THERE -> null
            else -> throw PhoneTrouble("keychain: ${answer.status}")
        }
    }

    private fun keep(name: String, data: NSData) {
        clean()
        requireDone(keychain.write(name, data))
    }

    private fun delete(name: String) {
        val status = keychain.delete(name)
        if (status != NOT_THERE) requireDone(status)
    }

    private fun clean() {
        if (isOwn) return
        if (!isThere(marker)) {
            val status = keychain.deleteAll()
            if (status != NOT_THERE) requireDone(status)
            openFolder(root)
            writeFile(marker, byteArrayOf())
        }
        isOwn = true
    }

    private fun requireDone(status: Int) {
        if (status != DONE) throw PhoneTrouble("keychain: $status")
    }
}

/** Larger texts in files of [folder], sealed with a key of their own that lies in the Keychain as [keyName]. */
public class SealedFolder(private val folder: String, private val keyName: String, private val texts: KeychainTexts, private val keychain: PhoneKeychain) : SealedTexts {
    private val turn = newTurn()

    override fun read(name: String): String? = turn.hold {
        val sealed = readFile(pathOf(name)) ?: return@hold null
        val key = texts.key(keyName, isNeeded = false) ?: return@hold null
        keychain.open(sealed.toData(), key, name)?.toBytes()?.decodeToString()
    }

    override fun write(name: String, value: String?): Unit = turn.hold {
        if (value == null) return@hold deleteFile(pathOf(name))
        val key = checkNotNull(texts.key(keyName, isNeeded = true))
        val sealed = keychain.seal(value.encodeToByteArray().toData(), key, name) ?: throw PhoneTrouble("cannot seal")
        openFolder(folder)
        writeFile(pathOf(name), sealed.toBytes())
    }

    private fun pathOf(name: String): String {
        require(NAME.matches(name)) { "not a name" }
        return "$folder/$name.sealed"
    }

    private companion object {
        val NAME = Regex("[a-z0-9.-]+")
    }
}
