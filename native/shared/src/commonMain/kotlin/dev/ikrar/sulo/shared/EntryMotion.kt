package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Something on its way to its place: how far off it still is, degrees, its size, and how much of it shows. */
public data class Arrival(val x: Double, val y: Double, val turn: Double, val size: Double, val shown: Double) {
    public companion object {
        public val THERE: Arrival = Arrival(0.0, 0.0, 0.0, 1.0, 1.0)
    }
}

/**
 * What moves on the way in. Every page counts its own milliseconds from when it came, and each thing on it arrives once: the
 * cards are dealt, the notices drop in as the clock turns, the lock clicks. After that only Sulo lives.
 */
public object EntryMotion {
    /** Everything on any of the pages has arrived. */
    public const val THERE_MS: Double = 2_600.0

    /** The clock on the second page turns, and with it the first notice comes. */
    public const val TURN_MS: Double = 620.0

    /** The lock clicks: a vibration. */
    public const val CLICK_MS: Double = 640.0

    /** Sulo comes down in "Semua siap": a vibration, and the only sound of the whole way in. */
    public const val READY_LAND_MS: Double = 470.0

    /** It is the one of "Terkumpul", but nothing was handed in yet: softer than there. */
    public const val READY_VOLUME: Float = 0.55f

    private val leans = listOf(3.0, -2.5, 2.0)

    /** Dealt from below, from the left and the right in turn, each turning into its own lean. */
    public fun card(i: Int, ms: Double): Arrival {
        val t = part(ms, 160.0 + 130 * i, 560.0)
        val way = overshoot(t, 1.3)
        val side = if (i % 2 == 0) 1 else -1
        return Arrival(side * 120 * (1 - way), 300 * (1 - way), leans[i % leans.size] + side * 22 * (1 - way), 1.0, part(t, 0.0, 0.15))
    }

    public fun clock(ms: Double): String = if (ms < TURN_MS) "16.39" else EntryTexts.CLOCK

    /** From above, as on the phone itself. */
    public fun notice(i: Int, ms: Double): Arrival {
        val from = TURN_MS + 60 + 430 * i
        val way = spring((ms - from) / 1_000, 0.0, 1.0, 2.3, 0.62)
        return Arrival(0.0, -70 * (1 - way), 0.0, 0.9 + 0.1 * way, part(ms, from, 140.0))
    }

    /** It falls in large, and shakes once when it clicks. */
    public fun lock(ms: Double): Arrival {
        val t = part(ms, 120.0, 420.0)
        val clicked = (ms - CLICK_MS) / 1_000
        val shake = if (clicked <= 0) 0.0 else exp(-6 * clicked) * sin(2 * PI * 4.2 * clicked)
        return Arrival(0.0, 10 * shake, 9 * shake, (0.4 + 0.6 * overshoot(t, 1.8)) * (1 - 0.06 * bump(ms, CLICK_MS, 180.0)), part(t, 0.0, 0.3))
    }

    /** The rings that run out from the lock as it clicks. */
    public fun rings(ms: Double): List<Wave> = listOf(0.0 to 150.0, 110.0 to 105.0).mapNotNull { (later, far) ->
        val t = part(ms, CLICK_MS + later, 680.0)
        if (ms < CLICK_MS + later || t >= 1) null else Wave(52 + far * easeOut(t), 7 * (1 - t) + 1, 0.8 * (1 - t) * (1 - t))
    }

    /** Lines, rows and cards that simply rise into their place, one after the other. */
    public fun rise(i: Int, ms: Double): Arrival {
        val t = easeOut(part(ms, 90.0 + 80 * i, 380.0))
        return Arrival(0.0, 22 * (1 - t), 0.0, 1.0, t)
    }

    /** Sulo drops in and looks about for as long as the page stands. */
    public fun sulo(ms: Double): MascotMoment = ScanFlight.mascot(ms + 560, ScanFlight.WAITING)

    /** Nothing came: it hangs its head, and looks up now and then. The pose is that of [MascotMood.SAD]. */
    public fun sad(ms: Double): MascotMoment {
        val s = ms / 1_000
        val sunk = smooth(0.0, 520.0, ms)
        val up = smooth(1_800.0, 2_000.0, ms % 4_600) * (1 - smooth(3_000.0, 3_200.0, ms % 4_600))
        return MascotMoment(
            0.0, 0.0, 0.0,
            MascotPose(stretch = -0.055 * sunk + 0.012 * sin(2 * PI * s / 3.6), lean = 0.012 * sin(2 * PI * s / 5), puff = -0.04 * sunk, droop = 0.1 * sunk * (1 - 0.35 * up), wave = 0.008, phase = s / 3, ear = -0.55 * sunk, blue = 0.85 * sunk),
            MascotEyes(lid = (1 - 0.12 * sunk * (1 - up)) * (1 - 0.95 * bump(ms % 4_600, 1_780.0, 170.0)), lookY = sunk * (0.75 - 1.2 * up), cut = 0.24 * sunk, slant = -16.0 * sunk),
        )
    }

    /** "Semua siap": up from under the screen and down on its place, as at "Terkumpul" but without the embers. */
    public fun ready(ms: Double): MascotMoment = Landing.mascot(joy(ms), 700.0, hides = false)

    private fun joy(ms: Double) = ms - READY_LAND_MS + CelebrationMotion.LAND_MS
}
