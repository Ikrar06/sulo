import { describe, expect, it } from 'vitest';
import { bundledCalendar, readCalendar } from '@sulo/core/calendar/remote';
import { holidayOn, holidayRanges } from '@sulo/core/neosia/schedule';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { greet, todayCard, todayLead } from '@sulo/core/view/today-lead';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import type { Task } from '@sulo/core/types';
import { memoryStore } from './helpers';

const TZ = 'Asia/Makassar';
const at = (day: string, clock = '09:00') => Date.parse(`${day}T${clock}:00+08:00`) / 1000;
const config = (themes: unknown) => ({ enabled: true, minIntervalMinutes: 60, message: '', themes, fetchedAt: 1 });
const dayOff = (over: object = {}) => ({ id: 'mendadak', start: '2026-11-18', end: '2026-11-18', holiday: 'Kuliah diliburkan', ...over });

async function calendarWith(themes: unknown) {
  const store = memoryStore();
  await store.set(REMOTE_CONFIG_KEY, config(themes));
  return readCalendar(store);
}

describe('a day off from the config', () => {
  it('is a holiday of the calendar, though the file knows nothing of it', async () => {
    const calendar = await calendarWith([dayOff()]);
    expect(holidayOn(holidayRanges(bundledCalendar()), '2026-11-18')).toBeNull();
    expect(holidayOn(holidayRanges(calendar), '2026-11-18')).toBe('Kuliah diliburkan');
    expect(holidayOn(holidayRanges(calendar), '2026-11-19')).toBeNull();
  });

  it('takes the place of the holidays inside its days, and leaves the others', async () => {
    const known = bundledCalendar().libur_nasional[0]!;
    const calendar = await calendarWith([dayOff({ start: known.mulai, end: known.selesai, holiday: 'Nama dari Sulo' })]);
    expect(calendar.libur_nasional).toHaveLength(bundledCalendar().libur_nasional.length);
    expect(holidayOn(holidayRanges(calendar), known.mulai)).toBe('Nama dari Sulo');
  });

  it('is gone with the config, and a config that says nothing changes nothing', async () => {
    for (const themes of [undefined, [], 'x', [dayOff({ holiday: 5 })]]) expect(await calendarWith(themes)).toEqual(bundledCalendar());
  });
});

const meeting = { code: null, name: 'Perencanaan Wilayah', weekday: 5, start: '10:20', end: '12:00', room: '105', lecturers: [], displayName: 'Perencanaan Wilayah', course: { id: 3 } } as unknown as LinkedMeeting;
const task = (id: number, dueAt: number): Task => ({ eventId: id, cmId: id, courseId: 3, name: `Tugas ${id}`, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0 }) as unknown as Task;
const words = { title: { id: 'Selamat Idulfitri', en: 'Happy Eid' }, line: { id: 'Mohon maaf lahir dan batin', en: 'Wishing you a joyful day' } };
const holidays = [{ mulai: '2026-11-18', selesai: '2026-11-18', nama: 'Hari Raya' }];
const see = (over: Partial<Parameters<typeof todayLead<LinkedMeeting>>[0]> = {}, now = at('2026-11-18')) => {
  const input = { now, timeZone: TZ, meetings: [meeting], holidays, events: [], krs: null, tasks: [], greeted: true, ...over };
  const lead = greet(todayLead<LinkedMeeting>(input), words, 'id');
  return { lead, card: todayCard(lead, { now, timeZone: TZ, tasks: input.tasks, presensi: null, neosia: null }) };
};

describe('the greeting on an empty day', () => {
  it('stands in for the title and keeps the next class as the card', () => {
    const { lead, card } = see();
    expect(lead).toEqual({ kind: 'greeting', day: 'holiday', title: 'Selamat Idulfitri', line: 'Mohon maaf lahir dan batin', next: { meeting, day: '2026-11-20' } });
    expect(card).toEqual({ kind: 'class' });
    expect(see({ holidays: [] }).lead).toMatchObject({ kind: 'greeting', day: 'free', next: { day: '2026-11-20' } });
  });
  it('gives the card to a task that is due today, or when there is no class to name', () => {
    expect(see({ tasks: [task(1, at('2026-11-18', '20:00'))] }).card).toMatchObject({ kind: 'task' });
    expect(see({ tasks: [task(1, at('2026-11-19', '20:00'))] }).card).toEqual({ kind: 'class' });
    expect(see({ meetings: [] }).card).toBeNull();
  });
  it('never covers a class, a deadline, the KRS or a day that had classes', () => {
    expect(see({ holidays: [] }, at('2026-11-20', '10:30')).lead.kind).toBe('class');
    expect(see({ holidays: [] }, at('2026-11-20', '18:00')).lead.kind).toBe('rest');
    expect(see({ holidays: [], tasks: [task(1, at('2026-11-18', '20:00'))] }).lead.kind).toBe('due');
    expect(see({ meetings: [], holidays: [], tasks: [task(1, at('2026-11-20', '20:00'))] }).lead.kind).toBe('nearest');
  });
  it('greets on a holiday without a timetable too, with the nearest task as the card', () => {
    const { lead, card } = see({ meetings: [], tasks: [task(1, at('2026-11-20', '20:00'))] });
    expect(lead).toMatchObject({ kind: 'greeting', day: 'holiday', next: null });
    expect(card).toMatchObject({ kind: 'task' });
  });
  it('is not there without one', () => {
    const lead = todayLead<LinkedMeeting>({ now: at('2026-11-18'), timeZone: TZ, meetings: [meeting], holidays, events: [], krs: null, tasks: [] });
    expect(greet(lead, null, 'id')).toBe(lead);
  });
});
