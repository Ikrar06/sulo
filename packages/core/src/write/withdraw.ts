// Taking back everything that is handed in to an assignment (owner decision, 27 Dec 2026): SIKOLA's own "Remove
// submission", for the 2.0.0 extension. SIKOLA looks neither at a grade nor at a group, and for a group it takes
// away everyone's, so Sulo looks at both first and leaves those to SIKOLA. "Withdrawn" is only said once SIKOLA's
// status says that there is no submission. Never tried again by itself.

import type { MoodleWriter } from '../moodle/client';
import type { UserId } from '../types';
import { readStatusPage, type StatusRead } from './hand-in-pages';
import { withdrawBody } from './submission-form';

type Writer = Pick<MoodleWriter, 'submitStep'>;

export type WithdrawAnswer =
  | 'withdrawn'
  /** It may be a group's, or one of several attempts. */
  | 'group'
  | 'graded'
  /** SIKOLA does not offer it (any more). */
  | 'closed'
  /** It is still handed in, as far as anyone knows. */
  | 'failed'
  /** Nobody saw the end of it. */
  | 'cut_off';

async function statusOf(writer: Writer, user: UserId, cmid: number): Promise<StatusRead | null> {
  const page = await writer.submitStep({ kind: 'read', page: 'status', cmid }, { source: 'manual', expectUser: user });
  return page.kind === 'page' ? readStatusPage(page.html) : null;
}

const isGone = (status: StatusRead): boolean => status.code === 'none' || status.code === 'reopened';

/** `beforeWrite` is awaited right before the one request that changes anything. */
export async function withdrawHandIn(writer: Writer, user: UserId, cmid: number, beforeWrite: () => Promise<void>): Promise<WithdrawAnswer> {
  const before = await statusOf(writer, user, cmid);
  if (before === null) return 'failed';
  if (isGone(before)) return 'withdrawn';
  if (before.graded) return 'graded';
  if (!before.alone) return 'group';
  if (before.code !== 'submitted' || !before.canWithdraw) return 'closed';

  await beforeWrite();
  const done = await writer.submitStep({ kind: 'withdraw', cmid, body: withdrawBody(cmid, user) }, { source: 'manual', expectUser: user });
  if (done.kind === 'refused' || done.kind === 'account_mismatch' || done.kind === 'login_required' || done.kind === 'session_unconfirmed') return 'failed';
  const after = await statusOf(writer, user, cmid);
  if (after === null) return 'cut_off';
  if (isGone(after)) return 'withdrawn';
  // The connection broke and the look came at once: SIKOLA may still be busy with it.
  return done.kind === 'network_error' || done.kind === 'timeout' ? 'cut_off' : 'failed';
}

/** After one whose end nobody saw: only looks. */
export async function checkWithdrawn(writer: Writer, user: UserId, cmid: number): Promise<WithdrawAnswer> {
  const status = await statusOf(writer, user, cmid);
  return status === null ? 'cut_off' : isGone(status) ? 'withdrawn' : 'failed';
}
