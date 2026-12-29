// The extension's popup, 2.0.0: which of its shapes shows, how its tasks are grouped, and what stands
// at the right of a row. Pure. Which state wins is still popup-view.ts; this only lays it out.

import { formatDateKey } from '../calendar/countdown';
import { daysBetween, weekday } from '../calendar/dates';
import { calendarDaysBetween, countdownOrLate, formatClock, formatLeft, formatShortDate, localeOf } from '../format/time';
import type { Messages } from '../i18n';
import type { Ext2PopupWords } from '../i18n/ext2-popup';
import type { Ext2TodayWords } from '../i18n/ext2-today';
import type { LinkedMeeting } from '../neosia/linked';
import type { DueFormat } from '../prefs';
import { localParts } from '../reminders/zoned';
import type { UnixSeconds } from '../types';
import type { PopupView, TaskRow } from './popup-view';
import type { TodayLead } from './today-lead';
import { spanLabel } from './task-words';
import { dueWithClock } from './today-parts';

export type PopupShape =
  /** Another account is signed in, or nothing is set up yet. */
  | 'account'
  | 'setup'
  /** The very first check is running. */
  | 'loading'
  /** Nothing to show, and SIKOLA waits for the student. */
  | 'blocked'
  /** Nothing waits, and no class is near. */
  | 'clear'
  | 'list';

/** Something on the sky that the student should not miss, tasks or not. */
const NOW_KINDS: ReadonlySet<TodayLead['kind']> = new Set(['class', 'soon', 'krs']);

export function popupShape(view: Pick<PopupView, 'screen' | 'onboarded' | 'banner' | 'syncing' | 'lastSyncAt' | 'pendingCount'>, lead: TodayLead['kind'], { never, lingering }: { /** Not one task this semester. */ never: boolean; /** A row just ticked still offers "Urungkan". */ lingering: boolean }): PopupShape {
  if (view.screen === 'mismatch') return 'account';
  if (!view.onboarded) return 'setup';
  if (view.pendingCount > 0 || lingering) return 'list';
  if (view.syncing && view.lastSyncAt === null) return 'loading';
  // What was read before stays on screen; only with nothing to keep does the message take the whole popup.
  if (view.banner?.kind === 'session_expired' || view.banner?.kind === 'sikola_action') return 'blocked';
  const calm = view.banner === null || view.banner.kind === 'syncing';
  return calm && !never && !NOW_KINDS.has(lead) ? 'clear' : 'list';
}

export type PopupGroupKey = 'overdue' | 'today' | 'tomorrow' | 'week' | 'nextWeek' | 'later' | 'undated';
const ORDER: readonly PopupGroupKey[] = ['overdue', 'today', 'tomorrow', 'week', 'nextWeek', 'later', 'undated'];
const NEAR: ReadonlySet<PopupGroupKey> = new Set(['overdue', 'today', 'tomorrow']);

export interface PopupGroup {
  key: PopupGroupKey;
  rows: TaskRow[];
  /** Whether it starts unfolded: what is near, or the first one when nothing is. */
  open: boolean;
}

/** By local calendar days, as "Tugas" does; tomorrow stands on its own here. */
export function popupGroupOf(dueAt: UnixSeconds | null, now: UnixSeconds, timeZone: string): PopupGroupKey {
  if (dueAt === null) return 'undated';
  if (dueAt < now) return 'overdue';
  const days = calendarDaysBetween(now, dueAt, timeZone);
  return days === 0 ? 'today' : days === 1 ? 'tomorrow' : days < 7 ? 'week' : days < 14 ? 'nextWeek' : 'later';
}

export function popupGroups(rows: readonly TaskRow[], now: UnixSeconds, timeZone: string): PopupGroup[] {
  const byKey = new Map<PopupGroupKey, TaskRow[]>();
  for (const row of rows) {
    const key = popupGroupOf(row.dueAt, now, timeZone);
    byKey.set(key, [...(byKey.get(key) ?? []), row]);
  }
  const keys = ORDER.filter((key) => byKey.has(key));
  const near = keys.some((key) => NEAR.has(key));
  return keys.map((key, i) => ({ key, rows: [...byKey.get(key)!].sort((a, b) => (a.dueAt ?? 0) - (b.dueAt ?? 0) || a.name.localeCompare(b.name)), open: near ? NEAR.has(key) : i === 0 }));
}

export interface PopupDue {
  primary: string;
  secondary: string;
  tone: 'late' | 'soon' | 'plain';
  /** The first line counts down every second. */
  ticking: boolean;
}

/** "17.00, 3 jam lagi"; "19.00, Minggu"; "Rabu, 23.59"; "27 Nov, 09.00"; and once late "2 hari, Sabtu". Null: no deadline. */
export function popupDue(dueAt: UnixSeconds | null, format: DueFormat, now: UnixSeconds, timeZone: string, m: Messages): PopupDue | null {
  if (dueAt === null) return null;
  const clock = formatClock(dueAt, timeZone, m);
  const days = calendarDaysBetween(now, dueAt, timeZone);
  const day = Math.abs(days) < 7 ? new Intl.DateTimeFormat(m.intl, { timeZone, weekday: 'long' }).format(new Date(dueAt * 1000)) : formatShortDate(dueAt, timeZone, m);
  if (dueAt < now) {
    const late = now - dueAt;
    // The group's name already says "Terlambat".
// The same figure as on "Tugas": whole days passed, not dates crossed.
    const by = late < 3600 || late >= 86_400 ? spanLabel(late, m) : m.time.hours(Math.floor(late / 3600));
    return { primary: by, secondary: days === 0 ? clock : day, tone: 'late', ticking: false };
  }
  const tone = days === 0 ? 'soon' : 'plain';
  if (format === 'countdown') return { primary: countdownOrLate(dueAt, now, timeZone, m), secondary: days === 0 ? clock : `${day} ${clock}`, tone, ticking: true };
  if (days === 0) return { primary: clock, secondary: formatLeft(dueAt, now, timeZone, m), tone, ticking: false };
  return days === 1 ? { primary: clock, secondary: day, tone, ticking: false } : { primary: day, secondary: clock, tone, ticking: false };
}

export interface PopupHero {
  pill: string | null;
  /** A green dot: it is going on right now. */
  live: boolean;
  title: string;
  line: string | null;
  /** At the right of the line. */
  side: string | null;
  /** 0 to 1. */
  progress: number | null;
}

export interface HeroInput {
  now: UnixSeconds;
  timeZone: string;
  m: Messages;
  /** The words of "Hari ini", which says the same with more room. */
  w: Ext2TodayWords;
  p: Ext2PopupWords;
}

function wording({ now, timeZone, m, w }: HeroInput) {
  const { dateKey: today, minuteOfDay } = localParts(now, timeZone);
  const clock = (hhmm: string) => (localeOf(m) === 'id' ? hhmm.replace(':', '.') : hhmm);
  const dayAndDate = (key: string) => formatDateKey(key, m.intl, { weekday: 'long', day: 'numeric', month: 'long' });
  /** "Besok", "Rabu", or "23 November" further on. */
  const day = (key: string) => {
    const n = daysBetween(today, key);
    return n === 1 ? w.lead.tomorrow : formatDateKey(key, m.intl, n < 7 ? { weekday: 'long' } : { day: 'numeric', month: 'long' });
  };
  const place = (c: LinkedMeeting) => (c.room ? w.room(c.room) : null);
  const nameAndPlace = (c: LinkedMeeting) => w.comma(c.displayName, place(c));
  return { today, minuteOfDay, clock, dayAndDate, day, place, nameAndPlace };
}

export function popupHero(lead: TodayLead<LinkedMeeting>, input: HeroInput): PopupHero {
  const { now, timeZone, m, w, p } = input;
  const { today, minuteOfDay, clock, dayAndDate, day, place, nameAndPlace } = wording(input);
  const hero = (pill: string | null, title: string, line: string | null, rest: Partial<PopupHero> = {}): PopupHero => ({ pill, title, line, live: false, side: null, progress: null, ...rest });
  /** "besok 10.20" inside a sentence. */
  const inside = (next: { meeting: LinkedMeeting; day: string }) => `${daysBetween(today, next.day) === 1 ? w.lead.tomorrow.toLowerCase() : day(next.day)} ${clock(next.meeting.start)}`;
  switch (lead.kind) {
    case 'class': {
      const c = lead.meeting;
      const left = w.duration(lead.minutesLeft);
      return lead.started
        ? hero(w.lead.now, c.displayName, place(c), { live: true, side: w.lead.left(left), progress: lead.progress })
        : hero(w.lead.startsIn(left), c.displayName, w.comma(clock(c.start), place(c)));
    }
    case 'soon':
      return hero(w.lead.startsIn(w.duration(lead.minutesLeft)), lead.meeting.displayName, w.comma(clock(lead.meeting.start), place(lead.meeting)));
    case 'later': {
      const { start } = lead.meeting;
      const minutes = Number(start.slice(0, 2)) * 60 + Number(start.slice(3, 5)) - minuteOfDay;
      return hero(w.lead.next, w.lead.starts(clock(start)), nameAndPlace(lead.meeting), { side: m.time.left(m.time.hours(Math.max(1, Math.floor(minutes / 60)))) });
    }
    case 'krs':
      return hero(w.lead.krs, lead.span.daysLeft === 1 ? w.lead.tomorrow : w.lead.daysLeft(lead.span.daysLeft), w.lead.krsCloses(dayAndDate(lead.span.end)), { live: true, progress: lead.span.progress });
    case 'break':
      return hero(w.lead.break, w.lead.breakTitle, w.lead.breakUntil(dayAndDate(lead.span.end)), { live: true, progress: lead.span.progress });
    case 'holiday':
      return hero(w.lead.holiday, lead.name, lead.next ? p.nextClass(inside(lead.next)) : w.lead.noClass);
    case 'due':
    case 'nearest': {
      const dueAt = lead.task.dueAt!;
      return hero(w.lead.due, lead.task.name, dueWithClock(dueAt, now, timeZone, m), { side: formatLeft(dueAt, now, timeZone, m) });
    }
    case 'rest':
      return hero(w.lead.over, w.lead.rest, lead.next ? p.nextClass(inside(lead.next)) : null);
    case 'next':
      // Saturday and Sunday are nothing to look into; on any other day the next class is the news.
      return [0, 6].includes(weekday(today)) ? hero(p.weekend, p.noClass, p.nextClass(inside(lead))) : hero(w.lead.next, `${day(lead.day)} ${clock(lead.meeting.start)}`, nameAndPlace(lead.meeting));
    case 'free':
      return hero(null, w.lead.free, null);
    case 'greeting': {
      const free = [0, 6].includes(weekday(today)) ? p.weekend : null;
      return hero({ holiday: w.lead.holiday, break: w.lead.break, free }[lead.day], lead.title, lead.line);
    }
  }
}

/** The glass card under "Semua beres": the next class, when the timetable knows one. */
export function nextClassCard(lead: TodayLead<LinkedMeeting>, input: HeroInput): { title: string; line: string } | null {
  const { clock, day, nameAndPlace } = wording(input);
  const next = lead.kind === 'later' ? { meeting: lead.meeting, name: input.p.today } : lead.kind === 'next' ? { meeting: lead.meeting, name: day(lead.day) } : (lead.kind === 'rest' || lead.kind === 'holiday' || lead.kind === 'greeting') && lead.next ? { meeting: lead.next.meeting, name: day(lead.next.day) } : null;
  return next && { title: input.p.starts(next.name, clock(next.meeting.start)), line: nameAndPlace(next.meeting) };
}

/** The attendance page of the class that is going on, when SIKOLA has one. */
export function attendanceOf(lead: TodayLead<LinkedMeeting>, rows: readonly { courseId: number; cmid: number }[] | null): number | null {
  const course = lead.kind === 'class' ? lead.meeting.course : null;
  return (course && rows?.find((r) => r.courseId === course.id)?.cmid) ?? null;
}
