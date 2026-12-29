// Words of the extension's "Kamu", 2.0.0 (view/you-page.ts); the same as on the phone
// (native/shared YouTexts.kt) wherever both say it.

import type { AccountAct, AccountId, AccountLine, CalendarGroup, YouTab } from '../view/you-page';
import type { Locale } from './index';

export interface Ext2YouWords {
  edit: string;
  tabsLabel: string;
  tabs: Record<YouTab, string>;
  done: string;
  cancel: string;
  open: string;

  accounts: string;
  connected: string;
  accountLine: Record<AccountLine, string>;
  withDate: (line: string, date: string) => string;
  act: Record<Exclude<AccountAct, 'none'>, string>;
  /** Read out with the button: "Perbarui NEOSIA". */
  actOn: (act: string, account: string) => string;
  manage: (account: string) => string;
  today: string;
  waitUntil: (clock: string) => string;

  look: string;
  mode: string;
  modes: { light: string; dark: string; system: string };
  language: string;
  auto: string;
  dueText: string;
  dueTexts: { clock: string; countdown: string };
  motion: string;
  motionLine: string;
  motions: { auto: string; lite: string };
  about: string;
  nickname: string;
  year: string;
  yearLine: string;
  noYear: string;

  window: {
    status: (when: string | null) => string;
    updated: (ago: string) => string;
    lastData: (date: string) => string;
    reads: string;
    readsText: Record<AccountId, string>;
    target: string;
    targetHint: string;
    credits: string;
    load: string;
    loads: { unset: string; 20: string; 10: string; none: string };
    pages: string;
    changedShape: string;
    mkpk: string;
    mkpkLine: string;
    openSite: string;
    browserClosed: string;
    disconnect: (account: string) => string;
    disconnectTitle: (account: string) => string;
    disconnectText: Record<AccountId, string>;
    disconnectNow: string;
    disconnected: (account: string) => string;
    /** In the consent windows, what was "lewat Pengaturan" in 1.2.0. */
    disconnectAnyTime: (account: string) => string;
  };

  remind: {
    deadlines: string;
    on: string;
    when: string;
    atLeastOne: string;
    news: string;
    watch: string;
    watchLine: string;
    watchStopped: string;
    times: string;
    morning: string;
    morningLine: string;
    at: string;
    quiet: string;
    from: string;
    until: string;
    atNight: string;
    atNightLine: string;
    snooze: string;
    snoozeLine: string;
    check: string;
    checkLine: string;
    test: string;
    tested: string;
    missing: string;
    steps: readonly { on: string; text: string }[];
    off: string;
    offLine: string;
  };

  calendar: { title: string; intro: string; groups: Record<CalendarGroup, { title: string; line: string }>; only: (kinds: readonly string[]) => string; kinds: Record<string, string>; app: string; subscribe: string; subscribeLine: string };

  send: { title: string; intro: string; always: string; handIn: string; handInLine: string; also: string; ticks: string; ticksLine: string; own: string; ownLine: string; readOnly: string };

  privacy: {
    title: string;
    mode: string;
    modeLine: string;
    data: string;
    points: readonly [string, string, string];
    courses: string;
    coursesLine: string;
    policy: string;
    policyLine: string;
    erase: string;
    eraseLine: string;
  };
  erase: { title: string; text: string; items: readonly string[]; after: string };

  more: string;
  feedback: string;
  feedbackLine: string;
  report: string;
  reportLine: string;
  privacyRow: string;
  privacyRowLine: string;
  aboutSulo: string;
  version: (v: string) => string;

  reportWindow: { text: string; updated: (ago: string) => string; never: string; connected: (accounts: readonly string[]) => string; noErrors: string; errors: (n: number) => string; copy: string; copied: string; failed: string };

  aboutPage: { versionLine: string; what: string; whatText: string; rest: string; whatsNew: string; source: string; treat: string; maker: string };

  ask: { title: string; text: string };
  other: { title: string; text: string; deferredTitle: string; deferredText: string; use: string; later: string; question: string; warning: string };
  notConnected: { title: string; text: string; button: string };
}

/** "SIKOLA", "SIKOLA dan NEOSIA", "SIKOLA, NEOSIA, dan SIPAKAMASE". */
const list = (items: readonly string[], and: string, comma: string) => (items.length < 2 ? (items[0] ?? '') : items.length === 2 ? `${items[0]} ${and} ${items[1]}` : `${items.slice(0, -1).join(', ')}${comma} ${and} ${items.at(-1)}`);

const id: Ext2YouWords = {
  edit: 'Ubah profil',
  tabsLabel: 'Bagian pengaturan',
  tabs: { akun: 'Akun dan tampilan', pengingat: 'Pengingat', kalender: 'Kalender', kirim: 'Kirim ke SIKOLA', privasi: 'Privasi dan data' },
  done: 'Selesai',
  cancel: 'Batal',
  open: 'Buka',

  accounts: 'Akun terhubung',
  connected: 'Terhubung',
  accountLine: {
    sikola: 'Tugas, materi, presensi',
    neosia: 'Jadwal, KRS, nilai',
    sipakamase: 'Kegiatan dan SKS',
    off: 'Belum terhubung',
    ended: 'Sesinya sudah habis',
    first: 'Masuk sekali supaya datanya terbaca',
    empty: 'Buka sekali supaya datanya masuk',
    other: 'Ada akun lain yang masuk',
    denied: 'Izinnya belum diberikan, jadi belum terhubung',
    failed: 'Belum bisa dihubungkan',
    stopped: 'Sedang dihentikan pengelola Sulo',
    changed: 'Halamannya berubah, belum bisa dibaca',
  },
  withDate: (line, date) => `${line}, data ${date}`,
  act: { refresh: 'Perbarui', signIn: 'Masuk lagi', connect: 'Hubungkan', retry: 'Coba lagi', open: 'Buka', choose: 'Pilih akun' },
  actOn: (act, account) => `${act} ${account}`,
  manage: (account) => `Kelola ${account}`,
  today: 'hari ini',
  waitUntil: (clock) => `Bisa diperbarui lagi pukul ${clock}`,

  look: 'Tampilan',
  mode: 'Mode',
  modes: { light: 'Terang', dark: 'Gelap', system: 'Ikuti perangkat' },
  language: 'Bahasa',
  auto: 'Otomatis',
  dueText: 'Tulisan tenggat',
  dueTexts: { clock: 'Hari dan jam', countdown: 'Hitung mundur' },
  motion: 'Gerakan',
  motionLine: 'Ringan lebih tenang dan hemat daya.',
  motions: { auto: 'Ikuti perangkat', lite: 'Ringan' },
  about: 'Tentang kamu',
  nickname: 'Nama panggilan',
  year: 'Angkatan',
  yearLine: 'Angkatan menentukan aturan MKPK-mu.',
  noYear: 'Belum diisi',

  window: {
    status: (when) => (when ? `Terhubung. ${when}.` : 'Terhubung.'),
    updated: (ago) => `Diperbarui ${ago}`,
    lastData: (date) => `Data terakhir ${date}`,
    reads: 'Yang dibaca Sulo',
    readsText: {
      sikola: 'Tugas, materi, presensi, dan nilai. Hanya tersimpan di browser ini.',
      neosia: 'Jadwal, KRS, dan nilai dari halaman NEOSIA yang terbuka. Hanya tersimpan di browser ini.',
      sipakamase: 'Kegiatan, SKS, dan status konversinya. Sulo tidak mengubah apa pun di sana.',
    },
    target: 'Target SKS lulus',
    targetHint: 'Isi 100 sampai 200, sesuai prodimu.',
    credits: 'SKS',
    load: 'Beban MKPK',
    loads: { unset: 'Belum dipilih', 20: '20 SKS, prodi non-kesehatan', 10: '10 SKS, prodi kesehatan', none: 'Kurikulumku tidak punya MKPK' },
    pages: 'Halaman yang sudah dibaca',
    changedShape: 'Sebagian halaman NEOSIA berubah, jadi belum bisa dibaca.',
    mkpk: 'Pengingat MKPK',
    mkpkLine: 'Saat ada kegiatan yang perlu diurus',
    openSite: 'Buka SIPAKAMASE',
    browserClosed: 'Setelah browser ditutup, kamu perlu masuk lagi ke SIPAKAMASE.',
    disconnect: (account) => `Putuskan ${account}`,
    disconnectTitle: (account) => `Putuskan ${account}?`,
    disconnectText: {
      sikola: 'Semua data Sulo di browser ini ikut dihapus. Datamu di SIKOLA tidak tersentuh.',
      neosia: 'Jadwal, KRS, dan nilai dihapus dari browser ini. Datamu di NEOSIA tidak tersentuh.',
      sipakamase: 'Kegiatan dan SKS-nya dihapus dari browser ini. Datamu di SIPAKAMASE tidak tersentuh.',
    },
    disconnectNow: 'Putuskan dan hapus',
    disconnected: (account) => `${account} sudah diputuskan`,
    disconnectAnyTime: (account) => `Kapan saja di halaman Kamu, pilih ${account}. Datanya ikut dihapus dan izinnya dicabut.`,
  },

  remind: {
    deadlines: 'Tenggat',
    on: 'Ingatkan aku soal tenggat',
    when: 'Kapan diingatkan',
    atLeastOne: 'Pilih minimal satu waktu.',
    news: 'Kabar baru dari SIKOLA',
    watch: 'Pantau tugas baru',
    watchLine: 'Dicek tiap 15 menit, dan sesimu di SIKOLA tetap aktif',
    watchStopped: 'Sedang dihentikan pengelola Sulo',
    times: 'Waktu',
    morning: 'Ringkasan pagi',
    morningLine: 'Kelas dan tenggat hari itu',
    at: 'Jam ringkasan',
    quiet: 'Jam tenang',
    from: 'Mulai',
    until: 'Sampai',
    atNight: 'Tetap ingatkan di jam tenang',
    atNightLine: 'Hanya pengingat terakhir',
    snooze: 'Tunda sampai besok pagi',
    snoozeLine: 'Pengingat yang ditunda muncul jam ini',
    check: 'Notifikasi',
    checkLine: 'Kirim satu untuk memastikannya muncul',
    test: 'Kirim contoh',
    tested: 'Contoh notifikasi sudah dikirim',
    missing: 'Tidak muncul?',
    steps: [
      { on: 'Windows', text: 'Pengaturan, Sistem, Notifikasi, lalu nyalakan untuk browsermu. Matikan juga Jangan ganggu.' },
      { on: 'macOS', text: 'Pengaturan Sistem, Notifikasi, pilih browsermu, lalu izinkan.' },
    ],
    off: 'Notifikasi Sulo mati',
    offLine: 'Nyalakan di pengaturan browser atau komputermu',
  },

  calendar: {
    title: 'Kalender akademik',
    intro: 'Diingatkan menjelang tanggal yang kamu pilih.',
    groups: {
      krs: { title: 'KRS dan UKT', line: 'Pengisian KRS dan batas pembayaran' },
      exams: { title: 'Ujian', line: 'UTS dan UAS' },
      limits: { title: 'Batas penting lainnya', line: 'Pembatalan, mundur, sanggah nilai' },
      daysOff: { title: 'Hari libur', line: 'Dikabarkan sehari sebelumnya' },
    },
    only: (kinds) => `Hanya ${list(kinds, 'dan', ',')}`,
    kinds: { krs: 'KRS', ukt: 'UKT', uts: 'UTS', uas: 'UAS', pembatalan: 'pembatalan', pengunduran: 'mundur', sanggah: 'sanggah nilai' },
    app: 'Di aplikasi kalendermu',
    subscribe: 'Pasang kalender akademik',
    subscribeLine: 'Ikut berubah kalau kampus merevisinya',
  },

  send: {
    title: 'Kirim ke SIKOLA',
    intro: 'Sulo hanya mengirim saat kamu mengekliknya.',
    always: 'Selalu bisa',
    handIn: 'Mengumpulkan tugas',
    handInLine: 'Langsung terkirim untuk dinilai',
    also: 'Juga boleh dikirim',
    ticks: 'Centang selesai buatanmu',
    ticksLine: 'Dosen hanya melihat tandanya',
    own: 'Tugas sendiri ke kalender SIKOLA',
    ownLine: 'Hanya kamu yang bisa melihatnya',
    readOnly: 'Untuk sekarang Sulo hanya membaca SIKOLA. Tidak ada yang dikirim ke sana.',
  },

  privacy: {
    title: 'Privasi',
    mode: 'Mode privasi',
    modeLine: 'Menyamarkan nama, nilai, dan presensi',
    data: 'Data di browser ini',
    points: ['Kamu masuk di halaman resminya. Password-mu tidak pernah dibaca.', 'Datamu hanya ada di browser ini. Sulo tidak punya server.', 'Tidak ada iklan atau pencatat pemakaian.'],
    courses: 'Mata kuliah yang dipantau',
    coursesLine: 'Pilih di halaman Kuliah',
    policy: 'Kebijakan privasi',
    policyLine: 'Yang dibaca, disimpan, dan dikirim',
    erase: 'Hapus semua data',
    eraseLine: 'Datamu di SIKOLA tetap ada',
  },
  erase: {
    title: 'Hapus semua data Sulo?',
    text: 'Yang dihapus dari browser ini:',
    items: ['Daftar tugas, tanda selesai, catatan, dan langkahmu', 'Mata kuliah yang kamu pantau', 'Pengingat dan kabar terbaru', 'Pengaturan, termasuk bahasa dan format waktu'],
    after: 'Datamu di SIKOLA tidak tersentuh.',
  },

  more: 'Lainnya',
  feedback: 'Kirim masukan',
  feedbackLine: 'Dibaca langsung oleh pembuatnya',
  report: 'Laporkan masalah',
  reportLine: 'Kamu lihat dulu isinya sebelum dikirim',
  privacyRow: 'Privasi',
  privacyRowLine: 'Semua data tersimpan di browser ini',
  aboutSulo: 'Tentang Sulo',
  version: (v) => `Versi ${v}`,

  reportWindow: {
    text: 'Ini yang disalin untuk formulir laporan, tanpa nama, NIM, atau isi tugasmu.',
    updated: (ago) => `Diperbarui ${ago}`,
    never: 'Belum pernah diperbarui',
    connected: (accounts) => (accounts.length > 0 ? `${list(accounts, 'dan', ',')} terhubung` : 'Belum ada akun terhubung'),
    noErrors: 'Tidak ada masalah tercatat',
    errors: (n) => `${n} masalah tercatat`,
    copy: 'Salin dan buka formulir',
    copied: 'Isinya sudah disalin. Tempel di formulir.',
    failed: 'Belum tersalin. Pilih isinya, lalu salin sendiri.',
  },

  aboutPage: {
    versionLine: 'Diperbarui otomatis oleh browsermu',
    what: 'Apa itu Sulo',
    whatText: 'Tugas, kuliah, dan nilaimu di satu tempat. Gratis, tanpa iklan, dan semua datamu tetap di browser ini. Sulo tidak resmi dan tidak berafiliasi dengan Universitas Hasanuddin.',
    rest: 'Selengkapnya',
    whatsNew: 'Yang baru di versi ini',
    source: 'Kode sumber dan lisensi',
    treat: 'Traktir pembuatnya',
    maker: 'Pembuat',
  },

  ask: { title: 'Bagaimana Sulo sejauh ini?', text: 'Formulirnya singkat dan terbuka di tab baru.' },
  other: {
    title: 'Akun SIKOLA berganti',
    text: 'Kamu masuk ke SIKOLA dengan akun lain. Data akun sebelumnya disembunyikan sampai kamu memilih.',
    deferredTitle: 'Data akun sebelumnya disembunyikan',
    deferredText: 'Masuk ke SIKOLA dengan akun sebelumnya, lalu perbarui. Datamu muncul lagi.',
    use: 'Pakai akun ini',
    later: 'Nanti saja',
    question: 'Pakai akun ini?',
    warning: 'Data akun sebelumnya di browser ini dihapus. Datamu di SIKOLA tidak tersentuh.',
  },
  notConnected: { title: 'SIKOLA belum terhubung', text: 'Hubungkan dulu supaya tugas dan kuliahmu muncul di sini.', button: 'Hubungkan SIKOLA' },
};

const en: Ext2YouWords = {
  edit: 'Edit profile',
  tabsLabel: 'Settings sections',
  tabs: { akun: 'Accounts and appearance', pengingat: 'Reminders', kalender: 'Calendar', kirim: 'Send to SIKOLA', privasi: 'Privacy and data' },
  done: 'Done',
  cancel: 'Cancel',
  open: 'Open',

  accounts: 'Connected accounts',
  connected: 'Connected',
  accountLine: {
    sikola: 'Tasks, materials, attendance',
    neosia: 'Schedule, KRS, grades',
    sipakamase: 'Activities and credits',
    off: 'Not connected',
    ended: 'The session has ended',
    first: 'Sign in once so Sulo can read it',
    empty: 'Open it once to bring in your data',
    other: 'Another account is signed in',
    denied: 'Not connected, permission was not granted',
    failed: 'Could not connect',
    stopped: 'Paused by Sulo’s maintainer',
    changed: 'Its pages changed and can’t be read yet',
  },
  withDate: (line, date) => `${line}, from ${date}`,
  act: { refresh: 'Refresh', signIn: 'Sign in again', connect: 'Connect', retry: 'Try again', open: 'Open', choose: 'Choose' },
  actOn: (act, account) => `${act}: ${account}`,
  manage: (account) => `Manage ${account}`,
  today: 'today',
  waitUntil: (clock) => `Can be refreshed again at ${clock}`,

  look: 'Appearance',
  mode: 'Mode',
  modes: { light: 'Light', dark: 'Dark', system: 'Match device' },
  language: 'Language',
  auto: 'Automatic',
  dueText: 'Deadlines',
  dueTexts: { clock: 'Day and time', countdown: 'Countdown' },
  motion: 'Motion',
  motionLine: 'Reduced is calmer and saves power.',
  motions: { auto: 'Match device', lite: 'Reduced' },
  about: 'About you',
  nickname: 'Nickname',
  year: 'Intake year',
  yearLine: 'It decides which MKPK rules apply to you.',
  noYear: 'Not set',

  window: {
    status: (when) => (when ? `Connected. ${when}.` : 'Connected.'),
    updated: (ago) => `Updated ${ago}`,
    lastData: (date) => `Last data from ${date}`,
    reads: 'What Sulo reads',
    readsText: {
      sikola: 'Tasks, materials, attendance and grades. Kept only in this browser.',
      neosia: 'Schedule, KRS and grades from the NEOSIA pages that are open. Kept only in this browser.',
      sipakamase: 'Activities, credits and whether they are converted. Sulo changes nothing there.',
    },
    target: 'Credits to graduate',
    targetHint: 'From 100 to 200, as your program requires.',
    credits: 'credits',
    load: 'MKPK load',
    loads: { unset: 'Not chosen yet', 20: '20 credits, non-health programs', 10: '10 credits, health programs', none: 'My curriculum has no MKPK' },
    pages: 'Pages already read',
    changedShape: 'Some NEOSIA pages changed and can’t be read yet.',
    mkpk: 'MKPK reminders',
    mkpkLine: 'When an activity needs something from you',
    openSite: 'Open SIPAKAMASE',
    browserClosed: 'After the browser closes, you need to sign in to SIPAKAMASE again.',
    disconnect: (account) => `Disconnect ${account}`,
    disconnectTitle: (account) => `Disconnect ${account}?`,
    disconnectText: {
      sikola: 'All Sulo data in this browser is deleted too. Your data on SIKOLA is not affected.',
      neosia: 'Schedule, KRS and grades are deleted from this browser. Your data on NEOSIA is not affected.',
      sipakamase: 'Activities and their credits are deleted from this browser. Your data on SIPAKAMASE is not affected.',
    },
    disconnectNow: 'Disconnect and delete',
    disconnected: (account) => `${account} is disconnected`,
    disconnectAnyTime: (account) => `Any time on the You page, choose ${account}. Its data is deleted and the permission is removed.`,
  },

  remind: {
    deadlines: 'Deadlines',
    on: 'Remind me about deadlines',
    when: 'When to remind',
    atLeastOne: 'Choose at least one time.',
    news: 'Updates from SIKOLA',
    watch: 'Watch for new tasks',
    watchLine: 'Checked every 15 minutes, and you stay signed in to SIKOLA',
    watchStopped: 'Paused by Sulo’s maintainer',
    times: 'Times',
    morning: 'Morning summary',
    morningLine: 'Classes and deadlines of the day',
    at: 'Summary time',
    quiet: 'Quiet hours',
    from: 'From',
    until: 'Until',
    atNight: 'Still remind me in quiet hours',
    atNightLine: 'Only the last reminder',
    snooze: 'Snooze until tomorrow morning',
    snoozeLine: 'Snoozed reminders appear at this time',
    check: 'Notifications',
    checkLine: 'Send one to make sure it appears',
    test: 'Send a sample',
    tested: 'Sample notification sent',
    missing: 'Nothing showed up?',
    steps: [
      { on: 'Windows', text: 'Settings, System, Notifications, then turn them on for your browser. Also turn off Do not disturb.' },
      { on: 'macOS', text: 'System Settings, Notifications, choose your browser, then allow them.' },
    ],
    off: 'Sulo’s notifications are off',
    offLine: 'Turn them on in your browser or computer settings',
  },

  calendar: {
    title: 'Academic calendar',
    intro: 'Get reminded before the dates you choose.',
    groups: {
      krs: { title: 'KRS and UKT', line: 'Course registration and the payment deadline' },
      exams: { title: 'Exams', line: 'Midterms and finals' },
      limits: { title: 'Other important deadlines', line: 'Dropping, withdrawing, grade appeals' },
      daysOff: { title: 'Days off', line: 'Told the day before' },
    },
    only: (kinds) => `Only ${list(kinds, 'and', ',')}`,
    kinds: { krs: 'KRS', ukt: 'UKT', uts: 'midterms', uas: 'finals', pembatalan: 'dropping', pengunduran: 'withdrawing', sanggah: 'grade appeals' },
    app: 'In your calendar app',
    subscribe: 'Add the academic calendar',
    subscribeLine: 'Updates when the campus revises it',
  },

  send: {
    title: 'Send to SIKOLA',
    intro: 'Sulo only sends something when you click.',
    always: 'Always available',
    handIn: 'Handing in tasks',
    handInLine: 'Submitted for grading right away',
    also: 'Also allowed',
    ticks: 'Your own done marks',
    ticksLine: 'Lecturers only see the mark',
    own: 'Your own tasks to the SIKOLA calendar',
    ownLine: 'Only you can see them',
    readOnly: 'For now Sulo only reads SIKOLA. Nothing is sent there.',
  },

  privacy: {
    title: 'Privacy',
    mode: 'Privacy mode',
    modeLine: 'Hides names, grades and attendance',
    data: 'Data in this browser',
    points: ['You sign in on the official page. Your password is never read.', 'Your data stays in this browser. Sulo has no server.', 'No ads and no usage tracking.'],
    courses: 'Followed courses',
    coursesLine: 'Choose them on the Courses page',
    policy: 'Privacy policy',
    policyLine: 'What is read, kept and sent',
    erase: 'Delete all data',
    eraseLine: 'Your data on SIKOLA stays',
  },
  erase: {
    title: 'Delete all of Sulo’s data?',
    text: 'Deleted from this browser:',
    items: ['Your task list, done marks, notes and steps', 'The courses you follow', 'Reminders and recent updates', 'Settings, including language and time format'],
    after: 'Your data on SIKOLA is not affected.',
  },

  more: 'More',
  feedback: 'Send feedback',
  feedbackLine: 'Read directly by the maker',
  report: 'Report a problem',
  reportLine: 'You see the contents before anything is sent',
  privacyRow: 'Privacy',
  privacyRowLine: 'All data stays in this browser',
  aboutSulo: 'About Sulo',
  version: (v) => `Version ${v}`,

  reportWindow: {
    text: 'This is what gets copied for the report form, without your name, student number or tasks.',
    updated: (ago) => `Updated ${ago}`,
    never: 'Never updated yet',
    connected: (accounts) => (accounts.length > 0 ? `${list(accounts, 'and', '')} connected` : 'No account connected'),
    noErrors: 'No errors recorded',
    errors: (n) => (n === 1 ? '1 error recorded' : `${n} errors recorded`),
    copy: 'Copy and open the form',
    copied: 'Copied. Paste it into the form.',
    failed: 'Not copied. Select the text and copy it yourself.',
  },

  aboutPage: {
    versionLine: 'Updated automatically by your browser',
    what: 'What is Sulo',
    whatText: 'Your tasks, courses and grades in one place. Free, without ads, and all your data stays in this browser. Sulo is unofficial and not affiliated with Universitas Hasanuddin.',
    rest: 'Learn more',
    whatsNew: 'New in this version',
    source: 'Source code and license',
    treat: 'Buy the maker a coffee',
    maker: 'Maker',
  },

  ask: { title: 'How is Sulo so far?', text: 'The form is short and opens in a new tab.' },
  other: {
    title: 'A different SIKOLA account',
    text: 'You are signed in to SIKOLA with another account. The previous account’s data is hidden until you choose.',
    deferredTitle: 'The previous account’s data is hidden',
    deferredText: 'Sign in to SIKOLA with the previous account, then refresh. Your data comes back.',
    use: 'Use this account',
    later: 'Not now',
    question: 'Use this account?',
    warning: 'The previous account’s data in this browser is deleted. Your data on SIKOLA is not affected.',
  },
  notConnected: { title: 'SIKOLA is not connected yet', text: 'Connect it to see your tasks and courses here.', button: 'Connect SIKOLA' },
};

const WORDS: Record<Locale, Ext2YouWords> = { id, en };

export const youWords = (locale: Locale): Ext2YouWords => WORDS[locale];
