package dev.ikrar.sulo.shared

import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone

/** What the trial finds after its pause. */
public enum class SampleWelcome(internal val word: String) {
    NONE(""),
    NEW("kabar"),
    NOTHING("tenang"),
    LATE("terlambat"),
    SIGN_IN("masuk"),
    OFFLINE("putus"),

    /** The read never ends, to look at that in peace. */
    READING("membaca"),
    ;

    internal suspend fun read(tasks: TaskListStore, news: NewsStore, notices: NoticeStore, now: Long, zone: TimeZone): WelcomeEnd {
        delay(if (this == READING) FOREVER_MS else READ_MS)
        when (this) {
            SIGN_IN -> return WelcomeEnd.SIGN_IN
            OFFLINE -> {
                notices.load(NoticeFacts(Trouble(TroubleKind.OFFLINE)))
                return WelcomeEnd.UNREACHABLE
            }
            else -> Unit
        }
        val all = sampleTasks(now, zone)
        tasks.load(if (this == NOTHING) all.filter { it.done || (it.due ?: now) >= now } else all)
        val old = sampleNews(now, zone).map { it.copy(seen = true) }
        news.load(if (this == NEW) found(now) + old.filter { it.id !in setOf("n1", "n6") } else old)
        return WelcomeEnd.READ
    }

    private fun found(now: Long): List<News> = listOf(
        News("w1", NewsKind.GRADE, now - 2 * HOUR, "Kuis pekan 4", "Perencanaan Wilayah"),
        News("w2", NewsKind.TASK, now - 26 * HOUR, "Peta tata guna lahan", "Perencanaan Wilayah", taskId = "e"),
        News("w3", NewsKind.TASK, now - 30 * HOUR, "Survei topografi", "Praktikum Lapangan", taskId = "f"),
        News("w4", NewsKind.GRADE, now - 75 * HOUR, "Laporan bilangan Reynolds", "Mekanika Fluida", taskId = "j"),
        News("w5", NewsKind.TASK, now - 100 * HOUR, "Ringkasan jurnal", "Hidrologi Terapan", taskId = "h"),
    )

    public companion object {
        private const val HOUR = 3_600L
        private const val READ_MS = 2_600L
        private const val FOREVER_MS = 86_400_000L

        public fun of(word: String?): SampleWelcome = entries.firstOrNull { it.word == word.orEmpty() } ?: NONE
    }
}
