// "Centang juga di SIKOLA" (owner decision, 9 Dec 2026): when the user's mark
// on a task settles (the 5-second Urungkan window is over) or they uncheck
// it, Sulo ticks or unticks the activity's manual completion on SIKOLA. Only
// when the user turned it on (lecturers can see completion), only while the
// maintainer has the feature on, only for a SIKOLA activity (never an added
// task), one write per settled change, never retried by itself. An activity
// SIKOLA refuses (automatic completion, or none) is remembered and never
// tried again.

import type { MoodleWriter } from '../moodle/client';
import { writeAllowed, writeCalls } from '../moodle/write-calls';
import { readPrefs } from '../prefs';
import { readRemoteConfig } from '../remote/remote-config';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import { isOwnTask } from '../tasks/own';
import type { Clock, KeyValueStore } from '../types';

export type CompletionResult = 'sent' | 'skipped' | 'refused' | 'failed';

export async function completionToSikola(deps: { writer: Pick<MoodleWriter, 'callWrite'>; store: KeyValueStore; clock: Clock }, eventId: number, done: boolean): Promise<CompletionResult> {
  const { writer, store } = deps;
  const user = await currentUser(store);
  if (user === null) return 'skipped';
  if (!(await readPrefs(store)).doneToSikola) return 'skipped';
  if (!writeAllowed(await readRemoteConfig(store), 'completion')) return 'skipped';
  const task = (await readUser(store, user, 'tasks')).find((t) => t.eventId === eventId);
  if (!task || isOwnTask(task) || task.cmId === null) return 'skipped';
  const cmId = task.cmId;
  const book = await readUser(store, user, 'sikolaWrites');
  if (book.noCompletion.includes(cmId)) return 'skipped';

  let outcome;
  try {
    outcome = await writer.callWrite(writeCalls.setCompletion(cmId, done), { source: 'manual', expectUser: user });
  } catch {
    return 'failed';
  }
  if (outcome.kind === 'ok') return 'sent';
  if (outcome.kind === 'write_error') {
    await writeUserIfCurrent(store, user, 'sikolaWrites', { ...book, noCompletion: [...book.noCompletion, cmId] });
    return 'refused';
  }
  return 'failed';
}
