// What each notification of the extension says, 2.0.0. The planner (reminders/plan.ts) decides what goes
// out and when; this only words it. The system may show a title of one line and nothing else, so the time
// or the fact stands there. Never a grade, an IPK or a lecturer's comment. Pure.

import { formatDateKey, formatRange } from '../calendar/countdown';
import { calendarDaysBetween, formatClock, formatShortDate } from '../format/time';
import type { MascotMood } from '../dashboard/mascot-mood';
import { greetSlot } from '../dashboard/mobile-greeting';
import type { Messages } from '../i18n';
import type { Count, Ext2NotifyWords } from '../i18n/ext2-notify';
import { categoryOf } from '../radar/settings';
import { isNewTaskActivity } from '../radar/task-modules';
import type { Notice } from '../reminders/plan';
import { shorten } from '../reminders/text';
import { localParts } from '../reminders/zoned';
import type { Change, ChangeLogEntry, CourseId, Task, UnixSeconds } from '../types';
import { splitForMiddle } from './middle';

export type NoticeButton = 'snooze' | 'done';

/** Its picture: how Sulo looks, and a wide one for the two that deserve it. It never says more than the title. */
export interface NoticeLook {
  mood: MascotMood;
  /** A deadline's time under the sky of its hour, or only a glad Sulo. */
  card: { at: UnixSeconds; clock: string; day: string } | 'glad' | null;
}

export interface NoticeView {
  title: string;
  /** Lines stand under each other. */
  message: string;
  buttons: { act: NoticeButton; label: string }[];
  look: NoticeLook;
}

export interface NoticeFacts {
  /** When it is shown, not when it was planned. */
  now: UnixSeconds;
  timeZone: string;
  m: Messages;
  w: Ext2NotifyWords;
  courseOfTask: (task: Task) => string;
  courseName: (id: CourseId | null) => string | null;
  /** The task a change is about, and whether its grade was read (then it is no mere comment). */
  taskOf: (change: Change) => { name: string; gradeRead: boolean; commentOnly?: boolean } | null;
  /** The tasks a summary of deadlines stands for; empty when not known. */
  due: readonly Task[];
  /** What a summary of updates stands for. */
  entries: readonly ChangeLogEntry[];
  /** Tasks that wait, the overdue ones too (the morning summary). */
  pending: readonly Task[];
}

export const SNOOZE_SECONDS = 3600;

const MINUTE = 60;

/** Two lines of a notification at most. */
const NAME_MAX = 90;

function name(text: string, max = NAME_MAX): string {
  const clean = text.replace(/\s+/g, ' ').trim();
  const chars = Array.from(clean);
  if (chars.length <= max) return clean;
  // Two names that differ only at their end stay apart.
  const { tail } = splitForMiddle(clean);
  return `${chars.slice(0, max - Array.from(tail).length - 1).join('').trimEnd()}…${tail}`;
}

const lines = (...parts: (string | null | undefined)[]) => parts.filter(Boolean).join('\n');

/** "3 jam", "2 jam 40 menit", "45 menit", "3 hari". An alarm that comes a moment late still says "3 jam". */
export function leftLabel(seconds: number, w: Ext2NotifyWords): string {
  const exact = Math.max(1, Math.round(seconds / MINUTE));
  if (exact < 60) return w.span.minutes(exact);
  const minutes = Math.round(exact / 5) * 5;
  if (minutes >= 1440) return w.span.days(Math.floor(minutes / 1440));
  const rest = minutes % 60;
  return rest === 0 ? w.span.hours(minutes / 60) : `${w.span.hours(Math.floor(minutes / 60))} ${w.span.minutes(rest)}`;
}

/** Null today; "besok", "Rabu" or "27 Nov" after it. */
function dayLabel(at: UnixSeconds, { now, timeZone, m, w }: NoticeFacts): string | null {
  const days = calendarDaysBetween(now, at, timeZone);
  if (days === 0) return null;
  if (days === 1) return w.tomorrow;
  return days > 1 && days < 7 ? new Intl.DateTimeFormat(m.intl, { timeZone, weekday: 'long' }).format(new Date(at * 1000)) : formatShortDate(at, timeZone, m);
}

const whenLabel = (at: UnixSeconds, f: NoticeFacts) => f.w.when(dayLabel(at, f), formatClock(at, f.timeZone, f.m));

/** A deadline less than an hour away has nothing left to put off to. */
export const canSnooze = (dueAt: UnixSeconds, now: UnixSeconds): boolean => dueAt - now >= SNOOZE_SECONDS;

const plain = (title: string, message: string, mood: MascotMood, card: NoticeLook['card'] = null): NoticeView => ({ title, message, buttons: [], look: { mood, card } });

/** "Malam ini", "Hari ini", "Besok", "Rabu": the day as a line of its own. */
function cardDay(at: UnixSeconds, f: NoticeFacts): string {
  const day = dayLabel(at, f);
  if (day !== null) return day.charAt(0).toLocaleUpperCase(f.m.intl) + day.slice(1);
  return greetSlot(Math.floor(localParts(at, f.timeZone).minuteOfDay / 60)) === 'malam' ? f.w.tonight : f.w.today;
}

export function dueView(task: Task, f: NoticeFacts): NoticeView {
  const { now, w } = f;
  const at = task.dueAt as UnixSeconds;
  const buttons: NoticeView['buttons'] = [{ act: 'done', label: w.done }];
  if (canSnooze(at, now)) buttons.unshift({ act: 'snooze', label: w.snooze });
  const look: NoticeLook = { mood: canSnooze(at, now) ? 'keen' : 'worried', card: { at, clock: formatClock(at, f.timeZone, f.m), day: cardDay(at, f) } };
  return { title: w.due(whenLabel(at, f), leftLabel(at - now, w)), message: lines(name(task.name), f.courseOfTask(task)), buttons, look };
}

function duesView(count: number, nearest: Task, f: NoticeFacts): NoticeView {
  const { due, now, timeZone, w, m } = f;
  const days = new Set(due.map((t) => calendarDaysBetween(now, t.dueAt as UnixSeconds, timeZone)));
  // Only when every one of them is known to fall on that day.
  const day = due.length !== count || days.size !== 1 ? null : days.has(0) ? 'today' : days.has(1) ? 'tomorrow' : null;
  const at = nearest.dueAt as UnixSeconds;
  return plain(w.dues(count, day), w.nearest(name(nearest.name), day ? null : dayLabel(at, f), formatClock(at, timeZone, m)), 'keen');
}

function morningView(full: { overdue: number; today: number; tomorrow: number; events: readonly string[] }, f: NoticeFacts): NoticeView {
  const { now, timeZone, m, w, pending } = f;
  const t = w.morning;
  const { overdue, today, tomorrow, events } = full;
  const event = events.length > 0 ? w.list(events.slice(0, 2).map((e) => shorten(e, 56)), Math.max(0, events.length - 2)) : null;
  const first = [...pending].filter((x) => (x.dueAt as number) >= now).sort((a, b) => (a.dueAt as number) - (b.dueAt as number))[0];
  const nearest = first && today + tomorrow > 0 ? w.nearest(name(first.name), today > 0 ? null : dayLabel(first.dueAt as number, f), formatClock(first.dueAt as number, timeZone, m)) : null;
  const rest = (late: boolean, next: boolean) => [late && overdue > 0 ? t.more.late(overdue) : '', next && tomorrow > 0 ? t.more.tomorrow(tomorrow) : ''].filter(Boolean).join(', ');
  if (today > 0) return plain(t.today(today), lines(nearest, rest(true, true), event && t.event(event)), overdue > 0 ? 'neutral' : 'happy');
  if (tomorrow > 0) return plain(t.tomorrow(tomorrow), lines(nearest, rest(true, false), event && t.event(event)), overdue > 0 ? 'neutral' : 'happy');
  if (overdue > 0) return plain(t.late(overdue), event ? t.event(event) : w.list(pending.slice(0, 2).map((x) => name(x.name, 40)), Math.max(0, pending.length - 2)), 'neutral');
  return plain(t.event(event ?? ''), t.calendar, 'happy');
}

const kindOf = (c: Change): keyof Count => (c.kind === 'task_added' || isNewTaskActivity(c) ? 'tasks' : (categoryOf(c) ?? 'materials'));

function count(changes: readonly Change[], w: Ext2NotifyWords): string {
  const n: Count = { materials: 0, tasks: 0, deadlines: 0, grades: 0, forum: 0, attendance: 0, campus: 0 };
  for (const c of changes) n[kindOf(c)] += 1;
  const parts = (Object.keys(n) as (keyof Count)[]).filter((k) => n[k] > 0).map((k) => w.kinds[k](n[k]));
  return w.list(parts, 0);
}

/** The updates of one course. */
function courseView(entries: readonly ChangeLogEntry[], courseId: CourseId | null, f: NoticeFacts): NoticeView {
  const { w } = f;
  const changes = entries.map((e) => e.change);
  const course = f.courseName(courseId);
  const kinds = new Set(changes.map(kindOf));
  const first = changes[0]!;
  const one = changes.length === 1;
  const nameOf = (c: Change) => ('name' in c ? c.name : c.kind === 'grade_feedback' ? (f.taskOf(c)?.name ?? '') : 'notification' in c ? c.notification.subject : '');
  const names = (max?: number) => w.list([...new Set(changes.map(nameOf).filter(Boolean))].slice(0, 2).map((n) => name(n, max)), Math.max(0, changes.length - 2));

  if (changes.every((c) => c.kind === 'neosia_grade')) return plain(w.finalGrades(changes.length), lines(names(one ? undefined : 40), w.neosia), 'happy', 'glad');
  if (kinds.size > 1) return plain(w.mixed(changes.length, 1), lines(count(changes, w), course), 'neutral');
  const body = lines(names(one ? undefined : 40), course ?? (kindOf(first) === 'grades' ? 'SIKOLA' : null));
  switch (kindOf(first)) {
    case 'tasks':
      return plain(one ? w.task(first.kind === 'task_added' && first.dueAt !== null ? whenLabel(first.dueAt, f) : null) : w.tasks(changes.length), body, 'surprised');
    case 'materials':
      return plain(w.materials(changes.length), body, 'neutral');
    case 'deadlines':
      if (!one || first.kind !== 'due_changed') return plain(w.deadlines(changes.length), body, 'keen');
      if (first.to === null) return plain(w.removed, body, 'happy');
      if (first.from === null) return plain(w.moved('set', whenLabel(first.to, f)), body, 'keen');
      return first.to < first.from ? plain(w.moved('earlier', whenLabel(first.to, f)), body, 'surprised') : plain(w.moved('later', whenLabel(first.to, f)), body, 'happy');
    case 'grades':
      // Only which task and course: its message on SIKOLA may quote the comment.
      if (changes.every((c) => f.taskOf(c)?.commentOnly)) return plain(w.comment, body, 'surprised');
      return plain(w.grade(changes.every((c) => c.kind === 'neosia_grade' || f.taskOf(c)?.gradeRead === true)), body, 'happy', 'glad');
    case 'forum':
      return plain(w.forum(changes.length), body, 'neutral');
    case 'attendance':
      return plain(w.noPoints.title, lines(course, w.noPoints.body), 'worried');
    case 'campus': {
      if (changes.every((c) => c.kind === 'schedule_changed')) return plain(w.campus.classMoved, lines(names(one ? undefined : 40), w.neosia), 'surprised');
      if (!one || first.kind !== 'calendar_moved') return plain(w.campus.many(changes.length), body, 'surprised');
      return plain(w.campus.moved, lines(name(first.name), w.campus.now(formatRange({ mulai: first.start, selesai: first.end }, f.m.intl, w.campus.until, w.campus.open))), 'surprised');
    }
  }
}

export function noticeText(notice: Notice, f: NoticeFacts): NoticeView {
  const { m, w } = f;
  const long = (key: string) => formatDateKey(key, m.intl, { weekday: 'long', day: 'numeric', month: 'long' });
  switch (notice.kind) {
    case 'task':
      return dueView(notice.task, f);
    case 'summary':
      return duesView(notice.count, notice.nearest, f);
    case 'morning':
      return morningView(notice.full ?? { overdue: 0, today: notice.today, tomorrow: 0, events: [] }, f);
    case 'session':
      return plain(w.signIn.title, notice.repeat ? w.signIn.again : w.signIn.body, 'stale');
    case 'changes':
      return courseView(notice.entries, notice.courseId, f);
    case 'changes_summary': {
      const courses = new Set(f.entries.map((e) => e.change.courseId));
      // Held back by quiet hours, and all from one course: it can say more.
      if (courses.size === 1) return courseView(f.entries, [...courses][0]!, f);
      return plain(w.mixed(notice.count, notice.courses), count(f.entries.map((e) => e.change), w), 'neutral');
    }
    case 'calendar': {
      const { stage, event } = notice;
      const runs = event.selesai !== event.mulai;
      if (event.kategori === 'libur') return plain(w.calendar.off.title(stage === 'h0'), lines(name(event.judul), runs ? w.calendar.off.until(long(event.selesai ?? event.mulai)) : long(event.mulai)), 'happy');
      return plain(w.calendar.title(stage, runs, long(stage === 'h1-akhir' ? (event.selesai ?? event.mulai) : event.mulai)), lines(name(event.judul), w.calendar.source(notice.source)), stage === 'h7' ? 'neutral' : 'keen');
    }
    case 'krs':
      return plain(w.krs.title(notice.stage), lines(name(notice.caption ?? w.krs.name), w.krs.until(long(notice.end))), 'keen');
    case 'nudge':
      return plain(w.nudge[notice.nudge].title, w.nudge[notice.nudge].body, 'wink');
  }
}

const daysBetween = (from: string, to: string) => Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);

/**
 * An MKPK notice by its key (mkpk/notices.ts): "a:<deadline>:<name>", "c:<krs start>:<name>" or
 * "news:<at>:<name>". Null: not one of these, so the words it came with are kept.
 */
export function mkpkText(key: string, { today, news, w }: { today: string; news: readonly { name: string; at: UnixSeconds; to: string }[]; w: Ext2NotifyWords }): NoticeView | null {
  const [, kind, on = '', of = ''] = /^(a|c|news):([^:]+):([\s\S]+)$/.exec(key) ?? [];
  if (kind === 'a') return plain(w.mkpk.deadline(Math.max(0, daysBetween(today, on))), lines(name(of), w.mkpk.notPassed), 'keen');
  if (kind === 'c') return plain(w.mkpk.open, lines(name(of), w.mkpk.passed), 'happy');
  const change = kind === 'news' ? news.find((n) => String(n.at) === on && n.name === of) : undefined;
  return change ? plain(w.mkpk.changed, lines(name(of), w.mkpk.now(change.to)), 'surprised') : null;
}
