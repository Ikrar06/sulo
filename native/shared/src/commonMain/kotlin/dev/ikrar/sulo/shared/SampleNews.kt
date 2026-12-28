package dev.ikrar.sulo.shared

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

/** Made-up news, as drawn. Early in the morning today's come from just before now, so none of them is from the future. */
internal fun sampleNews(now: Long, zone: TimeZone): List<News> {
    val today = localDate(now, zone)
    fun day(back: Int, hour: Int, minute: Int): Long = today.minus(back, DateTimeUnit.DAY).atTime(LocalTime(hour, minute)).toInstant(zone).epochSeconds
    val early = day(0, 11, 20) > now
    fun morning(hour: Int, minute: Int, before: Int): Long = if (early) maxOf(day(0, 0, 0), now - before * 60L) else day(0, hour, minute)

    return listOf(
        News("n1", NewsKind.GRADE, morning(11, 20, 4), "Kuis pekan 4", "Perencanaan Wilayah"),
        News(
            "n2", NewsKind.ANNOUNCEMENT, morning(10, 2, 9), "Kelas Jumat pindah ruang", "Hidrologi Terapan", author = "Dr. Contoh Empat",
            body = "Kelas hari Jumat pindah ke Ruang 203 karena Ruang Sidang dipakai. Jamnya tetap.\n\nBawa hasil hitungan debit banjir, kita bahas bersama.",
            link = "https://sikola-v2.unhas.ac.id/",
        ),
        News(
            "n3", NewsKind.SULO, morning(9, 24, 14), "SIKOLA sedang bermasalah", seen = true, until = now + 86_400,
            body = "Halaman SIKOLA sedang sulit dibuka. Tugas dan tenggatmu tetap bisa dilihat di Sulo.",
        ),
        News("n4", NewsKind.MATERIAL, morning(8, 15, 19), "Modul 6", "Mekanika Fluida"),
        News("n5", NewsKind.DUE, day(1, 19, 30), "Kuis pekan 5", "Perencanaan Wilayah", taskId = "d", was = day(0, 23, 59), due = day(-1, 23, 59), seen = true),
        News("n6", NewsKind.TASK, day(1, 17, 5), "Survei topografi", "Praktikum Lapangan", taskId = "f", due = day(-4, 16, 0), seen = true),
        News("n7", NewsKind.COMMENT, day(1, 16, 10), "Logbook pekan 2", "Praktikum Lapangan", taskId = "i", seen = true),
        News("k1", NewsKind.PERIOD_CLOSES, day(3, 8, 0), "Pembatalan mata kuliah", due = day(-4, 23, 59), seen = true),
        News("k2", NewsKind.INSTRUCTIONS, day(4, 13, 20), "Survei topografi", "Praktikum Lapangan", taskId = "f", seen = true),
        News("k3", NewsKind.NO_POINTS, day(4, 10, 5), "", "Hidrologi Terapan", seen = true),
        News("k4", NewsKind.MATERIAL_CHANGED, day(5, 15, 40), "Modul 5", "Mekanika Fluida", seen = true),
        News("k5", NewsKind.ACTIVITY, day(5, 9, 30), "Seminar Keselamatan Kerja", seen = true),
        News("n8", NewsKind.MATERIAL, day(6, 9, 0), "Tabel kekasaran pipa", "Mekanika Fluida", seen = true),
        News("k6", NewsKind.RETURNED, day(8, 16, 0), "Logbook pekan 1", "Praktikum Lapangan", seen = true),
        News("k7", NewsKind.GROUP, day(8, 11, 0), "Laporan kelompok", "Perencanaan Wilayah", seen = true),
        News("n9", NewsKind.REMOVED, day(9, 14, 0), "Jadwal responsi", "Etika Profesi", seen = true),
        News("k8", NewsKind.FINAL_GRADE, day(20, 9, 0), "Statistika", seen = true),
        News("k9", NewsKind.GRADE_CHANGED, day(24, 9, 0), "Kuis pekan 1", "Perencanaan Wilayah", seen = true),
        News("k10", NewsKind.SCHEDULE, day(60, 9, 0), "Mekanika Fluida", seen = true),
        News("k11", NewsKind.NEW_COURSE, day(80, 9, 0), "", "Etika Profesi", seen = true),
    )
}

internal fun News.farTooLong(): News = copy(
    name = name.farTooLong(),
    course = if (course.isEmpty()) "" else course.farTooLong(),
)
