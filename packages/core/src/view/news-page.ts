// "Kabar" in 2.0.0: what each change says, where it leads, and under which heading it stands. The same
// rules as the phone's (native/shared NewsStore.kt, NewsTexts.kt). A grade's number is never part of it. Pure.

import { weekday } from '../calendar/dates';
import type { TaskItem } from '../dashboard/tasks';
import { routeHash } from '../dashboard/routes';
import { formatRange } from '../calendar/countdown';
import { calendarDaysBetween, formatClock, formatDueClock, localDateKey } from '../format/time';
import type { Messages } from '../i18n';
import type { Ext2NewsWords } from '../i18n/ext2-news';
import { changeUrl } from '../radar/describe';
import { categoryOf, type UpdateCategory } from '../radar/settings';
import { isNewTaskActivity } from '../radar/task-modules';
import type { Change, ChangeLogEntry, CourseId, UnixSeconds } from '../types';
import { changePicture, type ChangePicture } from './change-kind';

export type NewsGroupKey = 'today' | 'yesterday' | 'thisWeek' | 'lastWeek' | 'older';

/** A page of Sulo's own, one on SIKOLA, or a message from Sulo by its id; null: what it was about is gone, so the row is no button. */
export type NewsTarget = { hash: string } | { url: string } | { message: string } | null;

export interface NewsRow {
  id: string;
  picture: ChangePicture;
  title: string;
  line: string;
  /** "11.20", "Kamis" or "2 Desember", as its group asks. */
  when: string;
  unread: boolean;
  to: NewsTarget;
}

export interface NewsFacts {
  tasks: readonly TaskItem[];
  /** Followed courses: only these have a page to lead to. */
  followed: ReadonlySet<CourseId>;
  courseNames: Readonly<Record<string, string>>;
  now: UnixSeconds;
  timeZone: string;
  m: Messages;
  w: Ext2NewsWords;
}

export function newsGroup(at: UnixSeconds, now: UnixSeconds, timeZone: string): NewsGroupKey {
  const ago = calendarDaysBetween(at, now, timeZone);
  // A computer whose clock runs behind still has it under today.
  if (ago <= 0) return 'today';
  if (ago === 1) return 'yesterday';
  const sinceMonday = (weekday(localDateKey(now, timeZone)) + 6) % 7;
  return ago <= sinceMonday ? 'thisWeek' : ago <= sinceMonday + 7 ? 'lastWeek' : 'older';
}

function whenLabel(at: UnixSeconds, { now, timeZone, m }: NewsFacts): string {
  const group = newsGroup(at, now, timeZone);
  if (group === 'today' || group === 'yesterday') return formatClock(at, timeZone, m);
  const date = new Date(at * 1000);
  if (group !== 'older') return new Intl.DateTimeFormat(m.intl, { timeZone, weekday: 'long' }).format(date);
  const sameYear = localDateKey(at, timeZone).slice(0, 4) === localDateKey(now, timeZone).slice(0, 4);
  return new Intl.DateTimeFormat(m.intl, { timeZone, day: 'numeric', month: sameYear ? 'long' : 'short', ...(sameYear ? {} : { year: 'numeric' }) }).format(date);
}

/** The activity a SIKOLA link opens, when it opens one. */
function activityOf(url: string | null): number | null {
  const id = url === null ? null : /\/mod\/\w+\/view\.php\?(?:[^#]*&)?id=(\d{1,10})(?:[&#]|$)/.exec(url)?.[1];
  return id ? Number(id) : null;
}

export function taskOf(change: Change, tasks: readonly TaskItem[]): TaskItem | null {
  const cmId = 'notification' in change ? activityOf(change.notification.contexturl) : 'cmId' in change ? change.cmId : null;
  const eventId = 'eventId' in change ? change.eventId : null;
  return tasks.find((t) => t.task.eventId === eventId) ?? (cmId === null ? undefined : tasks.find((t) => t.task.cmId === cmId)) ?? null;
}

/** SIKOLA tells a grade and a comment with one message; a page read since then knows which it was. */
export const isCommentOnly = (change: Change, task: Pick<TaskItem, 'gradeRead' | 'noGradeAt'> | null): boolean =>
  change.kind === 'grade_feedback' && task !== null && task.gradeRead === null && (task.noGradeAt ?? 0) > change.notification.timecreated;

const named = (name: string): string | null => name.trim() || null;

function titleOf(change: Change, task: TaskItem | null, w: Ext2NewsWords): string {
  const t = w.title;
  switch (change.kind) {
    case 'added':
      return isNewTaskActivity(change) ? t.task(named(change.name)) : t.added(named(change.name));
    case 'shown':
      return isNewTaskActivity(change) ? t.task(named(change.name)) : t.shown(named(change.name));
    case 'hidden':
      return t.hidden(named(change.name));
    case 'removed':
      return t.removed(named(change.name));
    case 'renamed':
      return t.renamed(named(change.from));
    case 'task_added':
      return t.task(named(change.name));
    case 'due_changed':
      return t.due(named(change.name), change.to === null ? 'removed' : change.from === null ? 'set' : change.to < change.from ? 'earlier' : 'later');
    case 'grade_feedback':
      if (isCommentOnly(change, task)) return t.comment;
      return task?.gradeRead ? t.grade(named(task.task.name)) : t.gradeOrComment(task && named(task.task.name));
    case 'neosia_grade':
      return t.finalGrade(named(change.name));
    case 'no_points':
      return t.noPoints;
    case 'calendar_moved':
      return t.moved(change.name);
    case 'schedule_changed':
      return t.classMoved(change.name);
    case 'activity_status':
      return t.activity(change.name);
    case 'forum':
      return named(change.notification.subject) ?? t.announcement;
    case 'other_notification':
      return named(change.notification.subject) ?? t.other;
  }
}

function lineOf(change: Change, task: TaskItem | null, { courseNames, now, timeZone, m, w }: NewsFacts): string {
  if (change.kind === 'neosia_grade' || change.kind === 'schedule_changed') return w.line.neosia;
  if (change.kind === 'activity_status') return `${w.line.sipakamase}, ${w.line.now(change.to)}`;
  if (change.kind === 'calendar_moved') return `${w.line.calendar}, ${w.line.now(formatRange({ mulai: change.start, selesai: change.end }, m.intl, w.line.until, w.line.open))}`;
  const from = (change.courseId !== null && courseNames[String(change.courseId)]) || 'SIKOLA';
  const more =
    change.kind === 'due_changed' && change.to !== null
      ? w.line.now(formatDueClock(change.to, now, timeZone, m))
      : change.kind === 'task_added' && change.dueAt !== null
        ? w.line.due(formatDueClock(change.dueAt, now, timeZone, m))
        : change.kind === 'renamed' && named(change.to)
          ? w.line.now(change.to.trim())
          : change.kind === 'no_points'
            ? w.line.check
            : isCommentOnly(change, task)
              ? named(task!.task.name)
              : null;
  return more ? `${from}, ${more}` : from;
}

function targetOf(change: Change, task: TaskItem | null, followed: ReadonlySet<CourseId>): NewsTarget {
  if (change.kind === 'hidden' || change.kind === 'removed') return null;
  if (change.kind === 'neosia_grade') return { hash: routeHash('nilai') };
  if (change.kind === 'activity_status') return { hash: routeHash('nilai', 'mkpk') };
  if (change.kind === 'calendar_moved') return { hash: routeHash('kalender', change.start) };
  if (change.kind === 'schedule_changed') return { hash: routeHash('kalender') };
  // Its words are only on SIKOLA.
  const url = changeUrl(change);
  if (change.kind === 'forum' && url) return { url };
  if (task) return { hash: routeHash('tugas', task.task.eventId) };
  if ('notification' in change && url) return { url };
  if (change.kind !== 'other_notification' && change.courseId !== null && followed.has(change.courseId)) return { hash: routeHash('mata-kuliah', change.courseId) };
  return url ? { url } : null;
}

export function newsRow(entry: Pick<ChangeLogEntry, 'id' | 'at' | 'change' | 'seen'>, facts: NewsFacts): NewsRow {
  const { change } = entry;
  const task = taskOf(change, facts.tasks);
  return {
    id: entry.id,
    picture: changePicture(change),
    title: titleOf(change, task, facts.w),
    line: lineOf(change, task, facts),
    when: whenLabel(entry.at, facts),
    unread: !entry.seen,
    to: targetOf(change, task, facts.followed),
  };
}

export interface NewsFilter {
  kind: UpdateCategory | null;
  courseId: string | null;
}

export const newsMatches = ({ change }: Pick<ChangeLogEntry, 'change'>, { kind, courseId }: NewsFilter): boolean =>
  (kind === null || categoryOf(change) === kind) && (courseId === null || String(change.courseId) === courseId);

/** A message from Sulo that was closed: read, and here until it ends. */
export interface ClosedMessage {
  id: string;
  at: UnixSeconds;
  title: string;
  line: string;
}
const messageRow = ({ id, at, title, line }: ClosedMessage, facts: NewsFacts): NewsRow => ({ id: `sulo-${id}`, picture: 'sulo', title, line, when: whenLabel(at, facts), unread: false, to: { message: id } });

/** Newest first, under their headings. Messages from Sulo belong to no kind and no course. */
export function newsSections(entries: readonly ChangeLogEntry[], filter: NewsFilter, facts: NewsFacts, messages: readonly ClosedMessage[] = []): { key: NewsGroupKey; rows: NewsRow[] }[] {
  const all = [
    ...entries.filter((e) => newsMatches(e, filter)).map((e) => ({ at: e.at, row: () => newsRow(e, facts) })),
    ...(filter.kind === null && filter.courseId === null ? messages : []).map((x) => ({ at: x.at, row: () => messageRow(x, facts) })),
  ].sort((a, b) => b.at - a.at);
  const groups = new Map<NewsGroupKey, NewsRow[]>();
  for (const { at, row } of all) {
    const key = newsGroup(at, facts.now, facts.timeZone);
    groups.set(key, [...(groups.get(key) ?? []), row()]);
  }
  return [...groups].map(([key, rows]) => ({ key, rows }));
}

/** Sets these entries read or unread and leaves every other one as it is. */
export const withSeen = (log: readonly ChangeLogEntry[], ids: ReadonlySet<string>, seen: boolean): ChangeLogEntry[] => log.map((e) => (ids.has(e.id) && e.seen !== seen ? { ...e, seen } : e));
