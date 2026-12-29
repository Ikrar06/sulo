package dev.ikrar.sulo.shared

public data class HelpEntry(val id: String, val question: String, val answer: String)

public data class HelpGroup(val title: String, val entries: List<HelpEntry>)

public object HelpTexts {
    public const val SEARCH: String = "Cari di bantuan"
    public const val NO_MATCH: String = "Belum ada jawabannya"
    public const val NO_MATCH_LINE: String = "Coba kata lain, atau tanyakan langsung."
    public const val ASK: String = "Tanya lewat formulir"

    /** Every word has to be somewhere in the question or its answer. Nothing typed: everything. */
    public fun find(query: String, phone: PhoneKind): List<HelpGroup> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        return groups(phone).map { group ->
            group.copy(entries = group.entries.filter { entry -> "${entry.question} ${entry.answer}".lowercase().let { text -> words.all { it in text } } })
        }.filter { it.entries.isNotEmpty() }
    }

    internal fun groups(phone: PhoneKind): List<HelpGroup> = listOf(
        HelpGroup(
            "Sulo dan datamu",
            listOf(
                HelpEntry("resmi", "Apakah Sulo aplikasi resmi Unhas?", "Bukan. Sulo tidak resmi dan tidak berafiliasi dengan Universitas Hasanuddin."),
                HelpEntry("password", "Apakah password-ku aman?", "Kamu masuk di halaman resmi SIKOLA. Sulo tidak pernah membaca atau menyimpan password-mu."),
                HelpEntry("data", "Di mana dataku disimpan?", "Hanya di perangkat ini. Sulo tidak punya server."),
                HelpEntry("hapus", "Bagaimana cara menghapus semuanya?", "Buka halaman Kamu, lalu ketuk Keluar dari Sulo. Datamu di SIKOLA tetap ada."),
            ),
        ),
        HelpGroup(
            "Tugas",
            listOf(
                HelpEntry("hilang", "Kenapa tugasku tidak muncul?", "Tarik daftar ke bawah untuk memperbarui. Pastikan juga mata kuliahnya dipantau di halaman Kuliah."),
                HelpEntry("terkumpul", "Apakah tugasku benar-benar terkirim?", "Sulo baru menulis Terkumpul setelah SIKOLA mencatat tugasnya dikirim dan filenya ada di sana."),
                HelpEntry("centang", "Apa bedanya centang dan Terkumpul?", "Centang hanya tandamu sendiri. Terkumpul berarti filemu sudah diterima SIKOLA untuk dinilai."),
                HelpEntry("sikola", "Kenapa sebagian tugas dibuka di SIKOLA?", "Kuis dan tugas yang diketik langsung hanya bisa dikerjakan di halaman SIKOLA."),
            ),
        ),
        HelpGroup(
            "Pengingat dan kabar",
            listOf(
                HelpEntry(
                    "cepat", "Seberapa cepat kabar baru masuk?",
                    when (phone) {
                        PhoneKind.ANDROID, PhoneKind.ANDROID_WIDE -> "Paling cepat saat Sulo dibuka. Saat ditutup, sekitar 15 menit sekali dan lebih jarang di malam hari."
                        PhoneKind.IPHONE, PhoneKind.IPAD -> "Paling cepat saat Sulo dibuka. Saat ditutup, ${phone.title} yang menentukan kapan Sulo boleh mengecek."
                    },
                ),
                HelpEntry("diam", "Kenapa pengingatnya tidak muncul?", "Pastikan notifikasi Sulo menyala di pengaturan perangkatmu, lalu cek Pengingat dan notifikasi di halaman Kamu."),
                HelpEntry("berhenti", "Kenapa pantauannya berhenti?", "Setelah 14 hari tidak dibuka, Sulo berhenti mengecek. Buka lagi untuk melanjutkan."),
            ),
        ),
        HelpGroup(
            "Presensi dan nilai",
            listOf(
                HelpEntry("presensi", "Bisakah Sulo mengisi presensi sendiri?", "Tidak. Kamu tetap perlu memindai atau memasukkan kode dari dosenmu."),
                HelpEntry("nilai", "Kenapa nilaiku ditutup?", "Supaya tidak terlihat orang di sebelahmu. Ketuk ikon mata, atau nyalakan Tampilkan nilai dan IPK di Kunci dan privasi."),
                HelpEntry("simulasi", "Apakah simulasi nilai itu resmi?", "Bukan, itu hanya perkiraan. Pastikan lagi ke dosen PA atau prodimu."),
            ),
        ),
        HelpGroup(
            "Akun",
            listOf(
                HelpEntry("lagi", "Kenapa aku diminta masuk lagi?", "Sesi SIKOLA ada batas waktunya. Setelah masuk lagi, datamu di Sulo tetap ada."),
                HelpEntry("neosia", "Apakah NEOSIA wajib dihubungkan?", "Tidak. Kalau dihubungkan, jadwal, KRS, dan IPK-mu ikut tampil di Sulo."),
            ),
        ),
    )
}
