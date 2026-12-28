package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay

/** The sample task most screens are drawn with. */
internal const val SAMPLE_TASK = "c"

/** The sample task that was left as a draft on SIKOLA. */
internal const val SAMPLE_DRAFT = "f"

private val REPORT = PickedFile("laporan-aliran-pipa.pdf", 3_250_586)

private val PHOTOS = PickedFile("foto-alat-praktikum.jpg", 4_404_019)
private val SHEET = PickedFile("data-pengukuran.docx", 867_328)
private val VIDEO = PickedFile("rekaman-praktikum.mp4", 6 * MB)

private fun numbered(count: Int) = listOf(REPORT) + (2..count).map { PickedFile("lampiran-$it.pdf", MB) }

/**
 * How the trial's made-up SIKOLA answers, so every message can be looked at. Without a word the phone's own file picker
 * opens; with one, those files are taken instead.
 */
public enum class SampleSend(internal val word: String, internal val files: List<PickedFile>) {
    USUAL("", emptyList()),
    SMOOTH("lancar", listOf(REPORT)),
    TWO("dua", listOf(REPORT, PHOTOS)),
    FOUR("empat", numbered(4)),
    SIX("enam", numbered(6)),
    SEVEN("tujuh", numbered(7)),
    EIGHT("delapan", numbered(8)),
    TWELVE("duabelas", numbered(12)),
    MANY("banyak", listOf(REPORT, PHOTOS, SHEET)),
    FIVE("lima", listOf(REPORT, PHOTOS, SHEET, PickedFile("grafik-debit.png", 1_153_434), PickedFile("daftar-pustaka.pdf", 402_000))),

    /** One of the three cannot go with the others. */
    MIXED("campur", listOf(REPORT, VIDEO, SHEET)),

    /** The assignment takes two. */
    TOO_MANY("lebih", listOf(REPORT, PHOTOS, SHEET)),
    CUT_OFF("putus", listOf(REPORT)),

    /** The assignment has drafts: saving alone does not hand it in. */
    DRAFTS("draf", listOf(REPORT, SHEET)),

    /** Everything was sent, and SIKOLA still calls it a draft. */
    STAYS_DRAFT("masihdraf", listOf(REPORT)),

    /** SIKOLA wants its statement ticked first. */
    STATEMENT("pernyataan", listOf(REPORT)),

    /** Handed in on SIKOLA in the meantime. */
    HANDED_IN("terkunci", listOf(REPORT)),

    /** As if Sulo had been closed in the middle of the last send. */
    KILLED("mati", emptyList()),
    TOO_BIG("besar", listOf(REPORT.copy(bytes = 24 * MB))),
    OVER_SULO("raksasa", listOf(REPORT.copy(bytes = 80 * MB))),
    WRONG_TYPE("jenis", listOf(VIDEO)),
    EMPTY("kosong", listOf(REPORT.copy(bytes = 0))),
    UNREADABLE("rusak", listOf(REPORT.copy(bytes = null))),
    LONG_NAME("panjang", listOf(REPORT.copy(name = REPORT.name.farTooLong()), PHOTOS.copy(name = PHOTOS.name.farTooLong()))),
    BAD_NAME("nama", listOf(PickedFile("laporan: revisi?.pdf", 2 * MB))),
    EXISTS("sama", listOf(REPORT)),
    FULL("penuh", listOf(REPORT)),
    NOT_SAVED("belum", listOf(REPORT)),
    CLOSED("tutup", listOf(REPORT)),
    UNSUPPORTED("isian", listOf(REPORT)),
    FAILED("gagal", listOf(REPORT)),
    ;

    public companion object {
        /** From the word given when starting the trial; anything unknown is the usual way. */
        public fun of(word: String?): SampleSend = entries.firstOrNull { it.word == word } ?: USUAL
    }
}

internal class SampleGate(private val play: SampleSend) : SubmissionGate {
    private var sent = 0

    /** How many files the made-up draft holds. */
    private var kept = 0

    override suspend fun prepare(taskId: String): FormAnswer {
        delay(FORM_MS)
        if (taskId == SAMPLE_DRAFT) return FormAnswer.Ready(RULES.copy(fileCount = 1, drafts = true))
        return when (play) {
            SampleSend.DRAFTS, SampleSend.STAYS_DRAFT -> FormAnswer.Ready(RULES.copy(fileCount = kept, drafts = true))
            SampleSend.STATEMENT -> FormAnswer.Ready(RULES.copy(fileCount = kept, drafts = true, statement = STATEMENT))
            SampleSend.HANDED_IN -> FormAnswer.HandedIn
            SampleSend.CLOSED -> FormAnswer.Closed
            SampleSend.UNSUPPORTED -> FormAnswer.Unsupported
            SampleSend.FAILED -> FormAnswer.Failed
            SampleSend.FULL -> FormAnswer.Ready(RULES.copy(fileCount = 1, maxFiles = 1))
            SampleSend.TOO_MANY -> FormAnswer.Ready(RULES.copy(maxFiles = 2))
            else -> FormAnswer.Ready(if (play.files.size > RULES.maxFiles) RULES.copy(maxFiles = 15) else RULES)
        }
    }

    /** Only the first send is cut off, so "Kirim lagi" can be seen to work. */
    override suspend fun send(taskId: String, order: SendOrder, onStep: (uploaded: Int, saved: Boolean) -> Unit): SendResult {
        val count = order.files.size
        repeat(count) {
            delay(UPLOAD_MS)
            onStep(it + 1, false)
        }
        delay(SAVE_MS)
        onStep(count, true)
        delay(STATUS_MS)
        sent++
        if (play == SampleSend.EXISTS) return SendResult(SendAnswer.EXISTS, setOf(0))
        val draft = !order.handIn || play == SampleSend.STAYS_DRAFT
        if (draft) kept += count
        val status = SubmissionStatus(
            if (draft) SubmissionStatus.DRAFT else SubmissionStatus.SUBMITTED,
            if (play == SampleSend.NOT_SAVED) emptyList() else order.files,
        )
        return SendResult(verdictOf(status.takeUnless { play == SampleSend.CUT_OFF && sent == 1 }, order.files))
    }

    override suspend fun finish(taskId: String, agreed: String): SendResult {
        delay(SAVE_MS + STATUS_MS)
        return SendResult(verdictOf(SubmissionStatus(SubmissionStatus.SUBMITTED, emptyList()), emptyList()))
    }

    override suspend fun takeBack(taskId: String): TakeBackAnswer {
        delay(SAVE_MS + STATUS_MS)
        return TakeBackAnswer.DONE
    }

    /** The one that was cut off did not arrive. */
    override suspend fun check(taskId: String, files: List<PickedFile>): SendResult {
        delay(STATUS_MS)
        return SendResult(verdictOf(SubmissionStatus("new", emptyList()), files))
    }

    internal companion object {
        private const val FORM_MS = 900L
        private const val UPLOAD_MS = 1_100L
        private const val SAVE_MS = 700L
        private const val STATUS_MS = 900L
        private const val STATEMENT = "Tugas ini hasil kerjaku sendiri, kecuali bagian yang sumbernya kutulis."
        val RULES = FormRules(maxFiles = 5, maxBytes = 10 * MB, accepted = listOf(".pdf", ".doc", ".docx", ".jpg", ".jpeg", ".png"))
    }
}
