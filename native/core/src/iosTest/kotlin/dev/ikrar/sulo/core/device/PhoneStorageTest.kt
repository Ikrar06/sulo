package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileFolder
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory

/** Outlives the "app", as the real one does. Its sealing is no real one, but it is bound to the key and the name. */
private class FakeKeychain : PhoneKeychain {
    val entries = mutableMapOf<String, ByteArray>()
    var trouble = 0

    override fun read(name: String): KeychainAnswer =
        if (trouble != 0) KeychainAnswer(trouble, null) else entries[name]?.let { KeychainAnswer(0, it.toData()) } ?: KeychainAnswer(-25300, null)

    override fun write(name: String, data: NSData): Int = trouble.also { if (it == 0) entries[name] = data.toBytes() }
    override fun delete(name: String): Int = if (trouble != 0) trouble else if (entries.remove(name) == null) -25300 else 0
    override fun deleteAll(): Int = trouble.also { if (it == 0) entries.clear() }
    override fun freshKey(): NSData = Random.nextBytes(32).toData()
    override fun seal(text: NSData, key: NSData, name: String): NSData = (mark(key, name) + turned(text.toBytes(), key.toBytes())).toData()

    override fun open(sealed: NSData, key: NSData, name: String): NSData? {
        val all = sealed.toBytes()
        val mark = mark(key, name)
        if (all.size < mark.size || !all.copyOf(mark.size).contentEquals(mark)) return null
        return turned(all.copyOfRange(mark.size, all.size), key.toBytes()).toData()
    }

    private fun mark(key: NSData, name: String) = byteArrayOf((key.toBytes().contentHashCode() * 31 + name.hashCode()).toByte(), 7)
    private fun turned(text: ByteArray, key: ByteArray) = ByteArray(text.size) { (text[it].toInt() xor key[it % key.size].toInt()).toByte() }
}

class PhoneStorageTest {
    private val root = NSTemporaryDirectory().trimEnd('/') + "/sulo-" + Random.nextLong().toULong()
    private val keychain = FakeKeychain()
    private fun store() = FileStore("$root/data")
    private fun texts() = KeychainTexts(keychain, root)
    private fun sealed() = SplitStore(store(), SealedStore(SealedFolder("$root/neosia", "key-neosia", texts(), keychain)), "neosia:")

    @AfterTest
    fun clean() = deleteFile(root)

    @Test
    fun whatIsWrittenIsThereAfterARestart() = runBlocking {
        val store = store()
        store.set("u:7:tasks", "[\"é\"]")
        store.set("u:7:ownTasks", "[]")
        store.set("u:71:tasks", "")
        store.set("aneh/../%2F *", "x")
        store.remove(listOf("u:7:ownTasks", "tidak ada"))
        for (one in listOf(store, store())) {
            assertEquals("[\"é\"]", one.get("u:7:tasks"))
            assertEquals("", one.get("u:71:tasks"))
            assertNull(one.get("u:7:ownTasks"))
            assertEquals("x", one.get("aneh/../%2F *"))
            assertEquals(listOf("u:7:tasks"), one.keys("u:7:"))
        }
        assertEquals(3, namesIn("$root/data").size)
    }

    /** "Nothing there" would let the next write replace the student's data. */
    @Test
    fun whatCannotBeReadIsNotNothing() = runBlocking<Unit> {
        openFolder("$root/data/u%3A7%3AownTasks.json")
        assertFailsWith<PhoneTrouble> { store().get("u:7:ownTasks") }
    }

    @Test
    fun manyAtOnce() = runBlocking {
        val store = store()
        (1..40).map { launch(Dispatchers.Default) { store.set("k$it", "$it") } }.forEach { it.join() }
        assertEquals((1..40).map { "$it" }.toSet(), (1..40).mapNotNull { store().get("k$it") }.toSet())
    }

    @Test
    fun aShelfHasOnlyWholeFilesUnderTheCoresNames() = runBlocking<Unit> {
        val shelf = FolderShelf(root)
        writeFile(shelf.halfOf(FileFolder.SKY, "ab-1.webp"), byteArrayOf(1, 2))
        shelf.keep(FileFolder.SKY, "ab-1.webp")
        writeFile(shelf.halfOf(FileFolder.SKY, "ef.webp"), byteArrayOf(1))
        assertEquals(listOf("ab-1.webp"), shelf.names(FileFolder.SKY))
        assertEquals(emptyList(), shelf.names(FileFolder.MATERIALS))
        assertContentEquals(byteArrayOf(1, 2), shelf.read(FileFolder.SKY, "ab-1.webp"))
        assertNull(shelf.read(FileFolder.SKY, "cd.webp"))
        for (name in listOf("../a", "a/b", "", ".", "a.b.c")) assertFailsWith<IllegalArgumentException> { shelf.pathOf(FileFolder.SKY, name) }
        shelf.remove(FileFolder.SKY, shelf.names(FileFolder.SKY))
        assertEquals(emptyList(), namesIn("$root/sky"))
    }

    @Test
    fun whatIsSealedCanBeReadByNobodyElse() = runBlocking {
        sealed().run { set("neosia:snap:x", "\"JEBAKAN\""); set("u:7:tasks", "[]") }
        assertEquals("\"JEBAKAN\"", sealed().get("neosia:snap:x"))
        assertEquals(1, namesIn("$root/data").size)
        val file = readFile("$root/neosia/data.sealed")!!.decodeToString()
        assertFalse("JEBAKAN" in file || "snap" in file)
        keychain.entries.remove("key-neosia")
        assertNull(sealed().get("neosia:snap:x"))
        sealed().set("neosia:b", "2")
        assertEquals("2", sealed().get("neosia:b"))
    }

    /** Just after the phone started nothing can be read: that is no reason to make a new key or to call it empty. */
    @Test
    fun aLockedKeychainIsTroubleAndLosesNothing() = runBlocking {
        texts().write("sikola-token", "JEBAKAN")
        sealed().set("neosia:a", "1")
        keychain.trouble = -25308
        assertFailsWith<PhoneTrouble> { texts().read("sikola-token") }
        assertFailsWith<PhoneTrouble> { sealed().get("neosia:a") }
        assertFailsWith<PhoneTrouble> { sealed().set("neosia:b", "2") }
        sealed().clear(emptySet())
        keychain.trouble = 0
        assertEquals("JEBAKAN", texts().read("sikola-token"))
        assertEquals(emptyList(), sealed().keys(""))
    }

    /** iOS keeps the Keychain when the app is deleted. */
    @Test
    fun whatAnEarlierInstallationLeftIsNeverRead() {
        texts().write("sikola-token", "JEBAKAN")
        assertEquals("JEBAKAN", texts().read("sikola-token"))
        deleteFile(root)
        keychain.trouble = -25308
        assertFailsWith<PhoneTrouble> { texts().read("sikola-token") }
        keychain.trouble = 0
        assertNull(texts().read("sikola-token"))
        assertTrue(keychain.entries.isEmpty())
    }
}
