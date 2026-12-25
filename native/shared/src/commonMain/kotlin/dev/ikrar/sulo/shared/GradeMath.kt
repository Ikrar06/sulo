package dev.ikrar.sulo.shared

/**
 * What a letter weighs, in quarters of a point, so that nothing is lost to rounding on the way.
 * NEEDS VERIFICATION against an official source of Unhas: every number made from it is called an estimate.
 */
internal val LETTERS: Map<String, Int> = linkedMapOf("A" to 16, "A-" to 15, "B+" to 14, "B" to 12, "B-" to 11, "C+" to 10, "C" to 8, "D" to 4, "E" to 0)

/** Null for a letter outside the scale: T, K, or none yet. */
internal fun weightOf(letter: String?): Int? = letter?.filterNot { it.isWhitespace() }?.uppercase()?.let(LETTERS::get)

/** A grade average in hundredths, 354 for 3,54. Null without credits that count. */
internal fun averageOf(rows: List<Pair<Int, String?>>): Int? {
    val counted = rows.mapNotNull { (credits, letter) -> weightOf(letter)?.takeIf { credits > 0 }?.let { credits to it } }
    val credits = counted.sumOf { it.first }
    if (credits == 0) return null
    return (counted.sumOf { it.first * it.second } * 50 + credits) / (2 * credits)
}

/** "3,54" */
internal fun gradeLabel(hundredths: Int): String = "${hundredths / 100},${(hundredths % 100).toString().padStart(2, '0')}"

/** The chart's three lines. Tight around the values, so a change of 0,05 can still be seen. */
public data class GradeAxis(val low: Int, val high: Int, val labels: List<String>) {
    /** 0 on the lowest line, 1 on the highest. */
    public fun share(value: Int): Float = (value - low).toFloat() / (high - low)
}

private val STEPS = listOf(10, 20, 25, 50, 100, 200)
private const val HIGHEST = 400

internal fun axisOf(values: List<Int>): GradeAxis {
    if (values.isEmpty()) return axis(HIGHEST - 2 * STEPS.first(), STEPS.first())
    STEPS.forEach { step ->
        val low = minOf(values.min() / step * step, HIGHEST - 2 * step)
        if (low + 2 * step >= values.max()) return axis(low, step)
    }
    return axis(0, STEPS.last())
}

private fun axis(low: Int, step: Int): GradeAxis {
    val lines = listOf(low, low + step, low + 2 * step)
    val short = lines.all { it % 10 == 0 }
    return GradeAxis(low, lines.last(), lines.map { if (short) gradeLabel(it).dropLast(1) else gradeLabel(it) })
}
