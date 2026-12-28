package dev.ikrar.sulo.shared

/** The words of "Masuk otomatis". */
public object AutoTexts {
    public const val TITLE: String = "Masuk otomatis"
    public const val TURN_ON: String = "Nyalakan"
    public const val LATER: String = "Nanti saja"
    public const val CANCEL: String = "Batal"
    public const val AGAIN: String = "Coba lagi"
    public const val DONE: String = "Selesai"

    // Tawaran
    public const val OFFER: String = "Tetap masuk di NEOSIA"
    public const val OFFER_LINE: String = "Tidak perlu masuk lagi tiap 5 hari"
    public const val OFFER_GIVES: String = "Jadwal, KRS, nilai"
    public const val CONNECTED: String = "Terhubung"
    public val days: List<String> = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    public fun lockedHere(phone: PhoneKind): String = "Password dikunci di ${phone.title} ini saja"
    public fun sentOnlyTo(account: Account): String = "Hanya dikirim ke halaman masuk ${account.title}"

    // Isian
    public fun formTitle(account: Account): String = "Akun ${account.title}-mu"
    public fun formLine(account: Account, neosiaRefused: Boolean): String =
        if (neosiaRefused) "Akun NEOSIA-mu tidak diterima di sini" else "Sama dengan yang kamu pakai di ${account.title}"
    public const val USERNAME: String = "Nama pengguna"
    public const val PASSWORD: String = "Password"
    public const val SHOW: String = "Tampilkan password"
    public const val HIDE: String = "Sembunyikan password"
    public const val SAVE: String = "Simpan dan masuk"
    public fun risk(phone: PhoneKind): String = "Dikunci di ${phone.title} ini. Kalau ${phone.yours} diretas, password ini ikut terancam."
    public fun problem(account: Account, problem: AutoProblem): String = when (problem) {
        AutoProblem.NONE -> ""
        AutoProblem.REFUSED -> "${account.title} menolaknya. Cek lagi nama pengguna dan password-mu."
        AutoProblem.OTHER_ACCOUNT -> "Ini akun lain. Pakai akun ${account.title} yang sedang terhubung."
    }

    // Mencoba, berhasil, dan belum berhasil
    public const val TRYING: String = "Sebentar, ya"
    public const val TRYING_LINE: String = "Sedang mencoba masuk"
    public const val ON: String = "Kamu tetap masuk"
    public const val ON_LINE: String = "Masuk otomatis menyala"
    public fun away(account: Account): String = "${account.title} sulit dihubungi"
    public const val AWAY_LINE: String = "Bukan karena password-mu"
    public const val ODD: String = "Belum bisa masuk"
    public fun oddLine(account: Account): String = "Jawaban ${account.title} belum dikenal Sulo"

    // Pilih akun atau caranya
    public const val WHICH: String = "Pakai akun yang mana?"
    public const val WHICH_LINE: String = "Untuk masuk otomatis ke SIPAKAMASE"
    public const val WITH_NEOSIA: String = "Akun NEOSIA"
    public const val WITH_NEOSIA_LINE: String = "Password-nya dikirim juga ke SIPAKAMASE"
    public const val WITH_OWN: String = "Akun lain"
    public const val WITH_OWN_LINE: String = "Isi yang khusus SIPAKAMASE"
    public fun again(account: Account): String = "Masuk lagi ke ${account.title}"
    public const val AUTO_LINE: String = "Sulo yang masuk ulang untukmu"
    public const val ONCE: String = "Sekali ini saja"
    public fun onceLine(account: Account): String = "Buka halaman masuk ${account.title}"
    public const val GO_ON: String = "Lanjut"

    // Kamu
    public const val OFF_LINE: String = "Mati"
    public fun asUser(name: String): String = "Sebagai $name"
    public const val USES_NEOSIA: String = "Pakai akun NEOSIA"
    public const val NEEDS_PASSWORD: String = "Perlu password baru"
    public const val NEEDS_NEOSIA: String = "Menunggu akun NEOSIA"
    public const val NEEDS_LOOK: String = "Berhenti, coba masuk lagi"
    public const val CHANGE: String = "Ganti password"
    public fun pageLine(phone: PhoneKind): String = "Password dikunci di ${phone.title} ini dan tidak ikut cadangan."
    public const val ERASE_ALL: String = "Hapus semua password"
    public const val ERASE_ALL_ASK: String = "Hapus semua password?"
    public const val ERASE_ALL_LINE: String = "Masuk otomatis mati di semua akun. Data yang sudah dibaca tetap ada."
    public const val ERASE: String = "Hapus"
    public const val OFF_ASK: String = "Matikan masuk otomatis?"
    public const val TURN_OFF: String = "Matikan"
    public fun offLine(account: Account, phone: PhoneKind, takesSipakamase: Boolean): String =
        "Password ${account.title} dihapus dari ${phone.title} ini." + if (takesSipakamase) " SIPAKAMASE ikut mati karena memakai akun yang sama." else ""
    public fun offNeosiasLine(): String = "SIPAKAMASE tidak lagi memakai akun NEOSIA."
    public const val NOT_ERASED: String = "Password belum terhapus. Coba lagi, ya"

    // Hari ini
    public fun needsPassword(account: Account): String = "${account.title} perlu password baru"
    public const val WAS_ERASED: String = "Yang lama ditolak dan sudah dihapus"
    public const val FILL_IN: String = "Isi password"
}
