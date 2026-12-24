package dev.ikrar.sulo.shared

/** One grey bar, measured from the top left of the panel it stands in. */
public data class SkeletonBar(val x: Double, val y: Double, val width: Double, val height: Double, val radius: Double)

/** A tablet's right panel while nothing has been read yet, read from the Figma frame "Tablet mendatar, memuat Tugas". */
public object DetailSkeleton {
    public val bars: List<SkeletonBar> = listOf(
        // The title, the course, and the three figures.
        SkeletonBar(32.0, 31.0, 383.4, 16.0, 8.0),
        SkeletonBar(32.0, 66.0, 108.9, 12.0, 6.0),
        SkeletonBar(32.0, 103.4, 63.0, 10.2, 5.1),
        SkeletonBar(32.0, 122.2, 45.9, 15.6, 7.8),
        SkeletonBar(124.0, 103.4, 49.5, 10.2, 5.1),
        SkeletonBar(124.0, 122.2, 49.5, 15.6, 7.8),
        SkeletonBar(201.0, 103.4, 37.8, 10.2, 5.1),
        SkeletonBar(201.0, 122.2, 146.7, 15.6, 7.8),
        // The two buttons.
        SkeletonBar(32.0, 164.0, 320.0, 55.0, 26.0),
        SkeletonBar(364.0, 164.0, 180.0, 55.0, 27.5),
        // Left: instructions, attachment, note.
        SkeletonBar(32.0, 255.0, 106.2, 12.0, 6.0),
        SkeletonBar(32.0, 302.5, 268.2, 16.0, 8.0),
        SkeletonBar(32.0, 364.0, 64.8, 12.0, 6.0),
        SkeletonBar(32.0, 391.0, 44.0, 44.0, 12.0),
        SkeletonBar(90.0, 398.5, 127.8, 12.0, 6.0),
        SkeletonBar(90.0, 417.9, 209.7, 10.2, 5.1),
        SkeletonBar(32.0, 457.0, 53.1, 12.0, 6.0),
        SkeletonBar(32.0, 479.0, 298.0, 74.0, 20.0),
        // Right: reminder and steps.
        SkeletonBar(356.0, 258.0, 69.3, 12.0, 6.0),
        SkeletonBar(356.0, 280.0, 342.0, 65.0, 20.0),
        SkeletonBar(356.0, 367.0, 67.4, 12.0, 6.0),
        SkeletonBar(653.0, 367.9, 40.5, 10.2, 5.1),
        SkeletonBar(356.0, 396.0, 22.0, 22.0, 7.0),
        SkeletonBar(390.0, 401.0, 115.8, 12.0, 6.0),
        SkeletonBar(356.0, 436.0, 22.0, 22.0, 7.0),
        SkeletonBar(390.0, 441.0, 84.9, 12.0, 6.0),
        SkeletonBar(356.0, 476.0, 22.0, 22.0, 7.0),
        SkeletonBar(390.0, 481.0, 154.4, 12.0, 6.0),
    )
}
