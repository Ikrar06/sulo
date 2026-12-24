package dev.ikrar.sulo.shared

/** Bar widths of one row while loading, as drawn: a page of equal bars looks like an error. */
public data class SkeletonRow(val name: Int, val course: Int, val due: Int)

public object TaskSkeleton {
    public val groups: List<List<SkeletonRow>> = listOf(
        listOf(SkeletonRow(139, 81, 38)),
        listOf(SkeletonRow(128, 136, 35), SkeletonRow(222, 106, 40)),
        listOf(SkeletonRow(94, 141, 42), SkeletonRow(153, 141, 36), SkeletonRow(183, 136, 42), SkeletonRow(157, 87, 53)),
    )
}
