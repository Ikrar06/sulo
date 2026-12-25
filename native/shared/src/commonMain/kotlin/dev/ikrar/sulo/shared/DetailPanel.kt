package dev.ikrar.sulo.shared

/**
 * How a detail fills the panel beside the list. The buttons, the cards and the columns all end on the same edges: the
 * buttons share the full width equally, and with two of them each stands exactly above one of the two columns.
 */
public object DetailPanel {
    /** Room left and right of everything in the panel. */
    public const val EDGE: Double = 32.0

    /** Between the columns, and between buttons beside each other. */
    public const val GAP: Double = 20.0

    /** Between buttons under one another. */
    public const val STACKED_GAP: Double = 12.0

    /** Under this width the two columns would each be too thin to read. */
    public const val TWO_COLUMNS: Double = 560.0

    private const val WIDE_BUTTON = 215.0
    private const val SMALL_BUTTON = 170.0

    /** Whether that many buttons fit beside each other with their words on one line. Three always have short words. */
    public fun beside(inside: Double, buttons: Int): Boolean {
        val least = if (buttons > 2) SMALL_BUTTON else WIDE_BUTTON
        return inside >= buttons * least + (buttons - 1) * GAP
    }

    /** One of the two columns, or everything where there is only one. */
    public fun column(inside: Double): Double = if (inside >= TWO_COLUMNS) (inside - GAP) / 2 else inside
}
