// "Selamat datang kembali", once after Sulo was not opened for two weeks (native/shared WelcomeStore.kt):
// what came meanwhile, or what keeps it from being known. Unlike on the phone nothing is read by itself:
// opening a page sends no request, so data from before the break gets a button. Pure, plus three store helpers.

import { buildTaskItems } from '../dashboard/tasks';
import { isNewTaskActivity } from '../radar/task-modules';
import type { UserData } from '../storage';
import type { KeyValueStore, UnixSeconds } from '../types';
import { LAST_OPEN_KEY, markOpened } from '../watch/idle';
import { taskOf } from './news-page';
import type { Banner } from './popup-view';

export const BACK_KEY = 'global:backFromBreak';
export const BREAK_DAYS = 14;
const DAY = 86_400;
/** Greeted within a day of coming back, or not at all. */
const GREET_FOR = DAY;
/** Data from a check this shortly before the return is as good as new. */
const FRESH_FOR = 3600;

export interface Back {
  /** When Sulo was last open before the break. */
  since: UnixSeconds;
  /** When it was opened again. */
  at: UnixSeconds;
}

/** In the place of `markOpened`: a return after a break is kept until it has been greeted. */
export async function noteReturn(store: KeyValueStore, now: UnixSeconds): Promise<void> {
  const last = (await store.get<number>(LAST_OPEN_KEY)) ?? null;
  if (last !== null && now - last >= BREAK_DAYS * DAY) await store.set(BACK_KEY, { since: last, at: now } satisfies Back);
  await markOpened(store, now);
}

export async function readBack(store: KeyValueStore, now: UnixSeconds): Promise<Back | null> {
  const back = await store.get<Back>(BACK_KEY);
  return back && typeof back.since === 'number' && typeof back.at === 'number' && now - back.at < GREET_FOR ? back : null;
}

export const forgetBack = (store: KeyValueStore): Promise<void> => store.remove(BACK_KEY);

export type WelcomeAct = 'news' | 'tasks' | 'start' | 'signIn' | 'refresh';

export type WelcomeState =
  | { kind: 'reading' }
  | { kind: 'signIn'; act: 'signIn' }
  | { kind: 'unreachable'; act: 'start' }
  | { kind: 'stopped'; since: UnixSeconds; act: 'refresh' }
  | { kind: 'found'; tasks: number; grades: number; all: number; late: number; act: 'news' | 'tasks' | 'start' };

export interface WelcomeFacts {
  back: Back;
  user: Pick<UserData, 'tasks' | 'taskState' | 'courses' | 'changes' | 'taskGrades'>;
  banner: Banner | null;
  syncing: boolean;
  lastSyncAt: UnixSeconds | null;
  now: UnixSeconds;
  /** "Perbarui" was pressed here and has ended. */
  tried: boolean;
}

/** Null: something else is wrong, and its own line says so. */
export function welcomeState({ back, user, banner, syncing, lastSyncAt, now, tried }: WelcomeFacts): WelcomeState | null {
  if (lastSyncAt === null) return null;
  if (banner?.kind === 'session_expired') return { kind: 'signIn', act: 'signIn' };
  const behind = lastSyncAt < back.at - FRESH_FOR;
  if (behind) {
    if (banner?.kind === 'offline') return { kind: 'unreachable', act: 'start' };
    if (syncing) return { kind: 'reading' };
    if (banner && !['stale', 'saver', 'notifications_off'].includes(banner.kind)) return null;
    return tried ? { kind: 'unreachable', act: 'start' } : { kind: 'stopped', since: lastSyncAt, act: 'refresh' };
  }
  return found(back.since, user, now);
}

/** Since Sulo was last open, and not since it stopped: what came in the days between was not seen either. */
function found(since: UnixSeconds, user: WelcomeFacts['user'], now: UnixSeconds): WelcomeState {
  const items = buildTaskItems(user);
  const late = items.filter(({ status, task }) => status === 'pending' && task.dueAt !== null && task.dueAt >= since && task.dueAt < now).length;
  const tasks = new Set<string>();
  let grades = 0;
  let other = 0;
  for (const { id, at, seen, change } of user.changes) {
    if (seen || at < since) continue;
    const task = taskOf(change, items);
    if (change.kind === 'task_added' || isNewTaskActivity(change)) {
      const due = task ? task.task.dueAt : change.kind === 'task_added' ? change.dueAt : null;
      // A new task that is over already is late or done, and not new.
      if ((due !== null && due < now) || (task && task.status !== 'pending')) continue;
      // The course page and the calendar may both have told of it.
      tasks.add(task ? `task:${task.task.eventId}` : 'cmId' in change && change.cmId !== null ? `cm:${change.cmId}` : id);
    } else if (change.kind === 'neosia_grade' || (change.kind === 'grade_feedback' && task?.gradeRead)) grades += 1;
    else other += 1;
  }
  const all = tasks.size + grades + other;
  return { kind: 'found', tasks: tasks.size, grades, all, late, act: all > 0 ? 'news' : late > 0 ? 'tasks' : 'start' };
}
