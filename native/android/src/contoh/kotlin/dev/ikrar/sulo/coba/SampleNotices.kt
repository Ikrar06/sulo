package dev.ikrar.sulo.coba

import android.content.Context
import dev.ikrar.sulo.core.notify.ChannelKind
import dev.ikrar.sulo.shared.CourseColor
import dev.ikrar.sulo.shared.MascotMood
import dev.ikrar.sulo.shared.NoticeSound
import dev.ikrar.sulo.shared.SkyMood
import dev.ikrar.sulo.shared.live.NoticeAct
import dev.ikrar.sulo.shared.live.NoticeCard
import dev.ikrar.sulo.shared.live.NoticePlace
import dev.ikrar.sulo.shared.live.NoticeTap
import dev.ikrar.sulo.shared.live.NoticeTile
import dev.ikrar.sulo.shared.live.PhoneNotice
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** `--es notif semua`, or one of `tenggat`, `siang`, `nilai`, `kabar`, `pagi`, `libur`: how they look on a phone. */
fun showSamples(context: Context, which: String?) {
    val fluida = NoticeTile("MF", CourseColor.ORANGE)
    val wilayah = NoticeTile("PW", CourseColor.PURPLE)
    val acts = listOf(NoticeAct.SUBMIT, NoticeAct.SNOOZE, NoticeAct.DONE)
    val all = mapOf(
        "tenggat" to PhoneNotice(
            "task|1|a", ChannelKind.DUE, "Tenggat 23.59, 3 jam lagi", listOf("Laporan praktikum aliran pipa", "Mekanika Fluida"),
            acts, "c", tile = fluida, card = NoticeCard(SkyMood.NIGHT, MascotMood.KEEN, "23.59", "Malam ini"), tap = NoticeTap(NoticePlace.TASK, "c"),
        ),
        "siang" to PhoneNotice(
            "task|2|a", ChannelKind.DUE, "Tenggat besok 13.00, 21 jam lagi", listOf("Peta tata guna lahan", "Perencanaan Wilayah"),
            acts, "e", tile = wilayah, card = NoticeCard(SkyMood.NOON, MascotMood.KEEN, "13.00", "Besok"), tap = NoticeTap(NoticePlace.TASK, "e"),
        ),
        "nilai" to PhoneNotice("changes|1", ChannelKind.NEWS, "Nilai baru keluar", listOf("Kuis pekan 4", "Perencanaan Wilayah"), tile = wilayah, card = NoticeCard(SkyMood.NOON, MascotMood.HAPPY)),
        "kabar" to PhoneNotice("changes|2", ChannelKind.NEWS, "Tenggat diundur ke Senin 23.59", listOf("Peta tata guna lahan", "Perencanaan Wilayah"), tile = wilayah),
        "pagi" to PhoneNotice(
            "morning|1", ChannelKind.MORNING, "Hari ini 2 kelas dan 1 tenggat",
            listOf("Kelas pertama 07.30, Mekanika Fluida", "Terdekat: Laporan praktikum aliran pipa, pukul 23.59"),
        ),
        "libur" to PhoneNotice("calendar|1", ChannelKind.DUE, "Besok libur", listOf("Hari Raya Natal", "Jumat, 25 Desember"), tap = NoticeTap(NoticePlace.CALENDAR, "2026-12-25")),
    )
    val desk = NoticeDesk(context.applicationContext) { NoticeSound.ONE }
    MainScope().launch { all.filterKeys { which == "semua" || it == which }.values.forEach { desk.show(it) } }
}
