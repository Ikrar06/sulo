// Words of the extension's popup, 2.0.0 (view/popup-page.ts). What it shares with the dashboard stays
// there: the class that is going on (ext2-today.ts), what is wrong (ext2-trouble.ts), news (ext2-news.ts).

import type { CopyScope } from '../format/copy-list';
import type { PopupGroupKey } from '../view/popup-page';
import type { Locale } from './index';

export interface Ext2PopupWords {
  updating: string;
  refresh: string;
  more: string;
  menu: { copy: Record<CopyScope, string>; reminders: string; courses: string; settings: string };
  copied: Record<CopyScope, string>;

  attendance: string;
  weekend: string;
  noClass: string;
  nextClass: (when: string) => string;
  /** "Besok mulai 10.20". */
  starts: (day: string, clock: string) => string;
  today: string;

  groups: Record<PopupGroupKey, string>;
  openTask: (name: string) => string;
  /** Beside a course's name. */
  marker: { new: string; due_changed: string };
  rowMenu: (name: string) => string;
  addToCalendar: (name: string) => string;
  marked: string;
  undo: string;

  clear: { title: string; text: string };
  never: { title: string; text: string };
  signIn: string;
  account: { title: string; text: string; use: string; note: string; later: string; laterTitle: string; laterText: string };
  setup: { title: string; text: string; button: string };

  newCourses: (n: number) => string;
  newCoursesLine: string;
  choose: string;
  gone: (n: number) => string;
  unfollowed: (n: number) => string;

  dates: (what: string) => string;
  news: (n: number) => string;
  newsTitle: string;
  allNews: string;
  back: string;
  dashboard: string;
  /** The stored data could not be read. */
  unreadable: string;
}

const id: Ext2PopupWords = {
  updating: 'Sedang memperbarui',
  refresh: 'Perbarui',
  more: 'Menu lainnya',
  menu: { copy: { week: 'Salin tugas pekan ini', all: 'Salin semua tugas' }, reminders: 'Pengingat', courses: 'Atur mata kuliah', settings: 'Pengaturan' },
  copied: { week: 'Tugas pekan ini disalin', all: 'Semua tugas disalin' },

  attendance: 'Buka presensi',
  weekend: 'Akhir pekan',
  noClass: 'Tidak ada kelas',
  nextClass: (when) => `Kelas berikutnya ${when}`,
  starts: (day, clock) => `${day} mulai ${clock}`,
  today: 'Hari ini',

  groups: { overdue: 'Terlambat', today: 'Hari ini', tomorrow: 'Besok', week: 'Pekan ini', nextWeek: 'Pekan depan', later: 'Nanti', undated: 'Tanpa tenggat' },
  openTask: (name) => `Lihat ${name}`,
  marker: { new: 'Baru', due_changed: 'Tenggat berubah' },
  rowMenu: (name) => `Pilihan untuk ${name}`,
  addToCalendar: (name) => `Tambahkan ${name} ke Google Kalender`,
  marked: 'Ditandai selesai',
  undo: 'Urungkan',

  clear: { title: 'Semua beres', text: 'Tidak ada tugas yang menunggu.' },
  never: { title: 'Belum ada tugas', text: 'Tugas baru dari SIKOLA muncul di sini.' },
  signIn: 'Masuk ke SIKOLA',
  account: {
    title: 'Akun SIKOLA berganti',
    text: 'Tugas akun sebelumnya disembunyikan sampai kamu memilih.',
    use: 'Pakai akun ini',
    note: 'Data akun sebelumnya di Sulo akan dihapus. Data di SIKOLA tidak tersentuh.',
    later: 'Nanti saja',
    laterTitle: 'Menunggu akun sebelumnya',
    laterText: 'Masuk ke SIKOLA dengan akun itu, lalu klik Perbarui.',
  },
  setup: { title: 'Sedikit lagi siap', text: 'Hubungkan SIKOLA dan pilih mata kuliahmu dulu.', button: 'Lanjutkan pengaturan' },

  newCourses: (n) => `${n} mata kuliah baru`,
  newCoursesLine: 'Pilih yang mau dipantau',
  choose: 'Atur',
  gone: (n) => `${n} tugas sudah hilang dari SIKOLA, mungkin sudah kamu kumpulkan.`,
  unfollowed: (n) => `${n} tugas dari mata kuliah yang tidak dipantau`,

  dates: (what) => `${what}. Buka Kalender`,
  news: (n) => (n === 0 ? 'Kabar' : `${n} kabar baru`),
  newsTitle: 'Kabar',
  allNews: 'Semua kabar',
  back: 'Kembali',
  dashboard: 'Buka dashboard',
  unreadable: 'Datamu belum bisa dibaca.',
};

const en: Ext2PopupWords = {
  updating: 'Updating',
  refresh: 'Refresh',
  more: 'More',
  menu: { copy: { week: 'Copy this week’s tasks', all: 'Copy all tasks' }, reminders: 'Reminders', courses: 'Choose courses', settings: 'Settings' },
  copied: { week: 'This week’s tasks copied', all: 'All tasks copied' },

  attendance: 'Attendance',
  weekend: 'Weekend',
  noClass: 'No classes',
  nextClass: (when) => `Next class ${when}`,
  starts: (day, clock) => `${day} from ${clock}`,
  today: 'Today',

  groups: { overdue: 'Overdue', today: 'Today', tomorrow: 'Tomorrow', week: 'This week', nextWeek: 'Next week', later: 'Later', undated: 'No deadline' },
  openTask: (name) => `View ${name}`,
  marker: { new: 'New', due_changed: 'Deadline changed' },
  rowMenu: (name) => `Options for ${name}`,
  addToCalendar: (name) => `Add ${name} to Google Calendar`,
  marked: 'Marked as done',
  undo: 'Undo',

  clear: { title: 'All done', text: 'Nothing is waiting for you.' },
  never: { title: 'No tasks yet', text: 'New tasks from SIKOLA show up here.' },
  signIn: 'Sign in to SIKOLA',
  account: {
    title: 'A different SIKOLA account',
    text: 'The previous account’s tasks are hidden until you choose.',
    use: 'Use this account',
    note: 'The previous account’s data in Sulo will be deleted. Your data on SIKOLA is not affected.',
    later: 'Not now, I’ll use the previous account',
    laterTitle: 'Waiting for the previous account',
    laterText: 'Sign in to SIKOLA with that account, then click Refresh.',
  },
  setup: { title: 'Almost ready', text: 'Connect SIKOLA and choose your courses first.', button: 'Continue setup' },

  newCourses: (n) => (n === 1 ? '1 new course' : `${n} new courses`),
  newCoursesLine: 'Choose the ones to follow',
  choose: 'Choose',
  gone: (n) => (n === 1 ? '1 task is gone from SIKOLA. You may have handed it in.' : `${n} tasks are gone from SIKOLA. You may have handed them in.`),
  unfollowed: (n) => (n === 1 ? '1 task from a course you do not follow' : `${n} tasks from courses you do not follow`),

  dates: (what) => `${what}. Open Calendar`,
  news: (n) => (n === 0 ? 'Updates' : n === 1 ? '1 new update' : `${n} new updates`),
  newsTitle: 'Updates',
  allNews: 'All updates',
  back: 'Back',
  dashboard: 'Open dashboard',
  unreadable: 'Your data could not be read.',
};

const WORDS: Record<Locale, Ext2PopupWords> = { id, en };
export const popupWords = (locale: Locale): Ext2PopupWords => WORDS[locale];
