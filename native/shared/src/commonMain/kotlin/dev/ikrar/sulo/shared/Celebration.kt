package dev.ikrar.sulo.shared

public enum class StarTone { GOLD, ORANGE, WHITE }

/** A star around the mascot, by its corner and size. */
public data class CelebrationStar(val x: Double, val y: Double, val size: Double, val tone: StarTone)

/** The mascot and its stars above "Terkumpul", placed as drawn in a frame 390 wide. */
public object Celebration {
    public const val WIDTH: Double = 390.0
    public const val HEIGHT: Double = 236.0
    public const val MASCOT_X: Double = 89.0
    public const val MASCOT_Y: Double = 20.0
    public const val MASCOT_WIDTH: Double = 212.0
    public const val MASCOT_HEIGHT: Double = 216.0
    public val stars: List<CelebrationStar> = listOf(
        CelebrationStar(53.0, 75.0, 22.0, StarTone.GOLD),
        CelebrationStar(105.0, 25.0, 14.0, StarTone.WHITE),
        CelebrationStar(305.0, 35.0, 26.0, StarTone.ORANGE),
        CelebrationStar(339.0, 125.0, 14.0, StarTone.WHITE),
        CelebrationStar(40.0, 156.0, 12.0, StarTone.ORANGE),
        CelebrationStar(280.0, 0.0, 12.0, StarTone.GOLD),
    )
}
