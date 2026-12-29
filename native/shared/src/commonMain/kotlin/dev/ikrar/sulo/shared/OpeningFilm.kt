package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** One letter of the name: how far it is from its place, degrees, its size, and how much of it shows. */
public data class Letter(val x: Double, val y: Double, val turn: Double, val size: Double, val shown: Double)

/** Where Sulo stands on the screen, from its middle, and how large it is drawn. */
public data class Standing(val x: Double, val y: Double, val size: Double)

/**
 * How Sulo opens. The phone itself shows Sulo from the moment its icon is touched, so there is no empty screen to wait
 * through; this only goes on from there, in the very same place. The phone can show one plain colour behind it and no
 * more, so that gives way as soon as there is something better to show ([plain]).
 *
 * The first time it hops, comes down, and pushes its own name out from under its feet. Then it leaps, and the world comes
 * down with it to the first page: two seconds. [brief] is every day after that: Sulo leaps out of the way and the
 * student's own page stands there, in a third of a second.
 *
 * Every function answers for one moment, as in [CelebrationMotion]. There is no sound: people open Sulo in class.
 */
public class OpeningFilm(public val brief: Boolean) {
    /** Down on the ground, and the name comes out: a vibration. */
    public val landMs: Double = 520.0

    /** Off and away: another. */
    public val leapMs: Double = if (brief) 90.0 else 1_620.0

    /** The page it leads to may begin. */
    public val handMs: Double = if (brief) 0.0 else leapMs + 430

    /** The first time: when the world has come to rest. */
    public val endMs: Double = if (brief) 380.0 else leapMs + 1_060

    /** Everything stands as drawn: where a phone that asks for less motion stays for a moment. */
    public val standMs: Double = leapMs - 220

    /**
     * How much is left of the phone's plain colour. The first time the sky takes over [since] the first moment there was
     * one to show, without waiting for the film. Every day it gives way to the student's own page and to nothing in
     * between: a sky that comes and goes again within half a second is only a flicker, and the page has its own.
     */
    public fun plain(since: Double, ms: Double): Double = 1 - if (brief) smooth(60.0, 280.0, ms) else smooth(0.0, PLAIN_MS, since)

    /** The lowest sky of the way up lies under the plain colour until the film runs over the very same one. */
    public fun ground(ms: Double): Boolean = !brief && ms <= 0

    /** From where the phone drew it to its place over the name. [scale]: how large the logo is on this screen. */
    public fun standing(ms: Double, scale: Double): Standing {
        val way = if (brief) 0.0 else smooth(HOP_MS, landMs, ms)
        fun between(from: Double, to: Double) = from + (to - from) * way
        return Standing(between(START_X * START, 0.0), between(START_Y * START, FOOT_Y * scale), between(START, UNIT * scale))
    }

    public fun mascot(ms: Double): MascotMoment? {
        val flight = if (brief) 270.0 else 420.0
        if (ms >= leapMs + flight) return null
        val s = ms / 1_000
        // Its first moment is the phone's own picture, so it starts from perfectly still.
        val alive = smooth(0.0, 220.0, ms)
        val hop = if (brief) 0.0 else part(ms, HOP_MS, landMs - HOP_MS)
        val down = (ms - landMs) / 1_000
        val landed = if (brief || down < 0) 0.0 else exp(-7.5 * down) * sin(2 * PI * 2.9 * down + PI / 2) * smooth(landMs, landMs + 45, ms)
        val before = if (brief) 0.0 else smooth(0.0, HOP_MS - 20, ms) * (1 - smooth(HOP_MS - 10, HOP_MS + 60, ms))
        val crouch = smooth(leapMs - (if (brief) 90 else 200), leapMs - 20, ms) * (1 - smooth(leapMs - 10, leapMs + 50, ms))
        val away = part(ms, leapMs, flight)
        val rising = smooth(leapMs, leapMs + 70, ms)
        val glad = if (brief) 0.0 else smooth(landMs + 90, landMs + 190, ms) * (1 - smooth(leapMs - 380, leapMs - 270, ms))
        return MascotMoment(
            x = 0.0,
            y = -64 * arc(hop) - (if (brief) 1_500 else 940) * away * away,
            tilt = -7 * sin(PI * hop) * (1 - hop),
            pose = MascotPose(
                stretch = -0.17 * before + 0.12 * sin(PI * hop) * (1 - 0.9 * hop) - 0.27 * landed - 0.22 * crouch + 0.17 * rising,
                lean = 0.03 * alive * sin(2 * PI * s / 1.9),
                tip = 0.05 * alive * sin(2 * PI * s / 1.3) + 0.08 * landed,
                droop = 0.05 * sin(PI * hop) - 0.06 * landed + 0.09 * rising,
                puff = 0.05 * landed,
                wave = 0.02 * alive,
                phase = s / 0.9,
                ear = 0.45 * glad,
                bright = 0.8 * glad,
            ),
            eyes = MascotEyes(
                from = EyeForm.WIDE,
                to = EyeForm.HAPPY,
                change = glad,
                lid = 1 - 0.95 * if (brief) 0.0 else bump(ms, landMs + 60, 130.0),
                lookY = 0.6 * smooth(HOP_MS, HOP_MS + 120, ms) * (1 - smooth(landMs, landMs + 80, ms)) * (if (brief) 0 else 1) - 0.9 * smooth(leapMs - 240, leapMs - 120, ms),
            ),
        )
    }

    /** Pushed out from under its feet to both sides as it comes down; at the leap they stay behind and fall. */
    public fun letters(ms: Double): List<Letter> = List(4) { i ->
        val side = i - 1.5
        val t = part(ms, landMs - 30 + 22 * (if (side < 0) -side else side), 400.0)
        if (brief || t <= 0) return@List Letter(0.0, 0.0, 0.0, 0.0, 0.0)
        val way = overshoot(t, 1.7)
        val left = part(ms, leapMs + 18 * i, 440.0)
        Letter(
            x = -Wordmark.letters[i].x * (1 - way),
            y = -40 * (1 - way) + 940 * left * left,
            turn = side * 16 * (1 - way) + side * 14 * left,
            size = 0.2 + 0.8 * way,
            shown = part(t, 0.0, 0.12),
        )
    }

    /** "Bukan aplikasi resmi Unhas". */
    public fun line(ms: Double): Double = if (brief) 0.0 else part(ms, landMs + 160, 260.0) * (1 - part(ms, leapMs, 160.0))

    /** The moment of [CelebrationMotion] the way up is at. */
    public fun climb(ms: Double): Double = if (ms < leapMs) 0.0 else ms - leapMs + CelebrationMotion.LEAP_MS

    public companion object {
        /** The logo as drawn: the flame over the name. */
        public const val WIDTH: Double = 214.0
        public const val HEIGHT: Double = 240.75

        /** Where its foot stands, from the middle of the logo. */
        public const val FOOT_Y: Double = 40.1

        /** Its size beside that on the pages. */
        public const val UNIT: Double = 0.8708

        /** Its size in the phone's own picture, on every screen; the drawing's middle is the screen's. */
        public const val START: Double = 0.62
        private const val START_X = Mascot.FOOT_X - Celebration.MASCOT_WIDTH / 2
        private const val START_Y = Mascot.FOOT_Y - Celebration.MASCOT_HEIGHT / 2
        private const val HOP_MS = 130.0

        /** The plain colour is gone after this. */
        public const val PLAIN_MS: Double = 140.0
    }
}
