// The last notifications Sulo showed, for the bug report (1.2.0): when, which kind, and for a task reminder
// which stage. Never a task, course or any text of the notification. Kept on the device, 20 at most, so a
// report like "it keeps notifying" can be read instead of guessed.

import type { KeyValueStore, UnixSeconds } from '../types';
import type { Notice } from './plan';

export const SHOWN_LOG_KEY = 'global:notifyLog';
export const SHOWN_LOG_MAX = 20;

export interface ShownEntry {
  at: UnixSeconds;
  kind: Notice['kind'] | 'test';
  /** A task reminder's stage in minutes before the due time, or "snooze". */
  stage?: string;
}

const KINDS = new Set(['task', 'summary', 'morning', 'session', 'changes', 'changes_summary', 'calendar', 'krs', 'nudge', 'test']);

/** What a shown notice leaves in the log. */
export function shownEntry(notice: Notice, at: UnixSeconds): ShownEntry {
  if (notice.kind !== 'task') return { at, kind: notice.kind };
  // "t:<id>:<stage>:<due>" or "t:<id>:snooze:<until>": only the third part is kept.
  const stage = notice.key.split(':')[2];
  return { at, kind: 'task', ...(stage && /^(\d{1,5}|snooze)$/.test(stage) ? { stage } : {}) };
}

export async function readShownLog(store: KeyValueStore): Promise<ShownEntry[]> {
  const raw = await store.get<unknown>(SHOWN_LOG_KEY);
  if (!Array.isArray(raw)) return [];
  return raw.filter((e): e is ShownEntry => typeof e === 'object' && e !== null && typeof (e as ShownEntry).at === 'number' && KINDS.has((e as ShownEntry).kind)).slice(0, SHOWN_LOG_MAX);
}

/** Newest first. */
export async function recordShown(store: KeyValueStore, entries: readonly ShownEntry[]): Promise<void> {
  if (entries.length === 0) return;
  await store.set(SHOWN_LOG_KEY, [...[...entries].reverse(), ...(await readShownLog(store))].slice(0, SHOWN_LOG_MAX));
}
