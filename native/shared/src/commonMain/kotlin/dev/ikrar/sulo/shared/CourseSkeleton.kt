package dev.ikrar.sulo.shared

/** Bar widths of one row while loading, as drawn. */
public data class CourseBones(val name: Int, val line: Int, val fresh: Boolean = false)

public data class FileBones(val name: Int, val line: Int, val pill: Int, val pillHeight: Int)

/** Read from the Figma frames "Memuat Kuliah" and "Memuat isi mata kuliah". */
public object CourseSkeleton {
    public val rows: List<CourseBones> = listOf(
        CourseBones(121, 148, fresh = true),
        CourseBones(93, 151),
        CourseBones(163, 153),
        CourseBones(133, 174),
        CourseBones(157, 169),
        CourseBones(71, 149),
    )

    /** Two weeks of files, under a heading each. */
    public val files: List<List<FileBones>> = listOf(
        listOf(FileBones(141, 77, 109, 29), FileBones(177, 115, 88, 42)),
        listOf(FileBones(167, 81, 109, 29), FileBones(156, 135, 109, 29)),
    )
    public const val PIECES: Int = 11
    public val legend: List<Int> = listOf(44, 75, 80)
}
