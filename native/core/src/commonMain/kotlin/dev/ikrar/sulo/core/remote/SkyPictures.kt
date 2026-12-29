package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.net.Domain
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.FileFolder
import dev.ikrar.sulo.core.platform.FileSave
import dev.ikrar.sulo.core.platform.FileShelf
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate

private const val FAILED_KEY = "global:themeFailed"
private const val RETRY_SEC = 86_400L
private const val ENDING = ".webp"
private const val HEADER_SIZE = 12

/** The pictures of another sky: the file in the SKY folder for each light. */
public data class SkyFiles(val themeId: String, internal val names: Map<SkyLight, String>) {
    /** Without a picture for this hour, the light one. */
    public fun nameFor(light: SkyLight): String = names[light] ?: names.getValue(SkyLight.LIGHT)
}

/**
 * Fetches the pictures of another sky from Sulo's public data: one after the other, each once, only the sizes this
 * device shows, and only when Sulo is opened. One is kept only when it is WebP and its size and SHA-256 are the ones
 * the config names; any other is tried again after a day.
 */
public class SkyPictures(
    private val scheduler: Scheduler,
    private val store: KeyValueStore,
    private val clock: Clock,
    private val files: FileShelf,
    /** A tablet that also shows a phone's page names both. */
    private val surfaces: Set<SkySurface>,
) {
    /** The sky of today, or null for the ordinary one: no theme, none for this surface, or not all of it is here yet. */
    public suspend fun current(surface: SkySurface): SkyFiles? {
        val theme = themeOn(themes(), clock.localDate()) ?: return null
        val own = theme.picturesFor(surface).ifEmpty { return null }
        val here = files.names(FileFolder.SKY).toSet() - failed().keys
        return if (own.all { it.fileName in here }) SkyFiles(theme.id, own.associate { it.light to it.fileName }) else null
    }

    /** Every picture of today's sky by its name in Sulo's public data ("hari-terang"), with the file that holds it. */
    public suspend fun today(): Map<String, String> =
        surfaces.flatMap { surface -> current(surface)?.names.orEmpty().map { (light, file) -> "${surface.key}-${light.key}" to file } }.toMap()

    /** After the config was read. Pictures no theme names any more, or whose last day is over, go. */
    public suspend fun refresh() {
        val today = clock.localDate()
        val themes = themes()
        val wanted = themes.filterNot { it.isOver(today) }.flatMap(::mine).map { it.fileName }.toSet()
        val here = files.names(FileFolder.SKY)
        files.remove(FileFolder.SKY, here.filter { it !in wanted })
        val now = clock.nowSeconds()
        val stored = failed()
        val have = here.filter { it in wanted && it !in stored }.toMutableSet()
        val failed = stored.filter { (name, at) -> name in wanted && now - at in 0 until RETRY_SEC }.toMutableMap()
        for (theme in themesToFetch(themes, today)) {
            for (picture in mine(theme)) {
                if (picture.fileName in have || picture.fileName in failed) continue
                // Noted first: one that is wrong, or never checked because Sulo was closed, is not shown.
                failed[picture.fileName] = now
                store.writeJson(FAILED_KEY, failed.toMap())
                if (fetch(theme.urlOf(picture), picture)) {
                    have += picture.fileName
                    failed -= picture.fileName
                    store.writeJson(FAILED_KEY, failed.toMap())
                }
            }
        }
        if (failed != stored) store.writeJson(FAILED_KEY, failed.toMap())
    }

    private suspend fun failed(): Map<String, Long> = store.readJson<Map<String, Long>>(FAILED_KEY).orEmpty()

    private suspend fun themes(): List<SkyTheme> = parseThemes(readRemoteConfig(store).themes)

    private fun mine(theme: SkyTheme): List<SkyPicture> = theme.pictures.filter { it.surface in surfaces }

    private suspend fun fetch(url: String, picture: SkyPicture): Boolean {
        val save = FileSave(FileFolder.SKY, picture.fileName)
        val reply = scheduler.request(Domain.SULO_DATA, Outgoing(url, "GET", trigger = "theme", save = save)).reply
        if (reply == null || !reply.isSuccess || reply.savedBytes == null) return false
        val isRight = reply.savedBytes == picture.size && files.read(FileFolder.SKY, picture.fileName)?.let { isWebp(it) && sha256Hex(it) == picture.sha256 } == true
        if (!isRight) files.remove(FileFolder.SKY, listOf(picture.fileName))
        return isRight
    }
}

private val SkyPicture.fileName: String get() = sha256 + ENDING

private fun isWebp(bytes: ByteArray): Boolean =
    bytes.size > HEADER_SIZE && bytes.decodeToString(0, 4) == "RIFF" && bytes.decodeToString(8, HEADER_SIZE) == "WEBP"
