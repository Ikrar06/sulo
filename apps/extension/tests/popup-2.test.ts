import { describe, expect, it } from 'vitest';
import calendarJson from '@sulo/core/calendar/data/2026-2027.json';
import { calendarFileSchema } from '@sulo/core/calendar/schema';
import { messagesFor, type Locale } from '@sulo/core/i18n';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { todayWords } from '@sulo/core/i18n/ext2-today';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import type { Task } from '@sulo/core/types';
import { attendanceOf, nextClassCard, popupDue, popupGroups, popupHero, popupShape } from '@sulo/core/view/popup-page';
import type { TaskRow } from '@sulo/core/view/popup-view';
import { todayLead, type LeadInput } from '@sulo/core/view/today-lead';

const TZ = 'Asia/Makassar';
const calendar = calendarFileSchema.parse(calendarJson);
/** Monday 16 November 2026 unless told otherwise. */
const at = (hour: number, minute = 0, day = 16, month = 11) => Date.UTC(2026, month - 1, day, hour - 8, minute) / 1000;
const meeting = (over: Partial<LinkedMeeting> = {}) =>
  ({ code: null, name: 'Mekanika Fluida', shortName: null, className: null, sks: 3, weekday: 1, start: '13:00', end: '15:30', room: '105', lecturers: [], displayName: 'Mekanika Fluida', course: { id: 7 }, ...over }) as LinkedMeeting;
const task = (eventId: number, dueAt: number | null, name = `Tugas ${eventId}`): Task => ({ eventId, cmId: eventId, courseId: 7, name, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null });
const row = (eventId: number, dueAt: number | null, name = `Tugas ${eventId}`) => ({ eventId, dueAt, name }) as TaskRow;

const see = (now: number, over: Partial<LeadInput<LinkedMeeting>> = {}, locale: Locale = 'id') => {
  const lead = todayLead<LinkedMeeting>({ now, timeZone: TZ, meetings: [], holidays: [], events: calendar.kegiatan, krs: null, tasks: [], ...over });
  const words = { now, timeZone: TZ, m: messagesFor(locale), w: todayWords(locale), p: popupWords(locale) };
  return { lead, hero: popupHero(lead, words), card: nextClassCard(lead, words) };
};

describe('which shape the popup takes', () => {
  const view = { screen: 'main' as never, onboarded: true, banner: null, syncing: false, lastSyncAt: 1, pendingCount: 0 };
  const calm = { never: false, lingering: false };
  it('puts another account and an unfinished setup first', () => {
    expect(popupShape({ ...view, screen: 'mismatch', pendingCount: 3 }, 'free', calm)).toBe('account');
    expect(popupShape({ ...view, onboarded: false }, 'free', calm)).toBe('setup');
  });
  it('keeps the tasks on screen whatever is wrong', () => {
    for (const banner of [{ kind: 'session_expired', lastSyncAt: 1 }, { kind: 'sikola_action' }, { kind: 'offline' }] as const) expect(popupShape({ ...view, pendingCount: 1, banner }, 'free', calm)).toBe('list');
  });
  it('gives the whole sky to what SIKOLA waits for, only with nothing to list', () => {
    expect(popupShape({ ...view, banner: { kind: 'session_expired', lastSyncAt: 1 } }, 'free', calm)).toBe('blocked');
    expect(popupShape({ ...view, banner: { kind: 'sikola_action' } }, 'class', calm)).toBe('blocked');
    expect(popupShape({ ...view, banner: { kind: 'offline' } }, 'free', calm)).toBe('list');
  });
  it('is all done only when nothing is near, and not before the first task or while one can be taken back', () => {
    expect(popupShape(view, 'next', calm)).toBe('clear');
    expect(popupShape({ ...view, syncing: true, banner: { kind: 'syncing' } }, 'free', calm)).toBe('clear');
    for (const kind of ['class', 'soon', 'krs'] as const) expect(popupShape(view, kind, calm)).toBe('list');
    expect(popupShape(view, 'next', { ...calm, never: true })).toBe('list');
    expect(popupShape(view, 'next', { ...calm, lingering: true })).toBe('list');
  });
  it('shows a skeleton only for the very first check', () => {
    expect(popupShape({ ...view, syncing: true, lastSyncAt: null, banner: { kind: 'syncing' } }, 'free', { ...calm, never: true })).toBe('loading');
  });
});

describe('the title on the sky', () => {
  it('is the class that is going on, with the time to its end', () => {
    expect(see(at(14, 38), { meetings: [meeting()] }).hero).toEqual({ pill: 'Sedang berlangsung', live: true, title: 'Mekanika Fluida', line: 'Ruang 105', side: '52 menit lagi selesai', progress: 98 / 150 });
  });
  it('names a class within the hour, and before that its time', () => {
    expect(see(at(12, 20), { meetings: [meeting()] }).hero).toMatchObject({ pill: 'Mulai 40 menit lagi', title: 'Mekanika Fluida', line: '13.00, Ruang 105', live: false });
    expect(see(at(10), { meetings: [meeting()] }).hero).toMatchObject({ pill: 'Kelas berikutnya', title: 'Mulai 13.00', line: 'Mekanika Fluida, Ruang 105', side: '3 jam lagi' });
    expect(see(at(10), { meetings: [meeting({ room: null })] }, 'en').hero).toMatchObject({ title: expect.stringContaining('13:00'), line: 'Mekanika Fluida' });
  });
  it('is the nearest deadline without a timetable', () => {
    expect(see(at(14), { tasks: [task(1, at(17), 'Logbook pekan 3')] }).hero).toMatchObject({ pill: 'Tenggat terdekat', title: 'Logbook pekan 3', line: 'Hari ini 17.00', side: '3 jam lagi' });
    expect(see(at(14), { tasks: [task(1, at(23, 59, 18))] }).hero).toMatchObject({ line: 'Rabu 23.59', side: '2 hari lagi' });
  });
  it('knows the weekend from a weekday without classes', () => {
    expect(see(at(9, 0, 21), { meetings: [meeting({ start: '07:30' })] }).hero).toMatchObject({ pill: 'Akhir pekan', title: 'Tidak ada kelas', line: 'Kelas berikutnya Senin 07.30' });
    expect(see(at(9, 0, 22), { meetings: [meeting({ start: '07:30' })] }).hero.line).toBe('Kelas berikutnya besok 07.30');
    expect(see(at(9, 0, 17), { meetings: [meeting({ weekday: 3 })] }).hero).toMatchObject({ pill: 'Kelas berikutnya', title: 'Besok 13.00', line: 'Mekanika Fluida, Ruang 105' });
  });
  it('says something in every state, in both languages', () => {
    const krs = { window: { start: '2026-11-10', end: '2026-11-20', caption: null, source: 'neosia' as const }, status: 'empty' as const };
    const holidays = [{ mulai: '2026-11-16', selesai: '2026-11-16', nama: 'Libur contoh' }];
    for (const locale of ['id', 'en'] as const) {
      const kinds = [see(at(9), { krs }, locale), see(at(10, 0, 23, 12), {}, locale), see(at(9), { holidays, meetings: [meeting()] }, locale), see(at(18), { meetings: [meeting()] }, locale), see(at(9), {}, locale)];
      expect(kinds.map((k) => k.lead.kind)).toEqual(['krs', 'break', 'holiday', 'rest', 'free']);
      for (const { hero } of kinds) expect(`${hero.title} ${hero.line ?? ''}`).not.toMatch(/undefined|null|NaN/);
    }
  });
  it('gives the next class to "Semua beres"', () => {
    expect(see(at(9, 0, 17), { meetings: [meeting({ weekday: 3, start: '10:20' })] }).card).toEqual({ title: 'Besok mulai 10.20', line: 'Mekanika Fluida, Ruang 105' });
    expect(see(at(9), { meetings: [meeting()] }).card?.title).toBe('Hari ini mulai 13.00');
    expect(see(at(9)).card).toBeNull();
  });
  it('leads to the attendance of the running class only', () => {
    const rows = [{ courseId: 7, cmid: 70 }];
    expect(attendanceOf(see(at(14), { meetings: [meeting()] }).lead, rows)).toBe(70);
    expect(attendanceOf(see(at(14), { meetings: [meeting({ course: null })] }).lead, rows)).toBeNull();
    expect(attendanceOf(see(at(14), { meetings: [meeting()] }).lead, null)).toBeNull();
    expect(attendanceOf(see(at(10), { meetings: [meeting()] }).lead, rows)).toBeNull();
  });
});

describe('the list', () => {
  const now = at(14);
  it('groups by calendar days and unfolds what is near', () => {
    const groups = popupGroups([row(1, null), row(2, at(23, 59, 30)), row(3, at(9, 0, 24)), row(4, at(8, 0, 19)), row(5, at(0, 1, 17)), row(6, at(20)), row(7, at(13)), row(8, at(17))], now, TZ);
    expect(groups.map((g) => [g.key, g.rows.map((r) => r.eventId), g.open])).toEqual([
      ['overdue', [7], true],
      ['today', [8, 6], true],
      ['tomorrow', [5], true],
      ['week', [4], false],
      ['nextWeek', [3], false],
      ['later', [2], false],
      ['undated', [1], false],
    ]);
  });
  it('unfolds the first group when nothing is near', () => {
    expect(popupGroups([row(1, at(8, 0, 19)), row(2, null)], now, TZ).map((g) => g.open)).toEqual([true, false]);
  });
  it('says when a task is due in two short lines', () => {
    const due = (dueAt: number | null, format: 'both' | 'countdown' = 'both', locale: Locale = 'id') => popupDue(dueAt, format, now, TZ, messagesFor(locale));
    expect(due(at(17))).toEqual({ primary: '17.00', secondary: '3 jam lagi', tone: 'soon', ticking: false });
    expect(due(at(19, 0, 17))).toMatchObject({ primary: '19.00', secondary: 'Selasa', tone: 'plain' });
    expect(due(at(23, 59, 18))).toMatchObject({ primary: 'Rabu', secondary: '23.59' });
    expect(due(at(9, 0, 27))).toMatchObject({ primary: '27 Nov', secondary: '09.00' });
    expect(due(at(9, 0, 14))).toMatchObject({ primary: '2 hari', secondary: 'Sabtu', tone: 'late' });
    // Whole days passed, like the row on "Tugas"; the day of the deadline still stands behind it.
    expect(due(at(23, 59, 14))).toMatchObject({ primary: '1 hari', secondary: 'Sabtu', tone: 'late' });
    expect(due(at(20, 0, 15))).toMatchObject({ primary: '18 jam', secondary: 'Minggu', tone: 'late' });
    expect(due(at(13, 30))).toMatchObject({ primary: '30 menit', secondary: '13.30', tone: 'late' });
    expect(due(at(17), 'countdown')).toMatchObject({ primary: '03:00:00', secondary: '17.00', ticking: true });
    expect(due(at(13), 'countdown')).toMatchObject({ ticking: false, tone: 'late' });
    expect(due(null)).toBeNull();
  });
});
