package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.platform.FileFolder
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class FileStoreTest {
    private val root = Files.createTempDirectory("sulo").toFile()
    private val folder = File(root, "data")
    private fun again() = FileStore(folder)

    @AfterTest
    fun clean() { root.deleteRecursively() }

    @Test
    fun whatIsWrittenIsThereAfterARestart() = runBlocking {
        val store = again()
        store.set("u:7:tasks", "[\"é\"]")
        store.set("u:7:ownTasks", "[]")
        store.set("u:71:tasks", "[1]")
        store.set("aneh/../%2F *", "x")
        store.remove(listOf("u:7:ownTasks", "tidak ada"))
        for (one in listOf(store, again())) {
            assertEquals("[\"é\"]", one.get("u:7:tasks"))
            assertNull(one.get("u:7:ownTasks"))
            assertEquals("x", one.get("aneh/../%2F *"))
            assertEquals(listOf("u:7:tasks"), one.keys("u:7:"))
        }
        assertEquals(folder.listFiles()!!.size, root.walk().count { it.isFile })
    }

    @Test
    fun aWriteThatWasCutOffLeavesTheOldValue() = runBlocking {
        again().set("a", "lama")
        File(folder, "a.json.tmp").writeText("sete")
        assertEquals("lama", again().get("a"))
        assertEquals(listOf("a"), again().keys(""))
    }

    /** "Nothing there" would let the next write replace the student's data. */
    @Test
    fun whatCannotBeReadIsNotNothing() = runBlocking<Unit> {
        File(folder, "u%3A7%3AownTasks.json").mkdirs()
        assertFailsWith<Exception> { again().get("u:7:ownTasks") }
    }

    @Test
    fun manyAtOnce() = runBlocking {
        val store = again()
        val all = (1..40).map { launch(Dispatchers.Default) { store.set("k$it", "$it") } }
        all.forEach { it.join() }
        assertEquals((1..40).map { "$it" }.toSet(), (1..40).mapNotNull { again().get("k$it") }.toSet())
    }

    @Test
    fun aShelfHasOnlyWholeFilesUnderTheCoresNames() = runBlocking<Unit> {
        val shelf = FolderShelf(root)
        shelf.keep(FileFolder.SKY, "ab-1.webp") { it.write(byteArrayOf(1, 2)) }
        assertFailsWith<IllegalStateException> { shelf.keep(FileFolder.SKY, "cd.webp") { it.write(1); error("cut off") } }
        File(root, "sky/ef.webp.tmp").writeText("half")
        assertEquals(listOf("ab-1.webp"), shelf.names(FileFolder.SKY))
        assertEquals(emptyList(), shelf.names(FileFolder.MATERIALS))
        assertContentEquals(byteArrayOf(1, 2), shelf.read(FileFolder.SKY, "ab-1.webp"))
        assertNull(shelf.read(FileFolder.SKY, "cd.webp"))
        for (name in listOf("../a", "a/b", "", ".", "a.b.c")) assertFailsWith<IllegalArgumentException> { shelf.fileOf(FileFolder.SKY, name) }
        shelf.remove(FileFolder.SKY, shelf.names(FileFolder.SKY))
        assertEquals(0, File(root, "sky").list()!!.size)
    }
}
