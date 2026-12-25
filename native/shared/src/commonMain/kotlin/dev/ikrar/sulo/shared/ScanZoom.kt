package dev.ikrar.sulo.shared

/** One button of the zoom row. The lit one tells the zoom as it is, also between two steps after a pinch. */
public data class ZoomChoice(val ratio: Float, val label: String, val lit: Boolean)

/** How near the scanner comes. Every phone reaches differently far, so the row holds only what its own camera can do. */
public object ScanZoom {
    /** Beyond this a hand can no longer hold a code in the frame. */
    public const val MOST: Float = 10f
    private val steps = listOf(1f, 2f, 3f, 5f, MOST)
    private const val NEAR = 0.05f

    /** For a camera that reaches [most]; empty when it cannot come nearer by even one step. */
    public fun choices(most: Float, zoom: Float): List<ZoomChoice> {
        val own = steps.filter { it <= most + NEAR }
        if (own.size < 2) return emptyList()
        val lit = own.indexOfLast { it <= zoom + NEAR }.coerceAtLeast(0)
        return own.mapIndexed { i, step -> ZoomChoice(step, ScanTexts.zoom(if (i == lit) zoom else step), i == lit) }
    }
}
