package dev.ikrar.sulo.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SkyThemeTest {
    private val plain = SkyTheme(setOf("hari-terang", "hari-gelap"))

    @Test
    fun lightWordsNeverStandOnALightPicture() {
        SkyMood.entries.forEach { assertEquals(if (it.dark) "hari-gelap" else "hari-terang", plain.picture(SkySurface.PAGE, it)) }
    }

    @Test
    fun morningAndAfternoonAreOwnPicturesWhenThereAreAny() {
        val theme = SkyTheme(setOf("hari-terang", "hari-gelap", "hari-pagi", "hari-sore"))
        assertEquals("hari-pagi", theme.picture(SkySurface.PAGE, SkyMood.MORNING))
        assertEquals("hari-terang", theme.picture(SkySurface.PAGE, SkyMood.NOON))
        assertEquals("hari-sore", theme.picture(SkySurface.PAGE, SkyMood.AFTERNOON))
        assertEquals("hari-gelap", theme.picture(SkySurface.PAGE, SkyMood.MORNING_DARK))
    }

    @Test
    fun aMissingPictureLeavesTheOrdinarySky() {
        assertNull(plain.picture(SkySurface.TABLET, SkyMood.NOON))
        assertNull(SkyTheme(setOf("tablet-terang")).picture(SkySurface.TABLET, SkyMood.NOON), "half a pair is none")
        assertNull(SkyTheme(emptySet()).picture(SkySurface.PAGE, SkyMood.NOON))
    }

    @Test
    fun aWholeScreenMakesDoWithThePagesPicture() {
        assertEquals("hari-terang", plain.picture(SkySurface.FULL, SkyMood.NOON))
        assertEquals("penuh-gelap", SkyTheme(setOf("penuh-terang", "penuh-gelap")).picture(SkySurface.FULL, SkyMood.NIGHT))
    }
}
