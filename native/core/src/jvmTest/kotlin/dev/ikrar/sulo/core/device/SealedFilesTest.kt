package dev.ikrar.sulo.core.device

import dev.ikrar.sulo.core.secret.Secret
import dev.ikrar.sulo.core.secret.SecretSlot
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

private class TestKey : SealKey {
    var key: SecretKey? = null
    var failures = 0

    override fun existing(): SecretKey? {
        if (failures > 0) throw ProviderException("JEBAKAN").also { failures -= 1 }
        return key
    }

    override fun existingOrNew(): SecretKey = existing() ?: KeyGenerator.getInstance("AES").apply { init(256) }.generateKey().also { key = it }
}

class SealedFilesTest {
    private val folder = Files.createTempDirectory("sulo").toFile()
    private val key = TestKey()
    private val pauses = mutableListOf<Long>()
    private fun again() = SealedFiles(folder, key) { pauses += it }

    @AfterTest
    fun clean() { folder.deleteRecursively() }

    @Test
    fun whatIsSealedIsReadAgainAndNeverLiesOpen() {
        again().write("sesskey", "JEBAKAN é")
        assertEquals("JEBAKAN é", again().read("sesskey"))
        val file = folder.listFiles()!!.single()
        assertFalse("JEBAKAN" in file.readText())
        val before = file.readText()
        again().write("sesskey", "JEBAKAN é")
        assertFalse(before == file.readText(), "never sealed the same way twice")
        again().write("sesskey", null)
        assertNull(again().read("sesskey"))
        assertTrue(folder.listFiles()!!.isEmpty())
    }

    @Test
    fun whatCanNeverBeReadAgainIsNotThere() {
        again().write("sesskey", "JEBAKAN")
        val file = File(folder, "sesskey.sealed")
        file.copyTo(File(folder, "lain.sealed"))
        assertNull(again().read("lain"), "one file cannot stand in for another")
        key.key = null
        assertNull(again().read("sesskey"), "the key is gone")
        again().write("sesskey", "JEBAKAN baru")
        assertEquals("JEBAKAN baru", again().read("sesskey"))
        file.writeText("v1:%%:x")
        assertNull(again().read("sesskey"))
        file.writeText("rusak")
        assertNull(again().read("sesskey"))
    }

    /** Just after the phone started. It must never look like a session that is over. */
    @Test
    fun aKeystoreThatFailsNowIsAskedAgainAndThenOnlyTrouble() {
        again().write("sesskey", "JEBAKAN")
        key.failures = 2
        assertEquals("JEBAKAN", again().read("sesskey"))
        assertEquals(listOf(150L, 600L), pauses)
        key.failures = 3
        assertFalse("JEBAKAN" in assertFailsWith<IOException> { again().read("sesskey") }.toString())
        assertEquals("JEBAKAN", again().read("sesskey"), "and it is still there")
    }

    @Test
    fun theCoresSecretsAndCookiesHaveFilesOfTheirOwn() = runBlocking {
        val files = again()
        val vault = SealedVault(files)
        SecretSlot.entries.forEach { vault.write(it, Secret("JEBAKAN ${it.key}")) }
        val cookies = SiteCookies(SealedCookies(files))
        cookies.replace("sikola-v2.unhas.ac.id", "MoodleSession=JEBAKAN; a=b")
        assertEquals("JEBAKAN neosia-token", vault.read(SecretSlot.NEOSIA_TOKEN)?.reveal())
        assertEquals("MoodleSession=JEBAKAN; a=b", cookies.lend("sikola-v2.unhas.ac.id").header)
        assertNull(cookies.lend("api.neosia.unhas.ac.id").header)
        vault.remove(SecretSlot.entries)
        cookies.forget("sikola-v2.unhas.ac.id")
        assertTrue(folder.listFiles()!!.isEmpty())
    }
}
