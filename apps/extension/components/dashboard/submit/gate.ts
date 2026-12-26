// Who carries the files to SIKOLA. The window (HandInWindow.tsx) only knows this interface; the real one runs
// core's order of steps here (write/hand-in.ts) and has the background send each of them, one after another.

import { systemClock } from '@sulo/core/clock';
import type { SubmitOutcome } from '@sulo/core/moodle/client';
import { readBudget } from '@sulo/core/moodle/budget';
import type { UnixSeconds } from '@sulo/core/types';
import { rulesOf, type Carrier, type HandInProblem, type HandInRules } from '@sulo/core/view/hand-in';
import type { HandInAnswer, HandInStep, PreparedForm, StoredFile } from '@sulo/core/write/hand-in';
import { HAND_IN_MAX_FILES, mayGoAt } from '@sulo/core/write/pace';
import {
  checkHandInForCurrent,
  clearSubmitInterrupted,
  finishDraftForCurrent,
  handInForCurrent,
  MESSAGE_FILE_MAX_BYTES,
  prepareHandInForCurrent,
  submitInterrupted,
  type SubmitDeps,
} from '@sulo/core/write/submit-current';
import { local, type DashboardActions } from '../data';

export interface NamedFile {
  /** As SIKOLA will know it. */
  name: string;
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
}
export type Reading = { kind: 'ready'; rules: HandInRules; graded: boolean; late: boolean } | Trouble;
/** `handed_in` only when SIKOLA itself says "submitted" and has every file. */
export type Sending = { kind: 'handed_in'; at: UnixSeconds } | Trouble;
export type SendingStep = HandInStep;

/** Told while something is under way. */
export interface Watch {
  onStep: (step: SendingStep) => void;
  /** Sulo holds itself back until then; null: it goes on. */
  onWait: (until: UnixSeconds | null) => void;
  /** Nobody is waiting for it any more. Only asked where nothing is sent. */
  left?: () => boolean;
}

export interface HandInGate extends Carrier {
  /** The limits as far as they are known without asking SIKOLA. */
  known: (cmid: number) => HandInRules | null;
  read: (cmid: number, watch: Watch) => Promise<Reading>;
  /** `keep`: leave it a draft. `agreed`: the statement the student ticked, word for word. */
  send: (cmid: number, files: readonly NamedFile[], order: { keep: boolean; agreed: string }, watch: Watch) => Promise<Sending>;
  /** Hands in what is a draft already. */
  finish: (cmid: number, agreed: string, watch: Watch) => Promise<Sending>;
  /** After a send whose end nobody saw: only asks SIKOLA how it stands. */
  check: (cmid: number, sent: StoredFile[], watch: Watch) => Promise<Sending>;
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

const sleep = (seconds: number) => new Promise((resolve) => setTimeout(resolve, seconds * 1000));

const told = (answer: HandInAnswer): Sending => {
  switch (answer.kind) {
    case 'handed_in':
      return { kind: 'handed_in', at: systemClock.now() };
    case 'draft':
      return { kind: 'problem', problem: 'draft', statement: answer.statement, elsewhere: answer.elsewhere };
    case 'cut_off':
      return { kind: 'problem', problem: 'cut_off', sent: answer.sent };
    case 'problem':
      return answer;
  }
};

export function sikolaGate(send: DashboardActions['send']): HandInGate {
  /** The form the confirmation was made from. Used once: its draft area on SIKOLA may hold files after that. */
  const prepared = new Map<number, PreparedForm>();
  /** A look that is still under way is not begun a second time. */
  const reading = new Map<number, Promise<Reading>>();

  const depsFor = (cmid: number, watch: Watch): SubmitDeps => ({
    store: local,
    clock: systemClock,
    writer: {
      submitStep: async (step): Promise<SubmitOutcome> => {
        for (;;) {
          const now = systemClock.now();
          const at = mayGoAt(await readBudget(local, systemClock), now, step);
          if (at <= now) break;
          watch.onWait(at);
          await sleep(at - now + 1);
        }
        watch.onWait(null);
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
    if (found.kind === 'problem') return found;
    prepared.set(cmid, found.prepared);
    return { kind: 'ready', rules: rulesOf(found.prepared.form, found), ...facts };
  };

  return {
    maxFiles: HAND_IN_MAX_FILES,
    maxBytes: MESSAGE_FILE_MAX_BYTES,
    known: () => null,
    read: (cmid, watch) => {
      const under = reading.get(cmid) ?? read(cmid, watch).finally(() => reading.delete(cmid));
      reading.set(cmid, under);
      return under;
    },
    send: async (cmid, files, { keep, agreed }, watch) => {
      const form = prepared.get(cmid) ?? null;
      prepared.delete(cmid);
      const order = {
        files: files.map(({ name, file }) => ({ name, type: file.type, size: file.size, read: async () => new Uint8Array(await file.arrayBuffer()) })),
        keep,
        agreed,
      };
      return told(await handInForCurrent(depsFor(cmid, watch), cmid, order, form, watch.onStep));
    },
    finish: async (cmid, agreed, watch) => told(await finishDraftForCurrent(depsFor(cmid, watch), cmid, agreed)),
    check: async (cmid, sent, watch) => told(await checkHandInForCurrent(depsFor(cmid, watch), cmid, sent)),
    interrupted: (cmid) => submitInterrupted(local, cmid),
    dismissInterrupted: (cmid) => clearSubmitInterrupted(local, cmid),
  };
}
