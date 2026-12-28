package dev.ikrar.sulo.shared

/** Words both phones show, kept in one place so they can never differ. */
public object Texts {
    public fun title(group: TaskGroup): String = when (group) {
        TaskGroup.OVERDUE -> "Terlambat"
        TaskGroup.TODAY -> "Hari ini"
        TaskGroup.THIS_WEEK -> "Pekan ini"
        TaskGroup.NEXT_WEEK -> "Pekan depan"
        TaskGroup.LATER -> "Nanti"
        TaskGroup.NO_DUE_DATE -> "Tanpa tenggat"
        TaskGroup.DONE -> "Selesai"
    }

    public fun label(filter: TaskFilter): String = when (filter) {
        TaskFilter.ALL -> "Semua"
        TaskFilter.OVERDUE -> "Terlambat"
        TaskFilter.THIS_WEEK -> "Pekan ini"
        TaskFilter.DONE -> "Selesai"
    }

    /** The line under "Tugas". */
    public fun count(state: TaskListState): String = when {
        state.shows == ListShows.LOADING -> ""
        state.openCount + state.doneCount == 0 -> "Belum ada tugas semester ini"
        state.filter == TaskFilter.DONE -> "${state.doneCount} sudah selesai"
        state.openCount == 0 -> "Semua selesai"
        else -> "${state.openCount} belum selesai"
    }

    /** The large words when there is no list. */
    public fun emptyTitle(shows: ListShows): String = when (shows) {
        ListShows.NONE_YET -> "Belum ada tugas"
        ListShows.ALL_CLEAR -> "Semua beres"
        ListShows.NO_MATCH -> "Tidak ada yang cocok"
        ListShows.LOADING, ListShows.LIST, ListShows.NOTHING_HERE -> ""
    }

    public fun emptyHint(state: TaskListState): String = when (state.shows) {
        ListShows.NONE_YET ->
            "Tugas dari SIKOLA muncul di sini dengan sendirinya."
        ListShows.ALL_CLEAR -> "Tidak ada tugas yang menunggu."
        ListShows.NO_MATCH -> "Coba kata yang lebih pendek."
        ListShows.NOTHING_HERE -> nothingHere(state.filter)
        ListShows.LOADING, ListShows.LIST -> ""
    }

    private fun nothingHere(filter: TaskFilter): String = when (filter) {
        TaskFilter.ALL -> "Tidak ada tugas yang menunggu."
        TaskFilter.OVERDUE -> "Tidak ada tugas yang terlambat."
        TaskFilter.THIS_WEEK -> "Tidak ada tenggat pekan ini."
        TaskFilter.DONE -> "Belum ada tugas yang selesai."
    }

    internal fun status(task: SuloTask): String = when {
        task.grade != null -> "Sudah dinilai"
        // Also when it was ticked by hand: on SIKOLA it has not been handed in.
        task.draft.isNotEmpty() -> "Masih draf"
        task.done -> "Selesai"
        task.isPast -> "Sudah lama lewat"
        // Unticked by hand after it was handed in: SIKOLA still has the file.
        task.handedInAt != null -> "Sudah terkumpul"
        task.handIn == HandIn.UPLOAD -> "Belum terkumpul"
        else -> "Belum selesai"
    }

    /** The line under a file's name. A tablet is not an "HP". */
    public fun saved(file: TaskFile, wide: Boolean): String =
        listOf(size(file), if (file.isSaved) "tersimpan di ${if (wide) "perangkat" else "HP"}" else "").filter { it.isNotEmpty() }.joinToString(", ")

    /** The same line for a file already handed in. */
    public fun size(file: TaskFile): String = listOf(file.kind, file.size).filter { it.isNotEmpty() }.joinToString(", ")

    public fun action(action: TaskAction): String = when (action) {
        TaskAction.OPEN_SIKOLA -> OPEN_SIKOLA
        TaskAction.EDIT -> EDIT_TASK
        TaskAction.CALENDAR -> "Tambah ke kalender"
        TaskAction.SNOOZE -> SNOOZE
    }

    public fun actionHint(action: TaskAction, wide: Boolean): String = when (action) {
        TaskAction.OPEN_SIKOLA -> "Halaman tugas aslinya"
        TaskAction.EDIT -> "Judul, mata kuliah, dan tenggatnya"
        TaskAction.CALENDAR -> "Kalender ${if (wide) "perangkat" else "HP"} atau Google Kalender"
        TaskAction.SNOOZE -> "Diingatkan lagi nanti"
    }

    public fun main(action: MainAction): String = when (action) {
        MainAction.SUBMIT -> "Pilih file dan kumpulkan"
        MainAction.FINISH -> "Kirim draf ini"
        MainAction.HAND_IN_ON_SIKOLA -> "Kumpulkan di SIKOLA"
        MainAction.OPEN_ON_SIKOLA -> OPEN_SIKOLA
        MainAction.ONLY_TICK -> ""
    }

    public fun tick(done: Boolean): String = if (done) "Batalkan tanda selesai" else "Tandai selesai"

    public fun ownHint(wide: Boolean): String =
        "Tenggatnya boleh kosong. Hanya tersimpan di ${if (wide) "perangkatmu" else "HP-mu"}."

    public fun personalHint(wide: Boolean): String =
        "Untuk pengingatmu. Hanya tersimpan di ${if (wide) "perangkatmu" else "HP-mu"}."

    internal fun snoozeQuestion(moment: String): String {
        val inside = if (moment.startsWith("Hari ini") || moment.startsWith("Besok")) moment.replaceFirstChar { it.lowercase() } else moment
        return "Tenggatnya $inside. Ingatkan lagi kapan?"
    }

    public const val OPEN_SIKOLA: String = "Buka di SIKOLA"
    public const val MORE: String = "Pilihan lainnya"
    public const val CLOSE: String = "Tutup"
    public const val CANCEL: String = "Batal"
    public const val SAVE: String = "Simpan"
    public const val INSTRUCTIONS: String = "Petunjuk dosen"
    public const val ATTACHMENT: String = "Lampiran"
    public const val REMINDER: String = "Pengingat"
    public const val PERSONAL_DUE: String = "Tenggat pribadi"
    public const val PERSONAL_DUE_REMOVE: String = "Hapus tenggat pribadi"
    public const val STEPS: String = "Langkahku"
    public const val STEP_ADD: String = "Tambah langkah"
    public const val STEP_REMOVE: String = "Hapus langkah"
    public const val STEP_EXAMPLE: String = "Misalnya: kumpulkan data"
    public const val NOTE: String = "Catatan"
    public const val NOTE_EXAMPLE: String = "Catatan untuk dirimu sendiri"
    public const val ON_SIKOLA: String =
        "Tugas ini diisi langsung di SIKOLA."
    public const val SUBMIT_OFF: String = "Sementara ini, kumpulkan lewat SIKOLA, ya."
    public const val REMINDERS_OFF: String = "Pengingat sedang mati"
    public const val REMINDERS_OFF_HINT: String = "Nyalakan lagi di halaman Kamu"
    public const val HANDED_IN: String = "File yang kamu kumpulkan"
    public const val DRAFT_FILES: String = "Masih draf di SIKOLA"
    public const val COMMENT: String = "Komentar dosen"
    public const val COMMENT_HINT: String = "Dibaca di halaman SIKOLA"
    public const val GRADE: String = "Nilaimu"
    public const val GRADE_HIDDEN: String = "Sudah keluar, tersembunyi"
    public const val GRADE_SHOW: String = "Lihat nilai"
    public const val GRADE_HIDE: String = "Sembunyikan"
    public const val SNOOZE: String = "Tunda pengingat"
    public const val SNOOZE_CANCEL: String = "Kembalikan pengingat biasa"
    public const val ADD_TASK: String = "Tambah tugas"
    public const val EDIT_TASK: String = "Ubah tugas"
    public const val REMOVE_TASK: String = "Hapus tugas"
    public const val REMOVE_QUESTION: String = "Hapus tugas ini?"
    public const val REMOVE_HINT: String = "Langkah dan catatannya ikut terhapus."
    public const val TITLE: String = "Judul"
    public const val TITLE_EXAMPLE: String = "Misalnya: Presentasi kelompok"
    public const val COURSE: String = "Mata kuliah"
    public const val NO_COURSE: String = "Tanpa mata kuliah"
    public const val DUE: String = "Tenggat"
    public const val NO_DUE: String = "Belum ada"
    public const val DUE_CLEAR: String = "Kosongkan tenggat"
    public const val CLOCK: String = "Jam"
    public const val OWN_COURSE: String = "Tugas sendiri"
    public const val ADDED: String = "Tugas ditambahkan"
    public const val DONE_ON_SIKOLA: String = "Tugas ini sudah selesai di SIKOLA"
    public const val REMOVED: String = "Tugas dihapus"
    public const val SEARCH: String = "Cari tugas"
    public const val SEARCH_CLEAR: String = "Hapus kata pencarian"
    public const val SEARCH_CLOSE: String = "Batal"
    public const val LOADING: String = "Memuat tugas"
    public const val TICKED: String = "Ditandai selesai"
    public const val UNDO: String = "Urungkan"
}
