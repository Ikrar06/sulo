// The loop guard (moodle/budget.ts) holds every request for half an hour once ten went out within five minutes.
// Sending a few files can need more than that, and stopping in the middle would leave the student in the dark. So a
// hand-in waits until there is room again, and never trips the guard. The guard itself stays as it is.

import { LOOP_GUARD } from '../moodle/limits';
import type { SubmitStep } from './submission-form';
import type { BudgetState, UnixSeconds } from '../types';

/** What one step costs: a write is preceded by the question who is signed in. */
const requestsOf = (step: SubmitStep): number => (step.kind === 'read' ? 1 : 2);

/** When this step may go; `now` when it may go at once (also while the guard holds already: the gateway then says so). */
export function mayGoAt(state: BudgetState, now: UnixSeconds, step: SubmitStep): UnixSeconds {
  if (state.pausedUntil !== undefined && now < state.pausedUntil) return now;
  const recent = (state.recent ?? []).filter((t) => now - t < LOOP_GUARD.windowSec);
  const over = recent.length + requestsOf(step) - LOOP_GUARD.posts;
  return over <= 0 ? now : recent[over - 1]! + LOOP_GUARD.windowSec;
}

/** Files in one go: at two requests each, more than this would mean waiting several times over. */
export const HAND_IN_MAX_FILES = 5;
