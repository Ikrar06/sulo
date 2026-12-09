// The phone's taps that write to SIKOLA (owner decision, 9 Dec 2026). Each is
// one tap, one write, through core's gates (moodle/client.ts callWrite): the
// remote switch per feature, the account check, the budget, SuloSession's lock.
// Nothing here runs in "Lihat data terakhir" or in pnpm mobile:web.

import type { Platform } from '@sulo/core/platform';
import { completionToSikola, type CompletionResult } from '@sulo/core/write/completion';
import { markNotificationReadOnSikola, type NoteReadResult } from '@sulo/core/write/notification-read';
import { ownTaskChanges, ownTaskToSikolaCalendar } from '@sulo/core/write/own-calendar';
import type { OwnTask } from '@sulo/core/tasks/own';
import { isReadOnly } from './read-only';
import { sikolaWriter } from './sync';

const offline = (): boolean => (__SULO_WEB_FAKE__ && import.meta.env.MODE === 'web') || isReadOnly();

/** A news entry from a SIKOLA notification was opened: mark that notification read there too. Never throws. */
export async function noteOpened(platform: Platform, entryId: string): Promise<NoteReadResult> {
  if (offline()) return 'skipped';
  return markNotificationReadOnSikola({ writer: sikolaWriter(platform), store: platform.store, clock: platform.clock }, entryId).catch(() => 'failed' as const);
}

/** A done mark settled: tick or untick the activity's manual completion on SIKOLA, when the user chose so. Never throws. */
export async function doneSettled(platform: Platform, eventId: number, done: boolean): Promise<CompletionResult> {
  if (offline()) return 'skipped';
  return completionToSikola({ writer: sikolaWriter(platform), store: platform.store, clock: platform.clock }, eventId, done).catch(() => 'failed' as const);
}

/** The user changed their added tasks: each touched task's event in the SIKOLA calendar follows, one at a time. Never throws. */
export async function ownTasksChanged(platform: Platform, before: readonly OwnTask[], after: readonly OwnTask[]): Promise<void> {
  if (offline()) return;
  const deps = { writer: sikolaWriter(platform), store: platform.store, clock: platform.clock };
  for (const [was, now] of ownTaskChanges(before, after)) await ownTaskToSikolaCalendar(deps, was, now).catch(() => 'failed' as const);
}
