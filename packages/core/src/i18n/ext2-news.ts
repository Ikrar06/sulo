// Words of the extension's "Kabar", 2.0.0 (view/news-page.ts); the same as on the phone
// (native/shared NewsTexts.kt) wherever both say it.

import type { UpdateCategory } from '../radar/settings';
import type { NewsGroupKey } from '../view/news-page';
import type { Locale } from './index';

export interface Ext2NewsWords {
  /** Null stands for a name SIKOLA did not give. */
  title: {
    added: (name: string | null) => string;
    shown: (name: string | null) => string;
    hidden: (name: string | null) => string;
    removed: (name: string | null) => string;
    renamed: (from: string | null) => string;
    task: (name: string | null) => string;
    due: (name: string | null, how: 'removed' | 'set' | 'earlier' | 'later') => string;
    grade: (name: string | null) => string;
    /** SIKOLA tells a grade and a comment with the same message. */
    gradeOrComment: (name: string | null) => string;
    comment: string;
    finalGrade: (name: string | null) => string;
    noPoints: string;
    moved: (name: string) => string;
    classMoved: (name: string) => string;
    activity: (name: string) => string;
    announcement: string;
    other: string;
  };
  line: {
    /** "jadi Selasa 23.59". */
    now: (what: string) => string;
    /** "tenggat Jumat 23.59". */
    due: (when: string) => string;
    neosia: string;
    sipakamase: string;
    calendar: string;
    /** Under `noPoints`, after the course. */
    check: string;
    /** "3 Jan sampai 7 Jan 2027". */
    until: string;
    open: string;
  };
  groups: Record<NewsGroupKey, string>;
  unread: string;

  markAll: string;
  marked: string;
  undo: string;

  kindLabel: string;
  all: string;
  kinds: Record<UpdateCategory, string>;
  course: string;
  allCourses: string;
  noMatchTitle: string;
  noMatch: (kind: UpdateCategory | null, course: string | null) => string;
  clear: string;
  none: { title: string; text: string };

  notices: { title: string; note: string; hints: Partial<Record<UpdateCategory, string>>; names: Record<UpdateCategory, string> };
  quiet: { title: string; range: (from: string, to: string) => string; note: (overnight: boolean) => string; change: string };
}

/** "Kuis pekan 4" becomes "kuis pekan 4" in the middle of a sentence; "UTS" and "Analisis Struktur" stay. */
function inside(name: string): string {
  const [first = '', ...rest] = [...name];
  return /\p{Lu}/u.test(rest.join('')) ? name : first.toLowerCase() + rest.join('');
}

const id: Ext2NewsWords = {
  title: {
    added: (name) => `${name ?? 'Materi'} baru diunggah`,
    shown: (name) => `${name ?? 'Materi'} sekarang bisa dibuka`,
    hidden: (name) => `${name ?? 'Materi'} disembunyikan dosen`,
    removed: (name) => `${name ?? 'Materi'} dihapus dosen`,
    renamed: (from) => `${from ?? 'Materi'} berganti nama`,
    task: (name) => (name ? `Tugas baru: ${inside(name)}` : 'Tugas baru'),
    due: (name, how) => `Tenggat ${name ? inside(name) : 'tugas'} ${{ removed: 'dihapus', set: 'ditetapkan', earlier: 'dimajukan', later: 'diundur' }[how]}`,
    grade: (name) => (name ? `Nilai ${inside(name)} keluar` : 'Nilai baru keluar'),
    gradeOrComment: (name) => (name ? `Nilai atau komentar baru: ${inside(name)}` : 'Nilai atau komentar baru'),
    comment: 'Dosen memberi komentar',
    finalGrade: (name) => (name ? `Nilai akhir ${name} keluar` : 'Nilai akhir keluar'),
    noPoints: 'Ada presensi tanpa poin',
    moved: (name) => `Jadwal ${inside(name)} berubah`,
    classMoved: (name) => `Jadwal kelas ${name} berubah`,
    activity: (name) => `Status ${name} berubah`,
    announcement: 'Pengumuman dari dosen',
    other: 'Kabar dari SIKOLA',
  },
  line: { now: (what) => `jadi ${what}`, due: (when) => `tenggat ${when}`, neosia: 'Dari NEOSIA', sipakamase: 'Dari SIPAKAMASE', calendar: 'Kalender akademik', check: 'cek kalau kamu hadir', until: 'sampai', open: 'tanpa tanggal akhir' },
  groups: { today: 'Hari ini', yesterday: 'Kemarin', thisWeek: 'Pekan ini', lastWeek: 'Pekan lalu', older: 'Lebih lama' },
  unread: 'Belum dibaca',

  markAll: 'Tandai dibaca',
  marked: 'Ditandai dibaca',
  undo: 'Urungkan',

  kindLabel: 'Jenis',
  all: 'Semua',
  kinds: { grades: 'Nilai', deadlines: 'Perubahan tugas', materials: 'Materi dan tugas baru', forum: 'Pengumuman', attendance: 'Presensi', campus: 'Kampus' },
  course: 'Mata kuliah',
  allCourses: 'Semua kuliah',
  noMatchTitle: 'Tidak ada yang cocok',
  noMatch: (kind, course) => `Belum ada ${kind ? { grades: 'kabar nilai', deadlines: 'perubahan tugas', materials: 'materi atau tugas baru', forum: 'pengumuman', attendance: 'kabar presensi', campus: 'kabar kampus' }[kind] : 'kabar'}${course ? ` dari ${course}` : ''}.`,
  clear: 'Hapus saringan',
  none: { title: 'Belum ada kabar', text: 'Materi, tugas, dan nilai baru muncul di sini.' },

  notices: {
    title: 'Notifikasi kabar',
    note: 'Yang dimatikan tetap bisa dibaca di Kabar.',
    names: { materials: 'Materi dan tugas baru', deadlines: 'Perubahan tugas', grades: 'Nilai baru', forum: 'Pengumuman', attendance: 'Presensi', campus: 'Kampus' },
    hints: { deadlines: 'Tenggat yang berubah', grades: 'Tanpa menyebut angkanya', attendance: 'Pertemuan yang tercatat tanpa poin', campus: 'Kalender akademik dan NEOSIA' },
  },
  quiet: { title: 'Jam tenang', range: (from, to) => `${from} sampai ${to}`, note: (overnight) => (overnight ? 'Kabar ditahan sampai pagi' : 'Kabar ditahan sampai selesai'), change: 'Ubah jamnya' },
};

const en: Ext2NewsWords = {
  title: {
    added: (name) => `${name ?? 'Material'} was uploaded`,
    shown: (name) => `${name ?? 'Material'} is now available`,
    hidden: (name) => `${name ?? 'Material'} was hidden by your lecturer`,
    removed: (name) => `${name ?? 'Material'} was removed by your lecturer`,
    renamed: (from) => `${from ?? 'Material'} has a new name`,
    task: (name) => (name ? `New task: ${inside(name)}` : 'New task'),
    due: (name, how) => `Deadline of ${name ? inside(name) : 'a task'} ${{ removed: 'removed', set: 'set', earlier: 'moved earlier', later: 'moved later' }[how]}`,
    grade: (name) => (name ? `Grade for ${inside(name)} is out` : 'A new grade is out'),
    gradeOrComment: (name) => (name ? `New grade or comment: ${inside(name)}` : 'New grade or comment'),
    comment: 'Your lecturer left a comment',
    finalGrade: (name) => (name ? `Final grade for ${name} is out` : 'A final grade is out'),
    noPoints: 'A meeting without attendance points',
    moved: (name) => `${name} was rescheduled`,
    classMoved: (name) => `${name} class was rescheduled`,
    activity: (name) => `${name} has a new status`,
    announcement: 'Announcement from your lecturer',
    other: 'Update from SIKOLA',
  },
  line: { now: (what) => `now ${what}`, due: (when) => `due ${when}`, neosia: 'From NEOSIA', sipakamase: 'From SIPAKAMASE', calendar: 'Academic calendar', check: 'check it if you were there', until: 'to', open: 'no end date' },
  groups: { today: 'Today', yesterday: 'Yesterday', thisWeek: 'This week', lastWeek: 'Last week', older: 'Older' },
  unread: 'Unread',

  markAll: 'Mark as read',
  marked: 'Marked as read',
  undo: 'Undo',

  kindLabel: 'Type',
  all: 'All',
  kinds: { grades: 'Grades', deadlines: 'Task changes', materials: 'New materials and tasks', forum: 'Announcements', attendance: 'Attendance', campus: 'Campus' },
  course: 'Course',
  allCourses: 'All courses',
  noMatchTitle: 'Nothing matches',
  noMatch: (kind, course) => `No ${kind ? { grades: 'grade updates', deadlines: 'task changes', materials: 'new materials or tasks', forum: 'announcements', attendance: 'attendance updates', campus: 'campus updates' }[kind] : 'updates'}${course ? ` from ${course}` : ''} yet.`,
  clear: 'Clear filters',
  none: { title: 'No updates yet', text: 'New materials, tasks and grades show up here.' },

  notices: {
    title: 'Notifications for updates',
    note: 'You can still read them here when turned off.',
    names: { materials: 'New materials and tasks', deadlines: 'Task changes', grades: 'New grades', forum: 'Announcements', attendance: 'Attendance', campus: 'Campus' },
    hints: { deadlines: 'Changed deadlines', grades: 'Without showing the grade', attendance: 'Meetings recorded without points', campus: 'Academic calendar and NEOSIA' },
  },
  quiet: { title: 'Quiet hours', range: (from, to) => `${from} to ${to}`, note: (overnight) => (overnight ? 'Updates wait until morning' : 'Updates wait until they end'), change: 'Change the hours' },
};

const WORDS: Record<Locale, Ext2NewsWords> = { id, en };

export const newsWords = (locale: Locale): Ext2NewsWords => WORDS[locale];
