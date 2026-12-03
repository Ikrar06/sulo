import { describe, expect, it } from 'vitest';
import { showInvite } from '@sulo/core/neosia/invite';
import { classNow, classesToday, nextClass } from '@sulo/core/neosia/today';
import type { ClassMeeting } from '@sulo/core/neosia/view';

const m = (weekday: number, start: string, end: string, name = 'X'): ClassMeeting => ({ code: null, name, shortName: null, className: null, sks: 2, weekday, start, end, room: null, lecturers: [] });

describe('Kuliah hari ini', () => {
  // 2026-11-16 is a Monday.
  const meetings = [m(1, '07:30', '10:00', 'pagi'), m(1, '13:00', '14:40', 'siang'), m(2, '08:00', '10:00', 'selasa')];
  it("lists today's classes, hiding those already over", () => {
    expect(classesToday(meetings, '2026-11-16', 9 * 60, []).map((x) => x.name)).toEqual(['pagi', 'siang']);
    expect(classesToday(meetings, '2026-11-16', 10 * 60, []).map((x) => x.name)).toEqual(['siang']);
    expect(classesToday(meetings, '2026-11-16', 15 * 60, [])).toEqual([]);
  });
  it('shows nothing on an academic-calendar holiday', () => {
    expect(classesToday(meetings, '2026-11-16', 6 * 60, [{ mulai: '2026-11-16', selesai: '2026-11-16', nama: 'Libur' }])).toEqual([]);
  });
});

describe('Kelas sekarang', () => {
  // 2026-11-16 is a Monday.
  const meetings = [m(1, '07:30', '10:00', 'pagi'), m(1, '09:30', '11:00', 'tumpuk'), m(1, '13:00', '14:40', 'siang'), m(2, '08:00', '10:00', 'selasa')];
  const at = (h: number, min: number, holidays: { mulai: string; selesai: string; nama: string }[] = []) => classNow(meetings, '2026-11-16', h * 60 + min, holidays)?.name ?? null;
  it('is the class running at this minute, from ten minutes before it starts until it ends', () => {
    expect(at(7, 19)).toBe(null);
    expect(at(7, 20)).toBe('pagi');
    expect(at(9, 0)).toBe('pagi');
    expect(at(14, 39)).toBe('siang');
    expect(at(14, 40)).toBe(null);
    expect(at(12, 0)).toBe(null);
  });
  it('picks the one that started last when two overlap', () => {
    expect(at(9, 45)).toBe('tumpuk');
  });
  it('is nothing on a holiday or another day', () => {
    expect(at(9, 0, [{ mulai: '2026-11-16', selesai: '2026-11-16', nama: 'Libur' }])).toBe(null);
    expect(classNow(meetings, '2026-11-18', 9 * 60, [])).toBe(null);
  });
});

describe('NEOSIA invite card', () => {
  const DAY = 86_400;
  const base = { moduleOn: false, dismissedAt: null, now: 100 * DAY, today: '2026-11-18', krsWindows: [{ mulai: '2027-01-03', selesai: '2027-02-12' }], dismissedDay: null };
  it('shows while the module is off and it was never dismissed; never while on', () => {
    expect(showInvite(base)).toBe(true);
    expect(showInvite({ ...base, moduleOn: true })).toBe(false);
  });
  it('"Nanti saja" hides it for 30 days', () => {
    expect(showInvite({ ...base, dismissedAt: base.now - 29 * DAY, dismissedDay: '2026-10-20' })).toBe(false);
    expect(showInvite({ ...base, dismissedAt: base.now - 30 * DAY, dismissedDay: '2026-10-19' })).toBe(true);
  });
  it('comes back 14 days before a KRS window, unless dismissed again since then', () => {
    expect(showInvite({ ...base, today: '2026-12-20', dismissedAt: base.now - 5 * DAY, dismissedDay: '2026-12-15' })).toBe(true);
    expect(showInvite({ ...base, today: '2026-12-22', dismissedAt: base.now - 1 * DAY, dismissedDay: '2026-12-21' })).toBe(false);
    expect(showInvite({ ...base, today: '2026-12-19', dismissedAt: base.now - 5 * DAY, dismissedDay: '2026-12-14' })).toBe(false);
  });
});

describe('Kuliah berikutnya', () => {
  // 2026-11-18 is a Wednesday; classes on Monday 07.30 and Wednesday 07.50.
  const meetings = [m(1, '07:30', '10:00', 'senin'), m(3, '07:50', '09:30', 'magang')];
  it('the nearest class after now, later today first', () => {
    expect(nextClass(meetings, '2026-11-18', 6 * 60, [])).toEqual({ meeting: meetings[1], day: '2026-11-18' });
    expect(nextClass(meetings, '2026-11-18', 8 * 60, [])).toEqual({ meeting: meetings[0], day: '2026-11-23' });
  });
  it('skips holidays', () => {
    expect(nextClass(meetings, '2026-11-18', 8 * 60, [{ mulai: '2026-11-23', selesai: '2026-11-23', nama: 'Libur' }])).toEqual({ meeting: meetings[1], day: '2026-11-25' });
  });
  it('none without classes', () => {
    expect(nextClass([], '2026-11-18', 0, [])).toBeNull();
  });
});
