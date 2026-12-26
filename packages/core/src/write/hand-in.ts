// Handing in from the 2.0.0 extension (owner decisions, 24 and 26 Dec 2026): one tap on "Kirim ke SIKOLA"
// uploads the chosen files one after another, saves the form once, hands the draft in where the lecturer uses
// drafts, and then asks SIKOLA how it stands. Same order and same rules as the phone (Submission.kt,
// SubmissionStatus.kt). "Handed in" is only ever said when SIKOLA's own status is "submitted" and every file
// sent is in its list. Nothing here removes a file, tries a write again by itself, or runs without a tap.
//
// The 1.2.0 phone app keeps its own way (submit.ts), which this leaves as it was.

import type { MoodleWriter, SubmitOutcome } from '../moodle/client';
import type { UserId } from '../types';
import type { HandInProblem } from '../view/hand-in';
import { readConfirmPage, readEditPage, readStatusPage, type EditRead, type StatusRead, type StoredFile } from './hand-in-pages';
import { checkFile, handInBody, readUploadAnswer, saveBody, uploadFields, type ReadPage, type SubmissionForm } from './submission-form';

export type { StoredFile } from './hand-in-pages';

type Writer = Pick<MoodleWriter, 'submitStep'>;

/** A form read for the confirmation; sending goes on with it. */
export interface PreparedForm {
  form: SubmissionForm;
  files: StoredFile[] | null;
  statement: string;
}

export type Prepared =
  | {
      kind: 'ready';
      prepared: PreparedForm;
      /** Whether saving leaves a draft: null while SIKOLA does not show it (nothing was saved there yet). */
      drafts: boolean | null;
      /** What has to be agreed to, as far as SIKOLA shows it by now. */
      statement: string;
    }
  | { kind: 'problem'; problem: 'closed' | 'unsupported' | 'handed_in' | 'failed' };

export interface FileToSend {
  name: string;
  type: string;
  size: number;
  /** Read only when it is its turn, so never two of them are in memory. */
  read: () => Promise<Uint8Array>;
}

export interface HandInOrder {
  files: readonly FileToSend[];
  /** Only a draft was asked for. */
  keep: boolean;
  /** The statement the student ticked, word for word; empty when none was shown. */
  agreed: string;
}

export type HandInStep = { step: 'file'; at: number } | { step: 'saving' | 'makingSure' };

export type HandInAnswer =
  | { kind: 'handed_in' }
  /** All of it is on SIKOLA as a draft. `statement`: to be agreed to first. `elsewhere`: Sulo cannot hand it in. */
  | { kind: 'draft'; statement: string; elsewhere: boolean }
  /** `which`: the files it is about, by their places. */
  | { kind: 'problem'; problem: HandInProblem; which?: number[] }
  /** Nobody saw the end of it. `sent`: what to look for on SIKOLA (checkHandIn). */
  | { kind: 'cut_off'; sent: StoredFile[] };

/** The most files in one go, as on the phone (SULO_MAX_FILES) and SIKOLA's own usual limit. */
export const HAND_IN_MAX_FILES = 20;
/** What a hand-in can cost at most: two requests a file, and around them the form, the save, the draft and the looks after it. */
export const requestsFor = (files: number): number => 2 * files + 10;

/** Any value works; SIKOLA only looks whether the button is there. */
const BUTTON = 'Simpan perubahan';

const problem = (p: HandInProblem, which?: number[]): HandInAnswer => ({ kind: 'problem', problem: p, ...(which ? { which } : {}) });

/** Stopped by the gateway before the write itself went out: nothing has changed on SIKOLA. */
const neverSent = (o: SubmitOutcome): boolean => o.kind === 'refused' || o.kind === 'account_mismatch' || o.kind === 'login_required' || o.kind === 'session_unconfirmed';

async function look(writer: Writer, user: UserId, page: ReadPage, cmid: number, confirmed: boolean): Promise<SubmitOutcome> {
  return writer.submitStep({ kind: 'read', page, cmid, ...(confirmed ? { confirmed: true as const } : {}) }, { source: 'manual', expectUser: user });
}

async function readEdit(writer: Writer, user: UserId, cmid: number, confirmed: boolean): Promise<EditRead | { kind: 'failed'; gone: boolean }> {
  const page = await look(writer, user, 'form', cmid, confirmed);
  if (page.kind === 'page') return readEditPage(page.html, cmid, user);
  // SIKOLA answers with an error page once the form is not open to the student any more.
  return { kind: 'failed', gone: page.kind === 'http_error' && page.status >= 400 && page.status < 500 && page.status !== 429 };
}

async function readStatus(writer: Writer, user: UserId, cmid: number, confirmed: boolean): Promise<StatusRead | null> {
  const page = await look(writer, user, 'status', cmid, confirmed);
  return page.kind === 'page' ? readStatusPage(page.html) : null;
}

/** Reads how it stands and the form, for the confirmation. Writes nothing. */
export async function prepareHandIn(writer: Writer, user: UserId, cmid: number): Promise<Prepared> {
  const status = await readStatus(writer, user, cmid, false);
  const edit = await readEdit(writer, user, cmid, false);
  if (edit.kind === 'unsupported') return { kind: 'problem', problem: 'unsupported' };
  if (edit.kind !== 'form') {
    if (edit.kind === 'failed' && !(edit.gone && status)) return { kind: 'problem', problem: 'failed' };
    return { kind: 'problem', problem: status?.code === 'submitted' ? 'handed_in' : 'closed' };
  }
  const drafts = status?.code === 'draft' && status.canHandIn ? true : status?.code === 'submitted' || edit.statement !== '' ? false : null;
  let { statement } = edit;
  if (drafts) {
    const page = await look(writer, user, 'confirm', cmid, false);
    statement = (page.kind === 'page' ? readConfirmPage(page.html, cmid)?.statement : undefined) ?? '';
  }
  return { kind: 'ready', prepared: { form: edit.form, files: edit.files, statement: edit.statement }, drafts, statement };
}

/** Whether every one of `sent` is there, under the name SIKOLA gave it and as large as it was. */
const allThere = (sent: readonly StoredFile[], there: readonly StoredFile[] | null): boolean =>
  there !== null && sent.every((s) => there.some((f) => f.name === s.name && f.size === s.size));

/**
 * How it stands now, held to the same two conditions however the send ended (the phone's verdictOf). `sent` is
 * empty where the files are known to be there. Only reads.
 */
async function verdict(writer: Writer, user: UserId, cmid: number, sent: StoredFile[], confirmed: boolean): Promise<HandInAnswer> {
  let seen = true;
  if (sent.length > 0) {
    const edit = await readEdit(writer, user, cmid, confirmed);
    if (edit.kind === 'form' && edit.files !== null) {
      if (!allThere(sent, edit.files)) return problem('not_saved');
    } else if (edit.kind === 'failed' && !edit.gone) return { kind: 'cut_off', sent };
    else seen = false;
  }
  const status = await readStatus(writer, user, cmid, confirmed);
  if (status === null) return { kind: 'cut_off', sent };
  // The form went away in the meantime, so the files in it cannot be counted.
  if (!seen) return problem('unconfirmed');
  if (status.code === 'submitted') return { kind: 'handed_in' };
  if (status.code === 'draft') return { kind: 'draft', statement: '', elsewhere: !status.canHandIn };
  return problem('not_saved');
}

/** "Submit assignment" for the draft that is there. Its answer is not believed; the status read after it is. */
export async function finishDraft(writer: Writer, user: UserId, cmid: number, agreed: string): Promise<HandInAnswer> {
  const asked = await look(writer, user, 'confirm', cmid, true);
  if (asked.kind !== 'page') return { kind: 'draft', statement: '', elsewhere: false };
  const confirm = readConfirmPage(asked.html, cmid);
  if (confirm === null) return { kind: 'draft', statement: '', elsewhere: true };
  // Never ticked for the student: not without them, and not for other words than those they saw.
  if (confirm.statement !== agreed && confirm.statement !== '') return { kind: 'draft', statement: confirm.statement, elsewhere: false };
  const ticked = confirm.statement !== '';
  const done = await writer.submitStep({ kind: 'handIn', cmid, body: handInBody(cmid, BUTTON, ticked), ...(ticked ? { agreed: true as const } : {}) }, { source: 'manual', expectUser: user });
  if (neverSent(done)) return { kind: 'draft', statement: confirm.statement, elsewhere: false };
  const after = await verdict(writer, user, cmid, [], true);
  // SIKOLA took it and still calls it a draft (a group that has to hand in together): pressing again changes nothing.
  return after.kind === 'draft' ? { kind: 'draft', statement: confirm.statement, elsewhere: done.kind === 'redirected' } : after;
}

/** After a send whose end nobody saw: only looks. */
export async function checkHandIn(writer: Writer, user: UserId, cmid: number, sent: StoredFile[]): Promise<HandInAnswer> {
  return verdict(writer, user, cmid, sent, false);
}

/**
 * Sends the confirmed files. Everything up to the save leaves the submission as it was, so a send that breaks off
 * among the uploads has handed in nothing at all, never half of it. `prepared` is what the confirmation was made
 * from; SIKOLA itself refuses the save when the submission changed since (its lastmodified field).
 */
export async function handInFiles(
  writer: Writer,
  user: UserId,
  cmid: number,
  order: HandInOrder,
  prepared: PreparedForm | null,
  /** `beforeSave` is awaited right before the first thing that changes the submission. */
  hooks: { onStep: (step: HandInStep) => void; beforeSave: () => Promise<void> },
): Promise<HandInAnswer> {
  const options = { source: 'manual' as const, expectUser: user };
  hooks.onStep({ step: 'file', at: 1 });
  let from = prepared;
  if (from === null) {
    const edit = await readEdit(writer, user, cmid, true);
    if (edit.kind !== 'form') return problem(edit.kind);
    from = edit;
  }
  const { form, files: there, statement } = from;
  if (statement !== '' && statement !== order.agreed) return problem('failed');

  // SIKOLA leaves out files beyond its number without a word, so what does not fit never goes.
  if (order.files.length === 0) return problem('failed');
  if (form.fileCount >= form.maxFiles) return problem('full');
  if (form.fileCount + order.files.length > form.maxFiles) return problem('too_many');
  const checks = order.files.map((f) => checkFile(form, f));
  const bad = checks.find((c) => c !== 'ok');
  if (bad) return problem(bad === 'too_many' ? 'full' : bad, checks.flatMap((c, i) => (c === bad ? [i] : [])));
  const taken = order.files.flatMap((f, i) => (there?.some((t) => t.name === f.name) ? [i] : []));
  if (taken.length > 0) return problem('exists', taken);

  const sent: StoredFile[] = [];
  for (const [i, file] of order.files.entries()) {
    hooks.onStep({ step: 'file', at: i + 1 });
    const bytes = await file.read().catch(() => null);
    if (bytes === null) return problem('unreadable', [i]);
    const up = await writer.submitStep({ kind: 'upload', fields: uploadFields(form, file.name), file: { name: file.name, type: file.type, bytes } }, options);
    if (up.kind !== 'json') return problem('failed');
    const answer = readUploadAnswer(up.data);
    if (answer.kind === 'exists') return problem('exists', [i]);
    if (answer.kind === 'error') return problem('failed');
    // SIKOLA drops some signs from a name, so what it calls the file is what to look for afterwards.
    sent.push({ name: answer.file, size: bytes.byteLength });
  }

  hooks.onStep({ step: 'saving' });
  await hooks.beforeSave();
  const ticked = statement !== '';
  const saved = await writer.submitStep({ kind: 'save', cmid, body: saveBody(form, BUTTON, ticked), ...(ticked ? { agreed: true as const } : {}) }, options);
  if (neverSent(saved)) return problem('failed');
  hooks.onStep({ step: 'makingSure' });
  // Whatever came back is not believed. A redirect does not say where it went, an answer that got lost may have been
  // a save, and even the form shown again may be: a browser repeats a POST whose connection broke, and SIKOLA
  // refuses the second one.
  const after = await verdict(writer, user, cmid, sent, true);
  return after.kind === 'draft' && !after.elsewhere && !order.keep ? finishDraft(writer, user, cmid, order.agreed) : after;
}
