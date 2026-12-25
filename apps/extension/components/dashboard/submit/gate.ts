// Who carries the files to SIKOLA. The window (HandIn.tsx) only knows this interface; the real one goes
// through the background and core's writer, one file at a time.

import type { UnixSeconds } from '@sulo/core/types';
import { problemOfResult, rulesOf, type Carrier, type HandInProblem, type HandInRules } from '@sulo/core/view/hand-in';
import { clearSubmitInterrupted, MESSAGE_FILE_MAX_BYTES, submitInterrupted } from '@sulo/core/write/submit-current';
import type { PrepareResult, SubmitResult } from '@sulo/core/write/submit';
import { local, type DashboardActions } from '../data';

export interface NamedFile {
  /** As SIKOLA will know it. */
  name: string;
  file: File;
}

export type Reading = { kind: 'ready'; rules: HandInRules; graded: boolean; late: boolean } | { kind: 'problem'; problem: HandInProblem };
/** `handed_in` only when SIKOLA itself says "submitted". */
export type Sending = { kind: 'handed_in'; at: UnixSeconds } | { kind: 'problem'; problem: HandInProblem };
export type SendingStep = { step: 'file'; at: number } | { step: 'saving' | 'makingSure' };

export interface HandInGate extends Carrier {
  /** The limits as far as they are known without asking SIKOLA. */
  known: (cmid: number) => HandInRules | null;
  read: (cmid: number) => Promise<Reading>;
  /** `keep`: leave it a draft. */
  send: (cmid: number, files: readonly NamedFile[], keep: boolean, onStep: (step: SendingStep) => void) => Promise<Sending>;
  /** Hands in what is a draft already. Absent where Sulo does not do that. */
  finish?: (cmid: number) => Promise<Sending>;
  /** A send that never came back: told until dismissed. */
  interrupted: (cmid: number) => Promise<boolean>;
  dismissInterrupted: (cmid: number) => Promise<void>;
}

/** The picked file as base64, for the runtime message (it carries JSON only). */
const fileBase64 = (file: File): Promise<string> =>
  new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).replace(/^data:[^,]*,/, ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });

export const sikolaGate = (send: DashboardActions['send']): HandInGate => ({
  maxFiles: 1,
  maxBytes: MESSAGE_FILE_MAX_BYTES,
  known: () => null,
  read: async (cmid) => {
    const r = (await send({ type: 'task/submitPrepare', cmid })) as PrepareResult | null | undefined;
    if (r?.kind === 'ready') return { kind: 'ready', rules: rulesOf(r.form), graded: r.facts?.graded ?? false, late: r.facts?.late ?? false };
    // Reading the form sends nothing, so whatever went wrong here is safe to try again.
    return { kind: 'problem', problem: r?.kind === 'closed' || r?.kind === 'unsupported' ? r.kind : 'failed' };
  },
  send: async (cmid, files, _keep, onStep) => {
    const { name, file } = files[0]!;
    onStep({ step: 'file', at: 1 });
    const base64 = await fileBase64(file).catch(() => null);
    if (base64 === null) return { kind: 'problem', problem: 'unreadable' };
    const r = (await send({ type: 'task/submitFile', cmid, file: { name, type: file.type, base64 } })) as SubmitResult | null | undefined;
    return { kind: 'problem', problem: r ? problemOfResult(r) : 'cut_off' };
  },
  interrupted: (cmid) => submitInterrupted(local, cmid),
  dismissInterrupted: (cmid) => clearSubmitInterrupted(local, cmid),
});
