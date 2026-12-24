package dev.ikrar.sulo.shared

/** Words of the Kalender tab, for both phones. */
public object CalendarTexts {
    public fun label(view: CalendarView): String = when (view) {
        CalendarView.MONTH -> "Bulan"
        CalendarView.LIST -> "Daftar"
    }

    public fun label(filter: CalendarFilter): String = when (filter) {
        CalendarFilter.ALL -> "Semua"
        CalendarFilter.TASKS -> "Tugas"
        CalendarFilter.CLASSES -> "Kuliah"
        CalendarFilter.ACADEMIC -> "Akademik"
        CalendarFilter.EXAMS -> "Ujian"
        CalendarFilter.HOLIDAYS -> "Libur"
    }

    /** The large words when the list has nothing in it. */
    public fun listEmpty(filter: CalendarFilter): String = when (filter) {
        CalendarFilter.ALL -> "Belum ada acara"
        CalendarFilter.TASKS -> "Tidak ada tenggat"
        CalendarFilter.CLASSES -> "Tidak ada kuliah"
        CalendarFilter.ACADEMIC -> "Tidak ada acara kampus"
        CalendarFilter.EXAMS -> "Tidak ada ujian"
        CalendarFilter.HOLIDAYS -> "Tidak ada libur"
    }

    public fun title(feed: AcademicFeed): String = when (feed) {
        AcademicFeed.LECTURES -> "Perkuliahan S1"
        AcademicFeed.GRADUATION -> "Wisuda"
        AcademicFeed.HOLIDAYS -> "Libur nasional"
    }

    public fun hint(feed: AcademicFeed): String = when (feed) {
        AcademicFeed.LECTURES -> "KRS, UTS, UAS, libur semester, nilai"
        AcademicFeed.GRADUATION -> "Sembilan periode wisuda"
        AcademicFeed.HOLIDAYS -> "Termasuk cuti bersama"
    }

    /** A tablet is not an "HP". */
    public fun device(wide: Boolean): String = if (wide) "Kalender perangkat" else "Kalender HP"

    public val weekdays: List<String> = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

    public const val TAB: String = "Kalender"
    public const val TODAY: String = "Hari ini"
    /** Told apart aloud from the tab of the same name. */
    public const val TODAY_SPOKEN: String = "Hari ini di kalender"
    public const val NOW: String = "Sekarang"
    public const val PREVIOUS: String = "Bulan sebelumnya"
    public const val NEXT: String = "Bulan berikutnya"
    /** Above the next campus date, which is not today's. */
    public const val AHEAD: String = "Berikutnya"
    public const val NOTHING: String = "Tidak ada jadwal"
    public const val LIST_EMPTY_HINT: String = "Coba bulan lain, atau pilih Semua."
    public const val LOADING: String = "Memuat kalender"
    public const val ACADEMIC: String = "Kalender akademik"
    public const val ACADEMIC_HINT: String = "Ikut berubah kalau kampus merevisinya."
    public const val CHOOSE: String = "Pilih"
    public const val CHOSEN: String = "Dipilih"
    public const val ADD_GOOGLE: String = "Tambah ke Google Kalender"
    public const val OTHER_APP: String = "Pakai kalender lain"
    public const val COPIED: String = "Alamatnya disalin. Tempel di aplikasi kalendermu."
    public const val ADD: String = "Tambah ke kalender"
    public const val GOOGLE: String = "Google Kalender"
    public const val ADD_NOTE: String = "Tidak ikut berubah kalau tenggatnya diganti."
    public const val LINK_HINT: String = "Yang mana mata kuliahnya di SIKOLA?"
    public const val LINK_NONE: String = "Tidak ada di SIKOLA"
}
