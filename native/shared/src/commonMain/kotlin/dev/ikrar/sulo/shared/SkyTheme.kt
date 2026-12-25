package dev.ikrar.sulo.shared

/** Where a picture of another sky stands. The words are those of Sulo's public data (`remote/theme.ts`). */
public enum class SkySurface(internal val word: String) {
    /** Behind a phone's page. A list's head shows its upper part. */
    PAGE("hari"),

    /** A phone's whole screen. */
    FULL("penuh"),
    TABLET("tablet"),
}

/**
 * Another sky, put into Sulo's public data by the owner, whose pictures have arrived and are right. [pictures]: "hari-terang" and so on.
 * Only the sky changes. Where a picture is missing, the ordinary sky stands.
 */
public class SkyTheme(private val pictures: Set<String>) {
    public fun picture(surface: SkySurface, mood: SkyMood): String? {
        val drawn = if (surface == SkySurface.FULL && !whole(surface)) SkySurface.PAGE else surface
        if (!whole(drawn)) return null
        fun own(light: String) = name(drawn, light).takeIf { it in pictures } ?: name(drawn, "terang")
        return when (mood) {
            SkyMood.MORNING -> own("pagi")
            SkyMood.NOON -> name(drawn, "terang")
            SkyMood.AFTERNOON -> own("sore")
            // Words are light on all of these, and only the dark picture carries them.
            else -> name(drawn, "gelap")
        }
    }

    private fun whole(surface: SkySurface) = name(surface, "terang") in pictures && name(surface, "gelap") in pictures

    private fun name(surface: SkySurface, light: String) = "${surface.word}-$light"
}
