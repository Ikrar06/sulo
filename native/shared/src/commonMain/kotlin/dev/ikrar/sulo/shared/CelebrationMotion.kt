package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** The mascot in the celebration: where its foot is, in drawn pixels, and how it stands and looks. */
public data class MascotMoment(val x: Double, val y: Double, val tilt: Double, val pose: MascotPose, val eyes: MascotEyes)

/** A flat star on its way: its middle, its size, how far it has turned in degrees, and 0 to 1 how much of it shows. */
public data class Spark(val x: Double, val y: Double, val size: Double, val turn: Double, val shown: Double, val tone: StarTone)

/** A file on its way: its middle, in drawn pixels from the middle and the top of the screen, how large it is, and how it leans. */
public data class Flier(val x: Double, val y: Double, val size: Double, val tilt: Double, val stretch: Double)

/** A line of wind, in shares of the screen: its middle and its top; [strength] is 0 to 1. */
public data class Streak(val x: Double, val y: Double, val length: Double, val strength: Double)

/**
 * How "Terkumpul" comes on, as places in time. The files come loose from their sheet, crouch, and shoot up into the sky
 * while the world rushes down past them. For a moment there is only a glint. Then the ticket falls out of the sky and tears
 * open, and from behind it Sulo peeps out, looks about, jumps up and lands on it, stars bursting out, and stays there alive.
 *
 * Every function takes the milliseconds since the start and answers for that moment alone. So Android and iPhone show
 * the same thing, and a slow phone skips frames without anything getting out of step. A phone that asks for less motion
 * simply stands at [REST_MS]. The files' way up is told in [TakeOff], Sulo's part in [Landing].
 */
public object CelebrationMotion {
    /** The file takes off: the first vibration. */
    public const val LEAP_MS: Double = 600.0

    /** The ticket is there, and with it everything that has to be read. */
    public const val TICKET_MS: Double = 1_500.0

    /** Sulo lands on it: the second vibration, and where a tap jumps to. */
    public const val LAND_MS: Double = 2_720.0

    /** Everything has arrived; from here on it only lives. Where a page that was already seen starts again. */
    public const val ALIVE_MS: Double = LAND_MS + 3_000.0

    /** Nobody looks at this for longer than a minute: it has come to rest, exactly as drawn, and the clock may stop. */
    public const val REST_MS: Double = ALIVE_MS + 6 * Landing.ROUND_MS + 4_000.0

    private const val DROP_MS = 370.0

    /** 0 to 1. */
    public fun sky(ms: Double): Double = easeOut(part(ms, 0.0, 260.0))

    /** What is left of the sheet the file came from, 1 to 0. */
    public fun sheet(ms: Double): Double = 1 - easeOut(part(ms, 0.0, 300.0))

    /** How far the world still has to come down, in screens: two at first, none once the ticket is there. */
    public fun world(ms: Double): Double = 2 * (1 - rush(ms))

    /**
     * Where the three pictures of the way up begin, in heights of a picture: the sky it ends in, under it the deck of
     * cloud the files go through, and under that the sky they set off from. Rendered as one, so they join by themselves.
     */
    public fun skies(ms: Double): List<Double> = List(3) { it - world(ms) }

    /** Until then the two lower pictures are needed. */
    public fun rises(ms: Double): Boolean = world(ms) > 0

    /** How fast it rushes by, 0 to 1. */
    public fun speed(ms: Double): Double = ((rush(ms + 8) - rush(ms - 8)) / 16 * FASTEST).coerceIn(0.0, 1.0)

    private fun rush(ms: Double): Double {
        // Off quickly, and a long time slowing down.
        val t = part(ms, LEAP_MS, 1_060.0).pow(0.8)
        return t * t * t * (t * (6 * t - 15) + 10)
    }

    private const val FASTEST = 587.0

    /** How far above its place the ticket still is: 1 is out of sight, 0 is there. It falls, so it is fastest at the end. */
    public fun ticketAbove(ms: Double): Double {
        val t = part(ms, TICKET_MS - DROP_MS, DROP_MS)
        return 1 - t * t
    }

    /** How far it gives, in drawn pixels: when it is caught, and each time Sulo comes down on it. */
    public fun ticketDip(ms: Double): Double =
        18 * give(ms - TICKET_MS) + 15 * give(ms - LAND_MS) + 7 * give(ms - LAND_MS - Landing.HOP_END)

    /** Degrees: it tumbles a little on its way, and rocks when it is caught. */
    public fun ticketTilt(ms: Double): Double = -5 * ticketAbove(ms) + 1.3 * give(ms - TICKET_MS) - 0.8 * give(ms - LAND_MS)

    /** The bites, the dashed line between them, and the tick beside the file, 0 to 1. */
    public fun tear(ms: Double): Double = easeOut(part(ms, TICKET_MS + 40, 280.0))

    /** The card with the task that comes next, 0 to 1. */
    public fun next(ms: Double): Double = easeOut(part(ms, TICKET_MS + 160, 260.0))

    /** The button that leads away, 0 to 1. */
    public fun home(ms: Double): Double = easeOut(part(ms, TICKET_MS, 240.0))

    /** Down and back through its place, smaller each time; about 1 at the first turn. */
    internal fun give(ms: Double): Double {
        val t = ms / 1_000
        return if (t <= 0) 0.0 else 1.75 * exp(-7 * t) * sin(2 * PI * 3 * t)
    }
}

/**
 * The files, from the sheet into the sky. A file alone flies in the middle; several fly like geese, the first one ahead and
 * the others behind it on both sides, evenly for every number. It takes as long for eight as for one, and more than
 * eight cannot be told apart in that second: then eight fly, and the ticket says how many there were.
 * Heights are in drawn pixels from the top of a screen that is [height] high.
 */
public object TakeOff {
    /** The most files that are seen flying. */
    public const val MOST: Int = 8

    /** A file alone grows this many times as large as in the sheet. */
    public const val FILE_SCALE: Double = 2.7

    /** The first is out of sight. */
    private const val GONE_MS = 1_170.0

    private const val LEAP = CelebrationMotion.LEAP_MS
    private const val CROUCH_MS = 390.0
    private const val AWAY_MS = 930.0
    private const val OVER = 110.0

    /** From the one that flies ahead, and how large it is beside a file that is alone. */
    private class Seat(val x: Double, val y: Double, val size: Double, val lag: Double)

    private val ALONE = listOf(Seat(0.0, 0.0, 1.0, 0.0))
    private val PAIR = listOf(Seat(-56.0, -18.0, 0.84, 0.0), Seat(56.0, 22.0, 0.8, 30.0))
    private val FLOCK = listOf(
        Seat(0.0, -28.0, 0.84, 0.0),
        Seat(-94.0, 40.0, 0.68, 35.0),
        Seat(94.0, 40.0, 0.68, 45.0),
        Seat(-138.0, 128.0, 0.52, 75.0),
        Seat(138.0, 128.0, 0.52, 85.0),
    )
    private val DIAMOND = listOf(
        Seat(0.0, -62.0, 0.8, 0.0),
        Seat(-88.0, 24.0, 0.7, 35.0),
        Seat(88.0, 24.0, 0.7, 45.0),
        Seat(0.0, 110.0, 0.62, 75.0),
    )

    /** Inside the arms of the five. */
    private val SIXTH = Seat(0.0, 92.0, 0.56, 95.0)
    private val INNER = listOf(Seat(-50.0, 112.0, 0.52, 95.0), Seat(50.0, 112.0, 0.52, 105.0))
    private val LAST = listOf(Seat(-56.0, 180.0, 0.46, 105.0), Seat(56.0, 180.0, 0.46, 110.0))

    private fun seats(count: Int) = when {
        count <= 1 -> ALONE
        count == 2 -> PAIR
        count == 4 -> DIAMOND
        count <= 5 -> FLOCK.take(count)
        count == 6 -> FLOCK + SIXTH
        count == 7 -> FLOCK + INNER
        else -> FLOCK + SIXTH + LAST
    }

    /** All of them are out of sight. */
    public fun gone(count: Int): Double = GONE_MS + seats(count).last().lag

    /** How far file [i] has come from the sheet to its place, 0 to 1; it grows on the way. */
    public fun taken(i: Int, ms: Double): Double = easeInOut(part(ms, 22.0 * i, 400.0 - 22 * i))

    /** File [i] of [count], once it is on its own. */
    public fun file(i: Int, count: Int, ms: Double, height: Double): Flier {
        val seat = seats(count)[i]
        val at = ms - seat.lag
        val shaken = smooth(LEAP, LEAP + 60, at)
        // Those behind have further to go.
        val far = seat.y.coerceAtLeast(0.0) * part(at, AWAY_MS, GONE_MS - AWAY_MS)
        return Flier(
            x = seat.x + shaken * (2.2 * sin(ms / 13 + i) + 1.3 * sin(ms / 7.3 + 2 * i)),
            y = up(at, height) + seat.y - far,
            size = seat.size,
            tilt = tilt(at, if (seat.x > 0) -1 else 1),
            stretch = stretch(at),
        )
    }

    /** Down for the push, then it hovers while the world rushes by, and is gone through the top. */
    private fun up(ms: Double, height: Double): Double {
        val stand = height * 0.56
        val hover = height * 0.41
        val away = part(ms, AWAY_MS, GONE_MS - AWAY_MS)
        return stand + 30 * crouch(ms) - (stand - hover) * easeOut(part(ms, LEAP, 300.0)) - (hover + OVER) * away * away
    }

    private fun crouch(ms: Double) = smooth(CROUCH_MS, LEAP - 50, ms) * (1 - smooth(LEAP - 20, LEAP + 50, ms))

    /** Taller or flatter than it is drawn, as a fraction; as much narrower or wider at the same time. */
    private fun stretch(ms: Double): Double {
        val shot = if (ms < LEAP) 0.0 else spring((ms - LEAP) / 1_000, 0.0, 0.10, 3.4, 0.32)
        return -0.2 * crouch(ms) + shot + 0.18 * smooth(AWAY_MS, GONE_MS, ms)
    }

    /** Degrees: it rocks as it comes loose, leans back for the push, and straightens into the wind. */
    private fun tilt(ms: Double, side: Int): Double {
        val loose = part(ms, 0.0, 200.0) * (1 - smooth(CROUCH_MS, CROUCH_MS + 120, ms))
        val flying = smooth(LEAP, LEAP + 120, ms)
        return side * (-9 * sin(ms / 75) * loose - 13 * crouch(ms) + flying * (6 + 2.5 * sin(ms / 41)))
    }

    /** Stars shaken loose from them, which the world takes down with it. */
    public fun sparks(ms: Double, height: Double): List<Spark> = (0 until 18).mapNotNull { i ->
        val born = LEAP + 10 + 27 * i
        val age = (ms - born) / 640
        if (age <= 0 || age >= 1) return@mapNotNull null
        val side = if (i % 2 == 0) 1 else -1
        Spark(
            x = side * (10 + 34 * chance(i, 1) + 95 * age * (0.4 + chance(i, 2))),
            y = up(born, height) + 40 + 560 * age * (0.45 + age),
            size = (17 + 19 * chance(i, 3)) * (1 - 0.5 * age) * part(age, 0.0, 0.12),
            turn = side * 320 * age,
            shown = 1 - part(age, 0.65, 0.35),
            tone = tone(i),
        )
    }

    /** The wind: it runs past faster than the sky behind it, and is only there while there is speed. */
    public fun wind(ms: Double): List<Streak> {
        val speed = CelebrationMotion.speed(ms)
        if (speed < 0.02) return emptyList()
        val come = 2 - CelebrationMotion.world(ms)
        return (0 until 24).map { i ->
            val near = 1.1 + 1.2 * chance(i, 5)
            val length = (0.06 + 0.32 * speed) * (0.5 + 0.6 * chance(i, 6))
            val y = (chance(i, 7) * 1.5 + come * near) % 1.5 - 0.4
            // Spread evenly, then moved a little, so that no two run over each other.
            Streak((i + 0.15 + 0.7 * chance(i, 8)) / 24, y, length, speed * (0.35 + 0.65 * chance(i, 9)))
        }
    }

    /** What is left where it went out of sight, 0 to 1 and back. */
    public fun glint(ms: Double): Double = sin(PI * part(ms, GONE_MS - 60, 330.0)).coerceAtLeast(0.0)

    public fun glintTurn(ms: Double): Double = 110 * part(ms, GONE_MS - 60, 330.0)
}

/** Sulo comes out from behind the ticket and lands on it, and what it does there from then on. Places are in the frame of [Celebration]. */
public object Landing {
    private const val LAND = CelebrationMotion.LAND_MS

    /** Up behind the ticket until its eyes are over the edge, down again for the push, and off. */
    private const val PEEP_MS = CelebrationMotion.TICKET_MS + 120
    private const val DUCK_MS = LAND - 560
    private const val JUMP_MS = LAND - 430
    private const val PEEP = 12.0
    private const val DUCK = 54.0
    internal const val HOP_START = 460.0

    /** When it comes down from its hop of joy, counted from the landing. */
    public const val HOP_END: Double = 900.0

    /** Where the stars come from: the middle of the body. */
    public const val HEART_X: Double = Celebration.MASCOT_X + Mascot.FOOT_X
    public const val HEART_Y: Double = Celebration.MASCOT_Y + 108.0

    /** The star eyes give way to its own eyes, and at the very end they come back. */
    private const val STARRY_MS = CelebrationMotion.ALIVE_MS
    private const val SLEEP_MS = CelebrationMotion.REST_MS - 4_000

    /** One round of looking about: down at the ticket, up at the stars, at you, and a hop. */
    internal const val ROUND_MS = 9_000.0
    private const val ROUND_HOP = 5_900.0
    private const val ROUND_HOP_MS = 460.0

    /**
     * [deep] is how far under its place it is out of sight. With a ticket to hide behind it peeps over the edge first;
     * where none stands in front of it ([hides] false) it jumps all the way up in one go.
     */
    public fun mascot(ms: Double, deep: Double, hides: Boolean): MascotMoment {
        val jump = part(ms, JUMP_MS, LAND - JUMP_MS)
        val y = when {
            ms >= LAND -> CelebrationMotion.ticketDip(ms) - 46 * arc(part(ms, LAND + HOP_START, HOP_END - HOP_START)) - 24 * arc(roundHop(ms))
            // Thrown up well over its place, and down on it.
            hides && ms >= JUMP_MS -> (1 - jump) * (DUCK - 4 * JUMP * jump)
            hides -> deep + (PEEP - deep) * spring((ms - PEEP_MS) / 1_000, 0.0, 1.0, 3.0, 0.72) + (DUCK - PEEP) * smooth(DUCK_MS, JUMP_MS - 20, ms)
            else -> (1 - jump) * deep * (1 - 2 * jump)
        }
        return MascotMoment(
            x = 0.0,
            y = y,
            tilt = 7 * arc(jump) * (1 - jump) - 5 * sin(2 * PI * part(ms, LAND + HOP_START, HOP_END - HOP_START)),
            pose = pose(ms),
            eyes = eyes(ms),
        )
    }

    private const val JUMP = 56.0

    /** While it is true the ticket is in front of Sulo. When it changes, Sulo is wholly above the edge, so nobody sees it. */
    public fun behind(ms: Double): Boolean = ms < JUMP_MS || mascot(ms, 0.0, hides = true).y > 0 && ms < LAND

    private fun pose(ms: Double): MascotPose {
        val t = (ms - LAND) / 1_000
        val life = (if (t < 0) 0.5 else smooth(0.8, 1.6, t)) * awake(ms)
        val s = ms / 1_000
        val lean = 0.62 * sin(2 * PI * s / 4.3) + 0.38 * sin(2 * PI * s / 6.7 + 1.3)
        val tip = 0.85 * sin(2 * PI * (s - 0.9) / 4.3) + 0.5 * sin(2 * PI * s / 2.9 + 0.7) + 0.32 * sin(2 * PI * s / 1.7 + 2.1)
        // Drawn out by the jump.
        val drawn = smooth(JUMP_MS - 20, JUMP_MS + 80, ms)
        val ducked = smooth(DUCK_MS, JUMP_MS - 40, ms) * (1 - drawn)
        val stretch = when {
            t < 0 -> UP + 0.10 * drawn - 0.2 * ducked
            // Flat in a few frames when it hits.
            t < SQUASH_S -> 0.15 - 0.43 * (1 - (1 - t / SQUASH_S).pow(1.4))
            else -> spring(t - SQUASH_S, -0.28, UP, 2.9, 0.42)
        }
        val whip = if (t < 0) 0.0 else exp(-3.6 * t)
        val glance = during(ms, LEFT_MS, RIGHT_MS, 110.0) - during(ms, RIGHT_MS + 20, DUCK_MS, 110.0)
        // On the way up the wind holds the tip down, on the way down it draws it up.
        val wind = if (t < 0) drawn * (0.06 - 0.13 * part(ms, JUMP_MS, LAND - JUMP_MS)) else -0.07 * exp(-14 * t)
        return MascotPose(
            stretch = stretch + hop(ms, LAND + HOP_START, HOP_END - HOP_START, 1.0) + hop(ms, roundStart(ms) + ROUND_HOP, ROUND_HOP_MS, 0.7) * awake(ms),
            // It leans the way it looks.
            lean = 0.034 * lean * life - 0.03 * glance,
            // The tip is always the last to arrive: it is thrown down after the body has stopped, and swings.
            tip = 0.034 * tip * life + 0.07 * whip * sin(2 * PI * 1.4 * t.coerceAtLeast(0.0)),
            droop = -0.025 + wind + 0.2 * whip * sin(2 * PI * 1.9 * t.coerceAtLeast(0.0)) + 0.01 * sin(2 * PI * s / 5.1) * life,
            wave = 0.013 * life,
            phase = s / 2.3,
            rise = 0.028 * (0.5 - 0.5 * sin(2 * PI * s / 3.4)) * life,
        )
    }

    private const val LEFT_MS = PEEP_MS + 130
    private const val RIGHT_MS = PEEP_MS + 320

    private const val UP = 0.05
    private const val SQUASH_S = 0.066

    /** A hop's own shape: low before it, tall on the way, low again as it comes down. */
    private fun hop(ms: Double, from: Double, length: Double, size: Double): Double {
        val before = bump(ms, from - 60, 110.0)
        val tall = arc(part(ms, from, length)) * 0.08
        val after = ((ms - from - length) / 1_000).let { if (it <= 0) 0.0 else -0.24 * exp(-8 * it) * sin(2 * PI * 2.6 * it) }
        return size * (tall - 0.13 * before + after)
    }

    private fun roundStart(ms: Double): Double =
        if (ms < STARRY_MS) STARRY_MS else STARRY_MS + ROUND_MS * ((ms - STARRY_MS) / ROUND_MS).toInt()

    private fun roundHop(ms: Double) = if (ms < SLEEP_MS) part(ms, roundStart(ms) + ROUND_HOP, ROUND_HOP_MS) else 0.0

    private fun awake(ms: Double) = 1 - smooth(SLEEP_MS, CelebrationMotion.REST_MS - 200, ms)

    private fun eyes(ms: Double): MascotEyes {
        val t = ms - LAND
        if (t < 40) return peeping(ms)
        if (ms < STARRY_MS) {
            // They pop open already turning, and swell as they go.
            val pop = overshoot(part(t, 40.0, 320.0), 2.2)
            val turning = (t - 40) / 1_000
            return MascotEyes(
                EyeForm.STAR,
                lid = 1 - 0.95 * smooth(STARRY_MS - 74, STARRY_MS, ms),
                spin = 300 * turning,
                scale = (0.25 + 0.75 * pop) * (1.05 - 0.05 * sin(2 * PI * turning / 0.64)),
            )
        }
        if (ms >= SLEEP_MS) {
            val open = smooth(SLEEP_MS, SLEEP_MS + 120, ms)
            return MascotEyes(EyeForm.STAR, lid = 0.05 + 0.95 * open, spin = STAR_TILT)
        }
        return about(ms - roundStart(ms), ms)
    }

    /** Left, right, and then wide open for the jump. */
    private fun peeping(ms: Double): MascotEyes {
        val left = during(ms, LEFT_MS, RIGHT_MS, 90.0)
        val right = during(ms, RIGHT_MS + 20, DUCK_MS, 90.0)
        val jump = part(ms, JUMP_MS, LAND - JUMP_MS)
        return MascotEyes(
            from = EyeForm.OPEN,
            to = EyeForm.WIDE,
            change = smooth(JUMP_MS - 60, JUMP_MS + 60, ms),
            lid = (1 - 0.95 * smooth(LAND - 10, LAND + 40, ms)) * (1 - 0.9 * bump(ms, (LEFT_MS + RIGHT_MS) / 2 + 105, 100.0)),
            lookX = 0.9 * (right - left),
            lookY = -0.7 * smooth(DUCK_MS, JUMP_MS, ms) + 1.6 * smooth(0.45, 0.8, jump),
        )
    }

    /** How the two star eyes lean apart where they stand still. */
    private const val STAR_TILT = 8.0

    /** Its own eyes, [at] milliseconds into a round. */
    private fun about(at: Double, ms: Double): MascotEyes {
        val blinks = listOf(2_150.0, 4_650.0, 4_860.0, 8_200.0).sumOf { bump(at, it, 165.0) }
        val opening = smooth(0.0, 90.0, ms - STARRY_MS)
        val closing = 1 - smooth(SLEEP_MS - 74, SLEEP_MS, ms)
        return MascotEyes(
            from = EyeForm.OPEN,
            to = EyeForm.HAPPY,
            change = during(at, 5_500.0, 7_500.0, 240.0),
            lid = ((0.05 + 0.95 * opening) * (1 - 0.95 * blinks) * (0.05 + 0.95 * closing)).coerceIn(0.05, 1.0),
            lookX = -0.75 * during(at, 2_350.0, 3_350.0, 150.0) + 0.75 * during(at, 3_500.0, 4_600.0, 150.0),
            lookY = 1.0 * during(at, 450.0, 2_100.0, 150.0) - 0.9 * during(at, 2_350.0, 4_600.0, 150.0),
        )
    }

    /** Star [i] of [Celebration]: out of the body to its place, and then it floats and glitters there. */
    public fun star(i: Int, ms: Double): Spark {
        val star = Celebration.stars[i]
        val out = part(ms, LAND + 50 + 35 * i, 480.0)
        val way = overshoot(out, 1.6)
        val s = ms / 1_000 + i * 1.7
        val life = part(ms, LAND + 700, 900.0) * awake(ms)
        val x = star.x + star.size / 2
        val y = star.y + star.size / 2
        val side = if (i % 2 == 0) 1 else -1
        return Spark(
            x = HEART_X + (x - HEART_X) * way + 2.5 * sin(2 * PI * s / 5.3) * life,
            // Up in a bow rather than straight.
            y = HEART_Y + (y - HEART_Y) * way - 26 * arc(out) + 5 * sin(2 * PI * s / (2.7 + 0.35 * i)) * life,
            size = star.size * way * (1 + 0.16 * sin(2 * PI * s / (1.9 + 0.3 * i)) * life),
            turn = side * (180 * (easeOut(out) - 1) + 14 * sin(2 * PI * s / 3.9) * life),
            shown = part(out, 0.0, 0.2),
            tone = star.tone,
        )
    }

    /** The burst: large stars near, small ones flung further; out fast, hanging a moment, then falling a little as they go. */
    public fun burst(ms: Double): List<Spark> {
        if (ms < STARRY_MS) return spread(ms - LAND - 20, 26, 1.0)
        return if (ms < SLEEP_MS) spread(ms - roundStart(ms) - ROUND_HOP - 60, 8, 0.72) else emptyList()
    }

    internal fun spread(since: Double, count: Int, power: Double): List<Spark> = (0 until count).mapNotNull { i ->
        val far = i % 2 == 1
        val t = (since - 14 * i) / (1_050 + 300 * chance(i, 11))
        if (t <= 0 || t >= 1) return@mapNotNull null
        val angle = 2 * PI * i / count + 0.4 * (chance(i, 12) - 0.5)
        val way = (if (far) 178 + 46 * chance(i, 13) else 118 + 30 * chance(i, 13)) * power * easeOut(part(t, 0.0, 0.62))
        val fall = part(t, 0.5, 0.5)
        val large = if (far) 15 + 9 * chance(i, 14) else 27 + 12 * chance(i, 14)
        Spark(
            x = HEART_X + way * sin(angle + PI / 2),
            y = HEART_Y + way * 0.9 * sin(angle) + 34 * fall * fall,
            size = large * overshoot(part(t, 0.0, 0.25), 1.7) * (1 - 0.5 * fall),
            turn = (if (far) -1 else 1) * 200 * t,
            shown = 1 - part(t, 0.68, 0.32),
            tone = tone(i),
        )
    }
}

internal fun part(at: Double, from: Double, length: Double) = ((at - from) / length).coerceIn(0.0, 1.0)

internal fun easeOut(t: Double): Double = 1 - (1 - t) * (1 - t) * (1 - t)

private fun easeInOut(t: Double): Double = if (t < 0.5) 4 * t * t * t else 1 - 4 * (1 - t) * (1 - t) * (1 - t)

/** Arrives with a little too much and settles: about 7 percent with 1.4. */
internal fun overshoot(t: Double, past: Double): Double {
    val back = t - 1
    return 1 + (past + 1) * back * back * back + past * back * back
}

/** Up and down again, as something thrown: 0, 1, 0. */
internal fun arc(t: Double) = 4 * t * (1 - t)

/** Once up and down around [middle]. */
internal fun bump(at: Double, middle: Double, length: Double): Double {
    val t = 1 - 2 * abs(at - middle) / length
    return if (t <= 0) 0.0 else t * t * (3 - 2 * t)
}

/** 1 from [from] to [until], with a soft beginning and end. */
private fun during(at: Double, from: Double, until: Double, soft: Double) = smooth(from, from + soft, at) * (1 - smooth(until, until + soft, at))

/** The same number for the same star every time: a throw of the dice would differ between two phones, and two frames. */
internal fun chance(i: Int, salt: Int): Double {
    val x = sin(i * 12.9898 + salt * 78.233) * 43_758.5453
    return x - kotlin.math.floor(x)
}

internal fun tone(i: Int) = when (i % 4) {
    0, 3 -> StarTone.GOLD
    1 -> StarTone.WHITE
    else -> StarTone.ORANGE
}
