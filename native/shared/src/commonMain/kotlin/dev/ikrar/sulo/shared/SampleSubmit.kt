package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay

/** The sample task most screens are drawn with. */
internal const val SAMPLE_TASK = "c"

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

    /** As if Sulo had been closed in the middle of the last send. */
    KILLED("mati", emptyList()),
    TOO_BIG("besar", listOf(REPORT.copy(bytes = 24 * MB))),
    OVER_SULO("raksasa", listOf(REPORT.copy(bytes = 80 * MB))),
    WRONG_TYPE("jenis", listOf(VIDEO)),
    EMPTY("kosong", listOf(REPORT.copy(bytes = 0))),
    UNREADABLE("rusak", listOf(REPORT.copy(bytes = null))),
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

    override suspend fun prepare(taskId: String): FormAnswer {
        delay(FORM_MS)
        return when (play) {
            SampleSend.CLOSED -> FormAnswer.Closed
            SampleSend.UNSUPPORTED -> FormAnswer.Unsupported
            SampleSend.FAILED -> FormAnswer.Failed
            SampleSend.FULL -> FormAnswer.Ready(RULES.copy(fileCount = 1, maxFiles = 1))
            SampleSend.TOO_MANY -> FormAnswer.Ready(RULES.copy(maxFiles = 2))
            else -> FormAnswer.Ready(if (play.files.size > RULES.maxFiles) RULES.copy(maxFiles = 15) else RULES)
        }
    }

    /** Only the first send is cut off, so "Kirim lagi" can be seen to work. */
    override suspend fun send(taskId: String, files: List<PickedFile>, onUploaded: (Int) -> Unit): SendResult {
        files.indices.forEach {
            delay(UPLOAD_MS)
            onUploaded(it + 1)
        }
        delay(SAVE_MS)
        sent++
        return when (play) {
            SampleSend.CUT_OFF -> if (sent == 1) SendResult(SendAnswer.CUT_OFF) else SendResult(SendAnswer.SUBMITTED)
            SampleSend.EXISTS -> SendResult(SendAnswer.EXISTS, 0)
            SampleSend.NOT_SAVED -> SendResult(SendAnswer.NOT_SAVED)
            else -> SendResult(SendAnswer.SUBMITTED)
        }
    }

    internal companion object {
        private const val FORM_MS = 900L
        private const val UPLOAD_MS = 1_100L
        private const val SAVE_MS = 700L
        val RULES = FormRules(maxFiles = 5, maxBytes = 10 * MB, accepted = listOf(".pdf", ".doc", ".docx", ".jpg", ".jpeg", ".png"))
    }
}
