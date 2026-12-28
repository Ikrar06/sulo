package dev.ikrar.sulo.shared

import kotlinx.datetime.daysUntil

private const val DATES = 3

internal fun krsHero(krs: KrsFacts, f: TodayFacts): Hero {
    val open = f.today >= krs.start
    val end = if (open) krs.end else krs.start
    val days = f.today.daysUntil(end)
    val title = when {
        days == 0 -> "Hari terakhir"
        days == 1 -> "Besok"
        else -> "$days hari lagi"
    }
    return Hero(
        HeroKind.KRS,
        if (open) "KRS sudah dibuka" else "KRS segera dibuka",
        title,
        "Pengisian KRS ${if (open) "ditutup" else "dibuka"} ${dateLabel(end, f.today)}",
    )
}

/** The one thing to do now. Sulo never does it: NEOSIA's own page opens. */
internal fun krsCard(krs: KrsFacts): TodayCard {
    val step = when {
        krs.paid == false -> "Bayar UKT dulu"
        krs.survey == false -> "Isi survei dosen di NEOSIA"
        krs.chosen == null -> "Cek KRS-mu di NEOSIA"
        krs.chosen == false -> "Pilih mata kuliah di NEOSIA"
        !krs.sent -> "Ajukan KRS di NEOSIA"
        else -> return TodayCard(TodayIcon.CLOCK, "KRS sudah diajukan", "Menunggu persetujuan dosen PA")
    }
    val icon = if (krs.survey == false && krs.paid != false) TodayIcon.SURVEY else TodayIcon.CALENDAR
    return TodayCard(icon, "Langkah berikutnya", step, TodayButton("Buka NEOSIA", TodayAction.OPEN_NEOSIA))
}

internal fun krsPart(krs: KrsFacts, f: TodayFacts): KrsPart {
    fun state(done: Boolean?) = when (done) {
        true -> StepState.DONE
        false -> StepState.ACTION
        null -> StepState.WAITING
    }
    val steps = listOf(
        KrsStep(if (krs.paid == true) "UKT lunas" else "UKT", if (krs.paid == true) krs.semester else if (krs.paid == false) "Belum lunas" else "Belum terbaca", state(krs.paid)),
        KrsStep("Survei dosen", when (krs.survey) { true -> "Sudah diisi"; false -> "Belum diisi"; null -> "Belum terbaca" }, state(krs.survey)),
        KrsStep(
            krs.credits?.let { "Kuota $it SKS" } ?: "Kuota SKS",
            if (krs.credits == null || krs.chosen == null) "Belum terbaca" else if (krs.chosen) "Mata kuliah sudah dipilih" else "Belum ada mata kuliah dipilih",
            if (krs.credits == null) StepState.WAITING else StepState.DONE,
        ),
        KrsStep("Persetujuan dosen PA", listOf(krs.adviser, if (krs.sent) "menunggu" else "setelah KRS diisi").filter { it.isNotEmpty() }.joinToString(", ").replaceFirstChar { it.uppercase() }, StepState.WAITING),
    )
    return KrsPart(
        read = f.study.neosiaAt?.let { "Data ${dateLabel(localDate(it, f.zone), f.today)}" }.orEmpty(),
        steps = steps,
        dates = f.calendar.academic?.events.orEmpty()
            .filter { it.kind.important && !it.estimate && it.end >= f.today }
            .sortedWith(compareBy({ it.end }, { it.start }))
            .take(DATES)
            .map { DatedRow(it.id, it.title, rangeLabel(it, f.today)) },
    )
}
