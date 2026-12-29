package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** Which trouble or message the trial opens with. */
public enum class SampleNotice(internal val word: String, private val trouble: TroubleKind? = null) {
    NOTHING(""),
    STOPPED("dihentikan", TroubleKind.STOPPED),
    OFFLINE("tanpa-koneksi", TroubleKind.OFFLINE),
    CHANGED("berubah", TroubleKind.CHANGED),
    NEEDS_SIKOLA("perlu-sikola", TroubleKind.NEEDS_SIKOLA),
    RESTING("istirahat", TroubleKind.RESTING),
    UNREACHABLE("sulit", TroubleKind.UNREACHABLE),

    /** SIKOLA does not answer, and the owner has said why. */
    EXPLAINED("sulit-siaran", TroubleKind.UNREACHABLE),
    INFO("info"),
    TROUBLE("gangguan"),
    IMPORTANT("penting"),
    OPTIONAL("versi"),
    LIMITED("versi-batas"),
    REQUIRED("wajib"),

    /** Too late, and the last data must not be looked at either. */
    REQUIRED_SHUT("wajib-tutup"),
    COURSES("kuliah-baru"),
    ASKS("masukan"),
    UPDATED("diperbarui"),
    GREETING("sapaan"),
    ;

    internal fun facts(now: Long, zone: TimeZone, phone: PhoneKind): NoticeFacts {
        val today = localDate(now, zone)
        val message = when (this) {
            EXPLAINED, TROUBLE -> Broadcast(
                "sikola-bermasalah", BroadcastLevel.TROUBLE, "SIKOLA sedang bermasalah", "Banyak yang tidak bisa masuk",
                "Banyak mahasiswa tidak bisa membuka SIKOLA. Tugas dan jadwal di Sulo tetap bisa kamu lihat.\n\nTenggatnya belum tentu ikut mundur, jadi coba lagi begitu SIKOLA pulih.",
                now - 4 * HOUR, now + 86_400, BroadcastAction.OPEN_SIKOLA,
            )
            INFO -> Broadcast(
                "pemeliharaan", BroadcastLevel.INFO, "Pemeliharaan SIKOLA malam ini", "Pukul 22.00 sampai 02.00",
                "SIKOLA tidak bisa dibuka selama pemeliharaan. Kalau ada tenggat malam ini, kumpulkan lebih awal.", now - 2 * HOUR, now + 86_400,
            )
            IMPORTANT -> Broadcast(
                "alamat-baru", BroadcastLevel.IMPORTANT, "Alamat SIKOLA berubah besok", "Sulo perlu diperbarui sebelum itu",
                "Mulai besok SIKOLA memakai alamat baru. Sulo versi ini belum mengenalnya.", now - 2 * HOUR, now + 86_400, BroadcastAction.OPEN_UPDATE,
            )
            else -> null
        }
        val link = "https://github.com/Ikrar06/sulo/releases"
        val notes = "Pengingat ikut mundur kalau tenggatnya diundur, dan file besar terkirim lebih lancar."
        val version = when (this) {
            OPTIONAL -> NewVersion("2.1", 20_100, notes, link = link)
            LIMITED -> NewVersion("2.1", 20_100, notes, required = true, requiredFrom = today.plus(4, DateTimeUnit.DAY).atStartOfDayIn(zone).epochSeconds, link = link)
            REQUIRED, REQUIRED_SHUT -> NewVersion("2.1", 20_100, notes, required = true, readOnlyAllowed = this == REQUIRED, link = link)
            else -> null
        }
        return NoticeFacts(trouble?.let { Trouble(it) }, listOfNotNull(message), version, newCourses = if (this == COURSES) 5 else 0, asks = this == ASKS, greeting = if (this == GREETING) "Selamat Idulfitri" to "Mohon maaf lahir dan batin" else null)
    }

    public companion object {
        private const val HOUR = 3_600L

        public fun of(word: String?): SampleNotice = entries.firstOrNull { it.word == word.orEmpty() } ?: NOTHING
    }
}
