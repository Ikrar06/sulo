package dev.ikrar.sulo.core.device

import java.nio.file.Files
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private class OneKey : SealKey {
    var key: SecretKey? = null
    override fun existing(): SecretKey? = key
    override fun existingOrNew(): SecretKey = key ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
}

class SealedStoreTest {
    private val root = Files.createTempDirectory("sulo").toFile()
    private val key = OneKey()
    private fun again() = SplitStore(FileStore(root.resolve("data")), SealedStore(SealedFiles(root.resolve("neosia"), key)), "neosia:")

    @AfterTest
    fun clean() { root.deleteRecursively() }

    @Test
    fun whatIsSealedCanBeReadByNobodyElse() = runBlocking {
        val store = again()
        store.set("neosia:snap:x", "\"JEBAKAN\"")
        store.set("u:7:tasks", "[]")
        assertEquals("\"JEBAKAN\"", again().get("neosia:snap:x"))
        assertEquals("[]", again().get("u:7:tasks"))
        val files = root.walk().filter { it.isFile }.toList()
        assertEquals(2, files.size)
        assertFalse(files.any { "JEBAKAN" in it.readText() || "snap" in it.readText() || "snap" in it.name })
    }

    @Test
    fun bothAreListedAndDeletedAsOne() = runBlocking {
        val store = again()
        for (name in listOf("neosia:a", "neosia:b", "global:x")) store.set(name, "1")
        assertEquals(setOf("neosia:a", "neosia:b", "global:x"), store.keys("").toSet())
        assertEquals(listOf("neosia:a", "neosia:b"), store.keys("neosia:"))
        store.remove(store.keys(""))
        assertEquals(emptyList(), again().keys(""))
        assertTrue(root.walk().none { it.isFile })
    }

    @Test
    fun withoutItsKeyThereIsNothingAndItStartsOver() = runBlocking {
        again().set("neosia:a", "1")
        key.key = null
        assertNull(again().get("neosia:a"))
        again().set("neosia:b", "2")
        assertEquals("2", again().get("neosia:b"))
    }

    @Test
    fun allOfItGoesEvenWhenItCannotBeOpened() = runBlocking {
        again().run { set("neosia:a", "1"); set("u:7:tasks", "[]"); set("global:wiping", "true") }
        val stuck = object : SealKey {
            override fun existing(): SecretKey = throw java.security.ProviderException("busy")
            override fun existingOrNew(): SecretKey = existing()
        }
        val store = SplitStore(FileStore(root.resolve("data")), SealedStore(SealedFiles(root.resolve("neosia"), stuck, pause = {})), "neosia:")
        assertTrue(runCatching { store.keys("") }.isFailure)
        store.clear(kept = setOf("global:wiping"))
        assertEquals(listOf("global:wiping"), again().keys(""))
    }
}
