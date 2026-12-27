// News that comes from elsewhere than SIKOLA's sync: it joins the current account's log, and leaves it with its source.

import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import type { Change, ChangeLogEntry, KeyValueStore, UnixSeconds } from '../types';
import { appendChanges } from './log';

/** Nothing without an account. */
export async function recordChanges(store: KeyValueStore, now: UnixSeconds, changes: readonly Change[]): Promise<void> {
  const userId = changes.length === 0 ? null : await currentUser(store);
  if (userId === null) return;
  await writeUserIfCurrent(store, userId, 'changes', appendChanges(await readUser(store, userId, 'changes'), changes, now));
}

/** Every account's news of these kinds is gone. */
export async function dropChanges(store: KeyValueStore, kinds: readonly Change['kind'][]): Promise<void> {
  for (const key of (await store.keys('u:')).filter((k) => k.endsWith(':changes'))) {
    const log = await store.get<unknown>(key);
    if (!Array.isArray(log)) continue;
    const kept = (log as ChangeLogEntry[]).filter((e) => !kinds.includes(e?.change?.kind));
    if (kept.length < log.length) await store.set(key, kept);
  }
}
