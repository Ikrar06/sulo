package dev.ikrar.sulo.shared

/**
 * What is heard around "Presensi berhasil": three quiet things, for it is heard in a classroom. [file] is made by
 * `sounds/make.py`. [TAKEN] counts from the taken code, the others from SIKOLA's answer: see [ScanFlight].
 */
public enum class ScanCue(public val file: String, public val ms: Double) {
    TAKEN("scan_taken", 440.0),
    LIFT("scan_lift", ScanFlight.LAUNCH_MS - 140),
    DONE("scan_done", ScanFlight.LAND_MS - 8),
    ;

    public companion object {
        /** What starts after the first moment, up to and with the second; each moment is that of [ScanFlight]. */
        public fun passed(ms: Double, since: Double, msNow: Double, sinceNow: Double): List<ScanCue> = entries.filter {
            if (it == TAKEN) it.ms > ms && it.ms <= msNow else it.ms > since && it.ms <= sinceNow
        }
    }
}
