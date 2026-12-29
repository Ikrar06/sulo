package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/** Words of the Kabar page, for both phones. */
public object NewsTexts {
    public const val TITLE: String = "Kabar"
    public const val CLOSE: String = "Tutup kabar"
    public const val ALL_KINDS: String = "Semua jenis"
    public const val ALL_COURSES: String = "Semua kuliah"
    /** Where the two pills have no room for "Semua jenis" and "Semua kuliah". */
    public const val KINDS_SHORT: String = "Jenis"
    public const val COURSES_SHORT: String = "Kuliah"
    public const val MARK_ALL: String = "Tandai dibaca"
    /** On the button behind a row. */
    public const val READ: String = "Dibaca"
    public const val MARKED: String = "Ditandai dibaca"
    public const val UNREAD: String = "Belum dibaca"
    public const val FILTER: String = "Saring kabar"
    public const val KIND: String = "Jenis"
    public const val COURSE: String = "Mata kuliah"
    public const val ALL: String = "Semua"
    public const val SHOW: String = "Tampilkan"
    public const val CLEAR: String = "Hapus saringan"
    public const val NOTICES: String = "Notifikasi kabar"
    public const val NOTICES_NOTE: String = "Yang dimatikan tetap bisa dibaca di Kabar."
    public const val DONE: String = "Selesai"
    public const val NONE_TITLE: String = "Belum ada kabar"
    public const val NONE_HINT: String = "Materi, tugas, dan nilai baru muncul di sini."
    public const val NO_MATCH: String = "Tidak ada yang cocok"
    public const val LOADING: String = "Memuat kabar"
    public const val FROM_SULO: String = "Pesan dari Sulo"

    public fun label(category: NewsCategory?): String = when (category) {
        null -> ALL
        NewsCategory.GRADES -> "Nilai"
        NewsCategory.TASK_CHANGES -> "Perubahan tugas"
        NewsCategory.MATERIALS -> "Materi dan tugas baru"
        NewsCategory.FORUM -> "Pengumuman"
        NewsCategory.ATTENDANCE -> "Presensi"
        NewsCategory.CAMPUS -> "Kampus"
    }

    internal fun notices(off: Set<NewsCategory>): List<NewsNotice> = listOf(
        NewsNotice(NewsCategory.MATERIALS, "Materi dan tugas baru", "", NewsCategory.MATERIALS !in off),
        NewsNotice(NewsCategory.TASK_CHANGES, "Perubahan tugas", "Tenggat, petunjuk, dan tugas dikembalikan", NewsCategory.TASK_CHANGES !in off),
        NewsNotice(NewsCategory.GRADES, "Nilai baru", "Angkanya tidak ikut ditulis", NewsCategory.GRADES !in off),
        NewsNotice(NewsCategory.FORUM, "Pengumuman", "", NewsCategory.FORUM !in off),
        NewsNotice(NewsCategory.ATTENDANCE, "Presensi", "Pertemuan yang tercatat tanpa poin", NewsCategory.ATTENDANCE !in off),
        NewsNotice(NewsCategory.CAMPUS, "Kampus", "Kalender akademik, NEOSIA, dan SIPAKAMASE", NewsCategory.CAMPUS !in off),
    )

    internal fun noMatch(category: NewsCategory?, course: String?): String {
        val what = when (category) {
            null -> "kabar"
            NewsCategory.GRADES -> "kabar nilai"
            NewsCategory.TASK_CHANGES -> "perubahan tugas"
            NewsCategory.MATERIALS -> "materi atau tugas baru"
            NewsCategory.FORUM -> "pengumuman"
            NewsCategory.ATTENDANCE -> "kabar presensi"
            NewsCategory.CAMPUS -> "kabar kampus"
        }
        return "Belum ada $what" + (course?.let { " dari $it" } ?: "") + "."
    }

    internal fun count(unread: Int, updated: String): String = when {
        unread == 0 -> updated
        updated.isEmpty() -> "$unread baru"
        else -> "$unread baru, ${updated.replaceFirstChar { it.lowercase() }}"
    }

    internal fun title(news: News): String {
        val name = news.name.trim()
        if (name.isEmpty()) return unnamed(news.kind)
        return when (news.kind) {
            NewsKind.MATERIAL -> "$name baru diunggah"
            NewsKind.MATERIAL_CHANGED -> "$name diperbarui dosen"
            NewsKind.RENAMED -> "$name berganti nama"
            NewsKind.HIDDEN -> "$name disembunyikan dosen"
            NewsKind.REMOVED -> "$name dihapus dosen"
            NewsKind.TASK -> "Tugas baru: ${inside(name)}"
            NewsKind.DUE -> "Tenggat ${inside(name)} ${moved(news.was, news.due)}"
            NewsKind.INSTRUCTIONS -> "Petunjuk ${inside(name)} berubah"
            NewsKind.RETURNED -> "$name dikembalikan dosen"
            NewsKind.GROUP -> "$name sudah dikumpulkan kelompokmu"
            NewsKind.GRADE -> "Nilai ${inside(name)} keluar"
            NewsKind.GRADE_CHANGED -> "Nilai ${inside(name)} berubah"
            NewsKind.FINAL_GRADE -> "Nilai akhir $name keluar"
            NewsKind.PERIOD_OPENS -> "$name dibuka"
            NewsKind.PERIOD_CLOSES -> "$name hampir ditutup"
            NewsKind.PERIOD_MOVED -> "Jadwal ${inside(name)} berubah"
            NewsKind.SCHEDULE -> "Jadwal kelas $name berubah"
            NewsKind.KRS_APPROVED -> unnamed(news.kind)
            NewsKind.ACTIVITY -> "Status $name berubah"
            NewsKind.ACTIVITY_NEW -> "Kegiatan baru: $name"
            NewsKind.ACTIVITY_COMPANION -> "$name sudah punya pendamping"
            NewsKind.ACTIVITY_SCORED -> "$name sudah dinilai"
            NewsKind.IN_NEOSIA -> "$name sudah masuk NEOSIA"
            NewsKind.COMMENT -> "Dosen memberi komentar"
            NewsKind.ATTENDANCE, NewsKind.NO_POINTS, NewsKind.NEW_COURSE -> unnamed(news.kind)
            NewsKind.ANNOUNCEMENT, NewsKind.SULO, NewsKind.OTHER -> name
        }
    }

    private fun unnamed(kind: NewsKind) = when (kind) {
        NewsKind.MATERIAL -> "Materi baru diunggah"
        NewsKind.MATERIAL_CHANGED -> "Materi diperbarui dosen"
        NewsKind.RENAMED -> "Materi berganti nama"
        NewsKind.HIDDEN -> "Materi disembunyikan dosen"
        NewsKind.REMOVED -> "Materi dihapus dosen"
        NewsKind.TASK -> "Tugas baru"
        NewsKind.DUE -> "Tenggat berubah"
        NewsKind.INSTRUCTIONS -> "Petunjuk tugas berubah"
        NewsKind.RETURNED -> "Tugasmu dikembalikan dosen"
        NewsKind.GROUP -> "Tugas kelompokmu sudah dikumpulkan"
        NewsKind.GRADE -> "Nilai baru keluar"
        NewsKind.GRADE_CHANGED -> "Nilaimu berubah"
        NewsKind.FINAL_GRADE -> "Nilai akhir keluar"
        NewsKind.PERIOD_OPENS, NewsKind.PERIOD_CLOSES, NewsKind.PERIOD_MOVED -> "Kalender akademik berubah"
        NewsKind.SCHEDULE -> "Jadwal kelas berubah"
        NewsKind.KRS_APPROVED -> "KRS-mu sudah disetujui"
        NewsKind.ACTIVITY -> "Status kegiatanmu berubah"
        NewsKind.ACTIVITY_NEW -> "Ada kegiatan baru"
        NewsKind.ACTIVITY_COMPANION -> "Kegiatanmu sudah punya pendamping"
        NewsKind.ACTIVITY_SCORED -> "Kegiatanmu sudah dinilai"
        NewsKind.IN_NEOSIA -> "Mata kuliahmu sudah masuk NEOSIA"
        NewsKind.COMMENT -> "Dosen memberi komentar"
        NewsKind.ANNOUNCEMENT -> "Pengumuman dari dosen"
        NewsKind.ATTENDANCE -> "Presensimu tercatat"
        NewsKind.NO_POINTS -> "Ada presensi tanpa poin"
        NewsKind.NEW_COURSE -> "Mata kuliah baru di SIKOLA"
        NewsKind.SULO -> FROM_SULO
        NewsKind.OTHER -> "Kabar dari SIKOLA"
    }

    private fun moved(was: Long?, due: Long?) = when {
        due == null -> "dihapus"
        was == null -> "ditetapkan"
        due < was -> "dimajukan"
        else -> "diundur"
    }

    /** "Kuis pekan 4" becomes "kuis pekan 4" in the middle of a sentence; "UTS" and "Analisis Struktur" stay. */
    private fun inside(name: String): String {
        val others = name.drop(1)
        return if (others.any { it.isUpperCase() }) name else name.replaceFirstChar { it.lowercase() }
    }

    /** Where news comes from that is of no course. */
    internal fun source(kind: NewsKind): String? = when (kind) {
        NewsKind.SULO -> FROM_SULO
        NewsKind.PERIOD_OPENS, NewsKind.PERIOD_CLOSES, NewsKind.PERIOD_MOVED -> "Kalender akademik"
        in FROM_NEOSIA -> "Dari NEOSIA"
        in FROM_SIPAKAMASE -> "Dari SIPAKAMASE"
        else -> null
    }

    /** [course] as it is called here. */
    internal fun line(news: News, course: String, now: Long, zone: TimeZone): String {
        val from = source(news.kind) ?: if (news.kind == NewsKind.COMMENT) news.name.ifEmpty { course } else course
        val due = news.due?.let { whenDue(it, now, zone) }
        val rest = when {
            news.kind == NewsKind.DUE && due != null -> "jadi $due"
            news.due != null && news.kind.isPeriod -> "sampai ${dayOf(news.due, now, zone)}"
            news.kind == NewsKind.TASK && due != null -> "tenggat $due"
            // The new status, in SIPAKAMASE's own words.
            news.kind == NewsKind.ACTIVITY && news.body.isNotEmpty() -> "sekarang ${news.body}"
            else -> since(news.at, now, zone)
        }
        return if (from.isEmpty()) rest.replaceFirstChar { it.uppercase() } else "$from, $rest"
    }

    /** "besok 23.59", "Selasa 23.59", "2 Desember 08.00" */
    private fun whenDue(at: Long, now: Long, zone: TimeZone): String = "${dayOf(at, now, zone)} ${clockLabel(at, zone)}"

    private fun dayOf(at: Long, now: Long, zone: TimeZone): String {
        val day = localDate(at, zone)
        return when (localDate(now, zone).daysUntil(day)) {
            0 -> "hari ini"
            1 -> "besok"
            in 2..6 -> weekday(day.dayOfWeek.ordinal)
            else -> dateLabel(day, localDate(now, zone))
        }
    }

    private fun since(at: Long, now: Long, zone: TimeZone): String = when (groupOf(at, now, zone)) {
        NewsGroup.TODAY, NewsGroup.YESTERDAY -> clockLabel(at, zone)
        NewsGroup.THIS_WEEK, NewsGroup.LAST_WEEK -> weekday(localDate(at, zone).dayOfWeek.ordinal)
        NewsGroup.OLDER -> dateLabel(localDate(at, zone), localDate(now, zone))
    }

    internal enum class NewsGroup(val title: String) {
        TODAY("Hari ini"), YESTERDAY("Kemarin"), THIS_WEEK("Pekan ini"), LAST_WEEK("Pekan lalu"), OLDER("Lebih lama")
    }

    internal fun groupOf(at: Long, now: Long, zone: TimeZone): NewsGroup {
        val today = localDate(now, zone)
        val day = localDate(at, zone)
        val monday = today.minus(today.dayOfWeek.ordinal, DateTimeUnit.DAY)
        return when {
            // A phone whose clock runs behind still has it under today.
            day >= today -> NewsGroup.TODAY
            day.daysUntil(today) == 1 -> NewsGroup.YESTERDAY
            day >= monday -> NewsGroup.THIS_WEEK
            day.daysUntil(monday) <= 7 -> NewsGroup.LAST_WEEK
            else -> NewsGroup.OLDER
        }
    }
}

/** "Diperbarui 12 menit lalu"; empty before the first read. */
internal fun updatedLabel(readAt: Long?, now: Long): String = when {
    readAt == null -> ""
    now - readAt < 60 -> "Baru saja diperbarui"
    else -> "Diperbarui ${spanLabel(now - readAt)} lalu"
}
