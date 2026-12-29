package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Sulo on "Selamat datang kembali": it slept while nobody was here, wakes, and hops once when there is something to see. */
public object WelcomeMotion {
    /** It is wide awake: what was found is not told before. */
    public const val AWAKE_MS: Double = 2_100.0

    /** The moment of [ScanFlight] from which it only looks about. */
    private const val IDLE = 1_700.0
    private const val HOP = 160.0
    private const val HOP_MS = 440.0
    private const val GLAD_MS = 1_900.0

    /** [ms] since it was first seen; [since] what was found was told, negative before. [glad]: there is something new. */
    public fun mascot(ms: Double, since: Double, glad: Boolean): MascotMoment {
        val joy = if (glad && since >= 0) since else -1.0
        // It stops looking about for as long as it is glad.
        val free = if (joy < 0) 1.0 else 1 - smooth(0.0, 140.0, joy) * (1 - smooth(GLAD_MS, GLAD_MS + 300, joy))
        val idle = ScanFlight.waiting(IDLE + maxOf(0.0, ms - AWAKE_MS), free * smooth(AWAKE_MS - 100, AWAKE_MS + 300, ms))
        return if (ms < AWAKE_MS) waking(ms, idle) else if (joy >= 0) hopping(joy, idle) else idle
    }

    private fun waking(ms: Double, awake: MascotMoment): MascotMoment {
        val s = ms / 1_000
        val up = smooth(1_150.0, 1_650.0, ms)
        val down = 1 - up
        // One eye-opening that does not last yet, then the real one.
        val lid = 0.05 + 0.3 * bump(ms, 830.0, 460.0) + 0.95 * smooth(1_250.0, 1_500.0, ms)
        val shaken = (ms - 1_500) / 1_000
        val shake = if (shaken <= 0) 0.0 else 0.09 * exp(-6 * shaken) * sin(2 * PI * 3.4 * shaken) * (1 - smooth(1_900.0, AWAKE_MS, ms))
        val pose = awake.pose
        return awake.copy(
            pose = pose.copy(
                stretch = pose.stretch * up - 0.09 * down + 0.11 * bump(ms, 1_560.0, 700.0),
                lean = pose.lean * up + 0.035 * down,
                tip = pose.tip * up + shake,
                droop = pose.droop * up + 0.17 * down - 0.06 * bump(ms, 1_560.0, 700.0),
                wave = pose.wave * up + 0.006 * down,
                // Slow breaths, as someone asleep.
                rise = pose.rise * up + 0.035 * (0.5 - 0.5 * cos(2 * PI * s / 1.9)) * down,
                flick = pose.flick * up + 0.006 * down,
                ear = pose.ear * up - 0.35 * down,
                dim = 0.5 * down,
            ),
            eyes = awake.eyes.copy(lid = lid.coerceIn(0.05, 1.0), lookX = awake.eyes.lookX * up, lookY = awake.eyes.lookY * up + 0.5 * down),
        )
    }

    private fun hopping(joy: Double, idle: MascotMoment): MascotMoment {
        val landed = (joy - HOP - HOP_MS) / 1_000
        val settle = if (landed <= 0) 0.0 else -0.2 * exp(-8 * landed) * sin(2 * PI * 2.6 * landed)
        val happy = smooth(140.0, 260.0, joy) * (1 - smooth(GLAD_MS - 160, GLAD_MS, joy))
        val eyes = idle.eyes
        return idle.copy(
            y = idle.y - 40 * arc(part(joy, HOP, HOP_MS)),
            pose = idle.pose.copy(stretch = idle.pose.stretch - 0.1 * bump(joy, HOP - 40, 200.0) + 0.08 * arc(part(joy, HOP, HOP_MS)) + settle, ear = idle.pose.ear + 0.4 * happy, bright = 0.8 * happy),
            // Wide eyes have come back to their own form before the glad ones begin.
            eyes = if (happy > 0) eyes.copy(from = EyeForm.OPEN, to = EyeForm.HAPPY, change = happy) else eyes,
        )
    }
}
