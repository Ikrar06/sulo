package dev.ikrar.sulo.core.materials

import dev.ikrar.sulo.core.net.Address
import dev.ikrar.sulo.core.request.Limits
import kotlinx.serialization.Serializable

/** One file a lecturer put up: a material, or a file that comes with an assignment. */
@Serializable
public data class SikolaFile(
    val name: String,
    /** On SIKOLA, without anything that opens it: "/pluginfile.php/…". */
    val path: String,
    /** Null when SIKOLA does not say. */
    val size: Long? = null,
    /** When the lecturer put it there. */
    val changedAt: Long? = null,
) {
    /** From here on the app asks first: it is a lot for a student's data plan. */
    public val isLarge: Boolean get() = size != null && size >= LARGE_BYTES

    /** SIKOLA's own page for it, for the browser. */
    public val url: String get() = Limits.SIKOLA_ORIGIN + path

    private companion object {
        const val LARGE_BYTES = 25L * 1024 * 1024
    }
}

/**
 * The areas lecturers fill. What students hand in lies in others ("assignsubmission_file", "mod_forum"), and Sulo never
 * asks for those.
 */
private val LECTURERS_AREA =
    Regex("""/pluginfile\.php/[0-9]{1,12}/(mod_resource/content|mod_folder/content|mod_assign/(intro|introattachment|activityattachment))/[^?#]+""")

internal fun isLecturersFile(path: String): Boolean =
    LECTURERS_AREA.matches(path) && path.none { it <= ' ' || it > '~' } && Address.parse(Limits.SIKOLA_ORIGIN + path)?.path == path

/** The path of a lecturer's file from an address in one of SIKOLA's answers, whichever door it names; null for anything else. */
internal fun lecturersFilePath(url: String): String? {
    val address = Address.parse(url)?.takeIf { it.origin == Limits.SIKOLA_ORIGIN } ?: return null
    return address.path.removePrefix("/webservice").takeIf(::isLecturersFile)
}
