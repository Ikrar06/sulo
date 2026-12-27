// A task's details from SIKOLA (2.0.0 extension; owner, 27 Dec 2026): what the lecturer wrote and what may be
// handed in, before a file is chosen. Read when the student opens the task, one task at a time, never in the
// background: one GET of its page and, where SIKOLA offers its form and the maintainer's submit switch is on, one
// GET of that form. Both go through the client's gates. Kept for 24 hours per account.
//
// The form is never opened for an assignment with a time limit: there the student starts the clock, on SIKOLA.

import { readBudget, remainingQuota } from '../moodle/budget';
import type { MoodleClient, MoodleWriter } from '../moodle/client';
import { HTML_ON_DEMAND_TTL_H } from '../moodle/limits';
import { readSession } from '../moodle/session';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import type { Clock, KeyValueStore, UnixSeconds, UserId } from '../types';
import { rulesOf, type HandInRules } from '../view/hand-in';
import { keepSeen, waitsAfterHandIn } from '../view/hand-in-record';
import { readEditPage, readStatusPage } from '../write/hand-in-pages';
import { parseTaskPage, type TaskPage } from './details';
import { assignViewPath } from './grade';
import { ownPage } from './grade-service';
import { DAY_SPARE } from './grade-sweep';

export const DETAILS_FRESH_SEC = HTML_ON_DEMAND_TTL_H * 3600;
/** After a form that did not come, it is asked for again sooner. */
export const DETAILS_RETRY_SEC = 3600;
export const TASK_DETAILS_MAX = 60;

export interface TaskDetails extends Pick<TaskPage, 'text' | 'files' | 'pictures'> {
  at: UnixSeconds;
  /** Read again from then on. */
  until: UnixSeconds;
  /** The lecturer's limits; null where Sulo does not know them. */
  rules: Pick<HandInRules, 'maxFiles' | 'maxBytes' | 'accepted'> | null;
  /** Handed in on SIKOLA only: text to type, a time limit, or fields Sulo does not know. */
  elsewhere: boolean;
}

/** What is kept is asked for again the next time, or at once in a task that is open: it was handed in since. */
export const detailsOutdated = (map: TaskDetailsMap, cmid: number): TaskDetailsMap => (map[String(cmid)] ? { ...map, [String(cmid)]: { ...map[String(cmid)]!, until: 0 } } : map);

/** Keyed by the assignment's cmid. */
export type TaskDetailsMap = Record<string, TaskDetails>;

export type TaskDetailsOutcome = { status: 'ok' } | { status: 'failed'; reason: string };

export interface TaskDetailsDeps {
  client: MoodleClient & Pick<MoodleWriter, 'submitStep'>;
  store: KeyValueStore;
  clock: Clock;
}

const failed = (reason: string): TaskDetailsOutcome => ({ status: 'failed', reason });

async function limitsOf(deps: TaskDetailsDeps, user: UserId, cmid: number): Promise<Pick<TaskDetails, 'rules' | 'elsewhere'> | null> {
  const page = await deps.client.submitStep({ kind: 'read', page: 'form', cmid }, { source: 'manual', expectUser: user });
  if (page.kind !== 'page') return null;
  const read = readEditPage(page.html, cmid, user);
  if (read.kind !== 'form') return { rules: null, elsewhere: read.kind === 'unsupported' };
  const { maxFiles, maxBytes, accepted } = rulesOf(read.form, { drafts: null, statement: '' });
  return { rules: { maxFiles, maxBytes, accepted }, elsewhere: false };
}

/** Reads and keeps the details of one of the student's own assignments, unless they are fresh. Never throws. */
export async function taskDetailsForCurrent(deps: TaskDetailsDeps, cmid: number): Promise<TaskDetailsOutcome> {
  try {
    const user = await currentUser(deps.store);
    if (user === null) return failed('NO_ACCOUNT');
    const now = deps.clock.now();
    const task = (await readUser(deps.store, user, 'tasks')).find((t) => t.cmId === cmid && t.module === 'assign');
    if (!task) return failed('NOT_A_TASK');
    const kept = (await readUser(deps.store, user, 'taskDetails'))[String(cmid)];
    if (kept && now < kept.until) return { status: 'ok' };
    if ((await readSession(deps.store)).state === 'EXPIRED') return failed('SESSION_EXPIRED');
    // Looking at tasks never uses up what the day's syncs need.
    if (remainingQuota(await readBudget(deps.store, deps.clock)).posts <= DAY_SPARE) return failed('BUDGET_EXHAUSTED');
    const page = await ownPage(deps, user, assignViewPath(cmid), now);
    if (!('html' in page)) return failed(page.status === 'failed' ? page.reason : page.status);
    const { opens, ...written } = parseTaskPage(page.html);
    // The same page says for sure what the list only suggests by leaving the task out.
    if (readStatusPage(page.html)?.code === 'submitted') {
      const state = await readUser(deps.store, user, 'taskState');
      const next = keepSeen(state, task);
      if (next !== state) await writeUserIfCurrent(deps.store, user, 'taskState', next);
    }
    // Handed in already, it can still be changed on SIKOLA until it is due.
    const changeable = task.missingSince === null || waitsAfterHandIn(task, now);
    const limits = opens === 'form' && changeable ? await limitsOf(deps, user, cmid) : { rules: null, elsewhere: opens === 'timed' };
    const details: TaskDetails = {
      ...written,
      at: now,
      until: now + (limits === null ? DETAILS_RETRY_SEC : DETAILS_FRESH_SEC),
      rules: limits === null ? (kept?.rules ?? null) : limits.rules,
      elsewhere: limits === null ? (kept?.elsewhere ?? false) : limits.elsewhere,
    };
    const [all, tasks] = await Promise.all([readUser(deps.store, user, 'taskDetails'), readUser(deps.store, user, 'tasks')]);
    const known = new Set(tasks.map((t) => String(t.cmId)));
    const next = Object.entries({ ...all, [String(cmid)]: details }).filter(([id]) => known.has(id));
    await writeUserIfCurrent(deps.store, user, 'taskDetails', Object.fromEntries(next.sort((a, b) => b[1].at - a[1].at).slice(0, TASK_DETAILS_MAX)));
    return { status: 'ok' };
  } catch (e) {
    return failed(e instanceof Error ? e.name : 'ERROR');
  }
}
