// Words of the extension's "Kalender", 2.0.0 (view/calendar-page.ts); the same as on the phone
// (native/shared CalendarTexts.kt) wherever both say it.

import type { FeedId } from '../calendar/ics';
import type { CalendarKind } from '../view/calendar-page';
import type { Locale } from './index';

export interface Ext2CalendarWords {
  view: string;
  views: { week: string; month: string; list: string };
  add: string;
  today: string;
  todayAria: string;
  previous: { week: string; month: string };
  next: { week: string; month: string };
  kindsLabel: string;
  kinds: Record<CalendarKind, string>;

  week: (n: number, total: number) => string;
  starts: (date: string) => string;
  excluded: string;
  breakTime: string;
  outside: string;
  expired: string;
  unknownWeek: string;

  range: (from: string, to: string) => string;
  until: (date: string) => string;
  about: (range: string) => string;
  daysLeft: (n: number) => string;
  holiday: string;
  jointLeave: string;
  check: string;
  details: string;

  classes: (n: number) => string;
  moreTasks: (n: number) => string;
  dues: (n: number) => string;
  due: string;
  dueAt: (clock: string) => string;
  dueOf: (course: string | null) => string;
  classIn: (room: string | null) => string;
  onHoliday: string;
  unlinkedShort: string;
  now: string;

  upNext: string;
  nothing: string;
  noDue: string;
  noClassNoDue: string;
  listEmpty: string;
  listEmptyHint: string;

  source: (date: string) => string;
  noClassWeek: string;
  openKrs: string;
  time: (start: string, end: string) => string;
  lecturers: string;
  openCourse: string;
  openCourseHint: string;
  addClassHint: string;
  addClassUnavailable: string;
  unlinked: string;
  which: string;
  tasksAndFiles: (tasks: number, files: number) => string;
  notOnSikola: string;
  notOnSikolaHint: string;

  install: string;
  installHint: string;
  feeds: Record<FeedId, { name: string; hint: string }>;
  installOne: string;
  google: string;
  outlook: string;
  other: string;
  copy: string;
  copied: string;
  myClasses: string;
  myClassesHint: string;
  download: string;
  howTo: string;
  steps: readonly string[];
  official: (sk: string, revision: number) => string;
  officialAction: string;
  reminders: string;
  loading: string;
}

const id: Ext2CalendarWords = {
  view: 'Tampilan kalender',
  views: { week: 'Pekan', month: 'Bulan', list: 'Daftar' },
  add: 'Tambah ke kalender',
  today: 'Hari ini',
  todayAria: 'Hari ini di kalender',
  previous: { week: 'Pekan sebelumnya', month: 'Bulan sebelumnya' },
  next: { week: 'Pekan berikutnya', month: 'Bulan berikutnya' },
  kindsLabel: 'Yang ditampilkan',
  kinds: { kuliah: 'Kuliah', tugas: 'Tugas', ujian: 'Ujian', akademik: 'Akademik', libur: 'Libur' },

  week: (n, total) => `Pekan ke-${n} dari ${total}`,
  starts: (date) => `Kuliah mulai ${date}`,
  excluded: 'Pekan tanpa kuliah',
  breakTime: 'Libur semester',
  outside: 'Di luar masa kuliah',
  expired: 'Kalender akademik yang baru belum ada',
  unknownWeek: 'Pekan kuliahnya belum diumumkan',

  range: (from, to) => `${from} sampai ${to}`,
  until: (date) => `Sampai ${date}`,
  about: (range) => `Perkiraan ${range}`,
  daysLeft: (n) => (n === 1 ? 'besok' : `${n} hari lagi`),
  holiday: 'Libur nasional',
  jointLeave: 'Cuti bersama',
  check: 'cek dokumen resminya',
  details: 'Rincian',

  classes: (n) => `${n} kelas`,
  moreTasks: (n) => `${n} tugas lainnya`,
  dues: (n) => `${n} tenggat`,
  due: 'Tenggat',
  dueAt: (clock) => `Tenggat ${clock}`,
  dueOf: (course) => (course === null ? 'Tenggat, tugas sendiri' : `Tenggat, ${course}`),
  classIn: (room) => (room ? `Kelas, ${room}` : 'Kelas'),
  onHoliday: 'bertepatan dengan hari libur',
  unlinkedShort: 'belum terhubung',
  now: 'Sekarang',

  upNext: 'Berikutnya',
  nothing: 'Tidak ada jadwal',
  noDue: 'Tanpa tenggat.',
  noClassNoDue: 'Tanpa kelas dan tenggat.',
  listEmpty: 'Belum ada acara',
  listEmptyHint: 'Coba bulan lain, atau tampilkan jenis lainnya.',

  source: (date) => `Jadwal dari NEOSIA, data ${date}`,
  noClassWeek: 'Tidak ada kuliah pekan ini',
  openKrs: 'Buka KRS',
  time: (start, end) => `${start} sampai ${end}`,
  lecturers: 'Dosen',
  openCourse: 'Buka mata kuliah',
  openCourseHint: 'Materi, tugas, dan presensi',
  addClassHint: 'Berulang sampai akhir semester',
  addClassUnavailable: 'Pekan kuliah semester ini belum ada di kalender akademik.',
  unlinked: 'Belum terhubung ke SIKOLA',
  which: 'Yang mana mata kuliahnya di SIKOLA?',
  tasksAndFiles: (tasks, files) => [tasks > 0 && `${tasks} tugas`, files > 0 && `${files} file`].filter(Boolean).join(', ') || 'Belum ada tugas',
  notOnSikola: 'Tidak ada di SIKOLA',
  notOnSikolaHint: 'Sulo tidak akan bertanya lagi',

  install: 'Pasang di kalendermu',
  installHint: 'Ikut berubah kalau kampus merevisinya.',
  feeds: {
    'inti-s1': { name: 'Perkuliahan S1', hint: 'KRS, UTS, UAS, libur, nilai' },
    wisuda: { name: 'Wisuda', hint: 'Sembilan periode wisuda' },
    'libur-nasional': { name: 'Libur nasional', hint: 'Termasuk cuti bersama' },
  },
  installOne: 'Pasang',
  google: 'Google Kalender',
  outlook: 'Outlook',
  other: 'Apple dan lainnya',
  copy: 'Salin alamat',
  copied: 'Alamatnya disalin. Tempel di aplikasi kalendermu.',
  myClasses: 'Jadwal kuliahmu',
  myClassesHint: 'Unduh lagi kalau jadwalmu berubah.',
  download: 'Unduh jadwal',
  howTo: 'Cara memasukkannya ke Google Kalender',
  steps: ['Buka Google Kalender di komputer, lalu Setelan.', 'Pilih Impor & ekspor.', 'Pilih file dari Sulo, lalu Impor.'],
  official: (sk, revision) => `${sk}, revisi ${revision}. Untuk urusan penting,`,
  officialAction: 'cek dokumen resminya',
  reminders: 'Atur pengingat kalender',
  loading: 'Memuat kalender',
};

const en: Ext2CalendarWords = {
  view: 'Calendar view',
  views: { week: 'Week', month: 'Month', list: 'List' },
  add: 'Add to calendar',
  today: 'Today',
  todayAria: 'Today in the calendar',
  previous: { week: 'Previous week', month: 'Previous month' },
  next: { week: 'Next week', month: 'Next month' },
  kindsLabel: 'What is shown',
  kinds: { kuliah: 'Classes', tugas: 'Tasks', ujian: 'Exams', akademik: 'Academic', libur: 'Holidays' },

  week: (n, total) => `Week ${n} of ${total}`,
  starts: (date) => `Classes begin ${date}`,
  excluded: 'A week without classes',
  breakTime: 'Semester break',
  outside: 'Outside the teaching weeks',
  expired: 'There is no new academic calendar yet',
  unknownWeek: 'The teaching weeks are not announced yet',

  range: (from, to) => `${from} to ${to}`,
  until: (date) => `Until ${date}`,
  about: (range) => `Around ${range}`,
  daysLeft: (n) => (n === 1 ? 'tomorrow' : `in ${n} days`),
  holiday: 'National holiday',
  jointLeave: 'Joint leave',
  check: 'check the official document',
  details: 'Details',

  classes: (n) => (n === 1 ? '1 class' : `${n} classes`),
  moreTasks: (n) => (n === 1 ? '1 more task' : `${n} more tasks`),
  dues: (n) => (n === 1 ? '1 deadline' : `${n} deadlines`),
  due: 'Due',
  dueAt: (clock) => `Due ${clock}`,
  dueOf: (course) => (course === null ? 'Due, your own task' : `Due, ${course}`),
  classIn: (room) => (room ? `Class, ${room}` : 'Class'),
  onHoliday: 'on a holiday',
  unlinkedShort: 'not linked',
  now: 'Now',

  upNext: 'Up next',
  nothing: 'Nothing scheduled',
  noDue: 'No deadlines.',
  noClassNoDue: 'No classes or deadlines.',
  listEmpty: 'Nothing yet',
  listEmptyHint: 'Try another month, or show more kinds.',

  source: (date) => `Schedule from NEOSIA, as of ${date}`,
  noClassWeek: 'No classes this week',
  openKrs: 'Open KRS',
  time: (start, end) => `${start} to ${end}`,
  lecturers: 'Lecturers',
  openCourse: 'Open the course',
  openCourseHint: 'Materials, tasks and attendance',
  addClassHint: 'Repeats until the end of the semester',
  addClassUnavailable: 'This semester’s teaching weeks are not in the academic calendar yet.',
  unlinked: 'Not linked to SIKOLA',
  which: 'Which course is it on SIKOLA?',
  tasksAndFiles: (tasks, files) => [tasks > 0 && (tasks === 1 ? '1 task' : `${tasks} tasks`), files > 0 && (files === 1 ? '1 file' : `${files} files`)].filter(Boolean).join(', ') || 'No tasks yet',
  notOnSikola: 'Not on SIKOLA',
  notOnSikolaHint: 'Sulo will not ask again',

  install: 'Put it in your calendar',
  installHint: 'It changes along when the campus revises it.',
  feeds: {
    'inti-s1': { name: 'Undergraduate dates', hint: 'KRS, exams, breaks, grades' },
    wisuda: { name: 'Graduation', hint: 'Nine graduation periods' },
    'libur-nasional': { name: 'National holidays', hint: 'Joint leave included' },
  },
  installOne: 'Add',
  google: 'Google Calendar',
  outlook: 'Outlook',
  other: 'Apple and others',
  copy: 'Copy the address',
  copied: 'Address copied. Paste it in your calendar app.',
  myClasses: 'Your classes',
  myClassesHint: 'Download it again when your schedule changes.',
  download: 'Download the schedule',
  howTo: 'How to get it into Google Calendar',
  steps: ['Open Google Calendar on your computer, then Settings.', 'Choose Import & export.', 'Choose the file from Sulo, then Import.'],
  official: (sk, revision) => `${sk}, revision ${revision}. For anything important,`,
  officialAction: 'check the official document',
  reminders: 'Set calendar reminders',
  loading: 'Loading the calendar',
};

const WORDS: Record<Locale, Ext2CalendarWords> = { id, en };

export function calendarWords(locale: Locale): Ext2CalendarWords {
  return WORDS[locale];
}
