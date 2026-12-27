// Words of the extension's "Tugas", 2.0.0 (view/task-list.ts, view/task-reminder.ts). What did not
// change is still read from dashboard/{id,en}.ts.

import type { ListFilter, ListGroupKey } from '../view/task-list';
import type { SnoozeOption } from '../view/task-reminder';
import type { Locale } from './index';

export interface Ext2TaskWords {
  search: string;
  filters: Record<ListFilter, string>;
  filterLabel: string;
  allCourses: string;
  groups: Record<ListGroupKey, string>;
  tomorrow: string;
  yesterday: string;
  noTasks: string;
  empty: Record<'none_yet' | 'all_clear' | 'no_match', { title: string; text: string }>;
  nothingHere: Record<ListFilter, string>;
  nothingInCourse: string;
  clearSearch: string;
  back: string;
  figures: { left: string; late: string; due: string; handedIn: string; status: string };
  noDue: string;
  /** "Hari ini, 20.40". */
  moment: (day: string, clock: string) => string;
  today: string;
  /** "Rabu, 18 November pukul 16.00". */
  fullDue: (date: string, clock: string) => string;
  status: Record<'draft' | 'handedIn' | 'graded' | 'marked' | 'submitted' | 'past' | 'unfollowed' | 'notHandedIn' | 'open', string>;
  handInOnSikola: string;
  /** The files, by where they stand. */
  filesDraft: string;
  filesHandedIn: string;
  openOnSikola: string;
  /** Handed in, and SIKOLA still lets it be changed. */
  changeOnSikola: string;
  addToCalendar: string;
  google: string;
  googleHint: string;
  laptop: string;
  laptopHint: string;
  more: string;
  sikolaHint: string;
  editTask: string;
  editHint: string;
  reminder: string;
  beforeDue: (span: string) => string;
  snoozed: string;
  noReminder: string;
  noReminderHint: string;
  remindersOff: string;
  remindersOffHint: string;
  change: string;
  snoozeTitle: string;
  snoozeQuestion: (moment: string) => string;
  onSikola: string;
  /** What the lecturer wrote. */
  brief: string;
  briefNone: string;
  briefMissed: string;
  briefMore: string;
  briefLess: string;
  briefPictures: string;
  briefFiles: string;
  comment: string;
  commentHint: string;
  snooze: Record<SnoozeOption['kind'], string>;
  snoozeCancel: string;
  personalDue: string;
  personalNone: string;
  personalNoneHint: string;
  personalHint: string;
  personalHelp: string;
  personalClear: string;
  set: string;
  steps: string;
  stepsCount: (done: number, all: number) => string;
  addStep: string;
  stepExample: string;
  removeStep: string;
  note: string;
  noteExample: string;
  grade: string;
  gradeKnown: string;
  gradeUnknown: string;
  gradeShow: string;
  gradeHide: string;
  gradeCheck: string;
  gradesShow: string;
  gradesHide: string;
  courseGrades: string;
  doneQuestion: string;
  doneQuestionOwn: string;
  doneAlready: string;
  markDone: string;
  markUndone: string;
  addTask: string;
  title: string;
  titleExample: string;
  course: string;
  noCourse: string;
  due: string;
  clock: string;
  dueHint: string;
  removeTask: string;
  removeQuestion: string;
  removeHint: string;
  remove: string;
  added: string;
  removed: string;
}

const id: Ext2TaskWords = {
  search: 'Cari tugas',
  filters: { open: 'Belum selesai', finished: 'Selesai', all: 'Semua' },
  filterLabel: 'Tampilkan',
  allCourses: 'Semua kuliah',
  groups: {
    overdue: 'Terlambat',
    today: 'Hari ini',
    week: 'Pekan ini',
    nextWeek: 'Pekan depan',
    later: 'Nanti',
    undated: 'Tanpa tenggat',
    graded: 'Sudah dinilai',
    handedIn: 'Terkumpul',
    marked: 'Ditandai selesai',
    submitted: 'Mungkin sudah dikumpulkan',
    past: 'Sudah lama lewat',
    unfollowed: 'Mata kuliah tidak dipantau',
  },
  tomorrow: 'Besok',
  yesterday: 'Kemarin',
  noTasks: 'Belum ada tugas semester ini',
  empty: {
    none_yet: { title: 'Belum ada tugas', text: 'Tugas dari SIKOLA otomatis muncul di sini.' },
    all_clear: { title: 'Semua beres', text: 'Tidak ada tugas yang menunggu.' },
    no_match: { title: 'Tidak ada yang cocok', text: 'Coba kata yang lebih pendek.' },
  },
  nothingHere: { open: 'Tidak ada tugas yang menunggu.', finished: 'Belum ada tugas yang selesai.', all: 'Belum ada tugas di sini.' },
  nothingInCourse: 'Tidak ada tugas di mata kuliah ini.',
  clearSearch: 'Hapus pencarian',
  back: 'Semua tugas',
  figures: { left: 'Sisa waktu', late: 'Terlambat', due: 'Tenggat', handedIn: 'Terkumpul', status: 'Status' },
  noDue: 'Belum ada',
  moment: (day, clock) => `${day}, ${clock}`,
  today: 'Hari ini',
  fullDue: (date, clock) => `${date} pukul ${clock}`,
  status: { draft: 'Masih draf', handedIn: 'Terkumpul', graded: 'Sudah dinilai', marked: 'Selesai', submitted: 'Mungkin terkumpul', past: 'Sudah lama lewat', unfollowed: 'Tidak dipantau', notHandedIn: 'Belum terkumpul', open: 'Belum selesai' },
  handInOnSikola: 'Kumpulkan di SIKOLA',
  filesDraft: 'Masih draf di SIKOLA',
  filesHandedIn: 'File yang kamu kumpulkan',
  openOnSikola: 'Buka di SIKOLA',
  changeOnSikola: 'Ubah di SIKOLA',
  addToCalendar: 'Tambah ke kalender',
  google: 'Google Kalender',
  googleHint: 'Dibuka di tab baru',
  laptop: 'Kalender di komputer',
  laptopHint: 'File .ics untuk Apple atau Outlook',
  more: 'Pilihan lainnya',
  sikolaHint: 'Halaman tugas aslinya',
  editTask: 'Ubah tugas',
  editHint: 'Judul, mata kuliah, dan tenggatnya',
  reminder: 'Pengingat',
  beforeDue: (span) => `${span} sebelum tenggat`,
  snoozed: 'Pengingat ditunda',
  noReminder: 'Tidak ada pengingat lagi',
  noReminderHint: 'Tenggatnya sudah dekat',
  remindersOff: 'Pengingat sedang mati',
  remindersOffHint: 'Nyalakan lagi di halaman Kamu',
  change: 'Ubah',
  snoozeTitle: 'Tunda pengingat',
  snoozeQuestion: (moment) => `Tenggatnya ${/^(Hari ini|Besok)/.test(moment) ? moment.charAt(0).toLowerCase() + moment.slice(1) : moment}. Ingatkan lagi kapan?`,
  onSikola: 'Tugas ini diisi langsung di SIKOLA.',
  brief: 'Petunjuk dosen',
  briefNone: 'Dosen tidak menulis petunjuk untuk tugas ini.',
  briefMissed: 'Petunjuknya belum bisa dibaca. Coba lihat di SIKOLA.',
  briefMore: 'Selengkapnya',
  briefLess: 'Ringkas lagi',
  briefPictures: 'Lihat gambarnya di SIKOLA',
  briefFiles: 'File dari dosen',
  comment: 'Komentar dosen',
  commentHint: 'Dibaca di halaman SIKOLA',
  snooze: { hour: '1 jam lagi', hours3: '3 jam lagi', morning: 'Besok pagi' },
  snoozeCancel: 'Kembalikan pengingat biasa',
  personalDue: 'Tenggat pribadi',
  personalNone: 'Pasang tenggat sendiri',
  personalNoneHint: 'Dosen belum memberi tenggat',
  personalHint: 'Kamu yang memasangnya',
  personalHelp: 'Untuk pengingatmu. Hanya tersimpan di browser ini.',
  personalClear: 'Hapus tenggat pribadi',
  set: 'Pasang',
  steps: 'Langkahku',
  stepsCount: (done, all) => `${done} dari ${all}`,
  addStep: 'Tambah langkah',
  stepExample: 'Misalnya: kumpulkan data',
  removeStep: 'Hapus langkah',
  note: 'Catatan',
  noteExample: 'Catatan untuk dirimu sendiri',
  grade: 'Nilaimu',
  gradeKnown: 'Sudah keluar, tersembunyi',
  gradeUnknown: 'Dibaca dari SIKOLA kalau kamu minta',
  gradeShow: 'Lihat nilai',
  gradeHide: 'Sembunyikan',
  gradeCheck: 'Cek nilai',
  gradesShow: 'Tampilkan nilai',
  gradesHide: 'Sembunyikan nilai',
  courseGrades: 'Cek nilai kuliah ini',
  doneQuestion: 'Sudah selesai di luar SIKOLA?',
  doneQuestionOwn: 'Sudah selesai?',
  doneAlready: 'Kamu menandainya selesai.',
  markDone: 'Tandai selesai',
  markUndone: 'Batalkan tanda selesai',
  addTask: 'Tambah tugas',
  title: 'Judul',
  titleExample: 'Misalnya: Presentasi kelompok',
  course: 'Mata kuliah',
  noCourse: 'Tanpa mata kuliah',
  due: 'Tenggat',
  clock: 'Jam',
  dueHint: 'Tenggatnya boleh kosong. Hanya tersimpan di browser ini.',
  removeTask: 'Hapus tugas',
  removeQuestion: 'Hapus tugas ini?',
  removeHint: 'Langkah dan catatannya ikut terhapus.',
  remove: 'Hapus',
  added: 'Tugas ditambahkan',
  removed: 'Tugas dihapus',
};

const en: Ext2TaskWords = {
  search: 'Search tasks',
  filters: { open: 'To do', finished: 'Finished', all: 'All' },
  filterLabel: 'Show',
  allCourses: 'All courses',
  groups: {
    overdue: 'Overdue',
    today: 'Today',
    week: 'This week',
    nextWeek: 'Next week',
    later: 'Later',
    undated: 'No deadline',
    graded: 'Graded',
    handedIn: 'Handed in',
    marked: 'Marked done',
    submitted: 'Probably handed in',
    past: 'Long past due',
    unfollowed: 'Course not followed',
  },
  tomorrow: 'Tomorrow',
  yesterday: 'Yesterday',
  noTasks: 'No tasks this semester yet',
  empty: {
    none_yet: { title: 'No tasks yet', text: 'Tasks from SIKOLA show up here automatically.' },
    all_clear: { title: 'All done', text: 'Nothing is waiting for you.' },
    no_match: { title: 'Nothing matches', text: 'Try a shorter word.' },
  },
  nothingHere: { open: 'Nothing is waiting for you.', finished: 'No finished tasks yet.', all: 'No tasks here yet.' },
  nothingInCourse: 'No tasks in this course.',
  clearSearch: 'Clear search',
  back: 'All tasks',
  figures: { left: 'Time left', late: 'Overdue', due: 'Due', handedIn: 'Handed in', status: 'Status' },
  noDue: 'Not set',
  moment: (day, clock) => `${day}, ${clock}`,
  today: 'Today',
  fullDue: (date, clock) => `${date} at ${clock}`,
  status: { draft: 'Still a draft', handedIn: 'Handed in', graded: 'Graded', marked: 'Done', submitted: 'Probably handed in', past: 'Long past due', unfollowed: 'Not followed', notHandedIn: 'Not handed in', open: 'To do' },
  handInOnSikola: 'Hand in on SIKOLA',
  filesDraft: 'Still a draft on SIKOLA',
  filesHandedIn: 'The files you handed in',
  openOnSikola: 'Open on SIKOLA',
  changeOnSikola: 'Change on SIKOLA',
  addToCalendar: 'Add to calendar',
  google: 'Google Calendar',
  googleHint: 'Opens in a new tab',
  laptop: 'Calendar on this computer',
  laptopHint: '.ics file for Apple or Outlook',
  more: 'More options',
  sikolaHint: 'The original task page',
  editTask: 'Edit task',
  editHint: 'Its title, course and deadline',
  reminder: 'Reminder',
  beforeDue: (span) => `${span} before the deadline`,
  snoozed: 'Reminder snoozed',
  noReminder: 'No reminders left',
  noReminderHint: 'The deadline is close',
  remindersOff: 'Reminders are off',
  remindersOffHint: 'Turn them back on under You',
  change: 'Change',
  snoozeTitle: 'Snooze the reminder',
  snoozeQuestion: (moment) => `Due ${/^(Today|Tomorrow)/.test(moment) ? moment.charAt(0).toLowerCase() + moment.slice(1) : moment}. When should Sulo remind you again?`,
  onSikola: 'You complete this task on SIKOLA.',
  brief: 'Instructions',
  briefNone: 'Your lecturer wrote no instructions for this task.',
  briefMissed: 'The instructions could not be read. Try SIKOLA.',
  briefMore: 'Show more',
  briefLess: 'Show less',
  briefPictures: 'See the pictures on SIKOLA',
  briefFiles: 'Files from your lecturer',
  comment: 'Lecturer’s comment',
  commentHint: 'Read on the SIKOLA page',
  snooze: { hour: 'In 1 hour', hours3: 'In 3 hours', morning: 'Tomorrow morning' },
  snoozeCancel: 'Use the usual reminders',
  personalDue: 'Personal deadline',
  personalNone: 'Set your own deadline',
  personalNoneHint: 'Your lecturer has not set one',
  personalHint: 'Set by you',
  personalHelp: 'For your reminders. Saved in this browser only.',
  personalClear: 'Remove personal deadline',
  set: 'Set',
  steps: 'My steps',
  stepsCount: (done, all) => `${done} of ${all}`,
  addStep: 'Add a step',
  stepExample: 'For example: collect the data',
  removeStep: 'Remove step',
  note: 'Note',
  noteExample: 'A note to yourself',
  grade: 'Your grade',
  gradeKnown: 'Released, and hidden',
  gradeUnknown: 'Read from SIKOLA only when you ask',
  gradeShow: 'Show grade',
  gradeHide: 'Hide',
  gradeCheck: 'Check grade',
  gradesShow: 'Show grades',
  gradesHide: 'Hide grades',
  courseGrades: 'Check this course’s grades',
  doneQuestion: 'Finished outside SIKOLA?',
  doneQuestionOwn: 'Finished?',
  doneAlready: 'You marked it done.',
  markDone: 'Mark as done',
  markUndone: 'Undo marking as done',
  addTask: 'Add task',
  title: 'Title',
  titleExample: 'For example: group presentation',
  course: 'Course',
  noCourse: 'No course',
  due: 'Deadline',
  clock: 'Time',
  dueHint: 'The deadline can stay empty. Saved in this browser only.',
  removeTask: 'Delete task',
  removeQuestion: 'Delete this task?',
  removeHint: 'Its steps and note are deleted too.',
  remove: 'Delete',
  added: 'Task added',
  removed: 'Task deleted',
};

export const taskWords = (locale: Locale): Ext2TaskWords => (locale === 'en' ? en : id);
