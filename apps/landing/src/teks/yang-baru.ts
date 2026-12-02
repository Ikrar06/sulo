// "Yang baru di Sulo" (/yang-baru/): what each version changed, newest first, in the students' words, from
// CHANGELOG.md (the full technical list stays on GitHub). Every feature names the devices that get it, shows
// the apps' own screens with sample data where a screen says it best, and the page says plainly what Sulo
// reads that it did not before. Same voice and rules as the other pages: "kamu", no separators between
// phrases, terms from the apps' glossary.
import type { Bahasa } from '../teks';
import type { GambarPakai } from './pakai';

export type PerangkatBaru = 'ekstensi' | 'android' | 'iphone';

export interface FiturBaru {
  id: string;
  /** At most six words (a section title). */
  judul: string;
  perangkat: readonly PerangkatBaru[];
  isi: readonly string[];
  poin?: readonly string[];
  gambar?: GambarPakai;
  /** A drawn picture in place of a screen (the iPhone's own add-event sheet: no app screen shows it). */
  ilustrasi?: 'kalender';
  /** A link under the section, to a page of this site (its path is made in the component). */
  tautan?: { teks: string; ke: 'pasang-iphone' | 'privasi' | 'panduan-hp' };
  /** The version's headline feature (1.1.0: the iPhone app and Sipakamase; 1.2.0: the attendance scanner): first, on a card. */
  sorot?: true;
}

interface Halaman {
  judul: string;
  kenapa: string;
  deskripsi: string;
  remah: string;
  isiHalaman: string;
  perangkat: Record<PerangkatBaru, string>;
  untuk: string;
  versi: (v: string) => string;
  tanggal: (t: string) => string;
  /** The day this version came out, as the card's cap says it. */
  terbit: string;
  ringkas: string;
  /** The version card's other half: where this version runs. */
  tersedia: { judul: string; ket: Record<PerangkatBaru, string> };
  fitur: readonly FiturBaru[];
  kecil: { id: string; judul: string; daftar: readonly string[] };
  dibaca: { id: string; judul: string; isi: string; daftar: readonly string[]; tautan: string };
  perbarui: { id: string; judul: string; isi: string; cara: Record<PerangkatBaru, string>; panduanIphone: string };
  /** The versions before this one, newest first: each a short list. */
  sebelumnya: readonly { id: string; judul: string; tanggal: string; isi: string; daftar: readonly string[] }[];
  teknis: string;
  dataContoh: string;
  kalender: { judul: string; batal: string; tambah: string; mulai: string; selesai: string; tugas: string; waktuMulai: string; waktuSelesai: string; catatan: string };
}

export const yangBaru: Record<Bahasa, Halaman> = {
  id: {
    judul: 'Yang baru di Sulo.',
    kenapa: 'Apa saja yang berubah di tiap versi Sulo, dari yang terbaru. Tiap fitur menyebut perangkat yang mendapatkannya.',
    deskripsi: 'Yang baru di Sulo 1.2.0: pindai presensi di HP, pengingat yang lebih tepat, nilai tugas yang terus terisi, dan gerak yang lebih mulus.',
    remah: 'Yang baru',
    isiHalaman: 'Isi halaman',
    perangkat: { ekstensi: 'Ekstensi', android: 'Android', iphone: 'iPhone' },
    untuk: 'Untuk',
    versi: (v) => `Versi ${v}`,
    tanggal: (t) => `Terbit ${t}`,
    terbit: 'Desember 2026',
    ringkas: 'Versi ini memperbaiki hal yang paling sering kamu laporkan: pengingat yang muncul berulang, nilai tugas yang berhenti terisi, dan gerak yang tersendat di HP. Ada juga satu fitur baru di HP yang dinyalakan menyusul, yaitu pindai presensi.',
    tersedia: { judul: 'Tersedia untuk', ket: { ekstensi: 'Chrome dan Edge, di laptop', android: 'Android 8 ke atas', iphone: 'iOS 16.4 ke atas, lewat Sideloadly' } },
    fitur: [
      {
        id: 'pindai',
        judul: 'Pindai presensi dari Sulo',
        sorot: true,
        perangkat: ['android', 'iphone'],
        isi: [
          'Arahkan kamera ke kode QR dari dosen, dan halaman presensi SIKOLA terbuka dengan akunmu yang sudah masuk. Kamu tidak perlu masuk lagi, jadi kode yang berganti tiap beberapa detik tidak keburu habis.',
          'Yang mencatat kehadiran tetap SIKOLA. Sulo tidak memilih status dan tidak menekan apa pun di halaman itu.',
          'Fitur ini dinyalakan menyusul setelah diuji di kelas, jadi tombolnya mungkin belum tampil di HP-mu.',
        ],
        poin: [
          'Saat ada kelas yang sedang berjalan menurut jadwal NEOSIA-mu, Ringkasan menampilkan Kelas sekarang dengan tombol Pindai presensi.',
          'Untuk kelas di luar jadwal, tombol yang sama ada di halaman Presensi.',
          'Kalau dosen memberi kode untuk diketik, ketuk tombol keypad di sebelahnya, lalu ketik kodenya di halaman SIKOLA.',
          'Setelah halaman itu ditutup, Sulo membaca ulang presensimu dan memberi tahu apa yang tercatat di SIKOLA.',
          'Kode yang jauh bisa diperbesar dengan tombol zoom atau dengan mencubit layar.',
          'Pakai hanya di kelas yang sedang kamu hadiri.',
        ],
        tautan: { teks: 'Baca kebijakan privasi lengkap', ke: 'privasi' },
      },
      {
        id: 'pengingat',
        judul: 'Pengingat yang lebih tepat',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Pengingat tidak lagi muncul untuk hal yang baru saja jadi mungkin, misalnya saat kamu menyalakan tahap pengingat baru, membatalkan tanda selesai, atau mulai memantau satu mata kuliah. Tahap pengingat berikutnya tetap datang tepat waktu.'],
        poin: [
          'Di HP, pengingat yang sudah tampil tidak diulang lagi saat Sulo dibuka atau memperbarui.',
          'Kabar lama tidak diumumkan lagi sekitar sebulan kemudian.',
          'Di ekstensi, tugas yang kamu tambah sendiri langsung mendapat pengingatnya.',
        ],
      },
      {
        id: 'nilai',
        judul: 'Nilai tugas terus terisi',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Kalau halaman nilai satu mata kuliah tidak bisa dibaca, Sulo sekarang melanjutkan ke mata kuliah lain dan mencoba yang gagal itu lagi nanti. Sebelumnya satu halaman yang gagal bisa menghentikan semuanya.'],
      },
      {
        id: 'gerak',
        judul: 'Gerak yang lebih mulus di HP',
        perangkat: ['android', 'iphone'],
        isi: ['Tarik untuk memperbarui sekarang mengikuti jarimu, dan layar digambar ulang lebih jarang selama Sulo memperbarui data.'],
        poin: ['Di iPhone, maskot tidak lagi membeku lalu meloncat saat ia melompat.'],
      },
      {
        id: 'masukan',
        judul: 'Ceritakan pengalamanmu',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Sesekali Sulo menanyakan pengalamanmu lewat satu dialog kecil, dengan tombol yang membuka formulir masukan. Sulo sendiri tidak mengirim apa pun.'],
        poin: ['Nanti saja menyembunyikannya selama seminggu.', 'Tidak, terima kasih mengakhirinya.'],
      },
    ],
    kecil: {
      id: 'kecil',
      judul: 'Perubahan kecil',
      daftar: ['Info teknis di laporan bug sekarang memuat notifikasi terakhir yang tampil (waktu, jenis, dan tahap pengingatnya saja, tanpa nama tugas atau mata kuliah) dan kode status permintaan yang gagal.'],
    },
    dibaca: {
      id: 'dibaca',
      judul: 'Izin dan akses yang bertambah',
      isi: 'Supaya jelas sejak awal, ini yang baru di Sulo 1.2.0. Keduanya hanya berlaku di HP dan hanya saat kamu memindai presensi.',
      daftar: [
        'Izin kamera di Android dan iPhone, diminta saat kamu pertama kali memindai dan boleh ditolak. Sulo hanya membaca kode QR dari gambar langsung. Gambar dan kodenya tidak disimpan.',
        'Saat kamu memindai, Sulo membuka halaman presensi SIKOLA itu sendiri dengan akunmu, seperti browser. Sulo tidak pernah membukanya sendiri tanpa kamu memindai.',
      ],
      tautan: 'Baca kebijakan privasi lengkap',
    },
    perbarui: {
      id: 'perbarui',
      judul: 'Cara memperbarui ke 1.2.0',
      isi: 'Datamu tetap ada di semua perangkat.',
      cara: {
        ekstensi: 'Ekstensi dari Chrome Web Store memperbarui dirinya sendiri. Kalau kamu memasangnya manual dari berkas zip, pasang dari Chrome Web Store, lalu hapus versi manualnya.',
        android: 'Sulo memberi tahu saat ada versi baru. Ketuk Unduh, lalu pasang APK-nya di atas versi lama.',
        iphone: 'Pasang berkas .ipa yang baru lewat Sideloadly dengan Apple ID yang sama, di atas versi lama.',
      },
      panduanIphone: 'Buka panduan iPhone',
    },
    sebelumnya: [
      {
        id: 'versi-1-1-0',
        judul: 'Versi 1.1.0',
        tanggal: 'Terbit 28 November 2026',
        isi: 'Dua yang paling banyak diminta: Sulo untuk iPhone, dan Sipakamase untuk MKPK.',
        daftar: [
          'Sulo untuk iPhone, dipasang dari laptop lewat Sideloadly.',
          'Sipakamase dan kartu MKPK (pilihan): kegiatan yang belum dikonversi dan nilai yang belum masuk NEOSIA.',
          'Nilai tugas dari SIKOLA, tersembunyi sampai kamu memilih Tampilkan nilai.',
          'Tambah tugas sendiri, dan tambah tugas ke kalender perangkatmu.',
          'Pantau tugas baru di ekstensi (pilihan), supaya kabar SIKOLA datang lebih cepat di laptop.',
        ],
      },
      {
        id: 'versi-1-0-0',
        judul: 'Versi 1.0.0',
        tanggal: 'Terbit 25 November 2026',
        isi: 'Rilis pertama untuk umum.',
        daftar: [
          'Ekstensi untuk Chrome dan Edge, dan aplikasi Android.',
          'Tugas dan tenggat dari kalender SIKOLA, pengingat, dan ringkasan pagi.',
          'Kabar terbaru: tugas baru, tenggat yang berubah, materi, dan forum.',
          'Presensi per mata kuliah, dan kalender akademik Unhas.',
          'NEOSIA (pilihan): jadwal kuliah, kesiapan KRS, dan nilai yang disembunyikan.',
        ],
      },
    ],
    teknis: 'Rincian teknis tiap versi di GitHub',
    dataContoh: 'Gambar layar memakai data contoh, bukan data siapa pun.',
    kalender: { judul: 'Acara Baru', batal: 'Batal', tambah: 'Tambah', mulai: 'Mulai', selesai: 'Selesai', tugas: 'Laporan praktikum (Mekanika Fluida)', waktuMulai: 'Rab, 25 Nov 10.00', waktuSelesai: '10.30', catatan: 'Tugas Mekanika Fluida di SIKOLA.' },
  },
  en: {
    judul: 'What’s new in Sulo.',
    kenapa: 'What each version of Sulo changed, newest first. Each feature names the devices that get it.',
    deskripsi: 'What’s new in Sulo 1.2.0: scanning attendance on the phone, more accurate reminders, task grades that keep filling in, and smoother motion.',
    remah: 'What’s new',
    isiHalaman: 'On this page',
    perangkat: { ekstensi: 'Extension', android: 'Android', iphone: 'iPhone' },
    untuk: 'For',
    versi: (v) => `Version ${v}`,
    tanggal: (t) => `Released ${t}`,
    terbit: 'December 2026',
    ringkas: 'This version fixes what you reported most: reminders that showed up again, task grades that stopped filling in, and motion that stuttered on the phone. There is also one new feature on the phone that is turned on later, scanning attendance.',
    tersedia: { judul: 'Available for', ket: { ekstensi: 'Chrome and Edge, on a laptop', android: 'Android 8 or later', iphone: 'iOS 16.4 or later, with Sideloadly' } },
    fitur: [
      {
        id: 'pindai',
        judul: 'Scan attendance from Sulo',
        sorot: true,
        perangkat: ['android', 'iphone'],
        isi: [
          'Point the camera at your lecturer’s QR code, and SIKOLA’s attendance page opens with the account you are already signed in to. You do not sign in again, so a code that changes every few seconds does not run out.',
          'SIKOLA still records your attendance. Sulo chooses no status and presses nothing on that page.',
          'This feature is turned on later, after it has been tested in a class, so the button may not show on your phone yet.',
        ],
        poin: [
          'While a class from your NEOSIA schedule is running, the overview shows Class now with a Scan attendance button.',
          'For a class off its schedule, the same button is on the Attendance page.',
          'If your lecturer gives a code to type, tap the keypad button beside it, then type the code on SIKOLA’s page.',
          'After that page is closed, Sulo reads your attendance again and tells you what SIKOLA holds.',
          'A code far away can be zoomed in on, with the zoom button or a pinch.',
          'Use it only in a class you are attending.',
        ],
        tautan: { teks: 'Read the full privacy policy', ke: 'privasi' },
      },
      {
        id: 'pengingat',
        judul: 'More accurate reminders',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Reminders no longer fire for what only just became possible, such as when you turn on a new reminder stage, undo a done mark, or start following a course. The next reminder stage still comes on time.'],
        poin: [
          'On the phone, a reminder that was already shown is not repeated when Sulo opens or updates.',
          'Old news is not announced again about a month later.',
          'In the extension, a task you add yourself gets its reminder at once.',
        ],
      },
      {
        id: 'nilai',
        judul: 'Task grades keep filling in',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['When one course’s grade page cannot be read, Sulo now goes on to the other courses and tries that one again later. Before, one failed page could stop them all.'],
      },
      {
        id: 'gerak',
        judul: 'Smoother motion on the phone',
        perangkat: ['android', 'iphone'],
        isi: ['Pull to refresh now follows your finger, and the screen is redrawn less often while Sulo updates its data.'],
        poin: ['On iPhone, the mascot no longer freezes and then snaps when it hops.'],
      },
      {
        id: 'masukan',
        judul: 'Tell us how it goes',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Now and then Sulo asks how it is doing in one small dialog, with a button that opens the feedback form. Sulo itself sends nothing.'],
        poin: ['Maybe later hides it for a week.', 'No, thanks ends it.'],
      },
    ],
    kecil: {
      id: 'kecil',
      judul: 'Smaller changes',
      daftar: ['The bug report’s technical info now lists the last notifications shown (only the time, kind and reminder stage, never a task or course name) and the status code of a failed request.'],
    },
    dibaca: {
      id: 'dibaca',
      judul: 'New permission and access',
      isi: 'To be clear from the start, this is what is new in Sulo 1.2.0. Both apply on the phone only, and only when you scan attendance.',
      daftar: [
        'The camera permission on Android and iPhone, asked the first time you scan, and you may refuse it. Sulo only reads the QR code from the live picture. Neither the picture nor the code is kept.',
        'When you scan, Sulo opens that SIKOLA attendance page itself with your account, like a browser. Sulo never opens it by itself without your scan.',
      ],
      tautan: 'Read the full privacy policy',
    },
    perbarui: {
      id: 'perbarui',
      judul: 'Updating to 1.2.0',
      isi: 'Your data stays on every device.',
      cara: {
        ekstensi: 'The extension from the Chrome Web Store updates itself. If you installed it by hand from the zip, install it from the Chrome Web Store, then remove the manual one.',
        android: 'Sulo tells you when a new version is out. Tap Download, then install the APK over the old one.',
        iphone: 'Install the new .ipa with Sideloadly and the same Apple ID, over the old version.',
      },
      panduanIphone: 'Open the iPhone guide',
    },
    sebelumnya: [
      {
        id: 'versi-1-1-0',
        judul: 'Version 1.1.0',
        tanggal: 'Released 28 November 2026',
        isi: 'The two most requested: Sulo for iPhone, and Sipakamase for MKPK.',
        daftar: [
          'Sulo for iPhone, installed from a laptop with Sideloadly.',
          'Sipakamase and the MKPK card (optional): activities not yet converted and grades not yet in NEOSIA.',
          'Task grades from SIKOLA, hidden until you choose Show grades.',
          'Add your own tasks, and add a task to your device’s calendar.',
          'Watch for new tasks in the extension (optional), so SIKOLA news arrives faster on a laptop.',
        ],
      },
      {
        id: 'versi-1-0-0',
        judul: 'Version 1.0.0',
        tanggal: 'Released 25 November 2026',
        isi: 'The first public release.',
        daftar: [
          'An extension for Chrome and Edge, and an Android app.',
          'Tasks and deadlines from the SIKOLA calendar, reminders and the morning summary.',
          'Latest updates: new tasks, changed deadlines, materials and forum posts.',
          'Attendance per course, and the Unhas academic calendar.',
          'NEOSIA (optional): class schedule, KRS readiness and hidden grades.',
        ],
      },
    ],
    teknis: 'Each version’s technical details on GitHub',
    dataContoh: 'The screens use sample data, nobody’s real data.',
    kalender: { judul: 'New Event', batal: 'Cancel', tambah: 'Add', mulai: 'Starts', selesai: 'Ends', tugas: 'Lab report (Mekanika Fluida)', waktuMulai: 'Wed, 25 Nov 10:00', waktuSelesai: '10:30', catatan: 'Mekanika Fluida task on SIKOLA.' },
  },
};
