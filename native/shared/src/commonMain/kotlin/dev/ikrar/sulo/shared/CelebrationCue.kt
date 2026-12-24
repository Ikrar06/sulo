package dev.ikrar.sulo.shared

/**
 * What is heard at "Terkumpul", each at its own moment of [CelebrationMotion]. The picture slows down when a phone cannot
 * keep up; one long recording would run ahead of it. [file] is made by `sounds/make.py`.
 */
public enum class CelebrationCue(public val file: String, public val ms: Double) {
    WHOOSH("sent_whoosh", CelebrationMotion.LEAP_MS - 170),
    CATCH("sent_catch", CelebrationMotion.TICKET_MS - 385),
    PEEP("sent_peep", CelebrationMotion.TICKET_MS + 150),
    JUMP("sent_jump", CelebrationMotion.LAND_MS - 420),
    LAND("sent_land", CelebrationMotion.LAND_MS - 8),
    CHEER("sent_cheer", CelebrationMotion.LAND_MS + Landing.HOP_START),
    ;

    public companion object {
        /** What starts after [from], up to and with [to]. Where no ticket [hides] Sulo it does not peep. */
        public fun passed(from: Double, to: Double, hides: Boolean): List<CelebrationCue> =
            entries.filter { it.ms > from && it.ms <= to && (hides || it != PEEP) }
    }
}
