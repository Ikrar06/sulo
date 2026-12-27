// Words of the extension's "Kuliah", 2.0.0 (view/course-page.ts); the same as on the phone
// (native/shared CourseTexts.kt) wherever both say it.

import type { AttendanceStatus } from '../presensi/types';
import type { MaterialKind } from '../view/course-page';
import type { Locale } from './index';

export interface Ext2CourseWords {
  /** "6 mata kuliah, 18 SKS". */
  count: (n: number, sks: number | null) => string;
  noCourses: string;
  semester: string;
  percentNote: string;
  percentOf: (percent: string) => string;
  others: (n: number) => string;
  othersHint: string;
  fresh: string;
  noneTitle: string;
  noneChoose: string;
  noneYet: string;
  choose: string;
  back: string;
  openOnSikola: string;
  more: string;
  rename: string;
  follow: string;
  unfollow: string;
  /** "Senin 13.00 sampai 14.40, Ruang 105". */
  meeting: (day: string, start: string, end: string | null, room: string | null) => string;
  lecturers: (names: readonly string[]) => string;

  materials: string;
  materialsCount: (n: number) => string;
  kind: Record<MaterialKind, string>;
  freshKind: (kind: string) => string;
  noMaterials: { title: string; text: string };
  materialsUnread: string;
  opensSikola: string;
  download: (name: string) => string;
  finding: string;
  /** Under the name for a moment: the browser has it from here. */
  downloading: string;
  downloadFailed: string;
  showMore: (n: number) => string;
  showLess: string;

  tasks: string;
  tasksOpen: (n: number) => string;
  noTasks: { title: string; text: string };
  late: string;
  noDue: string;
  moreTasks: (n: number) => string;

  grades: string;
  gradesCount: (n: number) => string;

  attendance: (percent: string | null) => string;
  attendanceCount: (n: number) => string;
  noAttendance: { title: string; text: string };
  status: Record<AttendanceStatus | 'notYet', string>;
  counted: Record<AttendanceStatus, (n: number) => string>;
  todayMeeting: string;
  openAttendance: string;
  openAttendanceHint: string;
  allMeetings: string;
  hideMeetings: string;
  today: string;
  meetingLine: (n: number, clock: string) => string;
  readAgo: (ago: string) => string;
  loading: string;

  settings: string;
  nickname: string;
  onSikola: (name: string) => string;
  color: string;
  colorAuto: string;
  colorNames: readonly string[];
  followThis: string;
  followHint: string;

  neosia: string;
  neosiaHint: string;
  neosiaChoose: string;
  neosiaNone: string;
}

const id: Ext2CourseWords = {
  count: (n, sks) => (sks === null ? `${n} mata kuliah` : `${n} mata kuliah, ${sks} SKS`),
  noCourses: 'Belum ada yang dipantau',
  semester: 'Semester ini',
  percentNote: 'Presensi, %',
  percentOf: (percent) => `Presensi ${percent}%`,
  others: (n) => `${n} mata kuliah lain tidak dipantau`,
  othersHint: 'Tugas dan kabarnya tidak muncul di Sulo.',
  fresh: 'Baru',
  noneTitle: 'Belum ada mata kuliah',
  noneChoose: 'Pilih yang ingin kamu pantau.',
  noneYet: 'Muncul setelah Sulo membacanya dari SIKOLA.',
  choose: 'Pilih mata kuliah',
  back: 'Semua mata kuliah',
  openOnSikola: 'Buka di SIKOLA',
  more: 'Lainnya',
  rename: 'Ganti nama panggilan',
  follow: 'Pantau mata kuliah ini',
  unfollow: 'Berhenti memantau',
  meeting: (day, start, end, room) => `${day} ${start}${end ? ` sampai ${end}` : ''}${room ? `, ${room}` : ''}`,
  lecturers: (names) => (names.length < 2 ? names.join('') : `${names.slice(0, -1).join(', ')} dan ${names.at(-1)}`),

  materials: 'Materi',
  materialsCount: (n) => `${n} materi`,
  kind: { pdf: 'PDF', slides: 'Presentasi', spreadsheet: 'Lembar kerja', document: 'Dokumen', picture: 'Gambar', other: 'File', folder: 'Folder', page: 'Halaman', link: 'Tautan', quiz: 'Kuis', activity: 'Aktivitas' },
  freshKind: (kind) => `Baru, ${kind === 'PDF' ? kind : kind.toLowerCase()}`,
  noMaterials: { title: 'Belum ada materi', text: 'Muncul setelah dosen mengunggahnya.' },
  materialsUnread: 'Muncul setelah Sulo membacanya dari SIKOLA.',
  opensSikola: 'dibuka di SIKOLA',
  download: (name) => `Unduh ${name}`,
  finding: 'Menyiapkan unduhan',
  downloading: 'Diunduh oleh browsermu',
  downloadFailed: 'Belum bisa diunduh, coba lagi',
  showMore: (n) => `${n} lainnya`,
  showLess: 'Lebih sedikit',

  tasks: 'Tugas',
  tasksOpen: (n) => (n === 0 ? 'Semua selesai' : `${n} belum selesai`),
  noTasks: { title: 'Belum ada tugas', text: 'Muncul setelah dosen membuatnya.' },
  late: 'Terlambat',
  noDue: 'Tanpa tenggat',
  moreTasks: (n) => `${n} tugas lainnya`,

  grades: 'Nilai tugas',
  gradesCount: (n) => `${n} dinilai`,

  attendance: (percent) => (percent === null ? 'Presensi' : `Presensi ${percent}%`),
  attendanceCount: (n) => `${n} pertemuan`,
  noAttendance: { title: 'Belum ada presensi', text: 'Muncul setelah dosen membuka presensi.' },
  status: { present: 'Hadir', late: 'Terlambat', excused: 'Izin', absent: 'Tidak hadir', unknown: 'Lainnya', notYet: 'Belum tercatat' },
  counted: { present: (n) => `${n} hadir`, late: (n) => `${n} terlambat`, excused: (n) => `${n} izin`, absent: (n) => `${n} tidak hadir`, unknown: (n) => `${n} lainnya` },
  todayMeeting: 'Pertemuan hari ini',
  openAttendance: 'Buka presensi',
  openAttendanceHint: 'Halaman presensi di SIKOLA',
  allMeetings: 'Semua pertemuan',
  hideMeetings: 'Tutup daftar',
  today: 'Hari ini',
  meetingLine: (n, clock) => `Pertemuan ${n}, ${clock}`,
  readAgo: (ago) => `Diperbarui ${ago}`,
  loading: 'Memuat presensi',

  settings: 'Atur mata kuliah',
  nickname: 'Nama panggilan',
  onSikola: (name) => `Di SIKOLA: ${name}`,
  color: 'Warna',
  colorAuto: 'Otomatis',
  colorNames: ['Merah', 'Oranye', 'Kuning', 'Hijau', 'Toska', 'Biru', 'Ungu', 'Merah muda'],
  followThis: 'Pantau mata kuliah ini',
  followHint: 'Tugas, kabar, dan presensinya ikut tampil',

  neosia: 'Jadwal dari NEOSIA',
  neosiaHint: 'Belum terhubung ke SIKOLA. Pilih mata kuliah yang sama.',
  neosiaChoose: 'Pilih mata kuliah',
  neosiaNone: 'Tidak dihubungkan',
};

const s = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;

const en: Ext2CourseWords = {
  count: (n, sks) => (sks === null ? s(n, 'course') : `${s(n, 'course')}, ${s(sks, 'credit')}`),
  noCourses: 'No courses followed yet',
  semester: 'This semester',
  percentNote: 'Attendance, %',
  percentOf: (percent) => `Attendance ${percent}%`,
  others: (n) => `${s(n, 'other course')} not followed`,
  othersHint: 'Their tasks and updates don’t show up in Sulo.',
  fresh: 'New',
  noneTitle: 'No courses yet',
  noneChoose: 'Choose the ones you want to follow.',
  noneYet: 'They show up once Sulo has read them from SIKOLA.',
  choose: 'Choose courses',
  back: 'All courses',
  openOnSikola: 'Open on SIKOLA',
  more: 'More',
  rename: 'Change nickname',
  follow: 'Follow this course',
  unfollow: 'Stop following',
  meeting: (day, start, end, room) => `${day} ${start}${end ? ` to ${end}` : ''}${room ? `, ${room}` : ''}`,
  lecturers: (names) => (names.length < 2 ? names.join('') : `${names.slice(0, -1).join(', ')} and ${names.at(-1)}`),

  materials: 'Materials',
  materialsCount: (n) => s(n, 'item'),
  kind: { pdf: 'PDF', slides: 'Slides', spreadsheet: 'Spreadsheet', document: 'Document', picture: 'Picture', other: 'File', folder: 'Folder', page: 'Page', link: 'Link', quiz: 'Quiz', activity: 'Activity' },
  freshKind: (kind) => `New, ${kind === 'PDF' ? kind : kind.toLowerCase()}`,
  noMaterials: { title: 'No materials yet', text: 'They show up once your lecturer uploads them.' },
  materialsUnread: 'They show up once Sulo has read them from SIKOLA.',
  opensSikola: 'opens on SIKOLA',
  download: (name) => `Download ${name}`,
  finding: 'Preparing the download',
  downloading: 'Downloading in your browser',
  downloadFailed: 'Not downloaded, try again',
  showMore: (n) => `${n} more`,
  showLess: 'Show fewer',

  tasks: 'Tasks',
  tasksOpen: (n) => (n === 0 ? 'All done' : `${n} to do`),
  noTasks: { title: 'No tasks yet', text: 'They show up once your lecturer creates them.' },
  late: 'Overdue',
  noDue: 'No deadline',
  moreTasks: (n) => `${n} more ${n === 1 ? 'task' : 'tasks'}`,

  grades: 'Task grades',
  gradesCount: (n) => `${n} graded`,

  attendance: (percent) => (percent === null ? 'Attendance' : `Attendance ${percent}%`),
  attendanceCount: (n) => s(n, 'meeting'),
  noAttendance: { title: 'No attendance yet', text: 'It shows up once your lecturer opens attendance.' },
  status: { present: 'Present', late: 'Late', excused: 'Excused', absent: 'Absent', unknown: 'Other', notYet: 'Not recorded yet' },
  counted: { present: (n) => `${n} present`, late: (n) => `${n} late`, excused: (n) => `${n} excused`, absent: (n) => `${n} absent`, unknown: (n) => `${n} other` },
  todayMeeting: 'Today’s meeting',
  openAttendance: 'Open attendance',
  openAttendanceHint: 'The attendance page on SIKOLA',
  allMeetings: 'All meetings',
  hideMeetings: 'Hide the list',
  today: 'Today',
  meetingLine: (n, clock) => `Meeting ${n}, ${clock}`,
  readAgo: (ago) => `Updated ${ago}`,
  loading: 'Loading attendance',

  settings: 'Course settings',
  nickname: 'Nickname',
  onSikola: (name) => `On SIKOLA: ${name}`,
  color: 'Color',
  colorAuto: 'Automatic',
  colorNames: ['Red', 'Orange', 'Yellow', 'Green', 'Teal', 'Blue', 'Purple', 'Pink'],
  followThis: 'Follow this course',
  followHint: 'Its tasks, updates and attendance show up too',

  neosia: 'Schedule from NEOSIA',
  neosiaHint: 'Not linked to SIKOLA yet. Choose the matching course.',
  neosiaChoose: 'Choose a course',
  neosiaNone: 'Not linked',
};

const WORDS: Record<Locale, Ext2CourseWords> = { id, en };

export const courseWords = (locale: Locale): Ext2CourseWords => WORDS[locale];
