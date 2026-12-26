// Words of the extension's "Nilai", 2.0.0 (view/grades-page.ts); the same as on the phone
// (native/shared StudyTexts.kt) wherever both say it.

import type { CourseNote } from '../view/grades-page';
import type { Locale } from './index';

export interface Ext2GradeWords {
  /** 354 is "3,54". */
  grade: (hundredths: number) => string;
  /** The same on the axis, short where all its lines allow it: "3,5". */
  axis: (lines: readonly number[]) => string[];
  /** "A-" is read out as "A minus". */
  spoken: (letter: string) => string;
  note: (semesters: number, date: string) => string;
  show: string;
  hide: string;
  hidden: string;
  gpa: string;
  left: { before: string; value: (n: number) => string };
  leftMore: (now: number, most: number) => string;
  passed: (done: string, all: number) => string;

  covered: { title: string; text: string };
  privacy: { text: string; off: string };
  none: { title: string; text: string; open: string };
  empty: { title: string; text: string };

  chart: string;
  chartNote: string;
  semester: (n: number) => string;
  semesterShort: (n: number) => string;
  ips: string;
  sks: (n: string) => string;
  pickSpoken: (n: number, sks: string, ips: string | null, ipk: string | null) => string;
  pickHidden: (n: number, sks: string) => string;
  courses: (n: number) => string;
  coursesAndSks: (n: number, sks: string) => string;
  loose: string;
  notes: Record<CourseNote, string>;
  gradeOf: (letter: string) => string;
  noGrade: string;

  simulation: string;
  simulationHint: string;
  noCourses: string;
  choose: string;
  chooseFor: (name: string) => string;
  remove: string;
  add: string;
  name: string;
  namePlaceholder: string;
  credits: string;
  addThis: string;
  repeat: string;
  repeats: string;
  nameless: string;
  reset: string;
  estimate: string;
  start: string;
  up: (by: string) => string;
  down: (by: string) => string;
  same: string;
  simulationNote: (date: string) => string;

  mkpk: string;
  load: (sks: number) => string;
  inTranscript: string;
  thisSemester: string;
  notInNeosia: string;
  notConverted: string;
  offered: string;
  creditUnit: string;

  improvable: string;
  improvableHidden: string;
  improvableNone: string;
  improvableNote: string;
  from: (name: string, semester: number | null) => string;
  showMore: (n: number) => string;
  showLess: string;

  adviser: string;
  source: (date: string, sipakamase: boolean) => string;
  update: string;
}

const id: Ext2GradeWords = {
  grade: (h) => (h / 100).toFixed(2).replace('.', ','),
  axis: (lines) => lines.map((h) => (h / 100).toFixed(lines.every((l) => l % 10 === 0) ? 1 : 2).replace('.', ',')),
  spoken: (letter) => letter.replace('-', ' minus').replace('+', ' plus'),
  note: (n, date) => (n === 0 ? `Data ${date}` : `${n} semester, data ${date}`),
  show: 'Tampilkan nilai',
  hide: 'Sembunyikan nilai',
  hidden: 'nilai disembunyikan',
  gpa: 'IPK',
  left: { before: 'Sisa masa studi', value: (n) => `${n} semester` },
  leftMore: (now, most) => `Sekarang semester ${now} dari maksimal ${most}`,
  passed: (done, all) => `${done} dari ${all} SKS lulus`,

  covered: { title: 'Nilaimu disembunyikan', text: 'Jadi aman dibuka di dekat orang lain.' },
  privacy: { text: 'Mode privasi sedang menyala.', off: 'Matikan mode privasi' },
  none: { title: 'Nilaimu belum masuk', text: 'Buka Kartu Hasil Studi di NEOSIA sekali, lalu IPK dan SKS-mu muncul di sini.', open: 'Buka NEOSIA' },
  empty: { title: 'Belum ada nilai', text: 'Transkripmu di NEOSIA masih kosong. IPK muncul di sini setelah nilai pertamamu keluar.' },

  chart: 'IPK per semester',
  chartNote: 'Garis ini dihitung Sulo, bisa sedikit berbeda dari NEOSIA.',
  semester: (n) => `Semester ${n}`,
  semesterShort: (n) => `Smt ${n}`,
  ips: 'IPS',
  sks: (n) => `${n} SKS`,
  pickSpoken: (n, sks, ips, ipk) => `Semester ${n}, ${sks} SKS, IPS ${ips ?? 'belum ada'}, IPK ${ipk ?? 'belum ada'}`,
  pickHidden: (n, sks) => `Semester ${n}, ${sks} SKS, nilai disembunyikan`,
  courses: (n) => `${n} mata kuliah`,
  coursesAndSks: (n, sks) => `${n} mata kuliah, ${sks} SKS`,
  loose: 'Tanpa semester',
  notes: { notCounted: 'Tidak dihitung', transfer: 'Alih kredit', manual: 'Diisi manual' },
  gradeOf: (letter) => `nilai ${letter}`,
  noGrade: 'belum ada nilai',

  simulation: 'Simulasi IPK',
  simulationHint: 'Coba nilai semester ini, hanya perkiraan.',
  noCourses: 'Mata kuliah semester ini belum terbaca. Tambah sendiri untuk mencoba.',
  choose: 'Pilih',
  chooseFor: (name) => `Nilai ${name}`,
  remove: 'Hapus dari simulasi',
  add: 'Tambah mata kuliah',
  name: 'Nama mata kuliah',
  namePlaceholder: 'Boleh dikosongkan',
  credits: 'Jumlah SKS',
  addThis: 'Tambah',
  repeat: 'Atau coba mengulang',
  repeats: 'Mengulang',
  nameless: 'Mata kuliah lain',
  reset: 'Mulai ulang',
  estimate: 'Perkiraan IPK',
  start: 'Pilih nilai untuk mulai',
  up: (by) => `Naik ${by} dari IPK sekarang`,
  down: (by) => `Turun ${by} dari IPK sekarang`,
  same: 'Sama dengan IPK sekarang',
  simulationNote: (date) => `Dari data NEOSIA ${date} dan tidak disimpan. Bobot nilainya belum pasti, jadi konfirmasi ke PA atau KPS.`,

  mkpk: 'Progres MKPK',
  load: (sks) => `Beban ${sks} SKS`,
  inTranscript: 'Di transkrip',
  thisSemester: 'Semester ini',
  notInNeosia: 'Belum di NEOSIA',
  notConverted: 'Belum dikonversi',
  offered: 'Ditawarkan prodimu',
  creditUnit: 'SKS',

  improvable: 'Bisa diperbaiki',
  improvableHidden: 'Tampilkan nilai untuk melihatnya',
  improvableNone: 'Tidak ada nilai C ke bawah.',
  improvableNote: 'Soal mengulang, tanyakan ke dosen PA.',
  from: (name, semester) => (semester === null ? name : `${name}, semester ${semester}`),
  showMore: (n) => `Tampilkan ${n} lagi`,
  showLess: 'Tampilkan lebih sedikit',

  adviser: 'Dosen PA',
  source: (date, sipakamase) => `Dari NEOSIA${sipakamase ? ' dan SIPAKAMASE' : ''}, data ${date}. Kalau ada yang berbeda, konfirmasi ke PA atau KPS.`,
  update: 'Perbarui di NEOSIA',
};

const en: Ext2GradeWords = {
  grade: (h) => (h / 100).toFixed(2),
  axis: (lines) => lines.map((h) => (h / 100).toFixed(lines.every((l) => l % 10 === 0) ? 1 : 2)),
  spoken: id.spoken,
  note: (n, date) => (n === 0 ? `Data from ${date}` : `${n} ${n === 1 ? 'semester' : 'semesters'}, data from ${date}`),
  show: 'Show grades',
  hide: 'Hide grades',
  hidden: 'grades hidden',
  gpa: 'GPA',
  left: { before: 'Study time left', value: (n) => (n === 1 ? '1 semester' : `${n} semesters`) },
  leftMore: (now, most) => `Now semester ${now} of at most ${most}`,
  passed: (done, all) => `${done} of ${all} credits passed`,

  covered: { title: 'Your grades are hidden', text: 'So this page is safe to open near other people.' },
  privacy: { text: 'Privacy mode is on.', off: 'Turn off privacy mode' },
  none: { title: 'Your grades are not here yet', text: 'Open your study results (Kartu Hasil Studi) in NEOSIA once, and your GPA and credits appear here.', open: 'Open NEOSIA' },
  empty: { title: 'No grades yet', text: 'Your transcript in NEOSIA is still empty. Your GPA appears here after your first grade.' },

  chart: 'GPA by semester',
  chartNote: 'Sulo counts this line itself, so it can differ slightly from NEOSIA.',
  semester: (n) => `Semester ${n}`,
  semesterShort: (n) => `Sem ${n}`,
  ips: 'IPS',
  sks: (n) => (n === '1' ? '1 credit' : `${n} credits`),
  pickSpoken: (n, sks, ips, ipk) => `Semester ${n}, ${en.sks(sks)}, semester GPA ${ips ?? 'none yet'}, GPA ${ipk ?? 'none yet'}`,
  pickHidden: (n, sks) => `Semester ${n}, ${en.sks(sks)}, grades hidden`,
  courses: (n) => (n === 1 ? '1 course' : `${n} courses`),
  coursesAndSks: (n, sks) => `${en.courses(n)}, ${en.sks(sks)}`,
  loose: 'Without a semester',
  notes: { notCounted: 'Not counted', transfer: 'Credit transfer', manual: 'Entered by hand' },
  gradeOf: (letter) => `grade ${letter}`,
  noGrade: 'no grade yet',

  simulation: 'GPA simulation',
  simulationHint: 'Try grades for this semester, only an estimate.',
  noCourses: "This semester's courses have not been read yet. Add one yourself to try.",
  choose: 'Choose',
  chooseFor: (name) => `Grade for ${name}`,
  remove: 'Remove from simulation',
  add: 'Add a course',
  name: 'Course name',
  namePlaceholder: 'Can be left empty',
  credits: 'Credits',
  addThis: 'Add',
  repeat: 'Or try a retake',
  repeats: 'Retake',
  nameless: 'Another course',
  reset: 'Start over',
  estimate: 'Estimated GPA',
  start: 'Choose a grade to start',
  up: (by) => `Up ${by} from your GPA now`,
  down: (by) => `Down ${by} from your GPA now`,
  same: 'Same as your GPA now',
  simulationNote: (date) => `From NEOSIA data of ${date}, and not saved. The weight of each grade is not certain, so check with your adviser (PA) or program head (KPS).`,

  mkpk: 'MKPK progress',
  load: (sks) => `Load of ${sks} credits`,
  inTranscript: 'On transcript',
  thisSemester: 'This semester',
  notInNeosia: 'Not in NEOSIA',
  notConverted: 'Not converted',
  offered: 'Offered to you',
  creditUnit: 'credits',

  improvable: 'Can be improved',
  improvableHidden: 'Show grades to see them',
  improvableNone: 'No grade of C or below.',
  improvableNote: 'About retaking, ask your adviser.',
  from: (name, semester) => (semester === null ? name : `${name}, semester ${semester}`),
  showMore: (n) => `Show ${n} more`,
  showLess: 'Show less',

  adviser: 'Adviser',
  source: (date, sipakamase) => `From NEOSIA${sipakamase ? ' and SIPAKAMASE' : ''}, data from ${date}. If anything differs, check with your adviser (PA) or program head (KPS).`,
  update: 'Update in NEOSIA',
};

const WORDS: Record<Locale, Ext2GradeWords> = { id, en };

export const gradeWords = (locale: Locale): Ext2GradeWords => WORDS[locale];
