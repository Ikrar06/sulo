// "Yang baru di Sulo" (/yang-baru/): what each version changed, newest first, in the students' words, from
// CHANGELOG.md (the full technical list stays on GitHub). Every feature names the devices that get it, shows
// the apps' own screens with sample data where a screen says it best, and the page says plainly what Sulo
// reads that it did not before. Same voice and rules as the other pages: "kamu", no separators between
// phrases, terms from the apps' glossary.
import type { Bahasa } from '../teks';
import type { GambarPakai } from './pakai';

export type PerangkatBaru = 'ekstensi' | 'android' | 'iphone';
export type JenisBaru = 'baru' | 'perbaikan';

export interface FiturBaru {
  id: string;
  /** At most six words (a section title). */
  judul: string;
  /** A new feature, or a fix of something that was wrong: said on the page beside the devices. */
  jenis: JenisBaru;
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
  jenis: Record<JenisBaru, string>;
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
    kenapa: 'Apa saja yang berubah di tiap versi Sulo, mulai dari yang terbaru. Tiap bagian menyebut apakah itu fitur baru atau perbaikan, dan di perangkat mana kamu mendapatkannya.',
    deskripsi: 'Yang baru di Sulo 1.2.0: pindai presensi di HP, pengingat yang lebih tepat, nilai tugas yang tidak lagi berhenti terisi, dan tampilan yang lebih mulus.',
    remah: 'Yang baru',
    isiHalaman: 'Isi halaman',
    perangkat: { ekstensi: 'Ekstensi', android: 'Android', iphone: 'iPhone' },
    untuk: 'Untuk',
    jenis: { baru: 'Fitur baru', perbaikan: 'Perbaikan' },
    versi: (v) => `Versi ${v}`,
    tanggal: (t) => `Terbit ${t}`,
    terbit: '3 Desember 2026',
    ringkas: 'Versi ini memperbaiki hal yang paling sering kamu laporkan: pengingat yang muncul berulang, nilai tugas yang berhenti terisi, dan tampilan yang patah-patah di HP. Ada juga satu fitur baru di HP, yaitu pindai presensi, yang baru diaktifkan setelah selesai diuji di kelas.',
    tersedia: { judul: 'Tersedia untuk', ket: { ekstensi: 'Chrome dan Edge, di laptop', android: 'Android 8 ke atas', iphone: 'iOS 16.4 ke atas, lewat Sideloadly' } },
    fitur: [
      {
        id: 'pindai',
        jenis: 'baru',
        judul: 'Pindai presensi dari Sulo',
        sorot: true,
        perangkat: ['android', 'iphone'],
        isi: [
          'Arahkan kamera ke kode QR dari dosen, lalu halaman presensi SIKOLA langsung terbuka dengan akunmu. Kamu tidak perlu masuk lagi ke SIKOLA, jadi kode yang berganti tiap beberapa detik tidak keburu hangus.',
          'Kehadiranmu tetap dicatat oleh SIKOLA, bukan oleh Sulo. Sulo tidak memilih status dan tidak menekan tombol apa pun di halaman itu.',
          'Fitur ini baru diaktifkan setelah selesai diuji di kelas, jadi tombolnya mungkin belum muncul di HP-mu.',
        ],
        poin: [
          'Kalau ada kelas yang sedang berlangsung menurut jadwal NEOSIA-mu, Ringkasan menampilkan kartu Kelas sekarang dengan tombol Pindai presensi.',
          'Untuk kelas di luar jadwal, tombol yang sama ada di halaman Presensi.',
          'Kalau dosen memberi kode untuk diketik, ketuk tombol keypad di sebelah tombol pindai, lalu ketik kodenya di halaman SIKOLA.',
          'Kode QR yang jauh bisa diperbesar dengan tombol zoom, atau dengan mencubit layar.',
          'Setelah halaman itu ditutup, Sulo membaca ulang presensimu dan menampilkan apa yang tercatat di SIKOLA.',
          'Pakai hanya di kelas yang sedang kamu ikuti.',
        ],
        gambar: { jenis: 'hp', nama: 'baru-kelas', ket: 'Kartu Kelas sekarang di Ringkasan, dengan tombol Pindai presensi dan tombol keypad untuk kode yang diketik.' },
        tautan: { teks: 'Baca kebijakan privasi lengkap', ke: 'privasi' },
      },
      {
        id: 'pengingat',
        jenis: 'perbaikan',
        judul: 'Pengingat yang lebih tepat',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: [
          'Sebelumnya Sulo kadang mengirim pengingat yang waktunya sudah lewat. Ini terjadi saat kamu baru menyalakan satu pilihan pengingat, membatalkan tanda selesai pada tugas, atau baru mulai memantau satu mata kuliah.',
          'Sekarang yang muncul hanya pengingat yang memang sudah waktunya. Pengingat berikutnya tetap datang tepat waktu.',
        ],
        poin: [
          'Di HP, pengingat yang sudah muncul tidak muncul lagi saat Sulo dibuka atau memperbarui data.',
          'Kabar lama tidak lagi diberitahukan ulang sebulan kemudian.',
          'Di ekstensi, tugas yang kamu tambah sendiri langsung dijadwalkan pengingatnya.',
        ],
      },
      {
        id: 'nilai',
        jenis: 'perbaikan',
        judul: 'Nilai tugas tidak lagi berhenti',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Sebelumnya, kalau halaman nilai satu mata kuliah gagal dibaca, nilai mata kuliah lain ikut tidak terisi. Sekarang Sulo tetap membaca mata kuliah lainnya, lalu mencoba lagi yang gagal itu di lain waktu.'],
      },
      {
        id: 'gerak',
        jenis: 'perbaikan',
        judul: 'Tampilan lebih mulus di HP',
        perangkat: ['android', 'iphone'],
        isi: ['Saat kamu menarik layar ke bawah untuk memperbarui, layar sekarang bergerak mengikuti jarimu. Layar juga lebih jarang dimuat ulang selama Sulo memperbarui data, jadi terasa lebih ringan.'],
        poin: ['Di iPhone, maskot tidak lagi tersendat saat melompat.'],
      },
      {
        id: 'masukan',
        jenis: 'baru',
        judul: 'Ceritakan pengalamanmu',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Sesekali Sulo menanyakan pengalamanmu lewat satu dialog kecil. Tombolnya membuka formulir singkat di browser, dan Sulo sendiri tidak mengirim data apa pun.'],
        poin: ['Kalau kamu memilih Nanti saja, Sulo bertanya sekali lagi tiga hari kemudian.', 'Kalau kamu memilih Tidak, terima kasih, Sulo tidak bertanya lagi.'],
      },
    ],
    kecil: {
      id: 'kecil',
      judul: 'Perubahan kecil',
      daftar: ['Info teknis di laporan bug sekarang mencantumkan notifikasi terakhir yang muncul, yaitu waktu, jenis, dan tahap pengingatnya saja, tanpa nama tugas atau mata kuliah.', 'Info teknis itu juga mencantumkan kode status dari permintaan yang gagal, supaya masalahnya lebih cepat ditemukan.'],
    },
    dibaca: {
      id: 'dibaca',
      judul: 'Izin dan akses yang bertambah',
      isi: 'Supaya jelas sejak awal, ada dua hal baru di Sulo 1.2.0. Keduanya hanya ada di HP, dan hanya berlaku saat kamu memindai presensi.',
      daftar: [
        'Izin kamera di Android dan iPhone. Izin ini diminta saat kamu pertama kali memindai, dan boleh kamu tolak. Sulo hanya membaca kode QR dari kamera, dan tidak menyimpan gambar maupun kodenya.',
        'Saat kamu memindai, Sulo membuka halaman presensi SIKOLA dengan akunmu, seperti browser biasa. Sulo tidak pernah membuka halaman itu kalau kamu tidak memindai.',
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
        iphone: 'Pasang berkas .ipa yang baru lewat Sideloadly dengan Apple ID yang sama. Versi lama tidak perlu dihapus dulu.',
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
    kenapa: 'What each version of Sulo changed, newest first. Each part says whether it is a new feature or a fix, and which devices get it.',
    deskripsi: 'What’s new in Sulo 1.2.0: scanning attendance on the phone, reminders that come at the right time, task grades that no longer stop, and a smoother phone app.',
    remah: 'What’s new',
    isiHalaman: 'On this page',
    perangkat: { ekstensi: 'Extension', android: 'Android', iphone: 'iPhone' },
    untuk: 'For',
    jenis: { baru: 'New', perbaikan: 'Fix' },
    versi: (v) => `Version ${v}`,
    tanggal: (t) => `Released ${t}`,
    terbit: '3 December 2026',
    ringkas: 'This version fixes what you reported most: reminders that came more than once, task grades that stopped appearing, and a phone app that felt jerky. There is also one new feature on the phone, scanning attendance, which is switched on once it has been tested in a class.',
    tersedia: { judul: 'Available for', ket: { ekstensi: 'Chrome and Edge, on a laptop', android: 'Android 8 or later', iphone: 'iOS 16.4 or later, with Sideloadly' } },
    fitur: [
      {
        id: 'pindai',
        jenis: 'baru',
        judul: 'Scan attendance from Sulo',
        sorot: true,
        perangkat: ['android', 'iphone'],
        isi: [
          'Point the camera at your lecturer’s QR code, and SIKOLA’s attendance page opens right away with your account. You do not have to sign in to SIKOLA again, so a code that changes every few seconds does not expire while you do.',
          'SIKOLA records your attendance, not Sulo. Sulo does not choose a status and does not press any button on that page.',
          'This feature is switched on only after it has been tested in a class, so the button may not be on your phone yet.',
        ],
        poin: [
          'When a class is in session by your NEOSIA schedule, the overview shows a Class now card with a Scan attendance button.',
          'For a class off its schedule, the same button is on the Attendance page.',
          'If your lecturer gives a code to type, tap the keypad button next to the scan button, then type the code on SIKOLA’s page.',
          'After you close that page, Sulo reads your attendance again and shows what SIKOLA has recorded.',
          'A QR code far away can be zoomed in on, with the zoom button or a pinch.',
          'Use it only in a class you are attending.',
        ],
        gambar: { jenis: 'hp', nama: 'baru-kelas', ket: 'The Class now card on the overview, with the Scan attendance button and the keypad button for a typed code.' },
        tautan: { teks: 'Read the full privacy policy', ke: 'privasi' },
      },
      {
        id: 'pengingat',
        jenis: 'perbaikan',
        judul: 'Reminders at the right time',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: [
          'Before, Sulo sometimes sent a reminder whose time had already passed. This happened when you had just turned on a reminder option, unmarked a task as done, or started following a course.',
          'Now only reminders that are actually due show up. The next ones still come on time.',
        ],
        poin: [
          'On the phone, a reminder you have already seen does not come again when Sulo opens or updates.',
          'Old updates are no longer announced a second time a month later.',
          'In the extension, a task you add yourself gets its reminders scheduled right away.',
        ],
      },
      {
        id: 'nilai',
        jenis: 'perbaikan',
        judul: 'Task grades no longer stop',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Before, when one course’s grade page could not be read, the grades of your other courses did not appear either. Now Sulo keeps reading the other courses and tries the failed one again later.'],
      },
      {
        id: 'gerak',
        jenis: 'perbaikan',
        judul: 'Smoother on the phone',
        perangkat: ['android', 'iphone'],
        isi: ['When you pull down to update, the screen now moves with your finger. It also reloads less often while Sulo updates its data, so the app feels lighter.'],
        poin: ['On iPhone, the mascot no longer stutters when it hops.'],
      },
      {
        id: 'masukan',
        jenis: 'baru',
        judul: 'Tell us how it goes',
        perangkat: ['ekstensi', 'android', 'iphone'],
        isi: ['Now and then Sulo asks about your experience in one small dialog. Its button opens a short form in your browser, and Sulo itself sends no data.'],
        poin: ['If you choose Maybe later, Sulo asks once more three days later.', 'If you choose No, thanks, Sulo does not ask again.'],
      },
    ],
    kecil: {
      id: 'kecil',
      judul: 'Smaller changes',
      daftar: ['The technical info in a bug report now lists the last notifications shown: only their time, kind and reminder stage, never a task or course name.', 'It also lists the status code of a request that failed, so a problem is found sooner.'],
    },
    dibaca: {
      id: 'dibaca',
      judul: 'New permission and access',
      isi: 'To be clear from the start, two things are new in Sulo 1.2.0. Both are on the phone only, and only apply when you scan attendance.',
      daftar: [
        'The camera permission on Android and iPhone. It is asked the first time you scan, and you can refuse it. Sulo only reads the QR code from the camera, and keeps neither the picture nor the code.',
        'When you scan, Sulo opens SIKOLA’s attendance page with your account, like an ordinary browser. Sulo never opens that page unless you scan.',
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
        iphone: 'Install the new .ipa with Sideloadly and the same Apple ID. You do not need to remove the old version first.',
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
