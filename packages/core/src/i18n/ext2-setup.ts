// Words of the first use, 2.0.0 (view/setup-page.ts): from the introduction to "Semua siap", and what the
// same page is opened for later. The phone says the same (native/shared EntryTexts.kt), but for what is
// different in a browser. Replaces ext-onboarding.ts, whose "Hanya membaca" is no longer true.

import type { SyncStage } from '../sync/run-sync';
import type { Locale } from './index';

/** What stopped the first reading, as far as it changes what the student can do. */
export type FailedReason = 'offline' | 'sikola' | 'unreadable' | 'action' | 'stopped' | 'busy';

interface Titled {
  title: string;
  line: string;
}

export interface Ext2SetupWords {
  back: string;
  intro: Titled & { points: [tasks: Titled, reminders: Titled, yours: Titled]; start: string };
  why: { title: string; points: [here: string, password: string, writes: string, server: string]; policy: string; gotIt: string };
  connect: Titled & {
    steps: [string, string, string];
    other: string;
    open: string;
    again: string;
    checking: string;
    waiting: Titled;
    connected: Titled;
  };
  reading: Titled & {
    parts: Record<SyncStage, string>;
    now: string;
    later: string;
    waits: string;
    ready: string;
    unread: string;
    tasks: (n: number) => string;
    courses: (n: number) => string;
  };
  /** `reasons`: why, in the same place as the line. */
  failed: { title: string; reasons: Record<FailedReason, string>; /** SIKOLA is left alone for a while after a failure. */ until: (when: string) => string; at: (clock: string) => string; again: string };
  rest: { title: string; until: (clock: string) => string; over: string; go: string; dayTitle: string; dayLine: string };
  courses: Titled & { choose: string; older: string; count: (n: number) => string; go: (n: number) => string; none: string; search: string; nothing: string; /** SIKOLA lists none: a new student before the semester. */ empty: Titled };
  next: string;
  skip: string;
  name: Titled;
  look: Titled;
  /** `sample`: the notification shown there, for the shortest time that is chosen. */
  remind: Titled & { sample: (left: string) => Titled; before: string; on: string; later: string };
  ready: { title: (name: string) => string; nothing: string; open: (n: number) => string; nearest: (n: number, when: string) => string; dashboard: string; /** Beside the two accounts that may follow. */ optional: string; connect: string; connected: string };
  manage: Titled & { save: string; reload: string; reloading: string; reloaded: string; same: string; saved: Titled; back: string; close: string };
  changed: Titled & { reload: string };
  news: { title: string; privacy: string; policy: string; ok: string };
}

const id: Ext2SetupWords = {
  back: 'Kembali',
  intro: {
    title: 'Semua tenggat, satu tempat',
    line: 'Sulo merangkum tugas, nilai, dan presensimu dari SIKOLA.',
    points: [
      { title: 'Tugas dari semua mata kuliah', line: 'Diurutkan dari tenggat terdekat' },
      { title: 'Diingatkan sebelum terlambat', line: 'Waktunya kamu yang pilih' },
      { title: 'Datamu tetap di browsermu', line: 'Tanpa server, iklan, atau pelacakan' },
    ],
    start: 'Mulai',
  },
  why: {
    title: 'Kenapa aman?',
    points: [
      'Kamu masuk di halaman resmi SIKOLA. Password-mu tidak pernah terlihat.',
      'Datamu hanya ada di browser ini, tanpa server Sulo.',
      'Sulo hanya mengubah sesuatu di SIKOLA kalau kamu memintanya.',
      'Tanpa iklan atau pelacakan, dan bisa dihapus kapan saja.',
    ],
    policy: 'Baca kebijakan privasi',
    gotIt: 'Mengerti',
  },
  connect: {
    title: 'Hubungkan dengan SIKOLA',
    line: 'Kamu masuk di halaman resminya. Sulo tidak pernah melihat password-mu.',
    steps: ['Klik Buka SIKOLA', 'Masuk seperti biasa di tab itu', 'Kembali ke sini, Sulo lanjut sendiri'],
    other: 'Sulo memakai akun yang sedang masuk di SIKOLA.',
    open: 'Buka SIKOLA',
    again: 'Buka SIKOLA lagi',
    checking: 'Mengecek SIKOLA',
    waiting: { title: 'Menunggu kamu masuk ke SIKOLA', line: 'Halaman ini lanjut sendiri setelah kamu masuk' },
    connected: { title: 'Terhubung', line: 'Berikutnya, Sulo membaca datamu' },
  },
  reading: {
    title: 'Menyiapkan Sulo',
    line: 'Sulo sedang membaca datamu dari SIKOLA.',
    parts: { tasks: 'Tugas', courses: 'Mata kuliah', attendance: 'Presensi' },
    now: 'Sedang dibaca',
    later: 'Berikutnya',
    waits: 'Menunggu',
    ready: 'Siap',
    unread: 'Belum terbaca',
    tasks: (n) => `${n} tugas`,
    courses: (n) => `${n} mata kuliah`,
  },
  failed: {
    title: 'Datanya belum berhasil diambil',
    reasons: {
      offline: 'Koneksinya mungkin terputus.',
      sikola: 'SIKOLA sedang sulit dihubungi.',
      unreadable: 'SIKOLA belum bisa dibaca.',
      action: 'Ada yang perlu kamu selesaikan di SIKOLA dulu.',
      stopped: 'Sulo sedang dihentikan pengelolanya.',
      busy: 'Pembacaan sebelumnya belum selesai.',
    },
    until: (when) => `Bisa dicoba lagi ${when}.`,
    at: (clock) => `pukul ${clock}`,
    again: 'Coba lagi',
  },
  rest: {
    title: 'Istirahat sebentar, ya',
    until: (clock) => `Bisa dilanjutkan pukul ${clock}.`,
    over: 'Sekarang sudah bisa dilanjutkan.',
    go: 'Lanjutkan',
    dayTitle: 'Cukup untuk hari ini',
    dayLine: 'Bisa dilanjutkan besok. Tidak ada yang hilang.',
  },
  courses: {
    title: 'Pantau yang mana?',
    line: 'Yang sedang berjalan sudah dipilih.',
    choose: 'Pilih yang kamu ambil semester ini.',
    older: 'Semester sebelumnya',
    count: (n) => `${n} mata kuliah`,
    go: (n) => `Lanjut dengan ${n} mata kuliah`,
    none: 'Pilih paling sedikit satu',
    search: 'Cari mata kuliah',
    nothing: 'Tidak ada mata kuliah dengan nama itu.',
    empty: { title: 'Belum ada mata kuliah', line: 'Kalau sudah ada di SIKOLA, Sulo memberi tahumu.' },
  },
  next: 'Lanjut',
  skip: 'Lewati',
  name: { title: 'Mau dipanggil apa?', line: 'Boleh dilewati. Hanya disimpan di browser ini.' },
  look: { title: 'Tampilannya sudah pas?', line: 'Bisa diubah lagi kapan saja.' },
  remind: {
    title: 'Mau diingatkan?',
    line: 'Contohnya akan tampil seperti ini.',
    sample: (left) => ({ title: `Tenggat 20.40, ${left} lagi`, line: 'Laporan aliran pipa, Mekanika Fluida' }),
    before: 'Ingatkan sebelum tenggat',
    on: 'Nyalakan pengingat',
    later: 'Nanti saja',
  },
  ready: {
    title: (name) => (name ? `Semua siap, ${name}` : 'Semua siap'),
    nothing: 'Tidak ada tugas yang menunggu',
    open: (n) => `${n} tugas belum selesai`,
    nearest: (n, when) => `${n} tugas belum selesai, terdekat ${when}`,
    dashboard: 'Buka dashboard',
    optional: 'Opsional',
    connect: 'Hubungkan',
    connected: 'Terhubung',
  },
  manage: {
    title: 'Mata kuliahmu',
    line: 'Sulo memantau yang kamu centang.',
    save: 'Simpan',
    reload: 'Muat ulang daftar',
    reloading: 'Memuat ulang',
    reloaded: 'Daftarnya sudah yang terbaru',
    same: 'Tidak ada yang berubah',
    saved: { title: 'Tersimpan', line: 'Sulo memakai pilihanmu yang baru.' },
    back: 'Kembali ke Sulo',
    close: 'Tutup',
  },
  changed: { title: 'Akun SIKOLA berganti', line: 'Muat ulang supaya pilihanmu masuk ke akun yang benar.', reload: 'Muat ulang' },
  news: { title: 'Yang baru di Sulo', privacy: 'Kebijakan privasi Sulo berubah.', policy: 'Baca kebijakan privasi', ok: 'Mengerti' },
};

const courses = (n: number) => `${n} ${n === 1 ? 'course' : 'courses'}`;
const tasks = (n: number) => `${n} ${n === 1 ? 'task' : 'tasks'}`;

const en: Ext2SetupWords = {
  back: 'Back',
  intro: {
    title: 'Every deadline, one place',
    line: 'Sulo gathers your tasks, grades, and attendance from SIKOLA.',
    points: [
      { title: 'Tasks from all your courses', line: 'Sorted by the nearest deadline' },
      { title: 'Reminded before it’s late', line: 'You choose when' },
      { title: 'Your data stays in your browser', line: 'No server, ads, or tracking' },
    ],
    start: 'Start',
  },
  why: {
    title: 'Why is this safe?',
    points: [
      'You sign in on the official SIKOLA page. Sulo never sees your password.',
      'Your data stays in this browser, with no Sulo server.',
      'Sulo only changes something on SIKOLA when you ask it to.',
      'No ads or tracking, and you can delete everything at any time.',
    ],
    policy: 'Read the privacy policy',
    gotIt: 'Got it',
  },
  connect: {
    title: 'Connect to SIKOLA',
    line: 'You sign in on its official page. Sulo never sees your password.',
    steps: ['Click Open SIKOLA', 'Sign in on that tab as usual', 'Come back here and Sulo continues'],
    other: 'Sulo uses the account that is signed in to SIKOLA.',
    open: 'Open SIKOLA',
    again: 'Open SIKOLA again',
    checking: 'Checking SIKOLA',
    waiting: { title: 'Waiting for you to sign in to SIKOLA', line: 'This page continues once you are signed in' },
    connected: { title: 'Connected', line: 'Next, Sulo reads your data' },
  },
  reading: {
    title: 'Getting Sulo ready',
    line: 'Sulo is reading your data from SIKOLA.',
    parts: { tasks: 'Tasks', courses: 'Courses', attendance: 'Attendance' },
    now: 'Reading',
    later: 'Next',
    waits: 'Waiting',
    ready: 'Ready',
    unread: 'Not read yet',
    tasks,
    courses,
  },
  failed: {
    title: 'Couldn’t read your data yet',
    reasons: {
      offline: 'The connection may have dropped.',
      sikola: 'SIKOLA is hard to reach right now.',
      unreadable: 'SIKOLA can’t be read yet.',
      action: 'SIKOLA needs you to finish something there first.',
      stopped: 'Sulo is paused by its maintainer.',
      busy: 'The last reading has not finished yet.',
    },
    until: (when) => `You can try again ${when}.`,
    at: (clock) => `at ${clock}`,
    again: 'Try again',
  },
  rest: {
    title: 'Time for a short break',
    until: (clock) => `You can continue at ${clock}.`,
    over: 'You can continue now.',
    go: 'Continue',
    dayTitle: 'That’s enough for today',
    dayLine: 'You can continue tomorrow. Nothing is lost.',
  },
  courses: {
    title: 'Which courses to follow?',
    line: 'This semester’s courses are already chosen.',
    choose: 'Choose the ones you take this semester.',
    older: 'Earlier semesters',
    count: courses,
    go: (n) => `Continue with ${courses(n)}`,
    none: 'Choose at least one',
    search: 'Search courses',
    nothing: 'No course by that name.',
    empty: { title: 'No courses yet', line: 'Sulo tells you once SIKOLA has one.' },
  },
  next: 'Continue',
  skip: 'Skip',
  name: { title: 'What should Sulo call you?', line: 'You can skip this. It stays in this browser.' },
  look: { title: 'Does this look right?', line: 'You can change it at any time.' },
  remind: {
    title: 'Want reminders?',
    line: 'They will look like this.',
    sample: (left) => ({ title: `Due 20:40, ${left} left`, line: 'Pipe flow report, Fluid Mechanics' }),
    before: 'Remind me before a deadline',
    on: 'Turn on reminders',
    later: 'Not now',
  },
  ready: {
    title: (name) => (name ? `All set, ${name}` : 'All set'),
    nothing: 'Nothing is waiting for you',
    open: (n) => `${tasks(n)} to do`,
    nearest: (n, when) => `${tasks(n)} to do, next one due ${when}`,
    dashboard: 'Open dashboard',
    optional: 'Optional',
    connect: 'Connect',
    connected: 'Connected',
  },
  manage: {
    title: 'Your courses',
    line: 'Sulo follows the ones you tick.',
    save: 'Save',
    reload: 'Reload the list',
    reloading: 'Reloading',
    reloaded: 'The list is up to date',
    same: 'Nothing changed',
    saved: { title: 'Saved', line: 'Sulo now follows your new choice.' },
    back: 'Back to Sulo',
    close: 'Close',
  },
  changed: { title: 'The SIKOLA account changed', line: 'Reload so your choice goes to the right account.', reload: 'Reload' },
  news: { title: 'What’s new in Sulo', privacy: 'Sulo’s privacy policy changed.', policy: 'Read the privacy policy', ok: 'Got it' },
};

export const setupWords = (locale: Locale): Ext2SetupWords => (locale === 'en' ? en : id);
