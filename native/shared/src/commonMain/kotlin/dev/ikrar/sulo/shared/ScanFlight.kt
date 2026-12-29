package dev.ikrar.sulo.shared

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** A small square on its way: its middle, its size, degrees, and 0 to 1 how much of it shows. */
public data class Bit(val x: Double, val y: Double, val size: Double, val turn: Double, val shown: Double, val tone: StarTone)

/** The ring that runs out from under Sulo when it lands: how wide it is by now, how thick, and how much of it shows. */
public data class Wave(val radius: Double, val thick: Double, val shown: Double)

/**
 * How a scanned code becomes "Presensi berhasil". A code bursts into its squares. Sulo drops onto the card and waits, the
 * squares circling around it, for as long as SIKOLA takes. When SIKOLA has it, Sulo draws the squares in, shoots up through
 * the clouds, and comes down on the card that says so; then the badge is stamped on it.
 *
 * Every function takes [ms] since the screen came and `since`, the milliseconds since SIKOLA's answer, negative while there
 * is none. Places are in the frame of [Celebration], with the card's edge at its foot. The squares are a drawing that
 * is always the same: nothing of the real code is in them. The way up is that of [CelebrationMotion], the end [Landing]'s.
 */
public object ScanFlight {
    /** While SIKOLA has not answered. */
    public const val WAITING: Double = -1.0

    /** It takes off: the first vibration. */
    public const val LAUNCH_MS: Double = 300.0

    /** It lands on the card: the second one, and where a touch jumps to. */
    public const val LAND_MS: Double = 1_900.0

    /** The badge comes down: the third. */
    public const val STAMP_MS: Double = 2_330.0

    /** All has come to rest. */
    public const val REST_MS: Double = LAND_MS + CelebrationMotion.REST_MS - CelebrationMotion.LAND_MS

    /** Where a phone that asks for less motion stands while it waits. */
    public const val CALM_MS: Double = 1_700.0

    private const val BURST_MS = 470.0
    private const val DROP_MS = 640.0
    private const val ON_CARD_MS = 1_000.0
    private const val SWAP_MS = 900.0
    private const val ROUND_MS = 4_200.0
    private const val HIGH = 620.0

    /** The sky comes over the camera, 0 to 1. */
    public fun fade(ms: Double): Double = out(share(ms, 0.0, 260.0))

    /** The moment of [CelebrationMotion] that the way up is at; before the launch nothing has moved yet. */
    public fun climb(since: Double): Double =
        if (since < 0) 0.0 else since + CelebrationMotion.LEAP_MS - LAUNCH_MS

    /** The same for [Landing]. */
    private fun landing(since: Double) = since - LAND_MS + CelebrationMotion.LAND_MS

    public fun mascot(ms: Double, since: Double): MascotMoment = when {
        since >= LAND_MS -> Landing.mascot(landing(since), 0.0, hides = false)
        since >= 0 -> flying(ms, since)
        else -> waiting(ms, 1.0)
    }

    /** [free] goes to 0 as it stops looking about. */
    internal fun waiting(ms: Double, free: Double): MascotMoment {
        val fall = share(ms, DROP_MS, ON_CARD_MS - DROP_MS)
        val t = (ms - ON_CARD_MS) / 1_000
        val s = ms / 1_000
        val at = if (t < 0.5) 0.0 else ((t - 0.5) * 1_000) % ROUND_MS
        val left = held(at, 200.0, 1_250.0)
        val right = held(at, 1_550.0, 2_600.0)
        val up = held(at, 2_850.0, 3_800.0)
        val life = smooth(0.4, 1.0, t) * free
        val blink = listOf(100.0, 1_400.0, 2_720.0, 3_950.0).sumOf { peak(at, it, 160.0) } * free
        return MascotMoment(
            x = 0.0,
            y = -HIGH * (1 - fall * fall) + cardDip(ms, WAITING),
            tilt = 0.0,
            pose = MascotPose(
                stretch = if (t < 0) 0.12 else spring(t, -0.26, 0.0, 2.9, 0.42),
                lean = 0.036 * (right - left) * free,
                tip = 0.05 * sin(2 * PI * s / 2.3) * life - 0.05 * (right - left) * free,
                droop = if (t < 0) -0.10 else -0.02 * up * free,
                wave = 0.013 * life,
                phase = s / 2.1,
                rise = 0.03 * (0.5 - 0.5 * cos(2 * PI * s / 2.6)) * life,
                ear = 0.5 * up * free,
            ),
            eyes = MascotEyes(
                EyeForm.OPEN, EyeForm.WIDE, change = up * free,
                lid = (1 - 0.95 * blink).coerceIn(0.05, 1.0),
                lookX = 0.9 * (right - left) * free,
                lookY = (-0.9 * up + 0.25 * (left + right)) * free,
            ),
        )
    }

    private fun flying(ms: Double, since: Double): MascotMoment {
        val still = waiting(ms, 1 - smooth(0.0, 140.0, since))
        // It gathers itself, trembling, while the squares go in.
        val crouch = smooth(40.0, LAUNCH_MS - 60, since) * (1 - smooth(LAUNCH_MS - 20, LAUNCH_MS + 60, since))
        val away = smooth(LAUNCH_MS, LAUNCH_MS + 90, since)
        val fall = share(since, LAND_MS - 330, 330.0)
        val hover = 118 * out(share(since, LAUNCH_MS, 320.0)) + 52 * smooth(LAND_MS - 620, LAND_MS - 330, since)
        val steady = 1 - smooth(1_100.0, 1_500.0, since)
        return MascotMoment(
            x = 1.6 * sin(since / 11) * crouch + away * steady * (2.4 * sin(since / 14) + 9 * sin(since / 190)),
            y = still.y * (1 - away) - hover * (1 - fall * fall) + 7 * sin(since / 120) * away * steady,
            tilt = away * steady * 5 * sin(since / 210) + 6 * peak(since, LAND_MS - 330, 560.0),
            pose = still.pose.copy(
                stretch = still.pose.stretch * (1 - away) - 0.24 * crouch +
                    spring((since - LAUNCH_MS) / 1_000, 0.0, 0.15, 3.2, 0.30) * away,
                // Rushing up holds the tip down; coming down it stands up.
                droop = still.pose.droop * (1 - away) + away * (0.10 * steady - 0.12 * fall + 0.02 * sin(since / 37) * steady),
                puff = 0.10 * crouch,
                wave = still.pose.wave + 0.022 * away * steady,
                phase = still.pose.phase + since / 420 * away,
                flick = still.pose.flick + 0.022 * away * steady,
                ear = still.pose.ear * (1 - away) + 1.1 * away,
                bright = 0.35 * away,
            ),
            eyes = MascotEyes(
                EyeForm.OPEN, EyeForm.WIDE, change = maxOf(still.eyes.change * (1 - crouch), away),
                lid = still.eyes.lid * (1 - 0.72 * crouch),
                lookX = still.eyes.lookX,
                lookY = still.eyes.lookY * (1 - away) + away * (-0.8 * (1 - smooth(LAND_MS - 520, LAND_MS - 300, since)) + 0.8 * smooth(LAND_MS - 420, LAND_MS - 200, since)),
            ),
        )
    }

    /** How far the card is under its place: 1 is out of sight. The one that waits stays behind; the one that tells comes up. */
    public fun cardBelow(ms: Double, since: Double): Double = when {
        since < LAUNCH_MS -> 1 - out(share(ms, 520.0, 420.0))
        since < SWAP_MS -> share(since, LAUNCH_MS, 330.0).let { it * it }
        else -> 1 - out(share(since, 1_260.0, 420.0))
    }

    /** How far it gives, in drawn pixels, each time something comes down on it. */
    public fun cardDip(ms: Double, since: Double): Double =
        if (since >= LAND_MS) CelebrationMotion.ticketDip(landing(since)) + 6 * CelebrationMotion.give(since - STAMP_MS)
        else 13 * CelebrationMotion.give(ms - ON_CARD_MS)

    /** Degrees: the stamp comes down on one side of it. */
    public fun cardTilt(since: Double): Double = -1.1 * CelebrationMotion.give(since - STAMP_MS)

    /** The card out of sight is the one with the answer. */
    public fun told(since: Double): Boolean = since >= SWAP_MS

    /** The badge, from large above the card to its own size on it. */
    public fun stamp(since: Double): Double {
        val t = share(since, STAMP_MS - 210, 210.0)
        return 2.7 - 1.7 * t * t - 0.10 * CelebrationMotion.give(since - STAMP_MS)
    }

    public fun stampShown(since: Double): Double = share(since, STAMP_MS - 210, 120.0)

    /** The button that leads away, 0 to 1. */
    public fun home(since: Double): Double = out(share(since, LAND_MS + 260, 260.0))

    /** What it throws off as it lands. */
    public fun embers(since: Double): List<Ember> = if (since < LAND_MS) emptyList() else Landing.embers(landing(since))

    /** The two rings at the landing, and the one under the stamp. */
    public fun waves(since: Double): List<Wave> = listOf(LAND_MS to 250.0, LAND_MS + 110 to 190.0, STAMP_MS to 150.0).mapNotNull { (from, far) ->
        val t = share(since, from, 620.0)
        if (since < from || t >= 1) null else Wave(30 + far * out(t), 9 * (1 - t) + 1, 0.75 * (1 - t) * (1 - t))
    }

    /** The squares; [front] are those that pass before Sulo just now. */
    public fun bits(ms: Double, since: Double, front: Boolean): List<Bit> {
        if (since >= LAUNCH_MS) return emptyList()
        val taken = share(since, 0.0, LAUNCH_MS - 30).let { it * it }
        val shaken = smooth(300.0, BURST_MS, ms)
        return modules.mapIndexedNotNull { i, (column, row) ->
            val loose = share(ms, BURST_MS + 5 * i, 620.0)
            val stays = i % 5 != 4
            // Faster as they are drawn in.
            val angle = 2 * PI * (i * 0.618034 + ms / (3_300 + 900 * dice(i, 1))) + 3 * taken
            if ((loose > 0.3 && sin(angle) > 0) != front) return@mapIndexedNotNull null
            val wide = 122 + 44 * dice(i, 2)
            val way = past(loose)
            // In the code: a breath, then pressed together before it bursts.
            val whole = (0.86 + 0.14 * out(share(ms, 0.0, 260.0))) * (1 - 0.14 * shaken)
            val fromX = (column - 4) * CELL * whole + 1.5 * sin(ms / 9 + i) * shaken * (1 - loose)
            val fromY = (row - 4) * CELL * whole
            val toX = wide * cos(angle)
            val toY = (26 + 20 * dice(i, 3)) * sin(angle) + 0.24 * toX + 7 * sin(ms / 700 + i) - ABOVE_THE_EYES
            val left = 1 - taken
            Bit(
                x = Landing.HEART_X + (fromX + (toX - fromX) * way) * left,
                y = Landing.HEART_Y + (fromY + (toY - fromY) * way) * left - 70 * 4 * loose * (1 - loose) * dice(i, 4),
                size = (CELL * 0.92 * whole * (1 - loose) + (6 + 8 * dice(i, 5)) * (0.82 + 0.24 * sin(angle)) * loose) * (1 - 0.6 * taken),
                turn = loose * (if (i % 2 == 0) 1 else -1) * (90 + ms / 14),
                shown = fade(ms) * if (stays) 1.0 else 1 - loose,
                tone = if (i % 3 == 0) StarTone.WHITE else if (i % 3 == 1) StarTone.GOLD else StarTone.ORANGE,
            )
        }
    }

    private const val CELL = 17.0

    /** They pass before its forehead, never before its eyes. */
    private const val ABOVE_THE_EYES = 34.0

    /** Looks like a code and is none: column and row of every filled square. */
    private val modules: List<Pair<Int, Int>> = listOf(
        "111010111",
        "101001101",
        "111010111",
        "010110010",
        "101101101",
        "010011010",
        "111010110",
        "101101011",
        "111010101",
    ).flatMapIndexed { row, line -> line.mapIndexedNotNull { column, c -> if (c == '1') column to row else null } }

    private fun share(at: Double, from: Double, length: Double) = ((at - from) / length).coerceIn(0.0, 1.0)

    private fun out(t: Double) = 1 - (1 - t) * (1 - t) * (1 - t)

    /** Arrives with a little too much. */
    private fun past(t: Double): Double = (t - 1).let { 1 + 2.5 * it * it * it + 1.5 * it * it }

    private fun held(at: Double, from: Double, until: Double) = smooth(from, from + 170, at) * (1 - smooth(until, until + 170, at))

    private fun peak(at: Double, middle: Double, length: Double): Double {
        val t = 1 - 2 * kotlin.math.abs(at - middle) / length
        return if (t <= 0) 0.0 else t * t * (3 - 2 * t)
    }

    private fun dice(i: Int, salt: Int): Double = (sin(i * 12.9898 + salt * 78.233) * 43_758.5453).let { it - floor(it) }
}
