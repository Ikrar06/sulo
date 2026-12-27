// "Kumpulkan dari Sulo" for whoever is signed in now: the cmid must be one of
// their own assignments Sulo already knows, so a message can never point the
// form at an arbitrary activity. The file travels between the page and the
// service worker as base64 (runtime messages carry JSON only).

import type { MoodleWriter, SubmitOutcome } from '../moodle/client';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import { gradedCmIds } from '../tasks/grade-view';
import type { Clock, KeyValueStore, UserId } from '../types';
import { prepareSubmission, submitFile, type PickedFile, type PrepareResult, type SubmitFacts, type SubmitResult } from './submit';
import { checkHandIn, finishDraft, handInFiles, prepareHandIn, type HandInAnswer, type HandInOrder, type HandInStep, type Prepared, type PreparedForm, type StoredFile } from './hand-in';
import { checkWithdrawn, withdrawHandIn, type WithdrawAnswer } from './withdraw';
import { SUBMIT_MAX_BYTES, type SubmitStep } from './submission-form';

/**
 * The largest file a runtime message can carry: base64 grows it by a third, and Chrome caps a message at 64 MiB.
 * Below SUBMIT_MAX_BYTES; the phone passes bytes natively and keeps the full limit.
 */
export const MESSAGE_FILE_MAX_BYTES = Math.min(SUBMIT_MAX_BYTES, 40 * 1024 * 1024);

export interface SubmitDeps {
  writer: Pick<MoodleWriter, 'submitStep'>;
  store: KeyValueStore;
  clock: Pick<Clock, 'now'>;
}

/** A file as a message carries it. */
export interface PickedFileMessage {
  name: string;
  type: string;
  base64: string;
}

/** Only assignments: the one module whose own form takes a file. */
export const isSubmittableModule = (module: string): boolean => module === 'assign';

async function ownAssignment(store: KeyValueStore, cmid: number): Promise<UserId | null> {
  if (!Number.isSafeInteger(cmid) || cmid <= 0) return null;
  const user = await currentUser(store);
  if (user === null) return null;
  const tasks = await readUser(store, user, 'tasks');
  return tasks.some((t) => t.cmId === cmid && isSubmittableModule(t.module)) ? user : null;
}

/** Graded (a grade read, or SIKOLA's grade notification) and past the due time, from what Sulo keeps. */
async function factsOf(deps: SubmitDeps, user: UserId, cmid: number): Promise<SubmitFacts> {
  const [tasks, changes, grades] = await Promise.all([readUser(deps.store, user, 'tasks'), readUser(deps.store, user, 'changes'), readUser(deps.store, user, 'taskGrades')]);
  const due = tasks.find((t) => t.cmId === cmid)?.dueAt ?? null;
  return { graded: gradedCmIds(changes, grades).has(cmid), late: due !== null && due < deps.clock.now() };
}

/** What is handed in is changed or taken back only before the deadline and before a grade (owner decision, 27 Dec 2026). */
async function mayDrop(deps: SubmitDeps, user: UserId, cmid: number): Promise<boolean> {
  const { graded, late } = await factsOf(deps, user, cmid);
  return !graded && !late;
}

export async function prepareForCurrent(deps: SubmitDeps, cmid: number): Promise<PrepareResult> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return { kind: 'failed', why: 'not_a_task' };
  const read = await prepareSubmission(deps.writer, user, cmid);
  return read.kind === 'ready' ? { ...read, facts: await factsOf(deps, user, cmid) } : read;
}

/** base64 to bytes, or null when it is not base64 or is over the limit. */
export function decodeFile(base64: string): Uint8Array | null {
  if (base64.length > Math.ceil(MESSAGE_FILE_MAX_BYTES / 3) * 4 || !/^[A-Za-z0-9+/]*={0,2}$/.test(base64)) return null;
  try {
    const raw = atob(base64);
    return Uint8Array.from(raw, (c) => c.charCodeAt(0));
  } catch {
    return null;
  }
}

async function markSubmitting(store: KeyValueStore, user: UserId, value: { cmid: number; at: number } | null): Promise<void> {
  const writes = await readUser(store, user, 'sikolaWrites');
  await writeUserIfCurrent(store, user, 'sikolaWrites', { ...writes, submitting: value });
}

/** The phone: the picked file's bytes, straight from the file input. */
export async function submitBytesForCurrent(deps: SubmitDeps, cmid: number, file: PickedFile): Promise<SubmitResult> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return { kind: 'failed', why: 'not_a_task' };
  // Ids only, never the file or its name: what is left after a send that never came back.
  await markSubmitting(deps.store, user, { cmid, at: deps.clock.now() });
  try {
    return await submitFile(deps.writer, user, cmid, file);
  } finally {
    await markSubmitting(deps.store, user, null).catch(() => undefined);
  }
}

/** A hand-in to this assignment was cut off before any answer came back (entry 10: tell it on the next open). */
export async function submitInterrupted(store: KeyValueStore, cmid: number): Promise<boolean> {
  const user = await currentUser(store);
  if (user === null) return false;
  return (await readUser(store, user, 'sikolaWrites')).submitting?.cmid === cmid;
}

/** The student read the line (or opened SIKOLA): it goes. */
export async function clearSubmitInterrupted(store: KeyValueStore, cmid: number): Promise<void> {
  if (await submitInterrupted(store, cmid)) {
    const user = (await currentUser(store))!;
    await markSubmitting(store, user, null);
  }
}

/** The extension: the file as a runtime message carries it. */
export async function submitForCurrent(deps: SubmitDeps, cmid: number, file: PickedFileMessage): Promise<SubmitResult> {
  if ((await ownAssignment(deps.store, cmid)) === null) return { kind: 'failed', why: 'not_a_task' };
  const bytes = decodeFile(file.base64);
  if (bytes === null) return { kind: 'refused_file', check: 'too_big' };
  return submitBytesForCurrent(deps, cmid, { name: file.name, type: file.type, bytes });
}

// ---------- The 2.0.0 extension (write/hand-in.ts) ----------
//
// The dashboard decides what comes next and the service worker sends it, one step per message, so a file is only
// ever held once and the worker keeps no state. Each step passes the gateway's own checks again there.

type UploadStep = Extract<SubmitStep, { kind: 'upload' }>;
/** A step as a runtime message carries it. */
export type StepMessage = Exclude<SubmitStep, UploadStep> | (Omit<UploadStep, 'file'> & { file: PickedFileMessage });

/** The service worker's side: one step, for one of the signed-in student's own assignments only. */
export async function sendStepForCurrent(deps: SubmitDeps, cmid: number, step: StepMessage): Promise<SubmitOutcome> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null || (step.kind !== 'upload' && step.cmid !== cmid)) return { kind: 'refused', reason: 'NOT_ALLOWLISTED' };
  const options = { source: 'manual' as const, expectUser: user };
  if ((step.kind === 'drop' || step.kind === 'withdraw') && !(await mayDrop(deps, user, cmid))) return { kind: 'refused', reason: 'NOT_ALLOWLISTED' };
  if (step.kind !== 'upload') return deps.writer.submitStep(step, options);
  const bytes = decodeFile(step.file.base64);
  if (bytes === null) return { kind: 'refused', reason: 'NOT_ALLOWLISTED' };
  return deps.writer.submitStep({ ...step, file: { name: step.file.name, type: step.file.type, bytes } }, options);
}

export async function prepareHandInForCurrent(deps: SubmitDeps, cmid: number): Promise<{ read: Prepared; facts: SubmitFacts }> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return { read: { kind: 'problem', problem: 'failed' }, facts: { graded: false, late: false } };
  return { read: await prepareHandIn(deps.writer, user, cmid), facts: await factsOf(deps, user, cmid) };
}

/** Runs what may change the submission. A mark is left from there on, and stays while nobody knows how it ended. */
async function marked<T>(deps: SubmitDeps, cmid: number, none: T, lost: (answer: T) => boolean, run: (user: UserId, mark: () => Promise<void>) => Promise<T>): Promise<T> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return none;
  let left = false;
  const mark = async () => {
    left = true;
    await markSubmitting(deps.store, user, { cmid, at: deps.clock.now() });
  };
  const answer = await run(user, mark);
  if (left && !lost(answer)) await markSubmitting(deps.store, user, null).catch(() => undefined);
  return answer;
}

const NOT_SENT: HandInAnswer = { kind: 'problem', problem: 'failed' };
const isLost = (answer: HandInAnswer) => answer.kind === 'cut_off';

export const handInForCurrent = (deps: SubmitDeps, cmid: number, order: HandInOrder, prepared: PreparedForm | null, onStep: (step: HandInStep) => void): Promise<HandInAnswer> =>
  marked<HandInAnswer>(deps, cmid, NOT_SENT, isLost, async (user, mark) =>
    order.drop?.length && !(await mayDrop(deps, user, cmid)) ? { kind: 'problem', problem: 'closed' } : handInFiles(deps.writer, user, cmid, order, prepared, { onStep, beforeSave: mark }),
  );

export const finishDraftForCurrent = (deps: SubmitDeps, cmid: number, agreed: string): Promise<HandInAnswer> =>
  marked(deps, cmid, NOT_SENT, isLost, async (user, mark) => {
    await mark();
    return finishDraft(deps.writer, user, cmid, agreed);
  });

/** "Cek lagi": only reads. Once SIKOLA has answered, the mark of the earlier send goes. */
export async function checkHandInForCurrent(deps: SubmitDeps, cmid: number, sent: StoredFile[], gone: readonly string[] = []): Promise<HandInAnswer> {
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return { kind: 'cut_off', sent, ...(gone.length > 0 ? { gone: [...gone] } : {}) };
  const answer = await checkHandIn(deps.writer, user, cmid, sent, gone);
  if (answer.kind !== 'cut_off') await clearSubmitInterrupted(deps.store, cmid);
  return answer;
}

/** Takes back all that is handed in; `look`: only asks whether an earlier try did. */
export async function withdrawForCurrent(deps: SubmitDeps, cmid: number, look: boolean): Promise<WithdrawAnswer> {
  if (!look)
    return marked<WithdrawAnswer>(deps, cmid, 'failed', (answer) => answer === 'cut_off', async (user, mark) => ((await mayDrop(deps, user, cmid)) ? withdrawHandIn(deps.writer, user, cmid, mark) : 'closed'));
  const user = await ownAssignment(deps.store, cmid);
  if (user === null) return 'cut_off';
  const answer = await checkWithdrawn(deps.writer, user, cmid);
  if (answer !== 'cut_off') await clearSubmitInterrupted(deps.store, cmid);
  return answer;
}
