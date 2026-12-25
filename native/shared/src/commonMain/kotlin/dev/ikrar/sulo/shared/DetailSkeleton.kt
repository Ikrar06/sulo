package dev.ikrar.sulo.shared

/** One grey bar, measured from the top left of the panel it stands in. */
public data class SkeletonBar(val x: Double, val y: Double, val width: Double, val height: Double, val radius: Double)

/** A tablet's right panel while nothing has been read yet, read from the Figma frame "Tablet mendatar, memuat Tugas". */
public object DetailSkeleton {
    /** The bars for a panel this wide; they end on the same edges as what comes after them. */
    public fun bars(width: Double): List<SkeletonBar> {
        val inside = width - 2 * DetailPanel.EDGE
        val column = DetailPanel.column(inside)
        val two = column < inside
        val right = if (two) DetailPanel.EDGE + column + DetailPanel.GAP else DetailPanel.EDGE
        val beside = DetailPanel.beside(inside, buttons = 2)
        val button = if (beside) (inside - DetailPanel.GAP) / 2 else inside
        val under = if (beside) 0.0 else BUTTON + DetailPanel.STACKED_GAP
        // In one column the student's own comes after the note.
        val own = if (two) under else under + 310.0
        return listOf(
            // The title, the course, and the three figures.
            SkeletonBar(32.0, 31.0, minOf(383.4, inside - 60.0), 16.0, 8.0),
            SkeletonBar(32.0, 66.0, 108.9, 12.0, 6.0),
            SkeletonBar(32.0, 103.4, 63.0, 10.2, 5.1),
            SkeletonBar(32.0, 122.2, 45.9, 15.6, 7.8),
            SkeletonBar(124.0, 103.4, 49.5, 10.2, 5.1),
            SkeletonBar(124.0, 122.2, 49.5, 15.6, 7.8),
            SkeletonBar(201.0, 103.4, 37.8, 10.2, 5.1),
            SkeletonBar(201.0, 122.2, 146.7, 15.6, 7.8),
            // The two buttons.
            SkeletonBar(DetailPanel.EDGE, 164.0, button, BUTTON, 27.5),
            SkeletonBar(if (beside) DetailPanel.EDGE + button + DetailPanel.GAP else DetailPanel.EDGE, 164.0 + under, button, BUTTON, 27.5),
            // Left: instructions, attachment, note.
            SkeletonBar(32.0, 258.0 + under, 106.2, 12.0, 6.0),
            SkeletonBar(32.0, 302.5 + under, minOf(268.2, column), 16.0, 8.0),
            SkeletonBar(32.0, 364.0 + under, 64.8, 12.0, 6.0),
            SkeletonBar(32.0, 391.0 + under, 44.0, 44.0, 12.0),
            SkeletonBar(90.0, 398.5 + under, 127.8, 12.0, 6.0),
            SkeletonBar(90.0, 417.9 + under, minOf(209.7, column - 58.0), 10.2, 5.1),
            SkeletonBar(32.0, 457.0 + under, 53.1, 12.0, 6.0),
            SkeletonBar(32.0, 479.0 + under, column, 74.0, 20.0),
            // Right: reminder and steps.
            SkeletonBar(right, 258.0 + own, 69.3, 12.0, 6.0),
            SkeletonBar(right, 280.0 + own, column, 65.0, 20.0),
            SkeletonBar(right, 367.0 + own, 67.4, 12.0, 6.0),
            SkeletonBar(right + column - 45.0, 367.9 + own, 40.5, 10.2, 5.1),
            SkeletonBar(right, 396.0 + own, 22.0, 22.0, 7.0),
            SkeletonBar(right + 34.0, 401.0 + own, 115.8, 12.0, 6.0),
            SkeletonBar(right, 436.0 + own, 22.0, 22.0, 7.0),
            SkeletonBar(right + 34.0, 441.0 + own, 84.9, 12.0, 6.0),
            SkeletonBar(right, 476.0 + own, 22.0, 22.0, 7.0),
            SkeletonBar(right + 34.0, 481.0 + own, 154.4, 12.0, 6.0),
        ).map { it.copy(width = minOf(it.width, width - DetailPanel.EDGE - it.x)) }
    }

    private const val BUTTON = 55.0
}
