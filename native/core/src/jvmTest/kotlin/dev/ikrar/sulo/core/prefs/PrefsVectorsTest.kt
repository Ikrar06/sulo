package dev.ikrar.sulo.core.prefs

import dev.ikrar.sulo.core.account.AccountPending
import dev.ikrar.sulo.core.account.accountStatus
import dev.ikrar.sulo.core.account.firstScreen
import dev.ikrar.sulo.core.account.setupStatus
import dev.ikrar.sulo.core.model.SessionState
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.support.MemoryStore
import dev.ikrar.sulo.core.support.bool
import dev.ikrar.sulo.core.support.checkEach
import dev.ikrar.sulo.core.support.coreVectors
import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.longOrNull
import dev.ikrar.sulo.core.support.plain
import dev.ikrar.sulo.core.support.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class PrefsVectorsTest {
    private val vectors = coreVectors("prefs")

    /** Written back in full, so the names 1.2.0 uses are checked too. */
    @Test
    fun oneBrokenSettingFallsBackAlone() = vectors.checkEach("prefs") { input, out ->
        val standard = vectors.getValue("standard")[0]["out"].jsonObject
        assertEquals(JsonObject(standard + out.jsonObject).plain(), prefsFrom(input.takeIf { it !is JsonNull }).toJson().plain())
    }

    @Test
    fun aChangeKeepsTheOthers() = runBlocking {
        val store = MemoryStore(mapOf(PREFS_KEY to """{"nickname":"Ikrar","theme":"dark"}"""))
        val changed = changePrefs(store, StoreTurn()) { it.copy(theme = Theme.LIGHT, mkpkLoad = MkpkLoad.TEN) }
        assertEquals(changed, readPrefs(store))
        assertEquals("Ikrar", changed.nickname)
        assertEquals(Prefs(), readPrefs(MemoryStore(mapOf(PREFS_KEY to "{rusak"))))
    }

    @Test
    fun nicknamesAreCutBetweenCharacters() = vectors.checkEach("nicknames") { input, out -> assertEquals(out.text, normalizeNickname(input.text)) }

    @Test
    fun theFirstScreenFollowsTheAccount() = vectors.checkEach("accounts") { input, out ->
        val pending = AccountPending(9, 1, 1, null).takeIf { input["pending"].bool }
        val account = accountStatus(input["hasUser"].bool, SessionState.valueOf(input["session"].text), pending)
        val setup = setupStatus(input["hasUser"].bool, input["completedAt"].longOrNull)
        assertEquals(listOf("account", "setup", "screen").map { out[it].text.uppercase() }, listOf(account.name, setup.name, firstScreen(account, setup).name))
    }
}
