import type { BudgetState, Clock, KeyValueStore, RequestSource } from '../types';
import { DAILY_BUDGET, DAILY_CALL_BUDGET, LOOP_GUARD } from './limits';

export const BUDGET_KEY = 'global:budget';

/**
 * Why a request was refused with BUDGET_EXHAUSTED, for one calm line:
 * 'short' while the loop guard pauses (minutes), else 'day' (the hard limit,
 * until the local reset).
 */
export const restKind = (state: BudgetState, now: number): 'short' | 'day' => (loopPaused(state, now) ? 'short' : 'day');

/** True while the loop guard holds every request. */
export const loopPaused = (state: BudgetState, now: number): boolean => state.pausedUntil !== undefined && now < state.pausedUntil;

/** Budget for the current local day. A stored state from another day counts as zero. */
export async function readBudget(store: KeyValueStore, clock: Clock): Promise<BudgetState> {
  const today = clock.localDate();
  const stored = await store.get<BudgetState>(BUDGET_KEY);
  if (!stored || stored.date !== today) return { date: today, used: 0 };
  return stored;
}

/** What is left today: requests (POST and GET) and Moodle function calls. */
export function remainingQuota(
  state: BudgetState,
  limits: { requests: number; calls: number } = { requests: DAILY_BUDGET, calls: DAILY_CALL_BUDGET },
): { posts: number; calls: number } {
  return { posts: Math.max(0, limits.requests - state.used), calls: Math.max(0, limits.calls - (state.calls ?? 0)) };
}

/**
 * Reserves one request from the daily budget and persists it before the
 * request is sent, so the count survives a service worker restart.
 * A batch also reserves its function calls (`calls`), counted separately.
 * Callers must serialize calls (the client queue does) to avoid lost updates.
 */
export async function reserveRequest(
  store: KeyValueStore,
  clock: Clock,
  limit: number = DAILY_BUDGET,
  source: RequestSource = 'manual',
  withCourseList = false,
  calls = 0,
  callLimit: number = DAILY_CALL_BUDGET,
): Promise<boolean> {
  const current = await readBudget(store, clock);
  const now = clock.now();
  // Hard limits and the loop guard refuse silently (the dev log shows why).
  if (current.used >= limit) return false;
  if (calls > 0 && (current.calls ?? 0) + calls > callLimit) return false;
  if (current.pausedUntil !== undefined && now < current.pausedUntil) return false;
  // Grade pages (source 'assign', owner's rule of 27 Nov 2026) are bounded by their own rules (tasks/grade-sweep.ts:
  // one sweep every 10 minutes, every course at most once in it, the day's budget): outside the loop guard's count,
  // so one sync can read every course without pausing Sulo. A pause already in force still stops them.
  // A confirmed hand-in (source 'submit', owner decision of 26 Dec 2026) is bounded too: by the files the student confirmed, two
  // requests each, and the day's budget. Stopping in the middle of one would leave them in the dark.
  const guarded = source !== 'assign' && source !== 'submit';
  const recent = (current.recent ?? []).filter((t) => now - t < LOOP_GUARD.windowSec);
  if (guarded && recent.length >= LOOP_GUARD.posts) {
    await store.set<BudgetState>(BUDGET_KEY, { ...current, recent, pausedUntil: now + LOOP_GUARD.pauseSec });
    return false;
  }
  const bySource = { ...current.bySource, [source]: (current.bySource?.[source] ?? 0) + 1 };
  const next: BudgetState = {
    date: current.date,
    used: current.used + 1,
    bySource,
    withCourseList: (current.withCourseList ?? 0) + (withCourseList ? 1 : 0),
    ...(calls > 0 || current.calls !== undefined ? { calls: (current.calls ?? 0) + calls } : {}),
    recent: guarded ? [...recent, now] : recent,
  };
  await store.set<BudgetState>(BUDGET_KEY, next);
  return true;
}
