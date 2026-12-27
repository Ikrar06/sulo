package dev.ikrar.sulo.core.notify

import dev.ikrar.sulo.core.support.get
import dev.ikrar.sulo.core.support.text
import dev.ikrar.sulo.core.support.textOrNull
import dev.ikrar.sulo.core.support.vectors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray

/** The file 1.2.0's app and worker share. Channel names are the app's words, so they are left out. */
class ChannelVectorsTest {
    private val vectors = vectors("packages/core/src/notify/channel-vectors.json")

    private fun sound(plan: JsonElement) = NotifySound.entries.single { it.key == plan["sound"].text }
    private fun ids(list: JsonElement) = list.jsonArray.map { it.text }

    @Test
    fun everySoundHasItsChannels() {
        for (case in vectors.getValue("plans").jsonArray) {
            val plan = case["out"]
            val expected = plan["channels"].jsonArray.map {
                Channel(it["id"].text, ChannelKind.valueOf(it["kind"].text.uppercase()), it["sound"].textOrNull, it["importance"].text == "default")
            }
            assertEquals(expected, channelsFor(sound(plan)))
            for (kind in ChannelKind.entries) assertEquals(plan["byKind"][kind.name.lowercase()].text, channelId(kind, sound(plan)))
        }
    }

    @Test
    fun anIdTellsItsKind() {
        for (case in vectors.getValue("kinds").jsonArray) {
            assertEquals(case["out"].text, channelKindOf(case["id"].text).name.lowercase(), case["id"].text)
        }
    }

    @Test
    fun onlySulosOldChannelsAreRemoved() {
        for (case in vectors.getValue("changes").jsonArray) {
            val changes = channelChanges(ids(case["existing"]), sound(case["plan"]))
            assertEquals(ids(case["out"]["create"]), changes.create.map { it.id })
            assertEquals(ids(case["out"]["remove"]), changes.remove)
        }
    }
}
