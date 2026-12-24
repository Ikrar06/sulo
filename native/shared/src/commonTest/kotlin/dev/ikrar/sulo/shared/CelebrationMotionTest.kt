package dev.ikrar.sulo.shared

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How far under its place Sulo waits behind the ticket. */
private const val DEEP = 230.0

class CelebrationMotionTest {
    private val motion = CelebrationMotion
    private val land = CelebrationMotion.LAND_MS
    private val height = 844.0

    /** 120 frames a second, until well into its quiet life. */
    private val frames = (0..1_800).map { it * 1_000.0 / 120 }

    @Test
    fun atRestEverythingStandsWhereItWasDrawn() {
        val rest = CelebrationMotion.REST_MS
        listOf(motion.sky(rest), motion.tear(rest), motion.next(rest), motion.home(rest)).forEach { assertEquals(1.0, it, 1e-9) }
        listOf(motion.sheet(rest), motion.world(rest), motion.speed(rest), motion.ticketAbove(rest), motion.ticketDip(rest), motion.ticketTilt(rest))
            .forEach { assertEquals(0.0, it, 1e-9) }
        val body = Landing.mascot(rest, DEEP, true)
        assertEquals(0.0, body.y, 1e-6)
        assertEquals(0.0, body.tilt, 1e-6)
        assertEquals(0.05, body.pose.stretch, 1e-6)
        assertEquals(-0.025, body.pose.droop, 1e-6)
        assertEquals(0.0, body.pose.lean, 1e-9)
        assertEquals(EyeForm.STAR, body.eyes.from)
        assertEquals(1.0, body.eyes.lid, 1e-9)
        assertTrue(Landing.burst(rest).isEmpty())
        Celebration.stars.forEachIndexed { i, star ->
            val drawn = Landing.star(i, rest)
            assertEquals(star.x + star.size / 2, drawn.x, 1e-6)
            assertEquals(star.y + star.size / 2, drawn.y, 1e-6)
            assertEquals(star.size, drawn.size, 1e-6)
            assertEquals(1.0, drawn.shown)
        }
    }

    @Test
    fun itDoesNotMoveAnyMoreOnceTheClockMayStop() {
        val rest = CelebrationMotion.REST_MS
        fun body(ms: Double) = Landing.mascot(ms, DEEP, true).let { Mascot.draw(it.pose, it.eyes) }.let { it.back + it.face + it.leftEye }
        body(rest).zip(body(rest + 500)).forEach { (now, later) -> assertEquals(now, later, 1e-3f) }
        assertEquals(Landing.star(2, rest).y, Landing.star(2, rest + 500).y, 1e-6)
    }

    @Test
    fun theFilesStartWhereTheSheetHadThem() {
        assertEquals(1.0, motion.sheet(0.0))
        assertEquals(0.0, motion.sky(0.0))
        repeat(TakeOff.MOST) { i ->
            assertEquals(0.0, TakeOff.taken(i, 0.0))
            assertEquals(1.0, TakeOff.taken(i, 400.0))
        }
    }

    @Test
    fun theyAllLeaveThroughTheTop() {
        for (count in 1..TakeOff.MOST) repeat(count) { i ->
            val file = TakeOff.file(i, count, TakeOff.gone(count), height)
            assertTrue(file.y + 26 * TakeOff.FILE_SCALE * file.size < 0, "$i of $count")
        }
        // A whole flock is gone in time for the ticket, as one file alone is.
        assertTrue(TakeOff.gone(TakeOff.MOST) < CelebrationMotion.TICKET_MS - 200)
    }

    @Test
    fun theyFlyBesideEachOtherOnTheNarrowestPhone() {
        val half = 22 * TakeOff.FILE_SCALE
        for (count in 1..TakeOff.MOST) {
            val flock = List(count) { TakeOff.file(it, count, 700.0, height) }
            flock.forEach { assertTrue(abs(it.x) + half * it.size < 180, "of $count") }
            for (i in flock.indices) for (k in 0 until i) {
                val apart = maxOf(abs(flock[i].x - flock[k].x), abs(flock[i].y - flock[k].y))
                assertTrue(apart > half * 0.72 * (flock[i].size + flock[k].size), "$i and $k of $count")
            }
        }
    }

    @Test
    fun everyNumberFliesEvenly() {
        for (count in 1..12) {
            val flock = List(count.coerceAtMost(TakeOff.MOST)) { TakeOff.file(it, count, 0.0, height) }
            assertEquals(0.0, flock.sumOf { it.x }, 1e-6, "$count")
        }
    }

    @Test
    fun theyCrouchBeforeTheyLeap() {
        val low = TakeOff.file(0, 1, CelebrationMotion.LEAP_MS - 40, height)
        val high = TakeOff.file(0, 1, CelebrationMotion.LEAP_MS + 140, height)
        assertTrue(low.stretch < -0.12)
        assertTrue(high.stretch > 0.1)
        assertTrue(high.y < low.y - 60)
    }

    @Test
    fun theWorldRushesOnlyWhileItFlies() {
        assertEquals(2.0, motion.world(CelebrationMotion.LEAP_MS), 1e-6)
        assertEquals(0.0, motion.speed(CelebrationMotion.LEAP_MS - 20), 1e-6)
        assertTrue(frames.maxOf(motion::speed) in 0.95..1.0)
        // Slow again by the time there is something to read.
        assertTrue(motion.speed(CelebrationMotion.TICKET_MS) < 0.2)
        frames.zipWithNext { a, b -> assertTrue(motion.world(b) <= motion.world(a)) }
        assertTrue(TakeOff.wind(CelebrationMotion.TICKET_MS + 200).isEmpty())
    }

    @Test
    fun theWayUpEndsInItsHighestSky() {
        assertEquals(listOf(-2.0, -1.0, 0.0), motion.skies(CelebrationMotion.LEAP_MS))
        assertEquals(0.0, motion.skies(CelebrationMotion.REST_MS).first() + 0.0)
        frames.forEach { ms ->
            val (top, deck, start) = motion.skies(ms)
            assertEquals(top + 1, deck, 1e-9)
            assertEquals(deck + 1, start, 1e-9)
            // Never above the highest one or under the lowest: there is no sky there.
            assertTrue(top <= 1e-9 && start >= -1e-9, "at $ms")
        }
        assertTrue(motion.rises(CelebrationMotion.TICKET_MS))
        assertFalse(motion.rises(CelebrationMotion.LAND_MS))
    }

    @Test
    fun theTicketFallsAndGivesWhenItIsCaught() {
        assertEquals(1.0, motion.ticketAbove(CelebrationMotion.TICKET_MS - 380))
        assertEquals(0.0, motion.ticketAbove(CelebrationMotion.TICKET_MS))
        frames.zipWithNext { a, b -> assertTrue(motion.ticketAbove(b) <= motion.ticketAbove(a)) }
        assertTrue(frames.maxOf(motion::ticketDip) in 12.0..24.0)
    }

    @Test
    fun suloPeepsOverTheTicketBeforeItJumps() {
        val before = frames.filter { it < land }
        // Wholly behind the paper until that is there: the tip is not seen over its edge.
        before.filter { it <= CelebrationMotion.TICKET_MS }.forEach { ms ->
            val body = Landing.mascot(ms, DEEP, true)
            assertTrue(body.y + Mascot.tip(body.pose).y > 0, "at $ms")
        }
        val peeping = before.filter { it in CelebrationMotion.TICKET_MS + 300..CelebrationMotion.TICKET_MS + 640 }.map { Landing.mascot(it, DEEP, true) }
        // Its eyes are over the edge, its foot is not.
        peeping.forEach { body ->
            assertTrue(body.y > 0)
            assertTrue(body.y + Mascot.draw(body.pose, body.eyes).leftEye.filterIndexed { i, _ -> i % 2 == 1 }.max() < 0)
        }
        assertTrue(peeping.any { it.eyes.lookX < -0.8 } && peeping.any { it.eyes.lookX > 0.8 })
        assertTrue(before.minOf { Landing.mascot(it, DEEP, true).y } < -30)
        // The tip stays on the screen: over the ticket there are 226 pixels and the status bar.
        val highest = before.minOf { ms -> Landing.mascot(ms, DEEP, true).let { it.y + Mascot.tip(it.pose).y } }
        assertTrue(highest > -258, "tip at $highest")
    }

    @Test
    fun itComesInFrontOfTheTicketOnlyWhenItIsOverIt() {
        val first = frames.first { !Landing.behind(it) }
        assertTrue(Landing.mascot(first, DEEP, true).y <= 0)
        assertTrue(frames.filter { it < first }.all { Landing.behind(it) } && frames.filter { it >= first }.none { Landing.behind(it) })
    }

    @Test
    fun suloLandsOnTheTicketAndNeverComesApartFromIt() {
        listOf(true, false).forEach { hides -> assertEquals(0.0, Landing.mascot(land - 0.001, 560.0, hides).y, 0.1) }
        assertEquals(motion.ticketDip(land), Landing.mascot(land, DEEP, true).y, 1e-9)
        // Flat a few frames later.
        assertTrue(Landing.mascot(land + 66, DEEP, true).pose.stretch < -0.2)
        // Never through the paper: its foot is where the paper is, or above it.
        frames.filter { it >= land }.forEach { assertTrue(Landing.mascot(it, DEEP, true).y <= motion.ticketDip(it) + 1e-6) }
    }

    @Test
    fun everythingToReadIsThereWhenATapSkipsAhead() {
        listOf(motion.tear(land), motion.home(land), motion.sky(land)).forEach { assertEquals(1.0, it, 1e-9) }
        assertEquals(0.0, motion.ticketAbove(land))
        assertEquals(1.0, motion.next(land + 260), 1e-9)
    }

    @Test
    fun theStarsComeOneAfterAnotherOutOfTheBody() {
        val starts = Celebration.stars.indices.map { i -> frames.first { Landing.star(i, it).shown > 0.0 } }
        assertEquals(starts.sorted(), starts)
        assertTrue(starts.first() > land)
        assertTrue(Landing.burst(land + 300).size >= 16)
    }

    @Test
    fun itStaysAlive() {
        val quiet = frames.filter { it > CelebrationMotion.ALIVE_MS }.map { Landing.mascot(it, DEEP, true) }
        assertTrue(quiet.any { it.eyes.lid < 0.2 })
        assertTrue(quiet.any { it.eyes.lookY > 0.9 } && quiet.any { it.eyes.lookX > 0.6 } && quiet.any { it.eyes.lookX < -0.6 })
        assertTrue(quiet.any { it.eyes.change == 1.0 })
        assertTrue(quiet.any { it.y < -20 })
    }

    @Test
    fun nothingJumpsBetweenTwoFrames() {
        fun points(moment: MascotMoment) = Mascot.draw(moment.pose, moment.eyes).let { it.back + it.face }.map { it.toDouble() }
        // Within the body no point goes further than this in a 120th of a second, not even when it hits the ticket.
        frames.zipWithNext { a, b ->
            points(Landing.mascot(a, DEEP, true)).zip(points(Landing.mascot(b, DEEP, true))).forEach { (from, to) -> assertTrue(abs(to - from) < 20, "body at $a") }
        }
        frames.filter { it > land + 60 }.zipWithNext { a, b ->
            Celebration.stars.indices.forEach { i ->
                val from = Landing.star(i, a)
                val to = Landing.star(i, b)
                assertTrue(hypot(to.x - from.x, to.y - from.y) < 14, "star $i at $a")
            }
        }
    }

    @Test
    fun theEyesOnlyChangeFormBehindAClosedLid() {
        frames.filter { it > CelebrationMotion.TICKET_MS }.zipWithNext { a, b ->
            val from = Landing.mascot(a, DEEP, true).eyes
            val to = Landing.mascot(b, DEEP, true).eyes
            if (from.from != to.from) assertTrue(minOf(from.lid * from.scale, to.lid * to.scale) < 0.35, "eyes at $a")
        }
    }
}
