// The phone's taps that write to SIKOLA (owner decision, 9 Dec 2026). Each is
// one tap, one write, through core's gates (moodle/client.ts callWrite): the
// remote switch per feature, the account check, the budget, SuloSession's lock.
// Nothing here runs in "Lihat data terakhir" or in pnpm mobile:web.

import type { Platform } from '@sulo/core/platform';
import { markNotificationReadOnSikola, type NoteReadResult } from '@sulo/core/write/notification-read';
import { isReadOnly } from './read-only';
import { sikolaWriter } from './sync';

const offline = (): boolean => (__SULO_WEB_FAKE__ && import.meta.env.MODE === 'web') || isReadOnly();

/** A news entry from a SIKOLA notification was opened: mark that notification read there too. Never throws. */
export async function noteOpened(platform: Platform, entryId: string): Promise<NoteReadResult> {
  if (offline()) return 'skipped';
  return markNotificationReadOnSikola({ writer: sikolaWriter(platform), store: platform.store, clock: platform.clock }, entryId).catch(() => 'failed' as const);
}
