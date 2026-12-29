package dev.ikrar.sulo.shared

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpeningFilmTest {
    private val films = listOf(OpeningFilm(false), OpeningFilm(true))

    /** No step from one frame of 60 to the next is larger than [most]. */
    private fun smoothIn(from: Double, to: Double, most: Double, at: (Double) -> Double) {
        val worst = generateSequence(from) { it + 16 }.takeWhile { it + 16 < to }.maxBy { abs(at(it + 16) - at(it)) }
        assertTrue(abs(at(worst + 16) - at(worst)) < most, "${at(worst)} to ${at(worst + 16)} at $worst")
    }

    @Test
    fun itBeginsExactlyAsThePhoneDrewIt() {
        for (film in films) {
            val first = film.mascot(0.0)!!
            assertTrue(abs(first.x) + abs(first.y) + abs(first.tilt) < 1e-9)
            val (still, drawn) = Mascot.draw(MascotPose(), MascotEyes()).outline to Mascot.draw(first.pose, first.eyes).outline
            assertTrue(still.indices.all { abs(still[it] - drawn[it]) < 0.01 })
            assertEquals(1.0, film.plain(0.0, 0.0))
            // The middle of the drawing is the middle of every screen.
            for (scale in listOf(1.0, 1.5)) assertTrue(film.standing(0.0, scale).let { abs(it.y - (Mascot.FOOT_Y - Celebration.MASCOT_HEIGHT / 2) * it.size) < 0.01 && it.size == OpeningFilm.START })
        }
    }

    @Test
    fun suloNeverSkips() {
        for (film in films) {
            val gone = generateSequence(film.leapMs) { it + 1 }.first { film.mascot(it) == null }
            smoothIn(0.0, gone, 175.0) { film.mascot(it)!!.y }
            smoothIn(0.0, gone, 0.17) { film.mascot(it)!!.pose.stretch }
            smoothIn(0.0, film.endMs, 6.0) { film.standing(it, 1.0).y }
            assertNull(film.mascot(film.endMs))
        }
    }

    @Test
    fun theLogoStandsAsDrawnBeforeTheLeap() {
        val film = films[0]
        for (letter in film.letters(film.standMs)) assertTrue(abs(letter.x) < 0.01 && abs(letter.y) < 0.01 && letter.turn == 0.0 && letter.size == 1.0 && letter.shown == 1.0)
        assertEquals(1.0, film.line(film.standMs))
        assertEquals(Standing(0.0, OpeningFilm.FOOT_Y, OpeningFilm.UNIT), film.standing(film.standMs, 1.0))
        assertTrue(film.letters(film.landMs - 40).all { it.shown == 0.0 })
    }

    @Test
    fun theWorldHasArrivedAtTheEnd() {
        val film = films[0]
        assertTrue(CelebrationMotion.rises(film.climb(film.standMs)))
        assertFalse(CelebrationMotion.rises(film.climb(film.endMs)))
        assertTrue(film.handMs <= 2_100)
    }

    @Test
    fun theDailyOneIsOutOfTheWayAtOnce() {
        val film = films[1]
        assertTrue(film.endMs < 400 && film.handMs == 0.0)
        assertEquals(0.0, film.plain(0.0, film.endMs))
        assertTrue(film.letters(200.0).all { it.shown == 0.0 })
        assertEquals(0.0, film.line(200.0))
    }

    @Test
    fun thePlainColourGivesWayOnlyOnce() {
        val (first, daily) = films
        assertEquals(1.0 to 0.0, first.plain(0.0, 0.0) to first.plain(OpeningFilm.PLAIN_MS, 0.0))
        smoothIn(0.0, 200.0, 0.25) { first.plain(it, 0.0) }
        // Under it lies the very picture the way up begins with.
        assertEquals(0.0, CelebrationMotion.skies(first.climb(0.0)).last())
        assertTrue(first.ground(0.0) && !first.ground(16.0))
        // Every day the page itself lies under it, and it waits for Sulo.
        assertFalse(daily.ground(0.0))
        assertEquals(1.0 to 0.0, daily.plain(1_000.0, 0.0) to daily.plain(0.0, daily.endMs))
        smoothIn(0.0, daily.endMs, 0.12) { daily.plain(0.0, it) }
    }

    @Test
    fun theNameHasItsFourLettersInOrder() {
        assertEquals(4, Wordmark.letters.size)
        assertEquals(Wordmark.letters.map { it.x }.sorted(), Wordmark.letters.map { it.x })
        assertEquals(listOf(1, 1, 1, 2), Wordmark.letters.map { it.outlines.size })
        assertTrue(Wordmark.letters.flatMap { it.outlines }.all { it.size % 6 == 2 })
    }

    @Test
    fun everythingOnThePagesArrives() {
        val end = EntryMotion.THERE_MS
        for (i in 0..2) {
            assertTrue(abs(EntryMotion.card(i, end).y) < 0.01)
            assertTrue(abs(EntryMotion.notice(i, end).y) < 0.5, "notice $i ${EntryMotion.notice(i, end)}")
        }
        for (i in 0..12) assertEquals(1.0, EntryMotion.rise(i, end).shown)
        assertTrue(abs(EntryMotion.lock(end).size - 1) < 0.001 && abs(EntryMotion.lock(end).turn) < 0.01)
        assertTrue(EntryMotion.rings(end).isEmpty())
        assertEquals("16.39" to "16.40", EntryMotion.clock(0.0) to EntryMotion.clock(end))
        assertTrue(abs(EntryMotion.ready(EntryMotion.READY_LAND_MS + 2_000).y) < 1)
        smoothIn(0.0, 9_000.0, 0.14) { EntryMotion.sad(it).eyes.lookY / 3 }
    }
}
