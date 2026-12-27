// Questions and answers of the extension, 2.0.0: short, in the words of the phone (native/shared
// HelpTexts.kt), plus what only a browser has. Bundled, so it opens without internet.

import type { Locale } from './index';

export interface HelpEntry {
  /** Stable anchor: #bantuan/<id>. */
  id: string;
  q: string;
  a: string;
}

export interface HelpGroup {
  title: string;
  entries: readonly HelpEntry[];
}

export interface HelpWords {
  title: string;
  search: string;
  clear: string;
  all: string;
  none: string;
  noneLine: string;
  ask: string;
  groups: readonly HelpGroup[];
}

/** The three beside the settings. */
export const TOP_QUESTIONS = ['hilang', 'password', 'lagi'] as const;

/** Anchors of 1.2.0 whose answer now has another one. */
const OLD_IDS: Readonly<Record<string, string>> = {
  aman: 'data',
  'tugas-tidak-muncul': 'hilang',
  'nilai-tugas': 'nilai',
  'tidak-diperbarui': 'cepat',
  'masuk-lagi': 'lagi',
  pengingat: 'diam',
  macos: 'tombol',
  'kabar-lama': 'lama',
  'mata-kuliah-aktif': 'pantau',
  'presensi-diperbarui': 'rekap',
  'akun-lain': 'lain',
  'hapus-data': 'hapus',
  'sikola-berubah': 'berubah',
  'langganan-kalender': 'kalender',
  'langganan-terlambat': 'kalender',
  'tidak-disimpan': 'disimpan',
  'ipk-nilai': 'ipk',
  'buka-neosia': 'neosia-baru',
  'mkpk-belum-lulus': 'mkpk',
  'sipakamase-aman': 'sipakamase',
};
export const helpId = (id: string): string => OLD_IDS[id] ?? id;

const id: HelpWords = {
  title: 'Bantuan',
  search: 'Cari pertanyaan',
  clear: 'Hapus pencarian',
  all: 'Semua pertanyaan',
  none: 'Belum ada jawabannya',
  noneLine: 'Coba kata lain, atau tanyakan langsung.',
  ask: 'Tanya lewat formulir',
  groups: [
    {
      title: 'Sulo dan datamu',
      entries: [
        { id: 'resmi', q: 'Apakah Sulo aplikasi resmi Unhas?', a: 'Bukan. Sulo tidak resmi dan tidak berafiliasi dengan Universitas Hasanuddin.' },
        { id: 'password', q: 'Apakah Sulo menyimpan password?', a: 'Tidak. Kamu masuk di halaman resmi SIKOLA. Sulo tidak pernah membaca atau menyimpan password-mu.' },
        { id: 'data', q: 'Di mana dataku disimpan?', a: 'Hanya di browser ini. Sulo tidak punya server. Pakai Sulo di laptopmu sendiri, bukan di komputer bersama.' },
        { id: 'disimpan', q: 'Data apa yang tidak pernah disimpan?', a: 'Password, NIM, kontak, alamat, tanggal lahir, nominal pembayaran, dan data mahasiswa lain. Dari dosen hanya namanya.' },
        { id: 'hapus', q: 'Bagaimana cara menghapus semuanya?', a: 'Buka Privasi dan data di halaman Kamu, lalu pilih Hapus semua data. Datamu di SIKOLA tetap ada.' },
      ],
    },
    {
      title: 'Tugas',
      entries: [
        { id: 'hilang', q: 'Kenapa tugasku belum muncul?', a: 'Klik Perbarui, lalu pastikan mata kuliahnya dipantau di halaman Kuliah. Tugas tanpa tenggat, atau yang tenggatnya lebih dari 90 hari lagi, belum ikut tampil.' },
        { id: 'terkumpul', q: 'Apakah tugasku benar-benar terkirim?', a: 'Sulo baru menulis Terkumpul setelah SIKOLA mencatat tugasnya dikirim dan filenya ada di sana.' },
        { id: 'centang', q: 'Apa bedanya centang dan Terkumpul?', a: 'Centang hanya tandamu sendiri. Terkumpul berarti filemu sudah diterima SIKOLA untuk dinilai.' },
        { id: 'sikola', q: 'Kenapa sebagian tugas dibuka di SIKOLA?', a: 'Kuis dan tugas yang diketik langsung hanya bisa dikerjakan di halaman SIKOLA.' },
        { id: 'pantau', q: 'Bagaimana memilih mata kuliah yang dipantau?', a: 'Buka halaman Kuliah, lalu nyalakan atau matikan mata kuliahnya. Kalau yang baru belum ada, perbarui dulu daftarnya.' },
      ],
    },
    {
      title: 'Pengingat dan kabar',
      entries: [
        { id: 'cepat', q: 'Seberapa cepat kabar baru masuk?', a: 'Sekitar 3 jam sekali selama browser terbuka dan komputermu dipakai. Nyalakan Pantau tugas baru supaya dicek tiap 15 menit.' },
        { id: 'diam', q: 'Kenapa pengingatnya tidak muncul?', a: 'Buka Pengingat di halaman Kamu, lalu pilih Kirim contoh. Kalau tidak muncul, nyalakan notifikasi browser di pengaturan komputermu.' },
        { id: 'tombol', q: 'Di mana tombol Tunda pada notifikasi di macOS?', a: 'Arahkan kursor ke notifikasinya, lalu buka Opsi. Supaya notifikasinya tidak cepat hilang, pilih gaya Peringatan untuk browsermu.' },
        { id: 'lama', q: 'Kenapa materi lama muncul sebagai kabar baru?', a: 'Materi itu baru dibuka dosen, atau Sulo baru sempat mengecek mata kuliahnya.' },
        { id: 'berhenti', q: 'Kenapa pantauannya berhenti?', a: 'Setelah 7 hari tidak dibuka, Sulo berhenti mengecek. Buka lagi untuk melanjutkan.' },
        { id: 'kalender', q: 'Kenapa kalender langgananku terlambat berubah?', a: 'Google Kalender memperbaruinya sendiri, bisa sampai sehari. Tanggal terbaru selalu ada di halaman Kalender.' },
      ],
    },
    {
      title: 'Presensi dan nilai',
      entries: [
        { id: 'presensi', q: 'Bisakah Sulo mengisi presensi sendiri?', a: 'Tidak. Kehadiranmu tetap kamu catat sendiri dengan kode dari dosenmu.' },
        { id: 'rekap', q: 'Seberapa sering presensi diperbarui?', a: 'Rekapnya paling sering sekali sehari. Rincian tiap pertemuan diambil saat kamu membukanya.' },
        { id: 'nilai', q: 'Kenapa nilaiku ditutup?', a: 'Supaya tidak terlihat orang di sebelahmu. Klik ikon mata untuk membukanya. Nilaimu tertutup lagi tiap Sulo dibuka.' },
        { id: 'ipk', q: 'Dari mana angka IPK-ku?', a: 'Dari NEOSIA. Garis per semester dihitung Sulo dari transkripmu.' },
        { id: 'simulasi', q: 'Apakah simulasi nilai itu resmi?', a: 'Bukan, itu hanya perkiraan. Pastikan lagi ke dosen PA atau prodimu.' },
      ],
    },
    {
      title: 'Akun',
      entries: [
        { id: 'lagi', q: 'Kenapa harus masuk lagi ke SIKOLA?', a: 'Sesi SIKOLA ada batas waktunya. Setelah masuk lagi, datamu di Sulo tetap ada.' },
        { id: 'lain', q: 'Bagaimana kalau aku masuk dengan akun lain?', a: 'Data akun sebelumnya langsung disembunyikan. Data itu baru dihapus kalau kamu memilih Pakai akun ini.' },
        { id: 'berubah', q: 'Bagaimana kalau halaman SIKOLA berubah?', a: 'Sulo tidak menebak. Data terakhirmu tetap tampil, dan kamu bisa memilih Laporkan masalah.' },
        { id: 'neosia', q: 'Apakah NEOSIA wajib dihubungkan?', a: 'Tidak. Kalau dihubungkan, jadwal, KRS, dan IPK-mu ikut tampil di Sulo.' },
        { id: 'neosia-baru', q: 'Kenapa data NEOSIA tidak berubah sendiri?', a: 'Sulo hanya membaca halaman NEOSIA yang kamu buka. Buka Kartu Hasil Studi saat ada nilai baru, dan KRS di awal semester.' },
        { id: 'sipakamase', q: 'Apa yang dilakukan Sulo di SIPAKAMASE?', a: 'Hanya membaca kegiatan, SKS, dan klaimmu. Sulo tidak mengisi, mengonversi, atau mengklaim apa pun.' },
        { id: 'mkpk', q: 'Apa artinya MKPK belum lulus di SIPAKAMASE?', a: 'Mata kuliahnya ada di KRS-mu, tapi SIPAKAMASE belum mencatatnya lulus. Pastikan batas waktunya ke PA atau KPS.' },
      ],
    },
  ],
};

const en: HelpWords = {
  title: 'Help',
  search: 'Search questions',
  clear: 'Clear the search',
  all: 'All questions',
  none: 'No answer yet',
  noneLine: 'Try other words, or ask directly.',
  ask: 'Ask through the form',
  groups: [
    {
      title: 'Sulo and your data',
      entries: [
        { id: 'resmi', q: 'Is Sulo an official Unhas app?', a: 'No. Sulo is unofficial and not affiliated with Universitas Hasanuddin.' },
        { id: 'password', q: 'Does Sulo keep my password?', a: 'No. You sign in on SIKOLA’s own page. Sulo never reads or keeps your password.' },
        { id: 'data', q: 'Where is my data kept?', a: 'Only in this browser. Sulo has no server. Use it on your own laptop, not on a shared computer.' },
        { id: 'disimpan', q: 'What does Sulo never keep?', a: 'Passwords, student number, contacts, address, date of birth, payment amounts and other students’ data. For lecturers, only the name.' },
        { id: 'hapus', q: 'How do I delete everything?', a: 'Open Privacy and data on the You page, then choose Delete all data. Your data on SIKOLA stays.' },
      ],
    },
    {
      title: 'Tasks',
      entries: [
        { id: 'hilang', q: 'Why is my task missing?', a: 'Click Refresh, then check that the course is followed on the Courses page. Tasks without a deadline, or due more than 90 days from now, are not listed yet.' },
        { id: 'terkumpul', q: 'Was my task really sent?', a: 'Sulo only says it is handed in after SIKOLA has recorded it as sent and the file is there.' },
        { id: 'centang', q: 'Is a tick the same as handed in?', a: 'No. The tick is only your own mark. Handed in means SIKOLA has your file for grading.' },
        { id: 'sikola', q: 'Why do some tasks open on SIKOLA?', a: 'Quizzes and tasks you type into can only be done on SIKOLA’s own page.' },
        { id: 'pantau', q: 'How do I choose the courses to follow?', a: 'Open the Courses page and turn a course on or off. If a new one is missing, refresh the list first.' },
      ],
    },
    {
      title: 'Reminders and updates',
      entries: [
        { id: 'cepat', q: 'How quickly do updates arrive?', a: 'About every 3 hours while the browser is open and your computer is in use. Turn on Watch for new tasks to check every 15 minutes.' },
        { id: 'diam', q: 'Why don’t my reminders appear?', a: 'Open Reminders on the You page and choose Send a sample. If nothing appears, turn on your browser’s notifications in your computer’s settings.' },
        { id: 'tombol', q: 'Where is Snooze on macOS notifications?', a: 'Hover over the notification and open Options. To keep notifications on screen longer, pick the Alerts style for your browser.' },
        { id: 'lama', q: 'Why does old material show up as new?', a: 'The lecturer has only just opened it, or Sulo has only just checked that course.' },
        { id: 'berhenti', q: 'Why did Sulo stop checking?', a: 'Sulo stops checking after 7 days without being opened. Open it again to resume.' },
        { id: 'kalender', q: 'Why is my subscribed calendar out of date?', a: 'Google Calendar refreshes it on its own, which can take a day. The Calendar page always has the latest dates.' },
      ],
    },
    {
      title: 'Attendance and grades',
      entries: [
        { id: 'presensi', q: 'Can Sulo record attendance for me?', a: 'No. You still record it yourself with the code from your lecturer.' },
        { id: 'rekap', q: 'How often is attendance updated?', a: 'The summary updates at most once a day. Details of each meeting load when you open them.' },
        { id: 'nilai', q: 'Why are my grades hidden?', a: 'So people next to you can’t see them. Click the eye to show them. They are hidden again each time you open Sulo.' },
        { id: 'ipk', q: 'Where does my GPA come from?', a: 'From NEOSIA. Sulo calculates the line per semester from your transcript.' },
        { id: 'simulasi', q: 'Is the grade simulation official?', a: 'No, it is only an estimate. Check with your advisor or program.' },
      ],
    },
    {
      title: 'Accounts',
      entries: [
        { id: 'lagi', q: 'Why do I have to sign in to SIKOLA again?', a: 'A SIKOLA session only lasts so long. After signing in again, your data in Sulo is still there.' },
        { id: 'lain', q: 'What if I sign in with another account?', a: 'The previous account’s data is hidden right away. It is only deleted if you choose Use this account.' },
        { id: 'berubah', q: 'What if SIKOLA’s pages change?', a: 'Sulo does not guess. Your last data stays, and you can choose Report a problem.' },
        { id: 'neosia', q: 'Do I have to connect NEOSIA?', a: 'No. If you do, your schedule, KRS and GPA show up in Sulo too.' },
        { id: 'neosia-baru', q: 'Why doesn’t NEOSIA data update by itself?', a: 'Sulo only reads NEOSIA pages you open. Open Kartu Hasil Studi when grades are released, and KRS at the start of a semester.' },
        { id: 'sipakamase', q: 'What does Sulo do on SIPAKAMASE?', a: 'It only reads your activities, credits and claims. It never fills in, converts or claims anything.' },
        { id: 'mkpk', q: 'Why does SIPAKAMASE say MKPK not passed?', a: 'The course is in your KRS, but SIPAKAMASE has not recorded it as passed. Check the deadline with your advisor (PA) or program head (KPS).' },
      ],
    },
  ],
};

const WORDS: Record<Locale, HelpWords> = { id, en };

export const helpWords = (locale: Locale): HelpWords => WORDS[locale];

/** Every word has to be somewhere in the question or its answer. Nothing typed: everything. */
export function findHelp(groups: readonly HelpGroup[], query: string): HelpGroup[] {
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  return groups
    .map((group) => ({ ...group, entries: group.entries.filter((e) => words.every((word) => `${e.q} ${e.a}`.toLowerCase().includes(word))) }))
    .filter((group) => group.entries.length > 0);
}
