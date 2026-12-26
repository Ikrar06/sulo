// Words of the extension's "Hari ini", 2.0.0 (view/today-lead.ts, view/today-parts.ts).

import type { AttendanceStatus } from '../presensi/types';
import type { KrsStep } from '../view/today-lead';
import type { Locale } from './index';

export interface Ext2TodayWords {
  /** "Senin, 16 November, pekan ke-12". */
  week: (date: string, n: number) => string;
  /** "52 menit", "1 jam 55 menit", "3 jam". */
  duration: (minutes: number) => string;
  room: (room: string) => string;
  comma: (...parts: (string | null)[]) => string;
  days: (n: number) => string;
  lead: {
    now: string;
    startsIn: (left: string) => string;
    left: (left: string) => string;
    ends: (clock: string) => string;
    next: string;
    starts: (clock: string) => string;
    daysLeft: (n: number) => string;
    krs: string;
    krsCloses: (date: string) => string;
    opened: (date: string) => string;
    closes: (date: string) => string;
    break: string;
    breakTitle: string;
    breakUntil: (date: string) => string;
    breakFrom: (date: string) => string;
    due: string;
    over: string;
    rest: string;
    nextIs: (when: string, name: string) => string;
    tomorrow: string;
    holiday: string;
    noClass: string;
    free: string;
  };
  card: {
    attendanceMissing: string;
    attendanceCheck: string;
    attendanceDone: string;
    attendanceStatus: Record<Exclude<AttendanceStatus, 'unknown'>, string>;
    attendanceHow: string;
    attendanceOpen: string;
    nextStep: string;
    krsSent: string;
    krsWaiting: string;
    handIn: string;
    krs: Record<KrsStep, string>;
    survey: string;
    surveyWhy: string;
    openNeosia: string;
    openTask: string;
    material: string;
    openMaterial: string;
  };
  tasks: {
    title: string;
    all: string;
    open: (n: number) => string;
    openFull: (n: number, day: string) => string;
    none: string;
    more: (n: number) => string;
    undated: string;
    /** Not one task this semester. */
    neverTitle: string;
    neverText: string;
    emptyTitle: string;
    emptyText: string;
    noneInBreak: string;
    day: (date: string, tasks: number, events: string) => string;
  };
  study: {
    title: string;
    gpa: string;
    credits: (n: number, of: number) => string;
    show: string;
    hide: string;
    hidden: string;
    unit: string;
    mkpk: string;
    mkpkOf: (n: number) => string;
    mkpkNoScale: string;
    attendance: string;
    lowest: (name: string, percent: string) => string;
    allEven: string;
    exam: Record<'uts' | 'uas', string>;
    running: string;
    until: (date: string) => string;
    dayUnit: (n: number) => string;
    weekOf: (n: number, of: number) => string;
    quota: string;
    quotaNone: string;
    quotaTaken: (n: number) => string;
    krsOpens: string;
    range: (from: string, to: string) => string;
    left: string;
    semesterUnit: (n: number) => string;
    leftOf: (semester: number, max: number) => string;
    leftMax: (max: number) => string;
  };
  krs: {
    title: string;
    dataAt: (date: string) => string;
    paid: string;
    unpaid: string;
    paidUnknown: string;
    survey: string;
    surveyDone: string;
    notFilled: string;
    quota: (n: number) => string;
    quotaUnknown: string;
    approval: string;
    approvalAfter: (name: string | null) => string;
    approvalWaiting: (name: string | null) => string;
    check: string;
    ok: string;
    todo: string;
    note: string;
  };
  dates: { title: string; source: (year: string) => string; opens: (day: string) => string; closes: (day: string) => string; tomorrow: string; today: string };
  needs: {
    title: string;
    neosia: (date: string) => string;
    sipakamase: (date: string) => string;
    today: string;
    newCourses: (n: number) => string;
    newCoursesWhy: string;
    connectNeosia: string;
    connectNeosiaWhy: string;
    data: string;
    dataOf: (done: number, total: number) => string;
    payment: string;
    survey: string;
    login: string;
    loginWhy: string;
    conversions: (n: number) => string;
    claim: (n: number) => string;
    connectSipakamase: string;
    connectSipakamaseWhy: string;
    later: string;
  };
  news: { title: string };
}

const ID_NUMBERS = ['Nol', 'Satu', 'Dua', 'Tiga', 'Empat', 'Lima', 'Enam', 'Tujuh', 'Delapan', 'Sembilan', 'Sepuluh'];
const EN_NUMBERS = ['Zero', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten'];
const inWords = (list: readonly string[], n: number) => list[n] ?? String(n);
const comma = (...parts: (string | null)[]) => parts.filter((p) => p !== null && p !== '').join(', ');

/** Beyond three hours the minutes say nothing any more. */
function duration(minutes: number, hour: (n: number) => string, minute: (n: number) => string): string {
  const all = Math.max(1, Math.round(minutes));
  const h = Math.floor(all / 60);
  const rest = all % 60;
  if (h === 0) return minute(rest);
  return h >= 3 || rest === 0 ? hour(h) : `${hour(h)} ${minute(rest)}`;
}

const id: Ext2TodayWords = {
  week: (date, n) => `${date}, pekan ke-${n}`,
  duration: (m) => duration(m, (n) => `${n} jam`, (n) => `${n} menit`),
  room: (room) => (/^\d/.test(room) ? `Ruang ${room}` : room),
  comma,
  days: (n) => `${n} hari lagi`,
  lead: {
    now: 'Sedang berlangsung',
    startsIn: (left) => `Mulai ${left} lagi`,
    left: (left) => `${left} lagi selesai`,
    ends: (clock) => `Selesai ${clock}`,
    next: 'Kelas berikutnya',
    starts: (clock) => `Mulai ${clock}`,
    daysLeft: (n) => (n === 0 ? 'Hari terakhir' : `${n} hari lagi`),
    krs: 'KRS sudah dibuka',
    krsCloses: (date) => `Pengisian KRS ditutup ${date}`,
    opened: (date) => `Dibuka ${date}`,
    closes: (date) => `Ditutup ${date}`,
    break: 'Libur semester',
    breakTitle: 'Selamat libur',
    breakUntil: (date) => `Libur sampai ${date}`,
    breakFrom: (date) => `Sejak ${date}`,
    due: 'Tenggat terdekat',
    over: 'Kelas hari ini selesai',
    rest: 'Selamat istirahat',
    nextIs: (when, name) => `Berikutnya ${when}, ${name}`,
    tomorrow: 'Besok',
    holiday: 'Hari libur',
    noClass: 'Tidak ada kelas hari ini',
    free: 'Tidak ada tenggat',
  },
  card: {
    attendanceMissing: 'Presensi belum tercatat',
    attendanceCheck: 'Cek presensi',
    attendanceDone: 'Presensi tercatat',
    attendanceStatus: { present: 'Hadir', late: 'Terlambat', excused: 'Izin', absent: 'Tidak hadir' },
    attendanceHow: 'Pindai kode QR lewat Sulo di HP',
    attendanceOpen: 'Buka presensi di SIKOLA',
    nextStep: 'Langkah berikutnya',
    krsSent: 'KRS sudah diajukan',
    krsWaiting: 'Menunggu persetujuan dosen PA',
    handIn: 'Kumpulkan',
    krs: { pay: 'Bayar UKT dulu', survey: 'Isi survei dosen di NEOSIA', fill: 'Isi KRS di NEOSIA', wait: 'Tunggu persetujuan dosen PA', check: 'Cek KRS di NEOSIA' },
    survey: 'Survei dosen belum diisi',
    surveyWhy: 'KHS terkunci sampai survei diisi',
    openNeosia: 'Buka NEOSIA',
    openTask: 'Lihat tugas',
    material: 'Materi baru',
    openMaterial: 'Lihat materi',
  },
  tasks: {
    title: 'Tugasmu',
    all: 'Lihat semua',
    open: (n) => `${n} belum selesai`,
    openFull: (n, day) => `${n} belum selesai, paling padat ${day}`,
    none: 'Tidak ada tenggat',
    more: (n) => `${n} tugas lainnya`,
    undated: 'Tanpa tenggat',
    neverTitle: 'Belum ada tugas',
    neverText: 'Tugas dari SIKOLA muncul di sini.',
    emptyTitle: 'Tidak ada tugas dua pekan ke depan',
    emptyText: 'Tugas baru muncul di sini begitu dosen membukanya.',
    noneInBreak: 'Tidak ada tugas selama libur semester.',
    day: (date, tasks, events) => comma(date, tasks === 0 ? 'tidak ada tenggat' : `${tasks} tenggat`, events),
  },
  study: {
    title: 'Studimu',
    gpa: 'IPK',
    credits: (n, of) => `${n} dari ${of} SKS lulus`,
    show: 'Tampilkan IPK dan MKPK',
    hide: 'Sembunyikan IPK dan MKPK',
    hidden: 'Disembunyikan',
    unit: 'SKS',
    mkpk: 'MKPK',
    mkpkOf: (n) => `dari ${n} di transkrip`,
    mkpkNoScale: 'di transkrip',
    attendance: 'Presensi',
    lowest: (name, percent) => `Terendah ${name} ${percent}`,
    allEven: 'Rata-rata semua kuliah',
    exam: { uts: 'UTS', uas: 'UAS' },
    running: 'Berlangsung',
    until: (date) => `Sampai ${date}`,
    dayUnit: () => 'hari',
    weekOf: (n, of) => `Pekan ke-${n} dari ${of}`,
    quota: 'Kuota SKS',
    quotaNone: 'Belum ada yang dipilih',
    quotaTaken: (n) => `${n} SKS dipilih`,
    krsOpens: 'KRS dibuka',
    range: (from, to) => `${from} sampai ${to}`,
    left: 'Sisa masa studi',
    semesterUnit: () => 'semester',
    leftOf: (semester, max) => `Semester ${semester} dari maksimal ${max}`,
    leftMax: (max) => `Maksimal ${max} semester`,
  },
  krs: {
    title: 'Kesiapan KRS',
    dataAt: (date) => `Data NEOSIA, ${date}`,
    paid: 'UKT lunas',
    unpaid: 'UKT belum lunas',
    paidUnknown: 'Pembayaran UKT',
    survey: 'Survei dosen',
    surveyDone: 'Sudah diisi',
    notFilled: 'Belum diisi',
    quota: (n) => `Kuota ${n} SKS`,
    quotaUnknown: 'Kuota SKS',
    approval: 'Persetujuan dosen PA',
    approvalAfter: (name) => (name ? `${name}, setelah KRS diisi` : 'Setelah KRS diisi'),
    approvalWaiting: (name) => (name ? `Menunggu ${name}` : 'Menunggu persetujuan'),
    check: 'Cek di NEOSIA',
    ok: 'Beres',
    todo: 'Perlu tindakan',
    note: 'KRS tetap kamu isi di NEOSIA. Pastikan lagi ke dosen PA atau KPS.',
  },
  dates: { title: 'Tanggal penting', source: (year) => `Kalender akademik ${year}`, opens: (day) => `Mulai ${day}`, closes: (day) => `Berakhir ${day}`, tomorrow: 'Besok', today: 'Hari ini' },
  needs: {
    title: 'Perlu diurus',
    neosia: (date) => `NEOSIA, data ${date}`,
    sipakamase: (date) => `SIPAKAMASE, data ${date}`,
    today: 'hari ini',
    newCourses: (n) => `${inWords(ID_NUMBERS, n)} mata kuliah baru`,
    newCoursesWhy: 'Pilih yang mau dipantau',
    connectNeosia: 'Hubungkan NEOSIA',
    connectNeosiaWhy: 'Jadwal, nilai, dan KRS tampil di sini',
    data: 'Lengkapi data NEOSIA',
    dataOf: (done, total) => `${done} dari ${total} halaman sudah dibaca`,
    payment: 'UKT belum lunas',
    survey: 'Survei dosen belum diisi',
    login: 'Masuk lagi ke SIPAKAMASE',
    loginWhy: 'Datanya berhenti diperbarui',
    conversions: (n) => `${inWords(ID_NUMBERS, n)} kegiatan belum dikonversi`,
    claim: (n) => `${inWords(ID_NUMBERS, n)} nilai MKPK belum di NEOSIA`,
    connectSipakamase: 'Hubungkan SIPAKAMASE',
    connectSipakamaseWhy: 'Kegiatan dan nilai MKPK ikut terpantau',
    later: 'Nanti saja',
  },
  news: { title: 'Kabar baru' },
};

const plural = (n: number, one: string, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;

const en: Ext2TodayWords = {
  week: (date, n) => `${date}, week ${n}`,
  duration: (m) => duration(m, (n) => `${n} hr`, (n) => `${n} min`),
  room: (room) => (/^\d/.test(room) ? `Room ${room}` : room),
  comma,
  days: (n) => `in ${plural(n, 'day')}`,
  lead: {
    now: 'Happening now',
    startsIn: (left) => `Starts in ${left}`,
    left: (left) => `${left} left`,
    ends: (clock) => `Ends ${clock}`,
    next: 'Next class',
    starts: (clock) => `Starts ${clock}`,
    daysLeft: (n) => (n === 0 ? 'Last day' : `${plural(n, 'day')} left`),
    krs: 'KRS is open',
    krsCloses: (date) => `KRS closes ${date}`,
    opened: (date) => `Opened ${date}`,
    closes: (date) => `Closes ${date}`,
    break: 'Semester break',
    breakTitle: 'Enjoy your break',
    breakUntil: (date) => `Until ${date}`,
    breakFrom: (date) => `Since ${date}`,
    due: 'Next deadline',
    over: 'Classes are done today',
    rest: 'Enjoy your evening',
    nextIs: (when, name) => `Next up ${when}, ${name}`,
    tomorrow: 'Tomorrow',
    holiday: 'Holiday',
    noClass: 'No classes today',
    free: 'No deadlines',
  },
  card: {
    attendanceMissing: 'Attendance not recorded',
    attendanceCheck: 'Check attendance',
    attendanceDone: 'Attendance recorded',
    attendanceStatus: { present: 'Present', late: 'Late', excused: 'Excused', absent: 'Absent' },
    attendanceHow: 'Scan the QR code with Sulo on your phone',
    attendanceOpen: 'Open attendance on SIKOLA',
    nextStep: 'Next step',
    krsSent: 'KRS submitted',
    krsWaiting: 'Waiting for your advisor',
    handIn: 'Hand in',
    krs: { pay: 'Pay your UKT first', survey: 'Fill in the survey on NEOSIA', fill: 'Fill in your KRS on NEOSIA', wait: 'Wait for your advisor', check: 'Check your KRS on NEOSIA' },
    survey: 'Survey not filled in',
    surveyWhy: 'Your KHS stays locked until then',
    openNeosia: 'Open NEOSIA',
    openTask: 'View task',
    material: 'New material',
    openMaterial: 'View material',
  },
  tasks: {
    title: 'Your tasks',
    all: 'See all',
    open: (n) => `${n} to do`,
    openFull: (n, day) => `${n} to do, busiest ${day}`,
    none: 'No deadlines',
    more: (n) => plural(n, 'more task'),
    undated: 'No deadline',
    neverTitle: 'No tasks yet',
    neverText: 'Tasks from SIKOLA show up here.',
    emptyTitle: 'No tasks in the next two weeks',
    emptyText: 'New tasks appear here once a lecturer opens them.',
    noneInBreak: 'No tasks during the semester break.',
    day: (date, tasks, events) => comma(date, tasks === 0 ? 'no deadlines' : plural(tasks, 'deadline'), events),
  },
  study: {
    title: 'Your studies',
    gpa: 'GPA',
    credits: (n, of) => `${n} of ${of} credits passed`,
    show: 'Show GPA and MKPK',
    hide: 'Hide GPA and MKPK',
    hidden: 'Hidden',
    unit: 'credits',
    mkpk: 'MKPK',
    mkpkOf: (n) => `of ${n} on transcript`,
    mkpkNoScale: 'on transcript',
    attendance: 'Attendance',
    lowest: (name, percent) => `Lowest ${name} ${percent}`,
    allEven: 'Average of all courses',
    exam: { uts: 'Midterms', uas: 'Final exams' },
    running: 'Now',
    until: (date) => `Until ${date}`,
    dayUnit: (n) => (n === 1 ? 'day' : 'days'),
    weekOf: (n, of) => `Week ${n} of ${of}`,
    quota: 'Credit limit',
    quotaNone: 'Nothing chosen yet',
    quotaTaken: (n) => `${plural(n, 'credit')} chosen`,
    krsOpens: 'KRS opens',
    range: (from, to) => `${from} to ${to}`,
    left: 'Study time left',
    semesterUnit: (n) => (n === 1 ? 'semester' : 'semesters'),
    leftOf: (semester, max) => `Semester ${semester} of ${max} at most`,
    leftMax: (max) => `${max} semesters at most`,
  },
  krs: {
    title: 'KRS checklist',
    dataAt: (date) => `NEOSIA data, ${date}`,
    paid: 'UKT paid',
    unpaid: 'UKT not paid',
    paidUnknown: 'UKT payment',
    survey: 'Lecturer survey',
    surveyDone: 'Filled in',
    notFilled: 'Not filled in',
    quota: (n) => `Limit of ${n} credits`,
    quotaUnknown: 'Credit limit',
    approval: 'Advisor’s approval',
    approvalAfter: (name) => (name ? `${name}, once the KRS is filled in` : 'Once the KRS is filled in'),
    approvalWaiting: (name) => (name ? `Waiting for ${name}` : 'Waiting for approval'),
    check: 'Check on NEOSIA',
    ok: 'Done',
    todo: 'Needs action',
    note: 'You still fill in your KRS on NEOSIA. Confirm it with your advisor (PA) or program head (KPS).',
  },
  dates: { title: 'Important dates', source: (year) => `Academic calendar ${year}`, opens: (day) => `Starts ${day}`, closes: (day) => `Ends ${day}`, tomorrow: 'Tomorrow', today: 'Today' },
  needs: {
    title: 'Needs attention',
    neosia: (date) => `NEOSIA, data from ${date}`,
    sipakamase: (date) => `SIPAKAMASE, data from ${date}`,
    today: 'today',
    newCourses: (n) => `${inWords(EN_NUMBERS, n)} new course${n === 1 ? '' : 's'}`,
    newCoursesWhy: 'Choose the ones to follow',
    connectNeosia: 'Connect NEOSIA',
    connectNeosiaWhy: 'See your schedule, grades and KRS here',
    data: 'Complete your NEOSIA data',
    dataOf: (done, total) => `${done} of ${total} pages read`,
    payment: 'UKT not paid',
    survey: 'Lecturer survey not filled in',
    login: 'Sign in to SIPAKAMASE again',
    loginWhy: 'Its data has stopped updating',
    conversions: (n) => `${inWords(EN_NUMBERS, n)} ${n === 1 ? 'activity' : 'activities'} not converted`,
    claim: (n) => `${inWords(EN_NUMBERS, n)} MKPK ${n === 1 ? 'grade' : 'grades'} not on NEOSIA`,
    connectSipakamase: 'Connect SIPAKAMASE',
    connectSipakamaseWhy: 'Follow your activities and MKPK grades',
    later: 'Not now',
  },
  news: { title: 'New updates' },
};

const WORDS: Record<Locale, Ext2TodayWords> = { id, en };

export function todayWords(locale: Locale): Ext2TodayWords {
  return WORDS[locale];
}
