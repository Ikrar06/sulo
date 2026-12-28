package dev.ikrar.sulo.core.materials

import dev.ikrar.sulo.core.json.asArray
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.moodle.idOf
import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.net.valueOf
import dev.ikrar.sulo.core.request.CallResult
import dev.ikrar.sulo.core.request.Limits
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** What is behind one entry of a course. Neither files nor a link: it opens on SIKOLA. */
@Serializable
public data class Material(
    val files: List<SikolaFile> = emptyList(),
    /** Somewhere else on the web, for the browser. */
    val link: String? = null,
)

@Serializable
public data class CourseMaterials(
    /** When it was read; 0 when the course changed since. */
    val at: Long,
    /** By cmId: files, folders and links only. */
    val items: Map<String, Material>,
)

private const val FILES_MAX = 200
private const val NAME_MAX = 200

/** Null when the answer is no list of sections. An entry Sulo cannot read is left out: it opens on SIKOLA then. */
internal fun parseMaterials(result: CallResult): Map<String, Material>? {
    if (!result.isOk) return null
    val modules = result.data.asArray()?.flatMap { it.asObject()?.get("modules").asArray().orEmpty() } ?: return null
    return modules.mapNotNull { it.asObject() }.mapNotNull { module ->
        val id = idOf(module["id"]) ?: return@mapNotNull null
        val contents = module["contents"].asArray().orEmpty().mapNotNull { it.asObject() }
        val material = when (module["modname"].asText()) {
            "resource", "folder" -> Material(files = contents.mapNotNull(::fileIn).distinctBy { it.path }.take(FILES_MAX))
            "url" -> Material(link = contents.firstNotNullOfOrNull { safeLink(it["fileurl"].asText()) })
            else -> return@mapNotNull null
        }
        id.toString() to material
    }.toMap()
}

/** From the shape all of Moodle's answers give a file; null for a folder's own row or a file that is not a lecturer's. */
internal fun fileIn(fields: JsonObject): SikolaFile? {
    val path = lecturersFilePath(fields["fileurl"].asText() ?: return null) ?: return null
    val name = fields["filename"].asText()?.take(NAME_MAX)?.takeIf { it.isNotBlank() && it != "." } ?: return null
    return SikolaFile(name, path, fields["filesize"].asInteger()?.takeIf { it > 0 }, fields["timemodified"].asInteger()?.takeIf { it > 0 })
}

/** An address that may be opened from Sulo: the web only, and never one that carries a session. */
internal fun safeLink(href: String?): String? {
    val written = href?.trim() ?: return null
    val url = if (written.startsWith('/') && !written.startsWith("//")) Limits.SIKOLA_ORIGIN + written else written
    val address = Address.parse(url) ?: return null
    if (!address.origin.startsWith("https://")) return null
    return url.takeIf { listOf("sesskey", "token", "wstoken").all { address.parameters.valueOf(it) == null } }
}
