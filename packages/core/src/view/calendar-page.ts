// "Kalender" in 2.0.0: what stands on a day, the month's cells, the week's columns and the list. One day
// is chosen, and the month, the week and the line under the title follow it. The same rules as the
// phone's (native/shared CalendarParts.kt, CalendarStore.kt). Pure; its words are in i18n/ext2-calendar.ts.

import { currentWeek } from '../calendar/current-week';
import { addDays, daysBetween, weekday } from '../calendar/dates';
import type { CalendarGroup, GroupFilter } from '../calendar/groups';
import { GROUP_OF_KATEGORI } from '../calendar/groups';
import { monthGrid, shiftMonth } from '../calendar/month';
import type { CalendarFile, Kegiatan, Libur } from '../calendar/schema';
import { upcomingList } from '../calendar/upcoming';
import { weekOf, type WeekInfo } from '../calendar/weeks';
import type { LinkedMeeting } from '../neosia/linked';
import { holidayOn, holidayRanges, mondayOf, semesterRange } from '../neosia/schedule';
import { lanes, toMinutes } from '../neosia/week-grid';
import type { SessionRow } from '../presensi/types';
import { localParts } from '../reminders/zoned';
import type { UnixSeconds } from '../types';

// ---------- The legend, which is also the filter ----------

export const CALENDAR_KINDS = ['kuliah', 'tugas', 'ujian', 'akademik', 'libur'] as const;
export type CalendarKind = (typeof CALENDAR_KINDS)[number];

/** KRS, fees, grades and graduation are all "Akademik". Dates only applicants need are never shown. */
const KIND_OF: Record<Exclude<CalendarGroup, 'penerimaan'>, CalendarKind> = { kuliah: 'kuliah', tugas: 'tugas', ujian: 'ujian', akademik: 'akademik', administrasi: 'akademik', wisuda: 'akademik', libur: 'libur' };
const GROUPS = Object.keys(KIND_OF) as (keyof typeof KIND_OF)[];

/** What the stored filter of 1.2.0 shows. Classes were off there, because each took a line of the month; here they are one. */
export function kindsShown(filter: GroupFilter, classes: boolean): ReadonlySet<CalendarKind> {
  const on = new Set(GROUPS.filter((g) => g !== 'kuliah' && filter[g]).map((g) => KIND_OF[g]));
  if (classes) on.add('kuliah');
  return on;
}

export function withKind(filter: GroupFilter, kind: CalendarKind, on: boolean): GroupFilter {
  return { ...filter, ...Object.fromEntries(GROUPS.filter((g) => KIND_OF[g] === kind).map((g) => [g, on])) };
}

// ---------- What stands on a day ----------

export interface DueTask {
  eventId: number;
  name: string;
  courseName: string;
  /** Added by the student without a course. */
  own: boolean;
  dueAt: UnixSeconds;
}

export interface Facts {
  calendar: CalendarFile;
  tasks: readonly DueTask[];
  meetings: readonly LinkedMeeting[];
  /** A course's recorded meetings, by its id. */
  sessions: ReadonlyMap<number, readonly SessionRow[]>;
  now: UnixSeconds;
  timeZone: string;
}

export type TimedRow =
  | { kind: 'class'; id: string; minute: number; meeting: LinkedMeeting; holiday: string | null; now: boolean; past: boolean; status: SessionRow['status'] | null }
  | { kind: 'task'; id: string; minute: number; task: DueTask };

export type DatedRow = { kind: 'holiday'; id: string; holiday: Libur } | { kind: 'event'; id: string; event: Kegiatan; group: Exclude<CalendarKind, 'kuliah' | 'tugas'> };

export interface DayFacts {
  day: string;
  timed: TimedRow[];
  dated: DatedRow[];
}

const endOf = (e: { mulai: string; selesai: string | null }): string => e.selesai ?? e.mulai;
const kindOfEvent = (e: Kegiatan) => KIND_OF[GROUP_OF_KATEGORI[e.kategori] as keyof typeof KIND_OF] as Exclude<CalendarKind, 'kuliah' | 'tugas'>;
const forStudents = (e: Kegiatan): boolean => e.audiens !== 'calon_mahasiswa' && e.kategori !== 'penerimaan';
const eventRow = (event: Kegiatan): DatedRow => ({ kind: 'event', id: event.id, event, group: kindOfEvent(event) });

const onBreak = (calendar: CalendarFile, day: string): boolean => calendar.kegiatan.some((e) => e.kategori === 'libur' && !e.perkiraan && e.mulai <= day && day <= endOf(e));

export interface CalendarDays {
  today: string;
  holiday: (day: string) => Libur | null;
  exam: (day: string) => Kegiatan | null;
  /** All that stands on a day, in the order it is read. */
  on: (day: string, shown?: ReadonlySet<CalendarKind>) => DayFacts;
  /** Whether the timetable holds in the week of that day. */
  taught: (day: string) => boolean;
}

export function calendarDays({ calendar, tasks, meetings, sessions, now, timeZone }: Facts): CalendarDays {
  const { dateKey: today, minuteOfDay } = localParts(now, timeZone);
  const byDay = new Map<string, { task: DueTask; minute: number }[]>();
  for (const task of tasks) {
    const { dateKey, minuteOfDay: minute } = localParts(task.dueAt, timeZone);
    byDay.set(dateKey, [...(byDay.get(dateKey) ?? []), { task, minute }]);
  }
  // The timetable is of this semester, and holds in its teaching weeks. Where the campus has not listed the
  // weeks of the next one yet, it goes on after the semester break, because nobody knows better.
  const range = semesterRange(calendar, today);
  const free = holidayRanges(calendar);
  const listed = [calendar.pekan.awal, calendar.pekan.akhir].filter((p) => p !== null);
  const lastListed = listed.map((p) => addDays(p.pekan.at(-1)!.mulai, 6)).sort().at(-1) ?? '';
  const taught = (day: string) => (range ? [range.pekan] : listed).some((p) => weekOf(p, day).kind === 'week') || (range === null && day > lastListed && !onBreak(calendar, day));
  const events = calendar.kegiatan.filter((e) => forStudents(e) && !e.perkiraan);

  const status = (meeting: LinkedMeeting, day: string) => {
    if (meeting.course === null || day > today) return null;
    const found = sessions.get(meeting.course.id)?.find((s) => {
      if (s.at === null) return false;
      const at = localParts(s.at, timeZone);
      return at.dateKey === day && at.minuteOfDay >= toMinutes(meeting.start) - 60 && at.minuteOfDay < toMinutes(meeting.end);
    });
    return found && found.status !== 'unknown' ? found.status : null;
  };

  const on = (day: string, shown?: ReadonlySet<CalendarKind>): DayFacts => {
    const holds = (kind: CalendarKind) => !shown || shown.has(kind);
    const timed: TimedRow[] = [];
    if (holds('kuliah') && taught(day)) {
      for (const meeting of meetings.filter((x) => x.weekday === weekday(day))) {
        const [minute, end] = [toMinutes(meeting.start), toMinutes(meeting.end)];
        timed.push({ kind: 'class', id: `${meeting.key}-${day}-${meeting.start}`, minute, meeting, holiday: holidayOn(free, day), now: day === today && minuteOfDay >= minute && minuteOfDay < end, past: day < today || (day === today && minuteOfDay >= end), status: status(meeting, day) });
      }
    }
    if (holds('tugas')) for (const { task, minute } of byDay.get(day) ?? []) timed.push({ kind: 'task', id: `task-${task.eventId}`, minute, task });
    timed.sort((a, b) => a.minute - b.minute || a.kind.localeCompare(b.kind) || a.id.localeCompare(b.id));
    const dated: DatedRow[] = [
      ...(holds('libur') ? calendar.libur_nasional.filter((l) => l.mulai <= day && day <= endOf(l)).map((holiday): DatedRow => ({ kind: 'holiday', id: holiday.id, holiday })) : []),
      ...events
        .filter((e) => e.mulai <= day && day <= endOf(e) && holds(kindOfEvent(e)))
        .sort((a, b) => endOf(a).localeCompare(endOf(b)) || a.mulai.localeCompare(b.mulai) || a.id.localeCompare(b.id))
        .map(eventRow),
    ];
    return { day, timed, dated };
  };

  return {
    today,
    taught,
    on,
    holiday: (day) => calendar.libur_nasional.find((l) => l.mulai <= day && day <= endOf(l)) ?? null,
    exam: (day) => events.find((e) => kindOfEvent(e) === 'ujian' && e.mulai <= day && day <= endOf(e)) ?? null,
  };
}

// ---------- The line under the title ----------

export type WeekLine = { kind: 'expired' } | { kind: 'break' } | WeekInfo;

/** Speaks of the chosen day, so February does not carry December's week. */
export function weekLine(calendar: CalendarFile, day: string): WeekLine {
  if (day > calendar.berlaku_sampai) return { kind: 'expired' };
  const { info } = currentWeek(calendar, day);
  if (info.kind === 'week' || info.kind === 'excluded') return info;
  return onBreak(calendar, day) && info.kind !== 'before' ? { kind: 'break' } : info;
}

// ---------- The month ----------

/** An exam period in one week of the month: the columns it covers, 0 to 6. */
export interface ExamBar {
  event: Kegiatan;
  from: number;
  to: number;
}

export interface MonthCell {
  day: string;
  inMonth: boolean;
  holiday: Libur | null;
  tasks: DueTask[];
  classes: number;
}

export interface MonthWeek {
  cells: MonthCell[];
  bars: ExamBar[];
}

/** KRS, fees and what else runs for weeks are not marked here: they stand under their day, in "Berikutnya" and in the list. */
export function monthWeeks(month: string, days: CalendarDays, shown: ReadonlySet<CalendarKind>): MonthWeek[] {
  return monthGrid(month).map((week) => {
    const cells = week.map((day): MonthCell => {
      const { timed } = days.on(day, shown);
      return { day, inMonth: day.slice(0, 7) === month, holiday: shown.has('libur') ? days.holiday(day) : null, tasks: timed.flatMap((r) => (r.kind === 'task' ? [r.task] : [])), classes: timed.filter((r) => r.kind === 'class').length };
    });
    const bars: ExamBar[] = [];
    if (shown.has('ujian')) {
      week.forEach((day, i) => {
        const event = days.exam(day);
        if (!event) return;
        const last = bars.at(-1);
        if (last && last.event.id === event.id && last.to === i - 1) last.to = i;
        else bars.push({ event, from: i, to: i });
      });
    }
    return { cells, bars };
  });
}

/** Where a month or a week further on begins: today's own month or week opens on today. */
export function turned(day: string, by: number, view: 'week' | 'month', today: string): string {
  if (view === 'week') {
    const monday = addDays(mondayOf(day), by * 7);
    return monday === mondayOf(today) ? today : monday;
  }
  const month = shiftMonth(day.slice(0, 7), by);
  return month === today.slice(0, 7) ? today : `${month}-01`;
}

// ---------- What comes next ----------

export type NextRow = { kind: 'task'; day: string; task: DueTask } | { kind: 'event'; day: string; event: Kegiatan; daysLeft: number };

const MAX_NEXT_TASKS = 3;
const MAX_NEXT_EVENTS = 2;

/** After the chosen day, and never before today: the nearest deadlines, and the campus's next dates that matter. */
export function nextRows(facts: Facts, days: CalendarDays, day: string, shown: ReadonlySet<CalendarKind>): NextRow[] {
  const after = day > days.today ? day : days.today;
  const tasks = shown.has('tugas')
    ? facts.tasks
        .map((task): NextRow => ({ kind: 'task', day: localParts(task.dueAt, facts.timeZone).dateKey, task }))
        .filter((r) => r.day > after)
        .sort((a, b) => a.day.localeCompare(b.day) || (a.kind === 'task' && b.kind === 'task' ? a.task.dueAt - b.task.dueAt : 0))
        .slice(0, MAX_NEXT_TASKS)
    : [];
  const events = upcomingList(facts.calendar, after)
    .map((u) => u.kegiatan)
    .filter((e) => e.mulai > after && shown.has(kindOfEvent(e)))
    .slice(0, MAX_NEXT_EVENTS)
    .map((event): NextRow => ({ kind: 'event', day: event.mulai, event, daysLeft: daysBetween(days.today, event.mulai) }));
  return [...tasks, ...events].sort((a, b) => a.day.localeCompare(b.day));
}

// ---------- The list ----------

/**
 * This month starts at today and always has two weeks to show. The campus's own dates are few, so with only
 * those switched on it goes on to the end of the campus's calendar. Any other month is shown whole, which is
 * also the way back to what has passed. A date that lasts stands where it begins, or on the first day.
 */
export function listDays(month: string, days: CalendarDays, calendar: CalendarFile, shown: ReadonlySet<CalendarKind>): DayFacts[] {
  const isNow = month === days.today.slice(0, 7);
  const start = isNow ? days.today : `${month}-01`;
  const monthEnd = addDays(`${shiftMonth(month, 1)}-01`, -1);
  const later = (a: string, b: string) => (a > b ? a : b);
  const far = !shown.has('kuliah') && !shown.has('tugas');
  const end = !isNow ? monthEnd : far ? later(monthEnd, calendar.berlaku_sampai) : later(monthEnd, addDays(start, 13));
  const estimates = shown.has('akademik') || shown.has('ujian') || shown.has('libur') ? calendar.kegiatan.filter((e) => forStudents(e) && e.perkiraan && shown.has(kindOfEvent(e))) : [];
  const out: DayFacts[] = [];
  for (let day = start; day <= end; day = addDays(day, 1)) {
    const { timed, dated } = days.on(day, shown);
    const begins = dated.filter((r) => day === start || (r.kind === 'holiday' ? r.holiday.mulai : r.event.mulai) === day);
    // An estimate knows no days, only months: it stands in the list and nowhere else.
    const all = [...begins, ...estimates.filter((e) => e.mulai === day).map(eventRow)];
    if (timed.length > 0 || all.length > 0) out.push({ day, timed, dated: all });
  }
  return out;
}

// ---------- The week ----------

export const HOUR_HEIGHT = 54;

export interface WeekColumn extends DayFacts {
  /** A weekend without a class takes less room. */
  narrow: boolean;
  blocks: { row: Extract<TimedRow, { kind: 'class' }>; top: number; height: number; lane: number; lanes: number }[];
}

export interface WeekView {
  /** Minutes of the day; whole hours. */
  start: number;
  end: number;
  columns: WeekColumn[];
}

const MIN_HOURS = 4;

/** The hours are the timetable's own, so they stay as they are from week to week. */
export function weekView(day: string, days: CalendarDays, meetings: readonly LinkedMeeting[]): WeekView {
  const monday = mondayOf(day);
  const start = Math.floor(Math.min(8 * 60, ...meetings.map((x) => toMinutes(x.start))) / 60) * 60;
  const last = Math.ceil(Math.max(start + MIN_HOURS * 60, ...meetings.map((x) => toMinutes(x.end))) / 60) * 60;
  const end = Math.min(24 * 60, last + 60);
  const columns = Array.from({ length: 7 }, (_, i): WeekColumn => {
    const facts = days.on(addDays(monday, i));
    const rows = facts.timed.flatMap((r) => (r.kind === 'class' ? [{ ...r, start: r.meeting.start, end: r.meeting.end }] : []));
    return {
      ...facts,
      narrow: i > 4 && !meetings.some((x) => x.weekday === (i + 1) % 7),
      blocks: lanes(rows).map(({ meeting: row, lane, lanes: n }) => ({ row, top: ((row.minute - start) / 60) * HOUR_HEIGHT, height: ((toMinutes(row.end) - row.minute) / 60) * HOUR_HEIGHT, lane, lanes: n })),
    };
  });
  return { start, end, columns };
}

// ---------- A class that SIKOLA's list does not know ----------

const wordsOf = (name: string): Set<string> => new Set(name.toLowerCase().split(/\s+/).filter((w) => w.length > 2));

/** The most alike first. */
export function likelyCourses<C extends { name: string }>(className: string, courses: readonly C[]): C[] {
  const words = wordsOf(className);
  const alike = (c: C) => [...wordsOf(c.name)].filter((w) => words.has(w)).length;
  return [...courses].sort((a, b) => alike(b) - alike(a) || a.name.localeCompare(b.name, 'id'));
}
