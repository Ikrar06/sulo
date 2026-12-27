// The times and figures of a task as the extension's "Tugas" writes them (2.0.0). Pure.

import type { TaskItem } from '../dashboard/tasks';
import { calendarDaysBetween, formatClock, formatShortDate } from '../format/time';
import type { Messages } from '../i18n';
import type { Ext2TaskWords } from '../i18n/ext2-tasks';
import type { UnixSeconds } from '../types';
import { recordOf } from './hand-in-record';
import { dueGroup } from './task-list';

const MINUTE = 60;
const HOUR = 3600;
const DAY = 86_400;

const date = (at: UnixSeconds, timeZone: string, m: Messages, options: Intl.DateTimeFormatOptions) => new Intl.DateTimeFormat(m.intl, { timeZone, ...options }).format(new Date(at * 1000));

/** "2 hari", "6 jam 52 menit", "52 menit": rounded down, but never "0 menit". */
export function spanLabel(seconds: number, m: Messages): string {
  if (seconds >= DAY) return m.time.days(Math.floor(seconds / DAY));
  const minutes = m.time.minutes(Math.max(1, Math.floor((seconds % HOUR) / MINUTE)));
  if (seconds < HOUR) return minutes;
  const hours = m.time.hours(Math.floor(seconds / HOUR));
  return seconds % HOUR < MINUTE ? hours : `${hours} ${minutes}`;
}

/** The time at the end of a row, under a heading that already says "Terlambat", "Hari ini" or "Pekan ini". */
export function rowDue(dueAt: UnixSeconds | null, now: UnixSeconds, timeZone: string, m: Messages, w: Ext2TaskWords): string {
  if (dueAt === null) return '';
  switch (dueGroup(dueAt, now, timeZone)) {
    case 'overdue': {
      const late = now - dueAt;
      return late < HOUR || late >= DAY ? spanLabel(late, m) : m.time.hours(Math.floor(late / HOUR));
    }
    case 'today':
      return formatClock(dueAt, timeZone, m);
    case 'week':
      return calendarDaysBetween(now, dueAt, timeZone) === 1 ? w.tomorrow : date(dueAt, timeZone, m, { weekday: 'long' });
    case 'nextWeek':
      return `${date(dueAt, timeZone, m, { weekday: 'long' })} ${date(dueAt, timeZone, m, { day: 'numeric' })}`;
    default:
      return formatShortDate(dueAt, timeZone, m);
  }
}

/** The time of a finished task: a day, not how late it would be. "17.00", "Kemarin", "Jumat", "2 Nov". */
export function finishedDue(dueAt: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages, w: Ext2TaskWords): string {
  const ago = calendarDaysBetween(dueAt, now, timeZone);
  if (ago === 0) return formatClock(dueAt, timeZone, m);
  if (ago === 1) return w.yesterday;
  return ago > 1 && ago < 7 ? date(dueAt, timeZone, m, { weekday: 'long' }) : formatShortDate(dueAt, timeZone, m);
}

/** "Hari ini, 17.40", "Besok, 07.00", "Rabu, 16.00", "27 Nov, 16.00". */
export function momentLabel(at: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages, w: Ext2TaskWords): string {
  const days = calendarDaysBetween(now, at, timeZone);
  const day = days === 0 ? w.today : days === 1 ? w.tomorrow : days > 1 && days < 7 ? date(at, timeZone, m, { weekday: 'long' }) : formatShortDate(at, timeZone, m);
  return w.moment(day, formatClock(at, timeZone, m));
}

/** "Rabu, 18 November pukul 16.00". */
export const fullDue = (at: UnixSeconds, timeZone: string, m: Messages, w: Ext2TaskWords): string =>
  w.fullDue(date(at, timeZone, m, { weekday: 'long', day: 'numeric', month: 'long' }), formatClock(at, timeZone, m));

export function statusWord(item: Pick<TaskItem, 'status' | 'graded' | 'task' | 'state'>, w: Ext2TaskWords): string {
  const record = recordOf(item);
  // Also when it was ticked by hand: on SIKOLA it has not been handed in.
  if (record?.draft && !item.graded) return w.status.draft;
  if (item.status === 'pending') return item.task.module === 'assign' ? w.status.notHandedIn : w.status.open;
  if (item.graded) return w.status.graded;
  if (item.status === 'submitted' && record) return w.status.handedIn;
  return item.status === 'done' ? w.status.marked : item.status === 'inactive' ? w.status.unfollowed : w.status[item.status];
}

export type Figure = ['left' | 'late' | 'due' | 'handedIn' | 'status', string];

/** The figures under a task's name, and the whole date where they only have room for a part of it. */
export function taskFigures(item: TaskItem, now: UnixSeconds, timeZone: string, m: Messages, w: Ext2TaskWords): { rows: Figure[]; line: string | null } {
  const due = item.task.dueAt;
  const status: Figure = ['status', statusWord(item, w)];
  const record = recordOf(item);
  const day = (at: UnixSeconds) => date(at, timeZone, m, { day: 'numeric', month: 'long' });
  if (item.status === 'submitted' && record && record.at !== null) {
    const rows: Figure[] = [['handedIn', day(record.at)]];
    if (due !== null) rows.push(['due', day(due)]);
    if (item.graded) rows.push(status);
    return { rows, line: null };
  }
  // How late a finished task would have been is nobody's business any more.
  if (item.status !== 'pending') return { rows: due === null ? [status] : [['due', day(due)], status], line: null };
  if (due === null) return { rows: [['due', w.noDue], status], line: null };
  return {
    rows: [due < now ? ['late', spanLabel(now - due, m)] : ['left', spanLabel(due - now, m)], ['due', momentLabel(due, now, timeZone, m, w)], status],
    line: calendarDaysBetween(now, due, timeZone) === 0 ? null : fullDue(due, timeZone, m, w),
  };
}

/** "besok 23.59" at the end of a sentence; a weekday's name keeps its capital. */
export const inSentence = (label: string) => label.replace(', ', ' ').replace(/^(Hari ini|Besok|Today|Tomorrow)/, (day) => day.toLowerCase());
