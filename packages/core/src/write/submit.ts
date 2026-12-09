// "Kumpulkan dari Sulo" (owner decision, 9 Dec 2026): one file the student
// picked and confirmed goes into one assignment, through SIKOLA's own form.
// Two calls, each from the user's own tap: `prepare` reads the form (so the
// confirmation can say what will happen), `submit` uploads the file into the
// form's draft, saves the form, and reads the form again to see the file
// counted. The file is added beside what is already submitted; Sulo never
// removes a file, never presses "Submit for grading", and never retries.

import type { MoodleWriter, SubmitOutcome } from '../moodle/client';
import type { UserId } from '../types';
import { checkFile, parseSubmissionForm, readUploadAnswer, saveBody, uploadFields, type FileCheck, type SubmissionForm } from './submission-form';

export interface PickedFile {
  name: string;
  type: string;
  bytes: Uint8Array;
}

/**
 * What Sulo already knows about the assignment, from its own data, for the confirmation (live test, 9 Dec
 * 2026): a file added after grading turns SIKOLA's grading status back to "Not graded", and one after the due
 * time is likely marked late. Read with no request.
 */
export interface SubmitFacts {
  graded: boolean;
  late: boolean;
}

export type PrepareResult =
  | { kind: 'ready'; form: SubmissionForm; facts?: SubmitFacts }
  | { kind: 'closed' }
  | { kind: 'unsupported' }
  | { kind: 'failed'; why: string };

export type SubmitResult =
  /** Saved, and the form now counts one more file. */
  | { kind: 'submitted' }
  /** A file with this name is already in the submission: nothing was sent past the upload. */
  | { kind: 'exists' }
  | { kind: 'refused_file'; check: Exclude<FileCheck, 'ok'> }
  /** SIKOLA showed the form again, or the count did not go up: open SIKOLA to look. */
  | { kind: 'not_saved' }
  | { kind: 'closed' }
  | { kind: 'unsupported' }
  | { kind: 'failed'; why: string };

/** The label the form's save button carries (any value works; SIKOLA only checks it is there). */
const SAVE_LABEL = 'Simpan perubahan';

const why = (o: SubmitOutcome): string => (o.kind === 'refused' ? `refused:${o.reason}` : o.kind);

async function readForm(writer: Pick<MoodleWriter, 'submitStep'>, user: UserId, cmid: number): Promise<PrepareResult> {
  const page = await writer.submitStep({ kind: 'form', cmid }, { source: 'manual', expectUser: user });
  if (page.kind !== 'page') return { kind: 'failed', why: why(page) };
  const read = parseSubmissionForm(page.html, cmid);
  return read.kind === 'form' ? { kind: 'ready', form: read.form } : read.kind === 'closed' ? { kind: 'closed' } : { kind: 'unsupported' };
}

/** Reads the assignment's form, for the confirmation. */
export async function prepareSubmission(writer: Pick<MoodleWriter, 'submitStep'>, user: UserId, cmid: number): Promise<PrepareResult> {
  try {
    return await readForm(writer, user, cmid);
  } catch {
    return { kind: 'failed', why: 'threw' };
  }
}

/** Sends the confirmed file. `form` is what prepareSubmission read; it is read again first, so nothing stale is saved. */
export async function submitFile(writer: Pick<MoodleWriter, 'submitStep'>, user: UserId, cmid: number, file: PickedFile): Promise<SubmitResult> {
  try {
    const fresh = await readForm(writer, user, cmid);
    if (fresh.kind !== 'ready') return fresh;
    const form = fresh.form;
    const check = checkFile(form, { name: file.name, size: file.bytes.byteLength });
    if (check !== 'ok') return { kind: 'refused_file', check };

    const options = { source: 'manual' as const, expectUser: user };
    const up = await writer.submitStep({ kind: 'upload', fields: uploadFields(form, file.name), file }, options);
    if (up.kind !== 'json') return { kind: 'failed', why: why(up) };
    const answer = readUploadAnswer(up.data);
    if (answer.kind === 'exists') return { kind: 'exists' };
    if (answer.kind === 'error') return { kind: 'failed', why: `upload:${answer.code}` };

    const saved = await writer.submitStep({ kind: 'save', cmid, body: saveBody(form, SAVE_LABEL) }, options);
    if (saved.kind === 'form_again') return { kind: 'not_saved' };
    if (saved.kind !== 'redirected') return { kind: 'failed', why: why(saved) };

    // The redirect alone does not say where it went (a browser hides it): the form read again must count the file.
    const after = await readForm(writer, user, cmid);
    return after.kind === 'ready' && after.form.fileCount === form.fileCount + 1 ? { kind: 'submitted' } : { kind: 'not_saved' };
  } catch {
    return { kind: 'failed', why: 'threw' };
  }
}
