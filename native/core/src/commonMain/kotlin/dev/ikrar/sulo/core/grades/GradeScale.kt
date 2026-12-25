package dev.ikrar.sulo.core.grades

import dev.ikrar.sulo.core.net.roundHalfUp
import dev.ikrar.sulo.core.text.trimSpace
import kotlin.math.ceil
import kotlin.math.floor

/** Still to be checked against an official source, so every count made with it is called an estimate. */
private val SCALE = mapOf("A" to 4.0, "A-" to 3.75, "B+" to 3.5, "B" to 3.0, "B-" to 2.75, "C+" to 2.5, "C" to 2.0, "D" to 1.0, "E" to 0.0)

/** In the order the simulation offers them. */
public val GRADE_LETTERS: List<String> = SCALE.keys.toList()

/** Null for letters that do not count, such as T and K. */
internal fun gradeWeight(letter: String?): Double? = letter?.let { SCALE[it.trimSpace().uppercase()] }

internal fun round2(value: Double): Double = roundHalfUp(value * 100) / 100.0

private const val TOP = 4.0
private const val CLOSE = 1e-9

/** The vertical axis of the chart; [ticks] go from [min] up. */
public data class GpaAxis(val min: Double, val max: Double, val step: Double, val ticks: List<Double>)

/** Starts just under the lowest value, so that small differences near the top stay visible. */
public fun gpaAxis(values: List<Double>): GpaAxis {
    val lowest = values.minOrNull() ?: TOP
    val below = maxOf(0.0, round2(floor(round2((lowest - 0.25) / 0.25)) * 0.25))
    val min = if (TOP - below < 0.5) 3.5 else below
    val step = if (TOP - min > 2) 0.5 else 0.25
    val first = ceil(round2(min / step)) * step
    val lines = generateSequence(first) { round2(it + step) }.takeWhile { it <= TOP + CLOSE }.filter { it > min + CLOSE }.map(::round2)
    return GpaAxis(min, TOP, step, listOf(min) + lines)
}
