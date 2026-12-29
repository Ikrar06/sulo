// Words of the extension's notifications, 2.0.0 (view/notice-text.ts). The time or the fact stands in the
// title and the name in the body, because the system cuts a title after one line. Never a grade, an IPK or
// a lecturer's comment.

import type { Locale } from './index';

export interface Count {
  materials: number;
  tasks: number;
  deadlines: number;
  grades: number;
  forum: number;
  attendance: number;
  campus: number;
}

export interface Ext2NotifyWords {
  span: { minutes: (n: number) => string; hours: (n: number) => string; days: (n: number) => string };
  /** "23.59", "besok 23.59", "Rabu 23.59", "27 Nov 23.59". */
  when: (day: string | null, clock: string) => string;
  tomorrow: string;
  /** On the picture of a deadline, under its time. */
  today: string;
  tonight: string;
  due: (when: string, left: string) => string;
  dues: (n: number, day: 'today' | 'tomorrow' | null) => string;
  nearest: (name: string, day: string | null, clock: string) => string;
  snooze: string;
  done: string;

  task: (due: string | null) => string;
  tasks: (n: number) => string;
  materials: (n: number) => string;
  moved: (how: 'set' | 'earlier' | 'later', when: string) => string;
  removed: string;
  deadlines: (n: number) => string;
  /** SIKOLA tells a grade and a comment with the same message; `sure` once a grade was read. */
  grade: (sure: boolean) => string;
  comment: string;
  finalGrades: (n: number) => string;
  neosia: string;
  noPoints: { title: string; body: string };
  campus: { moved: string; classMoved: string; many: (n: number) => string; now: (range: string) => string; until: string; open: string };
  forum: (n: number) => string;
  mixed: (n: number, courses: number) => string;
  kinds: Record<keyof Count, (n: number) => string>;
  /** "Kuis 1, Modul 2, dan 3 lainnya". */
  list: (names: readonly string[], more: number) => string;

  morning: {
    today: (n: number) => string;
    late: (n: number) => string;
    tomorrow: (n: number) => string;
    event: (name: string) => string;
    /** The rest, under the title. */
    more: { late: (n: number) => string; tomorrow: (n: number) => string };
    calendar: string;
  };
  calendar: {
    /** `runs`: it lasts more than a day. */
    title: (stage: 'h7' | 'h1' | 'h1-akhir' | 'h0', runs: boolean, date: string) => string;
    off: { title: (today: boolean) => string; until: (date: string) => string };
    source: (source: string) => string;
  };
  krs: { title: (stage: 'h3' | 'h1') => string; name: string; until: (date: string) => string };
  nudge: Record<'grades' | 'krs', { title: string; body: string }>;
  mkpk: {
    deadline: (days: number) => string;
    notPassed: string;
    open: string;
    passed: string;
    changed: string;
    now: (status: string) => string;
  };
  signIn: { title: string; body: string; again: string };
  signedIn: { title: string; body: string };
  paused: { title: string; body: string };
  test: { title: string; body: string };
}

const list = (and: string, more: (n: number) => string) => (names: readonly string[], n: number) => {
  const all = n > 0 ? [...names, more(n)] : [...names];
  return all.length < 2 ? (all[0] ?? '') : all.length === 2 ? `${all[0]} ${and} ${all[1]}` : `${all.slice(0, -1).join(', ')}, ${and} ${all.at(-1)}`;
};

const id: Ext2NotifyWords = {
  span: { minutes: (n) => `${n} menit`, hours: (n) => `${n} jam`, days: (n) => `${n} hari` },
  when: (day, clock) => (day ? `${day} ${clock}` : clock),
  tomorrow: 'besok',
  today: 'Hari ini',
  tonight: 'Malam ini',
  due: (when, left) => `Tenggat ${when}, ${left} lagi`,
  dues: (n, day) => `${n} tenggat ${day === 'today' ? 'hari ini' : day === 'tomorrow' ? 'besok' : 'mendekat'}`,
  nearest: (name, day, clock) => `Terdekat: ${name}, ${day ? `${day} ` : ''}pukul ${clock}`,
  snooze: 'Tunda 1 jam',
  done: 'Tandai selesai',

  task: (due) => (due ? `Tugas baru, tenggat ${due}` : 'Tugas baru'),
  tasks: (n) => `${n} tugas baru`,
  materials: (n) => (n === 1 ? 'Materi baru' : `${n} materi baru`),
  moved: (how, when) => `Tenggat ${{ set: 'ditetapkan', earlier: 'dimajukan ke', later: 'diundur ke' }[how]} ${when}`,
  removed: 'Tenggat dihapus dosen',
  deadlines: (n) => `${n} tenggat berubah`,
  grade: (sure) => (sure ? 'Nilai baru keluar' : 'Nilai atau komentar baru'),
  comment: 'Dosen memberi komentar',
  finalGrades: (n) => (n === 1 ? 'Nilai akhir keluar' : `${n} nilai akhir keluar`),
  neosia: 'Dari NEOSIA',
  noPoints: { title: 'Ada presensi tanpa poin', body: 'Cek kalau kamu hadir.' },
  campus: { moved: 'Tanggal penting bergeser', classMoved: 'Jadwal kelasmu berubah', many: (n) => `${n} kabar kampus`, now: (range) => `Jadi ${range}`, until: 'sampai', open: 'tanpa tanggal akhir' },
  forum: (n) => (n === 1 ? 'Pengumuman baru' : `${n} pengumuman baru`),
  mixed: (n, courses) => (courses > 1 ? `${n} kabar baru dari ${courses} mata kuliah` : `${n} kabar baru`),
  kinds: {
    materials: (n) => `${n} materi`,
    tasks: (n) => `${n} tugas`,
    deadlines: (n) => `${n} tenggat berubah`,
    grades: (n) => `${n} nilai atau komentar`,
    forum: (n) => `${n} pengumuman`,
    attendance: (n) => `${n} kabar presensi`,
    campus: (n) => `${n} kabar kampus`,
  },
  list: list('dan', (n) => `${n} lainnya`),

  morning: {
    today: (n) => `Hari ini ${n} tenggat`,
    late: (n) => `${n} tugas terlambat`,
    tomorrow: (n) => `Besok ${n} tenggat`,
    event: (name) => `Hari ini: ${name}`,
    more: { late: (n) => `${n} terlambat`, tomorrow: (n) => `${n} tenggat besok` },
    calendar: 'Dari kalender akademik',
  },
  calendar: {
    title: (stage, runs, date) => (stage === 'h7' ? `${runs ? 'Mulai seminggu lagi' : 'Seminggu lagi'}, ${date}` : stage === 'h1' ? `${runs ? 'Mulai besok' : 'Besok'}, ${date}` : `Berakhir besok, ${date}`),
    off: { title: (today) => (today ? 'Hari ini libur' : 'Besok libur'), until: (date) => `Sampai ${date}` },
    source: (source) => `Kalender akademik Unhas, ${source}`,
  },
  krs: { title: (stage) => (stage === 'h3' ? 'KRS ditutup 3 hari lagi' : 'KRS ditutup besok'), name: 'Pengisian KRS', until: (date) => `Sampai ${date}` },
  nudge: {
    grades: { title: 'Nilai mungkin sudah keluar', body: 'Buka KHS di NEOSIA untuk memeriksanya.' },
    krs: { title: 'KRS sudah dibuka', body: 'Buka NEOSIA untuk mengisi KRS-mu.' },
  },
  mkpk: {
    deadline: (days) => (days === 0 ? 'Batas nilai MKPK hari ini' : days === 1 ? 'Batas nilai MKPK besok' : `Batas nilai MKPK ${days} hari lagi`),
    notPassed: 'Belum lulus di SIPAKAMASE',
    open: 'KRS dibuka, MKPK ini bisa diambil',
    passed: 'Sudah lulus di SIPAKAMASE',
    changed: 'Status kegiatanmu berubah',
    now: (status) => `Di SIPAKAMASE: ${status}`,
  },
  signIn: { title: 'Masuk lagi ke SIKOLA', body: 'Supaya pengingatmu tetap baru.', again: 'Tugasmu belum diperbarui sejak kemarin.' },
  signedIn: { title: 'Tugasmu sudah diperbarui', body: 'Kamu sudah masuk lagi ke SIKOLA.' },
  paused: { title: 'Pemantauan dijeda', body: 'Sulo tidak dibuka 7 hari. Pemantauan jalan lagi saat kamu membukanya.' },
  test: { title: 'Notifikasi Sulo sudah menyala', body: 'Pengingat tenggat akan muncul di sini.' },
};

const s = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;

const en: Ext2NotifyWords = {
  span: { minutes: (n) => s(n, 'minute'), hours: (n) => s(n, 'hour'), days: (n) => s(n, 'day') },
  when: (day, clock) => (day ? `${day} ${clock}` : clock),
  tomorrow: 'tomorrow',
  today: 'Today',
  tonight: 'Tonight',
  due: (when, left) => `Due ${when}, ${left} left`,
  dues: (n, day) => (day ? `${s(n, 'deadline')} ${day}` : `${s(n, 'deadline')} coming up`),
  nearest: (name, day, clock) => `Next: ${name}, ${day ? `${day} ` : ''}at ${clock}`,
  snooze: 'Snooze 1 hour',
  done: 'Mark as done',

  task: (due) => (due ? `New task, due ${due}` : 'New task'),
  tasks: (n) => s(n, 'new task'),
  materials: (n) => (n === 1 ? 'New material' : `${n} new materials`),
  moved: (how, when) => `Deadline ${{ set: 'set to', earlier: 'moved up to', later: 'moved back to' }[how]} ${when}`,
  removed: 'Deadline removed',
  deadlines: (n) => `${s(n, 'deadline')} changed`,
  grade: (sure) => (sure ? 'A new grade is out' : 'New grade or comment'),
  comment: 'Your lecturer left a comment',
  finalGrades: (n) => (n === 1 ? 'A final grade is out' : `${n} final grades are out`),
  neosia: 'From NEOSIA',
  noPoints: { title: 'A meeting without attendance points', body: 'Check it if you were there.' },
  campus: { moved: 'An important date moved', classMoved: 'Your class schedule changed', many: (n) => s(n, 'campus update'), now: (range) => `Now ${range}`, until: 'to', open: 'no end date' },
  forum: (n) => (n === 1 ? 'New announcement' : `${n} new announcements`),
  mixed: (n, courses) => (courses > 1 ? `${n} updates from ${courses} courses` : s(n, 'new update')),
  kinds: {
    materials: (n) => s(n, 'material'),
    tasks: (n) => s(n, 'task'),
    deadlines: (n) => `${s(n, 'deadline')} changed`,
    grades: (n) => `${n} ${n === 1 ? 'grade or comment' : 'grades or comments'}`,
    forum: (n) => s(n, 'announcement'),
    attendance: (n) => s(n, 'attendance update'),
    campus: (n) => s(n, 'campus update'),
  },
  list: list('and', (n) => `${n} more`),

  morning: {
    today: (n) => `${s(n, 'deadline')} today`,
    late: (n) => s(n, 'overdue task'),
    tomorrow: (n) => `${s(n, 'deadline')} tomorrow`,
    event: (name) => `Today: ${name}`,
    more: { late: (n) => `${n} overdue`, tomorrow: (n) => `${n} due tomorrow` },
    calendar: 'From the academic calendar',
  },
  calendar: {
    title: (stage, runs, date) => (stage === 'h7' ? `${runs ? 'Starts in a week' : 'In a week'}, ${date}` : stage === 'h1' ? `${runs ? 'Starts tomorrow' : 'Tomorrow'}, ${date}` : `Ends tomorrow, ${date}`),
    off: { title: (today) => (today ? 'Today is a day off' : 'Tomorrow is a day off'), until: (date) => `Until ${date}` },
    source: (source) => `Unhas academic calendar, ${source}`,
  },
  krs: { title: (stage) => (stage === 'h3' ? 'KRS closes in 3 days' : 'KRS closes tomorrow'), name: 'KRS registration', until: (date) => `Until ${date}` },
  nudge: {
    grades: { title: 'Grades may be out', body: 'Open your KHS in NEOSIA to check.' },
    krs: { title: 'KRS is open', body: 'Open NEOSIA to fill in your KRS.' },
  },
  mkpk: {
    deadline: (days) => (days === 0 ? 'MKPK grades close today' : days === 1 ? 'MKPK grades close tomorrow' : `MKPK grades close in ${days} days`),
    notPassed: 'Not passed in SIPAKAMASE yet',
    open: 'KRS is open, you can take this MKPK',
    passed: 'Passed in SIPAKAMASE',
    changed: 'Your activity status changed',
    now: (status) => `In SIPAKAMASE: ${status}`,
  },
  signIn: { title: 'Sign in to SIKOLA again', body: 'So your reminders stay up to date.', again: 'Your tasks have not been updated since yesterday.' },
  signedIn: { title: 'Your tasks are up to date', body: 'You are signed in to SIKOLA again.' },
  paused: { title: 'Watching is paused', body: 'Sulo was not opened for 7 days. Watching starts again when you open it.' },
  test: { title: 'Sulo notifications are on', body: 'Deadline reminders will show up here.' },
};

const WORDS: Record<Locale, Ext2NotifyWords> = { id, en };

export const notifyWords = (locale: Locale): Ext2NotifyWords => WORDS[locale];
