import { describe, expect, it } from 'vitest';
import { DEFAULT_GROUP_FILTER } from '@sulo/core/calendar/groups';
import type { CalendarFile } from '@sulo/core/calendar/schema';
import { calendarWords } from '@sulo/core/i18n/ext2-calendar';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import type { SessionRow } from '@sulo/core/presensi/types';
import { CALENDAR_KINDS, calendarDays, kindsShown, likelyCourses, listDays, monthWeeks, nextRows, turned, weekLine, weekView, withKind, type DueTask, type Facts } from '@sulo/core/view/calendar-page';

const TZ = 'Asia/Makassar';
const at = (day: string, clock: string) => Date.parse(`${day}T${clock}:00+08:00`) / 1000;
const event = (id: string, kategori: string, mulai: string, selesai: string | null, more: object = {}) => ({ id, kategori, judul: id, mulai, selesai, semester: 'awal', audiens: 'mahasiswa', jenjang: ['semua'], perkiraan: false, ujung_terbuka: false, status_verifikasi: 'cocok_ics_pdf', nilai_lain: [], rincian: [], catatan: '', ...more });
const mondays = (first: string, n: number) => Array.from({ length: n }, (_, i) => ({ nomor: i + 1, mulai: new Date(Date.parse(first) + i * 7 * 86_400_000).toISOString().slice(0, 10) }));

// Week 1 is 31 August; Monday 16 November 2026 is in week 12 of 14, the exams begin on the 30th.
const calendar = {
  tahun_ajaran: '2026/2027',
  berlaku_sampai: '2027-06-30',
  kegiatan: [
    event('uas', 'uas', '2026-11-30', '2026-12-05'),
    event('krs', 'krs', '2026-11-10', '2027-01-20'),
    event('libur', 'libur', '2026-12-07', '2027-02-12'),
    event('kkn', 'kkn', '2026-12-01', '2027-02-28', { perkiraan: true }),
    event('maba', 'penerimaan', '2026-11-16', '2026-11-20', { audiens: 'calon_mahasiswa' }),
  ],
  libur_nasional: [{ id: 'contoh', nama: 'Hari libur contoh', mulai: '2026-11-25', selesai: '2026-11-25', jenis: 'libur_nasional', status_verifikasi: 'cocok_skb', catatan: '' }],
  pekan: { awal: { pekan: mondays('2026-08-31', 14), dikecualikan: [], uts_pekan: 8, uas_pekan: 14, catatan: '' }, akhir: null },
} as unknown as CalendarFile;
const meeting = (key: string, weekday: number, start: string, end: string, course: number | null = null) => ({ key, name: key, displayName: key, weekday, start, end, room: null, lecturers: [], optedOut: false, color: 1, course: course === null ? null : { id: course } }) as unknown as LinkedMeeting;
const task = (eventId: number, day: string, clock: string): DueTask => ({ eventId, name: `t${eventId}`, courseName: 'Statistika', own: false, dueAt: at(day, clock) });
const facts = (more: Partial<Facts> = {}): Facts => ({
  calendar,
  tasks: [task(1, '2026-11-16', '17:00'), task(2, '2026-11-17', '23:59'), task(3, '2026-12-02', '08:00')],
  meetings: [meeting('Etika', 1, '07:30', '09:10', 5), meeting('Fluida', 1, '13:00', '14:40'), meeting('Statistika', 3, '08:00', '09:40')],
  sessions: new Map([[5, [{ at: at('2026-11-16', '07:30'), status: 'present' } as SessionRow]]]),
  now: at('2026-11-16', '13:48'),
  timeZone: TZ,
  ...more,
});
const ALL = new Set(CALENDAR_KINDS);

describe('a day', () => {
  it('lays classes and deadlines in one line, by their time', () => {
    const { timed, dated } = calendarDays(facts()).on('2026-11-16');
    expect(timed.map((r) => (r.kind === 'class' ? [r.meeting.key, r.now, r.past, r.status] : [r.task.eventId]))).toEqual([['Etika', false, true, 'present'], ['Fluida', true, false, null], [1]]);
    // What lasts for weeks stands under its day; what only applicants need stands nowhere.
    expect(dated.map((r) => r.id)).toEqual(['krs']);
  });
  it('keeps a class that falls on a holiday, and says so', () => {
    const { timed, dated } = calendarDays(facts()).on('2026-11-25');
    expect(timed).toMatchObject([{ kind: 'class', holiday: 'Hari libur contoh' }]);
    expect(dated.map((r) => r.id)).toEqual(['contoh', 'krs']);
  });
  it('has no classes outside the teaching weeks', () => {
    const days = calendarDays(facts());
    expect(days.on('2026-12-07').timed).toEqual([]);
    expect(days.taught('2026-11-30')).toBe(true);
    // Once the listed weeks are over: not in the break, and after it as nobody knows better.
    const later = calendarDays(facts({ now: at('2026-12-08', '08:00') }));
    expect(['2026-11-16', '2026-12-08', '2027-02-15'].map(later.taught)).toEqual([true, false, true]);
    const unlisted = calendarDays(facts({ calendar: { ...calendar, pekan: { awal: null, akhir: null } } }));
    expect(['2026-11-16', '2026-12-08'].map(unlisted.taught)).toEqual([true, false]);
  });
});

describe('the month', () => {
  it('marks deadlines, holidays, classes and exams, never what runs for weeks', () => {
    const weeks = monthWeeks('2026-11', calendarDays(facts()), ALL);
    expect(weeks[3]!.cells[0]).toMatchObject({ day: '2026-11-16', inMonth: true, classes: 2, tasks: [{ eventId: 1 }] });
    expect(weeks[4]!.cells[2]!.holiday?.id).toBe('contoh');
    expect(weeks.flatMap((w) => w.bars).map((b) => [b.event.id, b.from, b.to])).toEqual([['uas', 0, 5]]);
  });
  it('hides what the legend switches off', () => {
    const weeks = monthWeeks('2026-11', calendarDays(facts()), new Set(['akademik']));
    expect(weeks.flatMap((w) => w.bars)).toEqual([]);
    expect(weeks[3]!.cells[0]).toMatchObject({ classes: 0, tasks: [] });
  });
  it('turns to the first day, and back to today', () => {
    expect(turned('2026-11-16', 1, 'month', '2026-11-16')).toBe('2026-12-01');
    expect(turned('2026-12-01', -1, 'month', '2026-11-16')).toBe('2026-11-16');
    expect(turned('2026-11-18', 1, 'week', '2026-11-18')).toBe('2026-11-23');
    expect(turned('2026-11-23', -1, 'week', '2026-11-18')).toBe('2026-11-18');
  });
});

describe('the legend', () => {
  it('is the filter of 1.2.0 with fewer kinds, and shows classes', () => {
    expect([...kindsShown(DEFAULT_GROUP_FILTER, true)].sort()).toEqual([...CALENDAR_KINDS].sort());
    expect(kindsShown(DEFAULT_GROUP_FILTER, false).has('kuliah')).toBe(false);
    const off = withKind(DEFAULT_GROUP_FILTER, 'akademik', false);
    expect(off).toMatchObject({ akademik: false, administrasi: false, wisuda: false, ujian: true, tugas: true });
    expect(kindsShown(off, false).has('akademik')).toBe(false);
  });
});

describe('the line under the title', () => {
  it('speaks of the chosen day', () => {
    expect(weekLine(calendar, '2026-11-16')).toMatchObject({ kind: 'week', nomor: 12, total: 14 });
    expect(weekLine(calendar, '2026-08-01')).toMatchObject({ kind: 'before', startsOn: '2026-08-31' });
    expect(weekLine(calendar, '2027-01-04')).toEqual({ kind: 'break' });
    expect(weekLine(calendar, '2027-07-01')).toEqual({ kind: 'expired' });
  });
});

describe('what comes next', () => {
  it('counts from today and starts after the chosen day', () => {
    const f = facts();
    const next = (day: string) => nextRows(f, calendarDays(f), day, ALL).map((r) => (r.kind === 'task' ? r.task.eventId : [r.event.id, r.daysLeft]));
    expect(next('2026-11-16')).toEqual([2, ['uas', 14], 3, ['libur', 21]]);
    expect(next('2026-11-01')).toEqual(next('2026-11-16'));
    expect(next('2026-12-02')).toEqual([['libur', 21]]);
  });
});

describe('the list', () => {
  const days = calendarDays(facts());
  it('starts at today, and leaves out empty days', () => {
    const list = listDays('2026-11', days, calendar, ALL);
    expect(list.slice(0, 3).map((x) => x.day)).toEqual(['2026-11-16', '2026-11-17', '2026-11-18']);
    expect(list[0]!.dated.map((r) => r.id)).toEqual(['krs']);
    expect(list[1]!.dated).toEqual([]);
    expect(list.at(-1)!.day).toBe('2026-11-30');
  });
  it('goes on to the end of the campus calendar with only its dates, estimates included', () => {
    expect(listDays('2026-11', days, calendar, new Set(['akademik'])).map((x) => x.day)).toEqual(['2026-11-16', '2026-12-01']);
    expect(listDays('2026-11', days, calendar, new Set(['libur'])).flatMap((x) => x.dated.map((r) => r.id))).toEqual(['contoh', 'libur']);
  });
});

describe('the week', () => {
  it('has the timetable’s own hours, and thin weekends', () => {
    const week = weekView('2026-11-18', days(), facts().meetings);
    expect([week.start, week.end]).toEqual([7 * 60, 16 * 60]);
    expect(week.columns.map((c) => c.narrow)).toEqual([false, false, false, false, false, true, true]);
    expect(week.columns[0]!.blocks.map((b) => [b.row.meeting.key, b.top, b.height])).toEqual([['Etika', 27, 90], ['Fluida', 324, 90]]);
    expect(week.columns[0]!.timed).toHaveLength(3);
  });
  function days() {
    return calendarDays(facts());
  }
});

describe('a class without a course', () => {
  it('offers the most alike first', () => {
    const names = likelyCourses('Statistika Terapan', [{ name: 'Mekanika Fluida' }, { name: 'Hidrologi Terapan' }, { name: 'Statistika Terapan A' }]).map((c) => c.name);
    expect(names).toEqual(['Statistika Terapan A', 'Hidrologi Terapan', 'Mekanika Fluida']);
  });
});

describe('words', () => {
  it('count, and name nothing that is not there', () => {
    const w = calendarWords('id');
    expect(w.tasksAndFiles(4, 12)).toBe('4 tugas, 12 file');
    expect(w.tasksAndFiles(0, 0)).toBe('Belum ada tugas');
    expect(w.daysLeft(1)).toBe('besok');
    expect(w.dueOf(null)).toBe('Tenggat, tugas sendiri');
  });
});
