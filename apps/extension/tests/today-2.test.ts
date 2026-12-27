import { describe, expect, it } from 'vitest';
import calendarJson from '@sulo/core/calendar/data/2026-2027.json';
import { calendarFileSchema } from '@sulo/core/calendar/schema';
import type { LoadDay } from '@sulo/core/dashboard/load-map';
import { messagesFor } from '@sulo/core/i18n';
import type { SipakamaseSummary } from '@sulo/core/mkpk/sipakamase-summary';
import type { ClassMeeting } from '@sulo/core/neosia/view';
import type { SessionRow } from '@sulo/core/presensi/types';
import type { Change, Task } from '@sulo/core/types';
import { changePicture } from '@sulo/core/view/change-kind';
import { attendanceNow, krsStep, namedTask, semesterBreak, todayCard, todayLead, type LeadInput } from '@sulo/core/view/today-lead';
import { dueLabel, dueWithClock, fullestDay, importantDates, needsList, nextExam, studyTiles, type NeedsInput, type TilesInput } from '@sulo/core/view/today-parts';

const TZ = 'Asia/Makassar';
const calendar = calendarFileSchema.parse(calendarJson);
/** Monday 16 November 2026 unless told otherwise. */
const at = (hour: number, minute = 0, day = 16, month = 11, year = 2026) => Date.UTC(year, month - 1, day, hour - 8, minute) / 1000;

type Meeting = ClassMeeting & { course: { id: number } | null };
const meeting = (over: Partial<Meeting> = {}): Meeting => ({ code: null, name: 'Mekanika Fluida', shortName: null, className: null, sks: 3, weekday: 1, start: '13:00', end: '15:30', room: '105', lecturers: [], course: { id: 7 }, ...over });
const task = (eventId: number, dueAt: number | null, name = `Tugas ${eventId}`): Task => ({ eventId, cmId: eventId, courseId: 7, name, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null });
const lead = (over: Partial<LeadInput<Meeting>> = {}) => todayLead<Meeting>({ now: at(13, 48), timeZone: TZ, meetings: [], holidays: [], events: calendar.kegiatan, krs: null, tasks: [], ...over });

describe('the title of Hari ini', () => {
  it('is the running class, with the time to its end', () => {
    expect(lead({ meetings: [meeting()] })).toMatchObject({ kind: 'class', started: true, minutesLeft: 102, progress: 0.32 });
  });
  it('counts a class as now ten minutes early, and names the next one within the hour', () => {
    expect(lead({ now: at(12, 51), meetings: [meeting()] })).toMatchObject({ kind: 'class', started: false, minutesLeft: 9, progress: 0 });
    expect(lead({ now: at(12, 0), meetings: [meeting()] })).toMatchObject({ kind: 'soon', minutesLeft: 60 });
    expect(lead({ now: at(11, 59), meetings: [meeting()] })).toMatchObject({ kind: 'later' });
  });
  it('puts a class before the KRS, and the KRS before a deadline', () => {
    const krs = { window: { start: '2026-11-10', end: '2026-11-20', caption: null, source: 'neosia' as const }, status: 'empty' as const };
    const tasks = [task(1, at(17))];
    expect(lead({ krs, tasks, meetings: [meeting()] }).kind).toBe('class');
    expect(lead({ krs, tasks })).toMatchObject({ kind: 'krs', span: { daysLeft: 4, progress: 0.6 } });
    expect(lead({ krs: { ...krs, status: 'approved' }, tasks }).kind).toBe('due');
    expect(lead({ now: at(9, 0, 21), krs, tasks: [] }).kind).toBe('free');
  });
  it('is the nearest deadline of today, never one that has passed', () => {
    expect(lead({ tasks: [task(1, at(20)), task(2, at(17)), task(3, at(9))] })).toMatchObject({ kind: 'due', task: { eventId: 2 } });
  });
  it('is the semester break with the days left, but a deadline today comes first', () => {
    const now = at(10, 0, 23, 12);
    expect(lead({ now })).toMatchObject({ kind: 'break', span: { start: '2026-12-07', end: '2027-02-13', daysLeft: 52 } });
    expect(lead({ now, tasks: [task(1, at(20, 0, 23, 12))] }).kind).toBe('due');
  });
  it('says the classes are over, with the next one', () => {
    expect(lead({ now: at(16), meetings: [meeting(), meeting({ weekday: 3, start: '08:00', end: '10:00' })] })).toMatchObject({ kind: 'rest', next: { day: '2026-11-18' } });
  });
  it('is the next class on a day without one, skipping holidays', () => {
    const meetings = [meeting({ weekday: 3 })];
    expect(lead({ meetings })).toMatchObject({ kind: 'next', day: '2026-11-18' });
    expect(lead({ meetings, holidays: [{ mulai: '2026-11-18', selesai: '2026-11-18', nama: 'Libur' }] })).toMatchObject({ kind: 'next', day: '2026-11-25' });
  });
  it('names a holiday that takes classes away, but not without a timetable or in a break', () => {
    const holidays = [{ mulai: '2026-11-16', selesai: '2026-11-16', nama: 'Hari Contoh' }];
    expect(lead({ holidays, meetings: [meeting(), meeting({ weekday: 3 })], tasks: [task(1, at(17))] })).toMatchObject({ kind: 'holiday', name: 'Hari Contoh', next: { day: '2026-11-18' } });
    expect(lead({ holidays }).kind).toBe('free');
    const now = at(10, 0, 23, 12);
    expect(lead({ now, meetings: [meeting({ weekday: 3 })], holidays: [{ mulai: '2026-12-07', selesai: '2027-02-13', nama: 'Libur' }] }).kind).toBe('break');
  });
  it('never speaks of classes without NEOSIA', () => {
    expect(lead({ tasks: [task(1, at(9, 0, 20))] })).toMatchObject({ kind: 'nearest', task: { eventId: 1 } });
    expect(lead().kind).toBe('free');
  });
  it('does not call one day off a break', () => {
    expect(semesterBreak([{ kategori: 'libur', mulai: '2026-11-16', selesai: '2026-11-16', perkiraan: false }], '2026-11-16')).toBeNull();
  });
});

describe('the glass card', () => {
  const recap = { fetchedAt: at(8), rows: [{ courseId: 7, cmid: 70, taken: 9, points: null, percent: 90 }] };
  const session = (over: Partial<SessionRow> = {}): SessionRow => ({ dateText: '', timeText: '', at: at(13), description: '', status: 'present', statusText: 'Hadir', points: null, remarks: '', ...over });
  const base = { now: at(13, 48), timeZone: TZ, tasks: [task(1, at(17)), task(2, at(20))], presensi: { recap, details: {} }, neosia: null };
  const running = lead({ meetings: [meeting()] });

  it('says attendance is missing only from a list read after the class began', () => {
    const read = (fetchedAt: number, sessions: SessionRow[]) => attendanceNow({ 70: { fetchedAt, sessions } }, 70, at(13), TZ).state;
    expect(read(at(12, 59), [])).toBe('unknown');
    expect(read(at(13, 20), [session({ at: at(13, 0, 9) })])).toBe('missing');
    expect(read(at(13, 20), [session()])).toBe('recorded');
    expect(read(at(13, 20), [session({ status: 'unknown' })])).toBe('unknown');
    expect(attendanceNow(undefined, 70, at(13), TZ).state).toBe('unknown');
  });
  it('is the attendance of the running class, else the nearest task', () => {
    expect(todayCard(running, base)).toEqual({ kind: 'attendance', cmid: 70, state: 'unknown', status: null });
    expect(todayCard(running, { ...base, presensi: { recap, details: { 70: { fetchedAt: at(13, 20), sessions: [session()] } } } })).toMatchObject({ kind: 'attendance', state: 'recorded' });
    expect(todayCard(running, { ...base, presensi: null })).toMatchObject({ kind: 'task' });
  });
  it('gives its place to a deadline within three hours once attendance is settled', () => {
    const after = (status: SessionRow['status'], due: number) => todayCard(running, { ...base, tasks: [task(1, due)], presensi: { recap, details: { 70: { fetchedAt: at(13, 20), sessions: [session({ status })] } } } });
    expect(after('present', at(16, 48))).toMatchObject({ kind: 'task' });
    expect(after('late', at(16))).toMatchObject({ kind: 'task' });
    expect(after('present', at(16, 49))).toMatchObject({ kind: 'attendance', status: 'present' });
    expect(after('absent', at(16))).toMatchObject({ kind: 'attendance', status: 'absent' });
  });
  it('names what the lecturer just put there, for the class about to start or already attended', () => {
    const newMaterial = (id: number) => (id === 7 ? 'Modul 6' : null);
    const soon = lead({ now: at(12, 15), meetings: [meeting()] });
    const here = { ...base, now: at(12, 15), newMaterial };
    expect(todayCard(soon, { ...here, tasks: [task(1, at(9, 0, 17))] })).toEqual({ kind: 'material', courseId: 7, name: 'Modul 6' });
    expect(todayCard(soon, { ...here, tasks: [task(1, at(15))] })).toMatchObject({ kind: 'task' });
    expect(todayCard(soon, { ...here, newMaterial: () => null, tasks: [task(1, at(9, 0, 17))] })).toMatchObject({ kind: 'task' });
    const attended = (status: SessionRow['status']) => todayCard(running, { ...base, tasks: [], newMaterial, presensi: { recap, details: { 70: { fetchedAt: at(13, 20), sessions: [session({ status })] } } } });
    expect(attended('present')).toMatchObject({ kind: 'material' });
    expect(attended('absent')).toMatchObject({ kind: 'attendance' });
  });
  it('names one task at most, so the list below can leave it out', () => {
    const due = lead({ tasks: base.tasks });
    expect(namedTask(due, todayCard(due, base))).toBe(1);
    expect(namedTask(lead(), todayCard(lead(), base))).toBe(1);
    expect(namedTask(running, todayCard(running, base))).toBeNull();
    expect(namedTask(lead(), null)).toBeNull();
  });
  it('does not repeat the title', () => {
    expect(todayCard(lead({ tasks: base.tasks }), base)).toMatchObject({ kind: 'task', task: { eventId: 2 } });
  });
  it('leaves out a deadline more than a week away', () => {
    expect(todayCard(lead(), { ...base, tasks: [task(1, at(9, 0, 23))] })).toMatchObject({ kind: 'task' });
    expect(todayCard(lead(), { ...base, tasks: [task(1, at(9, 0, 24))] })).toBeNull();
  });
  it('walks through the KRS in order', () => {
    expect(krsStep({ paid: false, surveyFilled: false, status: 'empty' })).toBe('pay');
    expect(krsStep({ paid: true, surveyFilled: false, status: 'empty' })).toBe('survey');
    expect(krsStep({ paid: null, surveyFilled: null, status: 'empty' })).toBe('fill');
    expect(krsStep({ paid: true, surveyFilled: true, status: 'submitted' })).toBe('wait');
    expect(krsStep({ paid: null, surveyFilled: null, status: null })).toBe('check');
  });
});

describe('days and times of tasks', () => {
  const day = (dateKey: string, n: number): LoadDay => ({ dateKey, tasks: Array.from({ length: n }, (_, i) => task(i, 1)), events: [], level: 0 });
  it('names a day as full from three tasks, the earlier one on a tie', () => {
    expect(fullestDay([day('a', 2), day('b', 1)])).toBeNull();
    expect(fullestDay([day('a', 2), day('b', 3), day('c', 3)])?.dateKey).toBe('b');
    expect(fullestDay([day('b', 3), day('c', 5)])?.dateKey).toBe('c');
  });
  it('writes the time shorter the further it is', () => {
    const id = messagesFor('id');
    const now = at(13, 48);
    expect(dueLabel(at(9, 0, 14), now, TZ, id)).toBe('Terlambat 2 hari');
    expect(dueLabel(at(17), now, TZ, id)).toBe('Hari ini 17.00');
    expect(dueLabel(at(23, 59, 17), now, TZ, id)).toBe('Besok 23.59');
    expect(dueLabel(at(9, 0, 18), now, TZ, id)).toBe('Rabu');
    expect(dueLabel(at(9, 0, 27), now, TZ, id)).toBe('27 Nov');
    expect(dueLabel(at(9, 0, 18), now, TZ, messagesFor('en'))).toBe('Wednesday');
    expect(dueWithClock(at(9, 0, 18), now, TZ, id)).toBe('Rabu 09.00');
    expect(dueWithClock(at(9, 0, 27), now, TZ, id)).toBe('27 Nov 09.00');
  });
});

describe('study cards', () => {
  const profile = { semester: 5, sksPassed: 86, ipk: 3.5, ips: null, masaStudi: { maksimal: 14, sisa: 10 } };
  const mkpk = { applies: true, passed: [], passedSks: 8, enrolled: [], enrolledSks: 0, offered: [], transcriptAt: 1, krsAt: 1 };
  const base: TilesInput = { today: '2026-11-16', calendar, season: 'teaching', neosia: { profile, quota: { max: 24, available: 24 }, mkpk, load: 20 }, sksTarget: 144, krsWindow: { start: '2027-01-03', end: '2027-02-12', caption: null, source: 'calendar' }, attendance: { average: 92, lowest: null } };
  const kinds = (over: Partial<TilesInput>) => studyTiles({ ...base, ...over }).map((t) => t.kind);
  it('follow the season', () => {
    expect(kinds({})).toEqual(['gpa', 'mkpk', 'attendance', 'exam']);
    expect(kinds({ season: 'krs', today: '2027-01-04' })).toEqual(['gpa', 'mkpk', 'quota', 'studyLeft']);
    expect(kinds({ season: 'break', today: '2026-12-23' })).toEqual(['gpa', 'mkpk', 'krsOpens', 'studyLeft']);
  });
  it('leave out what is not known or does not apply', () => {
    expect(kinds({ neosia: null })).toEqual(['attendance', 'exam']);
    expect(kinds({ neosia: { profile: null, quota: null, mkpk: { ...mkpk, transcriptAt: null }, load: null }, attendance: null })).toEqual(['exam']);
    expect(kinds({ neosia: { ...base.neosia!, load: 'none' } })).not.toContain('mkpk');
  });
  it('count the days to the exam, and none while it runs', () => {
    expect(nextExam(calendar, '2026-11-16')).toMatchObject({ exam: 'uas', daysLeft: 14, week: { n: 14, of: 16 } });
    expect(nextExam(calendar, '2026-10-06')).toMatchObject({ exam: 'uts', daysLeft: 0, end: '2026-10-09' });
  });
});

describe('to take care of', () => {
  const sipakamase: Pick<SipakamaseSummary, 'connected' | 'state' | 'unconvertedActivities' | 'notInNeosia'> = { connected: true, state: 'live', unconvertedActivities: 2, notInNeosia: [] };
  const base: NeedsInput = { newCourses: 0, inviteNeosia: false, neosiaData: { done: 2, total: 2, complete: true }, paid: null, surveyFilled: false, krsNear: false, told: new Set(), sipakamase, inviteSipakamase: false };
  it('lists what is known to be open, not what is unknown', () => {
    expect(needsList(base).map((n) => n.kind)).toEqual(['survey', 'conversions']);
    expect(needsList({ ...base, surveyFilled: null, paid: false, sipakamase: { ...sipakamase, connected: false } })).toEqual([]);
    expect(needsList({ ...base, krsNear: true, paid: false }).map((n) => n.kind)).toContain('payment');
  });
  it('puts new courses first: their tasks are not followed yet', () => {
    expect(needsList({ ...base, newCourses: 2 })[0]).toEqual({ kind: 'newCourses', n: 2 });
  });
  it('does not say twice what the card says, and stays short', () => {
    expect(needsList({ ...base, told: new Set(['survey'] as const) }).map((n) => n.kind)).toEqual(['conversions']);
    expect(needsList({ ...base, inviteNeosia: true, inviteSipakamase: true, sipakamase: { ...sipakamase, state: 'needs_login' } })).toHaveLength(3);
  });
});

describe('important dates', () => {
  it('gives the end of what runs and the start of what comes, without the break itself', () => {
    const dates = importantDates(calendar, '2026-12-23');
    expect(dates.map((d) => [d.date, d.edge, d.daysLeft])).toEqual([
      ['2026-12-27', 'closes', 4],
      ['2026-12-31', null, 8],
      ['2027-01-02', 'opens', 10],
    ]);
  });
});

describe('pictures of changes', () => {
  it('has one for every kind', () => {
    const note = { subject: 's' } as never;
    expect(changePicture({ kind: 'neosia_grade', courseId: null, key: 'k', name: 'n' })).toBe('grade');
    expect(changePicture({ kind: 'due_changed', courseId: 1 } as Change)).toBe('time');
    expect(changePicture({ kind: 'forum', courseId: 1, notification: note })).toBe('announcement');
    expect(changePicture({ kind: 'added', courseId: 1, cmId: 1, module: 'resource', name: 'n', url: null } as Change)).toBe('material');
    expect(changePicture({ kind: 'added', courseId: 1, cmId: 1, module: 'assign', name: 'n', url: null } as Change)).toBe('task');
    expect(changePicture({ kind: 'other_notification', courseId: null, notification: note })).toBe('other');
  });
});
