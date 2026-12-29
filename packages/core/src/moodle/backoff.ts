import type { BackoffState, Clock, KeyValueStore, UnixSeconds } from '../types';
import { BACKOFF_MAX_H, BACKOFF_STEPS_H, NETWORK_BACKOFF_STEPS_MIN } from './limits';

export const BACKOFF_KEY = 'global:backoff';

const HOUR = 3600;
const IDLE_STATE: BackoffState = { failures: 0, nextAllowedAt: 0 };

/** Wait time after the given number of consecutive failures (1-based). */
export function backoffDelaySeconds(failures: number): number {
  if (failures <= 0) return 0;
  const step = BACKOFF_STEPS_H[failures - 1];
  return (step ?? BACKOFF_MAX_H) * HOUR;
}

/**
 * Parses a Retry-After header (delta seconds or HTTP date) into seconds from now.
 * Returns null when absent or unparseable.
 */
export function parseRetryAfter(header: string | null, now: UnixSeconds): number | null {
  if (!header) return null;
  const trimmed = header.trim();
  if (/^\d+$/.test(trimmed)) return Number(trimmed);
  const date = Date.parse(trimmed);
  if (Number.isNaN(date)) return null;
  return Math.max(0, Math.floor(date / 1000) - now);
}

/**
 * The step delay with jitter: a random point between half and the full step
 * (3 h becomes 1.5 to 3 h). Not "full jitter" (0 to the full step) on
 * purpose: a wait of a few minutes after a SIKOLA failure would be a retry
 * storm in disguise, and spreading installs over the second half is enough
 * (docs/ATURAN-REQUEST.md). `random` returns [0, 1]; 1 means no jitter.
 */
export function jitteredDelaySeconds(failures: number, random: () => number = () => 1): number {
  const base = backoffDelaySeconds(failures);
  const r = Math.min(1, Math.max(0, random()));
  return Math.round(base * (0.5 + 0.5 * r));
}

/** Next state after a failure. Retry-After can only lengthen the wait, capped at 24 h. */
export function afterFailure(
  prev: BackoffState,
  now: UnixSeconds,
  retryAfterSeconds: number | null = null,
  random: () => number = () => 1,
): BackoffState {
  const failures = prev.failures + 1;
  const computed = jitteredDelaySeconds(failures, random);
  const honored = Math.min(Math.max(computed, retryAfterSeconds ?? 0), BACKOFF_MAX_H * HOUR);
  return { failures, nextAllowedAt: now + honored };
}

/**
 * Next state after a network error (no answer, not a timeout). While nothing
 * else has failed, the first two wait minutes, not hours; the third, or one
 * after a SIKOLA failure, takes the hour ladder like any other failure.
 */
export function afterNetworkFailure(prev: BackoffState, now: UnixSeconds, random: () => number = () => 1): BackoffState {
  const streak = prev.network ?? 0;
  const minutes = prev.failures === 0 ? NETWORK_BACKOFF_STEPS_MIN[streak] : undefined;
  if (minutes === undefined) return { ...afterFailure(prev, now, null, random), network: streak + 1 };
  const r = Math.min(1, Math.max(0, random()));
  return { failures: 0, network: streak + 1, nextAllowedAt: now + Math.round(minutes * 60 * (0.5 + 0.5 * r)) };
}

/** No wait is longer than a day. One that seems to be was written while the device's clock was wrong. */
export function isBackingOff(state: BackoffState, now: UnixSeconds): boolean {
  const left = state.nextAllowedAt - now;
  return (state.failures > 0 || (state.network ?? 0) > 0) && left > 0 && left <= BACKOFF_MAX_H * HOUR;
}

/**
 * Whether the wait holds a hand-in (source 'submit', owner decision, 26 Dec 2026). A dropped connection is the
 * student's own line, not SIKOLA in trouble, so a wait made of nothing but network errors does not: the student may
 * look or send again as soon as they are back. The first two network errors do not count as failures
 * (afterNetworkFailure); one failure more than that came from SIKOLA itself, and holds.
 */
export function holdsHandIn(state: BackoffState, now: UnixSeconds): boolean {
  const network = state.network ?? 0;
  return isBackingOff(state, now) && !(network > 0 && state.failures === Math.max(0, network - NETWORK_BACKOFF_STEPS_MIN.length));
}

/** Each domain has its own backoff; the default key is SIKOLA's. */
export interface BackoffOptions {
  key?: string;
  random?: () => number;
}

export async function readBackoff(store: KeyValueStore, key: string = BACKOFF_KEY): Promise<BackoffState> {
  return (await store.get<BackoffState>(key)) ?? IDLE_STATE;
}

export async function recordFailure(
  store: KeyValueStore,
  clock: Clock,
  retryAfterSeconds: number | null,
  options: BackoffOptions = {},
): Promise<BackoffState> {
  const key = options.key ?? BACKOFF_KEY;
  const next = afterFailure(await readBackoff(store, key), clock.now(), retryAfterSeconds, options.random);
  await store.set(key, next);
  return next;
}

export async function recordNetworkFailure(store: KeyValueStore, clock: Clock, options: BackoffOptions = {}): Promise<BackoffState> {
  const key = options.key ?? BACKOFF_KEY;
  const next = afterNetworkFailure(await readBackoff(store, key), clock.now(), options.random);
  await store.set(key, next);
  return next;
}

export async function recordSuccess(store: KeyValueStore, key: string = BACKOFF_KEY): Promise<void> {
  const current = await readBackoff(store, key);
  if (current.failures !== 0 || current.nextAllowedAt !== 0 || (current.network ?? 0) !== 0) await store.set(key, IDLE_STATE);
}
