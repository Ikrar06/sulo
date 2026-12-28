package dev.ikrar.sulo.core.prefs

import dev.ikrar.sulo.core.account.isWiping
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.storage.StoreTurn
import kotlinx.serialization.Serializable

private const val APP_CHOICES_KEY = "global:appChoices"

/** What 1.2.0 had no setting for. Names of the app's own choices, which the core only keeps. */
@Serializable
public data class AppChoices(
    val textSize: String? = null,
    val sound: String? = null,
    val appSounds: Boolean = true,
    /** "Pantau tugas baru". */
    val watch: Boolean = false,
    val lock: Boolean = false,
)

public suspend fun readAppChoices(store: KeyValueStore): AppChoices = store.readJson<AppChoices>(APP_CHOICES_KEY) ?: AppChoices()

/** Nothing is stored while everything is being deleted. */
public suspend fun changeAppChoices(store: KeyValueStore, turn: StoreTurn, change: (AppChoices) -> AppChoices): Unit = turn.run {
    if (!isWiping(store)) store.writeJson(APP_CHOICES_KEY, change(readAppChoices(store)))
}
