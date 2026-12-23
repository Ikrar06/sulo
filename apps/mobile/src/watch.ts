// "Pantau tugas baru" on the phone: the user's choice and what the screens
// show about it. A key of the app's own (not the shared prefs), so the
// extension is untouched. New installs turn it on during onboarding;
// installs from before it stay off until the user turns it on. The checks
// themselves run natively (watch-native.ts, WatchWorker); their timings
// come from the worker (readWatchStatus).

import type { Platform } from '@sulo/core/platform';

export const WATCH_KEY = 'mobile:watch';

export interface WatchState {
  /** The user's switch. In force only while the remote config allows it. */
  enabled: boolean;
  /** The app-lock offer is made once, the first time watching is turned on. */
  lockOffered: boolean;
  /** The sleep help was closed; it shows once. */
  sleepHelpDismissed: boolean;
  /** The offer to turn watching on after a session ended was answered; it shows once. */
  expiredOfferAnswered: boolean;
}

export const DEFAULT_WATCH: WatchState = { enabled: false, lockOffered: false, sleepHelpDismissed: false, expiredOfferAnswered: false };

/**
 * The session ended while watching was off: offer it once (user feedback, Dec 2026).
 * Never while the maintainer has watching off, never twice.
 */
export function offersWatchAfterExpiry(watch: WatchState, remoteEnabled: boolean, expired: boolean): boolean {
  return expired && remoteEnabled && !watch.enabled && !watch.expiredOfferAnswered;
}

export async function readWatch(platform: Platform): Promise<WatchState> {
  return { ...DEFAULT_WATCH, ...((await platform.store.get<Partial<WatchState>>(WATCH_KEY)) ?? {}) };
}

export async function updateWatch(platform: Platform, patch: Partial<WatchState>): Promise<WatchState> {
  const next = { ...(await readWatch(platform)), ...patch };
  await platform.store.set(WATCH_KEY, next);
  return next;
}
