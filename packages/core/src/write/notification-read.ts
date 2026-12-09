// "Tandai terbaca di SIKOLA" (owner decision, 9 Dec 2026): when the user
// opens a piece of news that came from a SIKOLA notification, Sulo marks that
// notification read on SIKOLA too, so the bell there does not show it again.
// One write per tap, only for a notification SIKOLA still had unread, only
// while the maintainer has the feature on, and never again for the same one:
// the stored entry is marked read whether or not SIKOLA took it, so a failure
// is never retried by itself. Opening the link never waits for this.

import type { MoodleWriter, WriteOutcome } from '../moodle/client';
import { writeAllowed, writeCalls } from '../moodle/write-calls';
import { readRemoteConfig } from '../remote/remote-config';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import type { ChangeLogEntry, Clock, KeptNotification, KeyValueStore } from '../types';

export type NoteReadResult = 'sent' | 'skipped' | 'failed';

/** The SIKOLA notification behind a news entry, when it is one still unread there. */
export function unreadNotificationOf(entry: Pick<ChangeLogEntry, 'change'>): KeptNotification | null {
  const c = entry.change;
  if (c.kind !== 'grade_feedback' && c.kind !== 'forum' && c.kind !== 'other_notification') return null;
  return c.notification.read ? null : c.notification;
}

export async function markNotificationReadOnSikola(deps: { writer: Pick<MoodleWriter, 'callWrite'>; store: KeyValueStore; clock: Clock }, entryId: string): Promise<NoteReadResult> {
  const { writer, store, clock } = deps;
  const user = await currentUser(store);
  if (user === null) return 'skipped';
  if (!writeAllowed(await readRemoteConfig(store), 'notificationsRead')) return 'skipped';
  const log = await readUser(store, user, 'changes');
  const entry = log.find((e) => e.id === entryId);
  const note = entry ? unreadNotificationOf(entry) : null;
  if (!note) return 'skipped';

  // Mark it read here first: one tap is one try, never a retry loop.
  await writeUserIfCurrent(store, user, 'changes', log.map((e) => (e.id === entryId ? withRead(e) : e)));
  let outcome: WriteOutcome;
  try {
    outcome = await writer.callWrite(writeCalls.markNotificationRead(note.id, clock.now()), { source: 'manual', expectUser: user });
  } catch {
    return 'failed';
  }
  return outcome.kind === 'ok' ? 'sent' : 'failed';
}

function withRead(entry: ChangeLogEntry): ChangeLogEntry {
  const c = entry.change;
  if (c.kind !== 'grade_feedback' && c.kind !== 'forum' && c.kind !== 'other_notification') return entry;
  return { ...entry, change: { ...c, notification: { ...c.notification, read: true } } };
}
