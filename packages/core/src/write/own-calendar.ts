// "Masukkan ke kalender SIKOLA" (owner decision, 9 Dec 2026): a task the
// student adds in Sulo, with a due time, also goes into their own private
// SIKOLA calendar as a user event, so it shows where SIKOLA shows deadlines.
// Only when the user turned it on, only while the maintainer has the feature
// on, and only as the direct result of the user adding, editing or deleting
// that task: one create, or one delete and one create for an edit, or one
// delete; never in the background, never retried by itself, never for a
// SIKOLA task. Which event belongs to which task is kept per account
// (sikolaWrites.calendar), so Sulo only ever deletes an event it made.

import type { MoodleWriter } from '../moodle/client';
import { writeAllowed, writeAnswers, writeCalls } from '../moodle/write-calls';
import { readPrefs } from '../prefs';
import { readRemoteConfig } from '../remote/remote-config';
import { currentUser, readUser, writeUserIfCurrent, type SikolaWrites } from '../storage';
import type { OwnTask } from '../tasks/own';
import type { Clock, KeyValueStore, UnixSeconds, UserId } from '../types';
import { userEventForm } from './calendar-form';

export type OwnCalendarResult = 'sent' | 'skipped' | 'refused' | 'failed';

interface Deps {
  writer: Pick<MoodleWriter, 'callWrite'>;
  store: KeyValueStore;
  clock: Clock;
}

const minute = (at: UnixSeconds): number => Math.floor(at / 60) * 60;

/** What the calendar should hold for a task: its name and minute, or nothing. */
function wanted(task: OwnTask | null): { name: string; at: number } | null {
  return task && task.dueAt !== null ? { name: task.title, at: minute(task.dueAt) } : null;
}

/**
 * Brings the SIKOLA calendar in line with one change the user just made to an
 * added task: `before` is the task as it was (null when new), `after` as it is
 * now (null when deleted).
 */
export async function ownTaskToSikolaCalendar(deps: Deps, before: OwnTask | null, after: OwnTask | null): Promise<OwnCalendarResult> {
  const { store } = deps;
  const user = await currentUser(store);
  if (user === null) return 'skipped';
  if (!(await readPrefs(store)).ownToSikolaCalendar) return 'skipped';
  if (!writeAllowed(await readRemoteConfig(store), 'calendar')) return 'skipped';

  const taskId = String((after ?? before)?.id ?? '');
  if (taskId === '') return 'skipped';
  const was = wanted(before);
  const now = wanted(after);
  const mapped = (await readUser(store, user, 'sikolaWrites')).calendar[taskId];
  const same = was !== null && now !== null && was.name === now.name && was.at === now.at;
  if (mapped !== undefined && same) return 'skipped';
  if (mapped === undefined && now === null) return 'skipped';

  if (mapped !== undefined) {
    const removed = await deleteEvent(deps, user, taskId, mapped);
    if (removed !== 'sent') return removed;
  }
  if (now === null) return 'sent';
  return createEvent(deps, user, taskId, now);
}

async function updateBook(store: KeyValueStore, user: UserId, change: (book: SikolaWrites) => SikolaWrites): Promise<void> {
  const book = await readUser(store, user, 'sikolaWrites');
  await writeUserIfCurrent(store, user, 'sikolaWrites', change(book));
}

const withoutTask = (taskId: string) => (book: SikolaWrites): SikolaWrites => {
  const { [taskId]: _gone, ...calendar } = book.calendar;
  return { ...book, calendar };
};

async function deleteEvent(deps: Deps, user: UserId, taskId: string, eventId: number): Promise<OwnCalendarResult> {
  let outcome;
  try {
    outcome = await deps.writer.callWrite(writeCalls.deleteEvent(eventId), { source: 'manual', expectUser: user });
  } catch {
    return 'failed';
  }
  // Gone either way: deleted now, or already deleted on SIKOLA (SIKOLA answers with an error).
  if (outcome.kind === 'ok' || outcome.kind === 'write_error') {
    await updateBook(deps.store, user, withoutTask(taskId));
    return 'sent';
  }
  return 'failed';
}

async function createEvent(deps: Deps, user: UserId, taskId: string, event: { name: string; at: number }): Promise<OwnCalendarResult> {
  let outcome;
  try {
    outcome = await deps.writer.callWrite(writeCalls.createUserEvent(userEventForm(user, event.name, event.at as UnixSeconds)), {
      source: 'manual',
      expectUser: user,
    });
  } catch {
    return 'failed';
  }
  if (outcome.kind === 'write_error') return 'refused';
  if (outcome.kind !== 'ok') return 'failed';
  const answer = writeAnswers.core_calendar_submit_create_update_form.safeParse(outcome.data);
  const made = answer.success ? answer.data.event : undefined;
  if (!made) return 'refused';
  await updateBook(deps.store, user, (book) => ({ ...book, calendar: { ...book.calendar, [taskId]: made.id } }));
  // SIKOLA read the time in another zone than the campus one: take the wrong event back out.
  if (made.timestart !== event.at) {
    await deleteEvent(deps, user, taskId, made.id);
    return 'refused';
  }
  return 'sent';
}

/** The tasks one edit of the list touched, as [before, after] pairs (null for added or removed). Pure. */
export function ownTaskChanges(before: readonly OwnTask[], after: readonly OwnTask[]): [OwnTask | null, OwnTask | null][] {
  const was = new Map(before.map((o) => [o.id, o]));
  const now = new Map(after.map((o) => [o.id, o]));
  const changed: [OwnTask | null, OwnTask | null][] = [];
  for (const o of after) {
    const old = was.get(o.id) ?? null;
    if (old !== o) changed.push([old, o]);
  }
  for (const o of before) if (!now.has(o.id)) changed.push([o, null]);
  return changed;
}
