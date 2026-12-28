package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

/** What became of "Batalkan pengumpulan". */
public enum class TakeBackAnswer {
    /** SIKOLA itself says there is nothing handed in any more. */
    DONE,

    /** It may be a group's, and would take the others' work along. */
    GROUP,
    GRADED,
    CLOSED,
    SIGN_IN,

    /** Everything is still handed in: trying again is safe. */
    FAILED,

    /** Nobody saw the end of it. */
    CUT_OFF,
}

/** The sheet before, during and after everything handed in is taken back. [answer] null: not asked yet, or [busy]. */
internal fun takeBackSheet(task: SuloTask, answer: TakeBackAnswer?, busy: Boolean, now: Long, zone: TimeZone): SubmitSheet {
    val asking = answer == null && !busy
    return SubmitSheet(
        taskId = task.id,
        stage = if (busy) SubmitStage.SENDING else if (asking) SubmitStage.ASKING else SubmitStage.PROBLEM,
        title = if (busy) TakeBackTexts.BUSY else TakeBackTexts.title(answer),
        files = if (asking) task.handedInFiles.mapIndexed { i, file -> SheetFile(file, FileMark.NONE, canRemove = false, canRename = false, place = i) } else emptyList(),
        canChange = false,
        canAdd = false,
        room = "",
        boxed = true,
        points = if (asking) listOfNotNull(task.dueAt?.let { SubmitPoint(PointKind.ON_TIME, "Kumpulkan lagi sebelum ", insideLabel(it, now, zone, "hari ini ")) }) else emptyList(),
        hint = if (busy) SubmitTexts.STAY else TakeBackTexts.hint(answer),
        busy = if (busy) TakeBackTexts.BUSY else "",
        buttons = if (busy) emptyList() else buttonsAfter(answer),
        link = task.link,
    )
}

private fun buttonsAfter(answer: TakeBackAnswer?): List<SubmitButton> {
    fun ember(label: String, ask: SubmitAsk) = SubmitButton(label, ask, ButtonLook.EMBER)
    val close = SubmitButton(Texts.CLOSE, SubmitAsk.CLOSE, ButtonLook.PLAIN)
    return when (answer) {
        null -> listOf(ember(TakeBackTexts.OPEN, SubmitAsk.TAKE_BACK), close.copy(label = TakeBackTexts.KEEP))
        TakeBackAnswer.GROUP, TakeBackAnswer.GRADED, TakeBackAnswer.CLOSED -> listOf(ember(Texts.OPEN_SIKOLA, SubmitAsk.OPEN_SIKOLA), close)
        TakeBackAnswer.SIGN_IN -> listOf(ember(SubmitTexts.SIGN_IN, SubmitAsk.SIGN_IN), SubmitButton(SubmitTexts.TRY_AGAIN, SubmitAsk.TAKE_BACK, ButtonLook.SOFT), close)
        TakeBackAnswer.CUT_OFF -> listOf(ember(TakeBackTexts.LOOK, SubmitAsk.LOOK_AGAIN), SubmitButton(Texts.OPEN_SIKOLA, SubmitAsk.OPEN_SIKOLA, ButtonLook.SOFT), close)
        TakeBackAnswer.FAILED, TakeBackAnswer.DONE -> listOf(ember(SubmitTexts.TRY_AGAIN, SubmitAsk.TAKE_BACK), close)
    }
}

/** The words of changing what is handed in, for both phones. */
public object TakeBackTexts {
    public const val OPEN: String = "Batalkan pengumpulan"
    internal const val KEEP = "Tidak jadi"
    internal const val BUSY = "Membatalkan di SIKOLA"
    internal const val DONE = "Pengumpulan sudah dibatalkan"
    internal const val LOOK = "Cek lagi"

    internal const val REMOVE_NOW = "Hapus file"
    internal const val REMOVING = "Menghapus di SIKOLA"
    internal const val REMOVED = "File dihapus dari SIKOLA"
    internal const val IN_PLACE_OF = "Menggantikan "

    public fun replace(file: TaskFile): String = "Ganti ${file.name}"

    public fun remove(file: TaskFile): String = "Hapus ${file.name} dari SIKOLA"

    internal fun othersStay(count: Int) = "$count file lain tetap terkumpul"

    internal fun title(answer: TakeBackAnswer?): String = when (answer) {
        null -> "Batalkan pengumpulan ini?"
        TakeBackAnswer.GROUP -> "Batalkan lewat SIKOLA, ya"
        TakeBackAnswer.GRADED -> "Tugas ini sudah dinilai"
        TakeBackAnswer.CLOSED -> "SIKOLA sudah menguncinya"
        TakeBackAnswer.SIGN_IN -> "Masuk ke SIKOLA dulu, ya"
        TakeBackAnswer.FAILED, TakeBackAnswer.DONE -> "Belum dibatalkan"
        TakeBackAnswer.CUT_OFF -> "Belum pasti dibatalkan"
    }

    internal fun hint(answer: TakeBackAnswer?): String = when (answer) {
        null -> "Semua filenya dihapus dari SIKOLA."
        TakeBackAnswer.GROUP -> "Kumpulan teman kelompokmu bisa ikut terhapus."
        TakeBackAnswer.GRADED -> "Yang sudah dinilai tidak bisa dibatalkan dari Sulo."
        TakeBackAnswer.CLOSED -> "Hubungi dosenmu kalau perlu mengubahnya."
        TakeBackAnswer.SIGN_IN, TakeBackAnswer.FAILED, TakeBackAnswer.DONE -> "Tugasmu masih terkumpul seperti semula."
        TakeBackAnswer.CUT_OFF -> "Koneksinya terputus. Cek dulu apakah masih terkumpul."
    }

    /** While, or after, one file is taken out; null where the usual words fit. */
    internal fun removalTitle(problem: SubmitProblem): String? = when (problem) {
        SubmitProblem.FAILED, SubmitProblem.NOT_SAVED -> "Belum terhapus"
        SubmitProblem.CUT_OFF, SubmitProblem.UNCONFIRMED -> "Belum pasti terhapus"
        else -> null
    }

    internal fun removalHint(problem: SubmitProblem): String? = when (problem) {
        SubmitProblem.FAILED, SubmitProblem.SIGN_IN -> "Filemu masih terkumpul seperti semula."
        SubmitProblem.CUT_OFF -> "Koneksinya terputus. Cek dulu apakah filenya masih ada."
        SubmitProblem.NOT_SAVED, SubmitProblem.UNCONFIRMED -> "Pastikan dulu di SIKOLA, ya."
        else -> null
    }
}
