// Who carries the files to SIKOLA. The window (HandInWindow.tsx) only knows this interface; the real one runs
// core's order of steps here (write/hand-in.ts) and has the background send each of them, one after another.

import type { WithdrawAnswer } from '@sulo/core/write/withdraw';
import { systemClock } from '@sulo/core/clock';
import { holdsHandIn, readBackoff } from '@sulo/core/moodle/backoff';
import type { SubmitOutcome } from '@sulo/core/moodle/client';
import type { UnixSeconds } from '@sulo/core/types';
import type { KeptFile } from '@sulo/core/view/hand-in-record';
import { rulesOf, type Carrier, type HandInProblem, type HandInRules } from '@sulo/core/view/hand-in';
import { HAND_IN_MAX_FILES, type HandInAnswer, type HandInStep, type PreparedForm, type StoredFile } from '@sulo/core/write/hand-in';
import {
  checkHandInForCurrent, withdrawForCurrent,
  clearSubmitInterrupted,
  finishDraftForCurrent,
  handInForCurrent,
  MESSAGE_FILE_MAX_BYTES,
  prepareHandInForCurrent,
  submitInterrupted,
  type SubmitDeps,
} from '@sulo/core/write/submit-current';
import { local, type DashboardActions } from '../data';

/** Under the name SIKOLA will know it by. */
export interface NamedFile extends KeptFile {
  file: File;
}

export interface Trouble {
  kind: 'problem';
  problem: HandInProblem;
  /** The files it is about, by their places; all of them when left out. */
  which?: readonly number[];
  /** With `draft`: what has to be agreed to before it can be handed in. */
  statement?: string;
  /** With `draft`: only SIKOLA itself can hand it in. */
  elsewhere?: boolean;
  /** With `cut_off`: what `check` looks for. */
  sent?: StoredFile[];
  /** With `cut_off`: what must not be there any more. */
  gone?: string[];
  /** With `failed` and `cut_off`: SIKOLA is left alone until then, so asking again before would send nothing. */
  until?: UnixSeconds;
}
export type Reading = { kind: 'ready'; rules: HandInRules; graded: boolean; late: boolean; /** What is in the submission already; null when it cannot be seen. */ there: readonly KeptFile[] | null } | Trouble;
/** `handed_in` only when SIKOLA itself says "submitted" and has every file. */
export type Sending = { kind: 'handed_in'; at: UnixSeconds } | Trouble;
export type SendingStep = HandInStep;

/** Told while something is under way. */
export interface Watch {
  onStep: (step: SendingStep) => void;
  /** Nobody is waiting for it any more. Only asked where nothing is sent. */
  left?: () => boolean;
}

export interface HandInGate extends Carrier {
  /** The limits as far as they are known without asking SIKOLA. */
  known: (cmid: number) => HandInRules | null;
  read: (cmid: number, watch: Watch) => Promise<Reading>;
  /** `keep`: leave it a draft. `agreed`: the statement the student ticked, word for word. */
  send: (cmid: number, files: readonly NamedFile[], order: { keep: boolean; agreed: string; /** The files of the submission that go. */ drop?: readonly string[] }, watch: Watch) => Promise<Sending>;
  /** Hands in what is a draft already. */
  finish: (cmid: number, agreed: string, watch: Watch) => Promise<Sending>;
  /** After a send whose end nobody saw: only asks SIKOLA how it stands. */
  check: (cmid: number, left: { sent: StoredFile[]; gone?: string[] }, watch: Watch) => Promise<Sending>;
  /** Takes back all that is handed in; `look`: only asks whether an earlier try did. */
  withdraw: (cmid: number, look: boolean) => Promise<WithdrawAnswer>;
  /** A send that never came back: told until dismissed. */
  interrupted: (cmid: number) => Promise<boolean>;
  dismissInterrupted: (cmid: number) => Promise<void>;
}

/** Bytes as base64, for the runtime message (it carries JSON only). */
const base64Of = (bytes: Uint8Array): Promise<string> =>
  new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).replace(/^data:[^,]*,/, ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(new Blob([bytes as Uint8Array<ArrayBuffer>]));
  });

const told = (answer: HandInAnswer): Sending => {
  switch (answer.kind) {
    case 'handed_in':
      return { kind: 'handed_in', at: systemClock.now() };
    case 'draft':
      return { kind: 'problem', problem: 'draft', statement: answer.statement, elsewhere: answer.elsewhere };
    case 'cut_off':
      return { kind: 'problem', problem: 'cut_off', sent: answer.sent, gone: answer.gone };
    case 'problem':
      return answer;
  }
};

/** Only a list that can be shown whole. */
const listed = (files: readonly StoredFile[] | null): KeptFile[] | null => {
  const shown = files?.flatMap(({ name, size }) => (size === null ? [] : [{ name, size }])) ?? [];
  return files !== null && shown.length === files.length ? shown : null;
};

/** A trouble that asking again may solve, with the time from which that does anything. */
async function withWait<T extends Reading | Sending>(answer: T): Promise<T> {
  if (answer.kind !== 'problem' || (answer.problem !== 'failed' && answer.problem !== 'cut_off')) return answer;
  const wait = await readBackoff(local);
  return holdsHandIn(wait, systemClock.now()) ? { ...answer, until: wait.nextAllowedAt } : answer;
}

export function sikolaGate(send: DashboardActions['send'], known: HandInGate['known']): HandInGate {
  /** The form the confirmation was made from. Used once: its draft area on SIKOLA may hold files after that. */
  const prepared = new Map<number, PreparedForm>();
  /** A look that is still under way is not begun a second time. */
  const reading = new Map<number, Promise<Reading>>();

  const depsFor = (cmid: number, watch: Watch): SubmitDeps => ({
    store: local,
    clock: systemClock,
    writer: {
      submitStep: async (step): Promise<SubmitOutcome> => {
        if (watch.left?.()) return { kind: 'bad_response', detail: 'left' };
        const message = step.kind === 'upload' ? { ...step, file: { name: step.file.name, type: step.file.type, base64: await base64Of(step.file.bytes) } } : step;
        const answer = (await send({ type: 'task/handInStep', cmid, step: message as never })) as SubmitOutcome | null | undefined;
        // The background went away in the middle: it may or may not have been sent.
        return answer ?? { kind: 'bad_response', detail: 'no answer' };
      },
    },
  });

  const read = async (cmid: number, watch: Watch): Promise<Reading> => {
    const { read: found, facts } = await prepareHandInForCurrent(depsFor(cmid, watch), cmid);
    if (found.kind === 'problem') return withWait(found);
    prepared.set(cmid, found.prepared);
    return { kind: 'ready', rules: rulesOf(found.prepared.form, found), ...facts, there: listed(found.prepared.files) };
  };

  return {
    maxFiles: HAND_IN_MAX_FILES,
    maxBytes: MESSAGE_FILE_MAX_BYTES,
    known,
    read: (cmid, watch) => {
      const under = reading.get(cmid) ?? read(cmid, watch).finally(() => reading.delete(cmid));
      reading.set(cmid, under);
      return under;
    },
    send: async (cmid, files, { keep, agreed, drop }, watch) => {
      const form = prepared.get(cmid) ?? null;
      prepared.delete(cmid);
      const order = {
        files: files.map(({ name, file }) => ({ name, type: file.type, size: file.size, read: async () => new Uint8Array(await file.arrayBuffer()) })),
        keep,
        agreed,
        drop,
      };
      return withWait(told(await handInForCurrent(depsFor(cmid, watch), cmid, order, form, watch.onStep)));
    },
    finish: async (cmid, agreed, watch) => withWait(told(await finishDraftForCurrent(depsFor(cmid, watch), cmid, agreed))),
    withdraw: (cmid, look) => withdrawForCurrent(depsFor(cmid, { onStep: () => undefined }), cmid, look),
    check: async (cmid, { sent, gone }, watch) => withWait(told(await checkHandInForCurrent(depsFor(cmid, watch), cmid, sent, gone))),
    interrupted: (cmid) => submitInterrupted(local, cmid),
    dismissInterrupted: (cmid) => clearSubmitInterrupted(local, cmid),
  };
}
