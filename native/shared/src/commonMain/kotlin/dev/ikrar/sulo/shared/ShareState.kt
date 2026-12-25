package dev.ikrar.sulo.shared

import kotlinx.datetime.TimeZone

public enum class ShareStage {
    /** The files or the tasks are still being read. */
    READING,
    CHOOSE,

    /** No open task takes a file. */
    NO_TASK,

    /** Nothing that could be read as a file came along. */
    NO_FILE,

    /** Handing in is switched off for now. */
    OFF,
}

/** A task the files could be for; [line] is its course and how long there is left. */
public data class ShareRow(val id: String, val name: String, val line: String, val chosen: Boolean)

/** The sheet over whatever was open when another app shared files to Sulo. */
public data class ShareSheet(
    val stage: ShareStage,
    val title: String,
    /** The icons that stand for the files, at most three. The first file's lies on top. */
    val looks: List<FileKind>,
    val fileTitle: String,
    val fileLine: String,
    val rows: List<ShareRow>,
    val hint: String,
)

public object ShareTexts {
    public const val NEXT: String = "Lanjut"
    public const val READING: String = "Membuka file"

    internal fun title(stage: ShareStage): String = when (stage) {
        ShareStage.READING, ShareStage.CHOOSE -> "Untuk tugas yang mana?"
        ShareStage.NO_TASK -> "Belum ada tugas untuk file ini"
        ShareStage.NO_FILE -> "Filenya belum sampai"
        ShareStage.OFF -> "Kumpulkan lewat SIKOLA dulu, ya"
    }

    internal fun hint(stage: ShareStage): String = when (stage) {
        ShareStage.READING, ShareStage.CHOOSE -> ""
        ShareStage.NO_TASK -> "Tidak ada tugas yang menunggu file."
        ShareStage.NO_FILE -> "Coba bagikan sekali lagi, ya."
        ShareStage.OFF -> "Pengumpulan dari Sulo sedang dimatikan."
    }
}

/** What is still ahead comes first, the nearest on top; then what was missed last; then what has no deadline. */
internal fun forSharing(tasks: List<SuloTask>, now: Long): List<SuloTask> {
    val (ahead, rest) = tasks.partition { (it.due ?: 0) >= now }
    val (missed, open) = rest.partition { it.due != null }
    return ahead.sortedWith(compareBy({ it.due }, { it.name })) + missed.sortedByDescending { it.due } + open.sortedBy { it.name }
}

/** "Mekanika Fluida, 3 jam lagi", "Perencanaan Wilayah, besok", "Etika Profesi, lewat 2 hari" */
internal fun shareLine(task: SuloTask, now: Long, zone: TimeZone): String {
    val due = task.due ?: return task.course
    val left = when {
        due < now -> "lewat ${spanLabel(now - due)}"
        isToday(due, now, zone) -> "${spanLabel(due - now)} lagi"
        else -> dueLabel(due, now, zone).replace("Besok", "besok")
    }
    return "${task.course}, $left"
}
