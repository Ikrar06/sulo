// The extension's "Tugas" (2.0.0): which tasks stand in the list, in which groups, and what the space
// says when there are none. Pure. The phone groups the same way (native/shared TaskListStore.kt).

import { filterTasks, type TaskItem } from '../dashboard/tasks';
import { calendarDaysBetween } from '../format/time';
import type { CourseId, UnixSeconds } from '../types';
import { recordOf } from './hand-in-record';

export type ListFilter = 'open' | 'finished' | 'all';

export type ListGroupKey =
  | 'overdue'
  | 'today'
  | 'week'
  | 'nextWeek'
  | 'later'
  | 'undated'
  /** Finished, by how Sulo knows it. */
  | 'graded'
  | 'marked'
  /** SIKOLA itself said so. */
  | 'handedIn'
  | 'submitted'
  | 'past'
  /** A course the student does not follow. */
  | 'unfollowed';

const ORDER: readonly ListGroupKey[] = ['overdue', 'today', 'week', 'nextWeek', 'later', 'undated', 'graded', 'handedIn', 'marked', 'submitted', 'past', 'unfollowed'];
const FINISHED: ReadonlySet<ListGroupKey> = new Set(['graded', 'handedIn', 'marked', 'submitted', 'past']);

export interface ListGroup {
  key: ListGroupKey;
  items: TaskItem[];
}

export type ListShows =
  | 'list'
  /** Not one task this semester. */
  | 'none_yet'
  /** There were tasks, and none is waiting. */
  | 'all_clear'
  | 'no_match'
  /** Only the chosen filter or course is empty. */
  | 'nothing_here';

export interface ListInput {
  items: readonly TaskItem[];
  filter: ListFilter;
  courseId: CourseId | null;
  query: string;
  /** What SIKOLA calls each course: a search finds it by that name too, not only by the student's own. */
  fullNames?: ReadonlyMap<CourseId, string>;
  /** Just ticked: they keep their place for as long as "Urungkan" is offered. */
  lingering: ReadonlySet<number>;
  now: UnixSeconds;
  timeZone: string;
}

/** By local calendar days: "this week" is the next seven days, so on a Sunday evening Monday is in it. */
export function dueGroup(dueAt: UnixSeconds | null, now: UnixSeconds, timeZone: string): ListGroupKey {
  if (dueAt === null) return 'undated';
  if (dueAt < now) return 'overdue';
  const days = calendarDaysBetween(now, dueAt, timeZone);
  return days === 0 ? 'today' : days < 7 ? 'week' : days < 14 ? 'nextWeek' : 'later';
}

export function groupOf(item: TaskItem, lingering: ReadonlySet<number>, now: UnixSeconds, timeZone: string): ListGroupKey {
  if (item.status === 'pending' || (item.status === 'done' && lingering.has(item.task.eventId))) return dueGroup(item.task.dueAt, now, timeZone);
  if (item.graded) return 'graded';
  if (item.status === 'submitted' && recordOf(item)) return 'handedIn';
  return item.status === 'done' ? 'marked' : item.status === 'inactive' ? 'unfollowed' : item.status;
}

export const isFinishedGroup = (key: ListGroupKey): boolean => FINISHED.has(key);

export function taskList({ items, filter, courseId, query, fullNames, lingering, now, timeZone }: ListInput): { groups: ListGroup[]; shows: ListShows } {
  const searching = query.trim() !== '';
  const byId = new Map(items.map((i) => [i.task.eventId, i]));
  const named = searching && fullNames ? items.map((i) => ({ ...i, courseName: `${i.courseName} ${(i.task.courseId !== null && fullNames.get(i.task.courseId)) || ''}` })) : items;
  const found = filterTasks(named, searching ? { courseId: null, status: 'all', query } : { courseId, status: 'all', query: '' }).map((i) => byId.get(i.task.eventId)!);
  const byKey = new Map<ListGroupKey, TaskItem[]>();
  for (const item of found) {
    const key = groupOf(item, lingering, now, timeZone);
    // A search looks through everything: the filter would hide what someone is looking for.
    if (!searching && filter !== 'all' && (key === 'unfollowed' || isFinishedGroup(key) !== (filter === 'finished'))) continue;
    const list = byKey.get(key);
    if (list) list.push(item);
    else byKey.set(key, [item]);
  }
  const groups = ORDER.filter((key) => byKey.has(key)).map((key) => {
    const list = byKey.get(key)!;
    // What is finished: newest first.
    return { key, items: isFinishedGroup(key) ? [...list].sort((a, b) => (b.task.dueAt ?? 0) - (a.task.dueAt ?? 0)) : list };
  });
  if (groups.length > 0) return { groups, shows: 'list' };
  if (items.length === 0) return { groups, shows: 'none_yet' };
  if (searching) return { groups, shows: 'no_match' };
  return { groups, shows: filter === 'open' && courseId === null ? 'all_clear' : 'nothing_here' };
}

/** The task the panel shows before one is picked: the nearest that can still be met, else the first. */
export function firstPick(groups: readonly ListGroup[]): TaskItem | null {
  return (groups.find((g) => g.key !== 'overdue') ?? groups[0])?.items[0] ?? null;
}

/** What is due next once `sent` is handed in: the nearest deadline still ahead, and one that has passed only when nothing else waits. */
export function nextTask(items: readonly TaskItem[], sent: TaskItem, now: UnixSeconds): TaskItem | null {
  const waiting = items.filter((i) => i.status === 'pending' && i.task.eventId !== sent.task.eventId && i.task.dueAt !== null).sort((a, b) => a.task.dueAt! - b.task.dueAt!);
  return waiting.find((i) => i.task.dueAt! >= now) ?? waiting[0] ?? null;
}
