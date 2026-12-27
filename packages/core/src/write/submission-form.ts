// "Kumpulkan dari Sulo" (owner decision, 9 Dec 2026): a file the student
// picks goes into an assignment through SIKOLA's own submission form, over
// the student's session, the way the browser does it: the form page, one
// upload into the form's draft area (repository_ajax.php, the upload
// repository), then the form saved with that draft. Never a web-service token.
//
// This module only reads the form and builds what is sent. It refuses any
// form it does not fully know (online text, a submission statement, another
// plugin's field): saving such a form without that field could empty what the
// student wrote there, so Sulo opens SIKOLA's page instead. Text level, no
// DOM, pure; the parts read are the form's own hidden fields and the file
// manager's options, never the submission's content or anyone's comments.

import { SIKOLA_ORIGIN } from '../moodle/limits';
import { SESSKEY_FORM_MARKER } from '../moodle/write-calls';

export const ASSIGN_VIEW = '/mod/assign/view.php';
/** The statement a lecturer can ask for: sent only when the student ticked it in Sulo, under its own words. */
export const STATEMENT_FIELD = 'submissionstatement';
export const UPLOAD_PATH = '/repository/repository_ajax.php?action=upload';
/** Only ever the draft area of the student's own form (owner decision, 27 Dec 2026). */
export const DROP_PATH = '/repository/draftfiles_ajax.php?action=delete';

/** The form's fields Sulo knows; any other named field makes the form unsupported. */
const KNOWN_FIELDS = new Set(['lastmodified', 'id', 'userid', 'action', 'sesskey', '_qf__mod_assign_submission_form', 'mform_isexpanded_id_submissionheader', 'files_filemanager', 'submitbutton', 'cancel']);

const positive = (s: string | undefined): number | null => (s !== undefined && /^\d{1,12}$/.test(s) && Number(s) > 0 ? Number(s) : null);

/** The student's own submission form for one assignment. */
export const editSubmissionPath = (cmid: number): string => `${ASSIGN_VIEW}?id=${cmid}&action=editsubmission`;

/** True only for view.php?id={number}&action=editsubmission, nothing else. */
export function isEditSubmissionUrl(pathAndQuery: string): boolean {
  let url: URL;
  try {
    url = new URL(pathAndQuery, SIKOLA_ORIGIN);
  } catch {
    return false;
  }
  if (url.origin !== SIKOLA_ORIGIN || url.pathname !== ASSIGN_VIEW) return false;
  const keys = [...url.searchParams.keys()].sort().join(',');
  return keys === 'action,id' && url.searchParams.get('action') === 'editsubmission' && positive(url.searchParams.get('id') ?? undefined) !== null;
}

export interface SubmissionForm {
  cmid: number;
  lastModified: number;
  /** The draft area the form was prepared with (holds the files already submitted). */
  draftItemId: number;
  /** Files already in the submission. */
  fileCount: number;
  maxFiles: number;
  /** Largest file SIKOLA takes, in bytes; null when it sets no limit of its own. */
  maxBytes: number | null;
  /** Extensions the assignment takes (".pdf"), empty when any is fine. */
  accepted: string[];
  uploadRepoId: number;
  contextId: number;
  clientId: string;
}

export type FormRead =
  | { kind: 'form'; form: SubmissionForm }
  /** No submission form on the page (closed, past the cut-off, or not open to the student). */
  | { kind: 'closed' }
  /** A form with parts Sulo does not handle (online text, a statement, ...): SIKOLA's page instead. */
  | { kind: 'unsupported'; field: string };

/** The named inputs of the submission form, by name, in order. */
function formInputs(html: string): { name: string; value: string }[] | null {
  const start = html.search(/<form\b[^>]*\bclass="[^"]*\bmform\b[^"]*"[^>]*>/i);
  if (start < 0) return null;
  const end = html.indexOf('</form>', start);
  const form = html.slice(start, end < 0 ? undefined : end);
  if (!/name="_qf__mod_assign_submission_form"/.test(form)) return null;
  const out: { name: string; value: string }[] = [];
  for (const tag of form.match(/<(input|textarea|select)\b[^>]*>/gi) ?? []) {
    const name = /\bname="([^"]*)"/i.exec(tag)?.[1];
    if (!name) continue;
    out.push({ name, value: /\bvalue="([^"]*)"/i.exec(tag)?.[1] ?? '' });
  }
  return out;
}

const endingsIn = (list: string): string[] => [...list.matchAll(/"(\.[A-Za-z0-9]{1,10})"/g)].map((m) => m[1]!.toLowerCase());

/**
 * The endings the assignment takes. The manager's own list comes first and may name whole groups ("document",
 * "image/png"); its file picker's list, further on, has every ending of them. SIKOLA only looks at the kind when the
 * form is saved, so a list nobody can read is null and never "any kind".
 */
function acceptedIn(options: string): string[] | null {
  const [own = '', ...further] = [...options.matchAll(/"accepted_types":\[([^\]]*)\]/g)].map((m) => m[1]!);
  const named: string[] = own.match(/"[^"]*"/g) ?? [];
  const endings = endingsIn(own);
  if (named.includes('"*"')) return [];
  if (endings.length === named.length) return endings;
  const spelled = further.flatMap(endingsIn);
  return spelled.length === 0 ? null : [...new Set([...endings, ...spelled])];
}

/** The file manager's options, from its init call. */
function managerOptions(html: string) {
  const at = html.indexOf('M.form_filemanager.init');
  if (at < 0) return null;
  const chunk = html.slice(at, at + 20_000);
  const num = (re: RegExp): number | null => {
    const m = re.exec(chunk)?.[1];
    return m !== undefined && /^-?\d+$/.test(m) ? Number(m) : null;
  };
  const uploadRepo = /"(\d+)":\{"id":"?\d+"?,"name":"[^"]*","type":"upload"/.exec(chunk)?.[1];
  return {
    itemId: num(/"itemid":(\d+)/),
    maxFiles: num(/"maxfiles":"?(-?\d+)/),
    maxBytes: num(/"maxbytes":"?(-?\d+)/),
    fileCount: num(/"filecount":(\d+)/) ?? 0,
    contextId: num(/"context":\{"id":(\d+)/) ?? num(/"ctx_id":(\d+)/),
    clientId: /"client_id":"([0-9a-f]{6,40})"/.exec(chunk)?.[1] ?? null,
    accepted: acceptedIn(chunk),
    uploadRepoId: uploadRepo === undefined ? null : Number(uploadRepo),
  };
}

export function parseSubmissionForm(html: string, cmid: number): FormRead {
  const inputs = formInputs(html);
  if (inputs === null) return { kind: 'closed' };
  const other = inputs.find((i) => !KNOWN_FIELDS.has(i.name));
  if (other) return { kind: 'unsupported', field: other.name };
  const value = (name: string): string | undefined => inputs.find((i) => i.name === name)?.value;
  if (positive(value('id')) !== cmid || value('action') !== 'savesubmission') return { kind: 'closed' };
  const lastModified = Number(value('lastmodified'));
  const draft = positive(value('files_filemanager'));
  const o = managerOptions(html);
  if (draft === null || !Number.isInteger(lastModified) || lastModified < 0 || !o) return { kind: 'unsupported', field: 'files_filemanager' };
  if (o.itemId !== draft || o.uploadRepoId === null || o.contextId === null || o.clientId === null || o.maxFiles === null) return { kind: 'unsupported', field: 'filemanager' };
  if (o.accepted === null) return { kind: 'unsupported', field: 'accepted_types' };
  return {
    kind: 'form',
    form: {
      cmid,
      lastModified,
      draftItemId: draft,
      fileCount: o.fileCount,
      maxFiles: o.maxFiles < 0 ? Number.MAX_SAFE_INTEGER : o.maxFiles,
      maxBytes: o.maxBytes !== null && o.maxBytes > 0 ? o.maxBytes : null,
      accepted: o.accepted,
      uploadRepoId: o.uploadRepoId,
      contextId: o.contextId,
      clientId: o.clientId,
    },
  };
}

export type FileCheck = 'ok' | 'too_big' | 'wrong_type' | 'too_many' | 'empty';

/** Whether a picked file fits the assignment, before anything is sent. */
export function checkFile(form: SubmissionForm, file: { name: string; size: number }): FileCheck {
  if (file.size <= 0) return 'empty';
  if (form.fileCount >= form.maxFiles) return 'too_many';
  if (form.maxBytes !== null && file.size > form.maxBytes) return 'too_big';
  const ext = /\.[A-Za-z0-9]{1,10}$/.exec(file.name)?.[0]?.toLowerCase();
  if (form.accepted.length > 0 && (ext === undefined || !form.accepted.includes(ext))) return 'wrong_type';
  return 'ok';
}

/** The upload's fields beside the file itself, as the file picker sends them (sesskey as the marker the gateway fills). */
export function uploadFields(form: SubmissionForm, fileName: string): [string, string][] {
  return [
    ['title', fileName],
    ['author', ''],
    ['license', 'allrightsreserved'],
    ['itemid', String(form.draftItemId)],
    ['repo_id', String(form.uploadRepoId)],
    ['p', ''],
    ['page', ''],
    ['env', 'filemanager'],
    ['sesskey', SESSKEY_FORM_MARKER],
    ['client_id', form.clientId],
    ['maxbytes', String(form.maxBytes ?? -1)],
    ['areamaxbytes', '-1'],
    ['ctx_id', String(form.contextId)],
    ['savepath', '/'],
  ];
}

/** The saved form: the same fields the page holds, with the draft that now has the new file. */
export function saveBody(form: SubmissionForm, submitLabel: string, agreed = false): string {
  const body = new URLSearchParams();
  body.set('lastmodified', String(form.lastModified));
  body.set('id', String(form.cmid));
  body.set('action', 'savesubmission');
  body.set('sesskey', SESSKEY_FORM_MARKER);
  body.set('_qf__mod_assign_submission_form', '1');
  body.set('mform_isexpanded_id_submissionheader', '1');
  body.set('files_filemanager', String(form.draftItemId));
  if (agreed) body.set(STATEMENT_FIELD, '1');
  body.set('submitbutton', submitLabel);
  return body.toString();
}

/** "Submit assignment", confirmed: the fields of SIKOLA's own confirmation page (mod_assign_confirm_submission_form). */
export function handInBody(cmid: number, submitLabel: string, agreed = false): string {
  const body = new URLSearchParams();
  body.set('id', String(cmid));
  body.set('action', 'confirmsubmit');
  body.set('sesskey', SESSKEY_FORM_MARKER);
  body.set('_qf__mod_assign_confirm_submission_form', '1');
  if (agreed) body.set(STATEMENT_FIELD, '1');
  body.set('submitbutton', submitLabel);
  return body.toString();
}

/**
 * One file taken out of the form's draft area, as SIKOLA's own file manager does it. What is handed in stays as it
 * is until the form is saved.
 */
export function dropBody(form: Pick<SubmissionForm, 'clientId' | 'draftItemId'>, fileName: string): string {
  return new URLSearchParams([
    ['sesskey', SESSKEY_FORM_MARKER],
    ['client_id', form.clientId],
    ['filepath', '/'],
    ['itemid', String(form.draftItemId)],
    ['filename', fileName],
  ]).toString();
}

/** SIKOLA names the folder it took the file out of; plain `false` means that nothing was taken out. */
export const wasDropped = (json: unknown): boolean => typeof json === 'object' && json !== null && (json as { filepath?: unknown }).filepath === '/';

/** "Remove submission", confirmed: the fields of the button on SIKOLA's own question (core_renderer::confirm). */
export const withdrawBody = (cmid: number, user: number): string =>
  new URLSearchParams([
    ['id', String(cmid)],
    ['action', 'removesubmission'],
    ['sesskey', SESSKEY_FORM_MARKER],
    ['userid', String(user)],
  ]).toString();

export type UploadAnswer = { kind: 'ok'; file: string } | { kind: 'exists' } | { kind: 'error'; code: string };

/** The upload's JSON answer: the stored name, a same-name file already there, or SIKOLA's error. */
export function readUploadAnswer(json: unknown): UploadAnswer {
  if (typeof json !== 'object' || json === null) return { kind: 'error', code: 'bad_response' };
  const o = json as Record<string, unknown>;
  if (o.event === 'fileexists') return { kind: 'exists' };
  if (typeof o.error === 'string') return { kind: 'error', code: typeof o.errorcode === 'string' ? o.errorcode : 'upload_error' };
  if (typeof o.file === 'string' && (typeof o.id === 'number' || typeof o.id === 'string')) return { kind: 'ok', file: o.file };
  return { kind: 'error', code: 'bad_response' };
}

/**
 * The form was saved when SIKOLA answers with a redirect to the assignment's
 * own page; a page in place (status 200) is the form again, with an error.
 */
export function savedTo(status: number, location: string | null, cmid: number): boolean {
  if (status < 300 || status > 399 || location === null) return false;
  try {
    const url = new URL(location, SIKOLA_ORIGIN);
    return url.origin === SIKOLA_ORIGIN && url.pathname === ASSIGN_VIEW && url.searchParams.get('id') === String(cmid) && !url.searchParams.has('action');
  } catch {
    return false;
  }
}

/** Largest file Sulo sends at all, whatever the assignment allows (a phone's memory, a slow connection). */
export const SUBMIT_MAX_BYTES = 50 * 1024 * 1024;

/** One step of a submission, as the gateway sends it (moodle/client.ts submitStep). */
export type SubmitStep =
  | { kind: 'form'; cmid: number }
  | { kind: 'upload'; fields: [string, string][]; file: { name: string; type: string; bytes: Uint8Array } }
  | { kind: 'save'; cmid: number; body: string; agreed?: true }
  /** One of the assignment's own pages, only looked at (write/hand-in.ts; the 2.0.0 extension). */
  | { kind: 'read'; page: ReadPage; cmid: number }
  /** A saved draft handed in for grading (owner decision, 24 and 26 Dec 2026): the tap that sent the files, or one of its own. */
  | { kind: 'handIn'; cmid: number; body: string; agreed?: true }
  /** A file the student chose to replace or remove leaves the form's draft (owner decision, 27 Dec 2026). */
  | { kind: 'drop'; cmid: number; body: string }
  /** All of the student's own submission is taken back (owner decision, 27 Dec 2026; write/withdraw.ts). */
  | { kind: 'withdraw'; cmid: number; body: string };

/** The form, how the submission stands, and what SIKOLA asks before a draft is handed in. */
export type ReadPage = 'form' | 'status' | 'confirm';
const READ_QUERY: Record<ReadPage, string> = { form: '&action=editsubmission', status: '', confirm: '&action=submit' };
export const readPath = (page: ReadPage, cmid: number): string => `${ASSIGN_VIEW}?id=${cmid}${READ_QUERY[page]}`;

const UPLOAD_KEYS = 'title,author,license,itemid,repo_id,p,page,env,sesskey,client_id,maxbytes,areamaxbytes,ctx_id,savepath';
const SAVE_KEYS = 'lastmodified,id,action,sesskey,_qf__mod_assign_submission_form,mform_isexpanded_id_submissionheader,files_filemanager,submitbutton';
const DROP_KEYS = 'sesskey,client_id,filepath,itemid,filename';
const HAND_IN_KEYS = 'id,action,sesskey,_qf__mod_assign_confirm_submission_form,submitbutton';
/** The statement goes along exactly when the step says the student agreed to it. */
const withStatement = (keys: string, agreed: boolean): string => (agreed ? keys.replace(/submitbutton$/, `${STATEMENT_FIELD},submitbutton`) : keys);
const FILE_NAME = /^[^\\/:*?"<>|\u0000-\u001f]{1,200}$/;

/**
 * Whether a step is exactly what Sulo builds (the gateway and the phone's
 * native side check the same): the form by its id, an upload with exactly the
 * file picker's fields into the upload repository, a save with exactly the
 * form's fields; the sesskey only as the marker. Anything else is refused.
 */
export function checkSubmitStep(step: SubmitStep): boolean {
  if (step.kind === 'form') return Number.isInteger(step.cmid) && step.cmid > 0;
  if (step.kind === 'upload') {
    const f = new Map(step.fields);
    if (step.fields.map(([k]) => k).join(',') !== UPLOAD_KEYS || f.size !== step.fields.length) return false;
    if (f.get('sesskey') !== SESSKEY_FORM_MARKER || f.get('env') !== 'filemanager' || f.get('savepath') !== '/' || f.get('title') !== step.file.name) return false;
    if (positive(f.get('itemid')) === null || positive(f.get('repo_id')) === null || positive(f.get('ctx_id')) === null) return false;
    return FILE_NAME.test(step.file.name) && step.file.bytes.byteLength > 0 && step.file.bytes.byteLength <= SUBMIT_MAX_BYTES;
  }
  if (step.kind === 'read') return Number.isInteger(step.cmid) && step.cmid > 0 && Object.hasOwn(READ_QUERY, step.page);
  const body = new URLSearchParams(step.body);
  if (step.kind === 'drop') {
    return (
      [...body.keys()].join(',') === DROP_KEYS &&
      Number.isInteger(step.cmid) &&
      step.cmid > 0 &&
      body.get('sesskey') === SESSKEY_FORM_MARKER &&
      /^[0-9a-f]{6,40}$/.test(body.get('client_id') ?? '') &&
      body.get('filepath') === '/' &&
      positive(body.get('itemid') ?? undefined) !== null &&
      // "." is the folder itself, with everything in it.
      !/^\.+$/.test(body.get('filename') ?? '') &&
      FILE_NAME.test(body.get('filename') ?? '')
    );
  }
  if (step.kind === 'withdraw') {
    // The gateway also holds the userid against who is signed in.
    return (
      [...body.keys()].join(',') === 'id,action,sesskey,userid' &&
      Number.isInteger(step.cmid) &&
      step.cmid > 0 &&
      body.get('id') === String(step.cmid) &&
      body.get('action') === 'removesubmission' &&
      body.get('sesskey') === SESSKEY_FORM_MARKER &&
      positive(body.get('userid') ?? undefined) !== null
    );
  }
  const agreed = step.agreed === true;
  if (agreed && body.get(STATEMENT_FIELD) !== '1') return false;
  if (step.kind === 'handIn') {
    return (
      [...body.keys()].join(',') === withStatement(HAND_IN_KEYS, agreed) &&
      Number.isInteger(step.cmid) &&
      step.cmid > 0 &&
      body.get('id') === String(step.cmid) &&
      body.get('action') === 'confirmsubmit' &&
      body.get('sesskey') === SESSKEY_FORM_MARKER &&
      body.get('_qf__mod_assign_confirm_submission_form') === '1'
    );
  }
  if ([...body.keys()].join(',') !== withStatement(SAVE_KEYS, agreed)) return false;
  return (
    body.get('action') === 'savesubmission' &&
    body.get('id') === String(step.cmid) &&
    body.get('sesskey') === SESSKEY_FORM_MARKER &&
    body.get('_qf__mod_assign_submission_form') === '1' &&
    positive(body.get('files_filemanager') ?? undefined) !== null
  );
}

const MANAGER_INIT = 'M.form_filemanager.init';
const MANAGER_INIT_MAX = 20_000;

/**
 * What the phone's native side hands JavaScript of the submission page
 * (Kotlin SikolaSubmit.formForJs and Swift SikolaSubmit.formForJS give the
 * same, shared submit-vectors.json): the submission form and the file
 * manager's init call only, every sesskey in `secrets` replaced by the
 * marker. Nothing else of the page (names, menus, other scripts) goes over.
 * "" when the page has no such form (closed).
 */
export function submissionPageForJs(html: string, secrets: readonly string[]): string {
  const start = html.search(/<form\b[^>]*\bclass="[^"]*\bmform\b[^"]*"[^>]*>/i);
  if (start < 0) return '';
  const end = html.indexOf('</form>', start);
  if (end < 0) return '';
  const form = `${html.slice(start, end)}</form>`;
  const at = html.indexOf(MANAGER_INIT);
  const close = at < 0 ? -1 : html.indexOf('});', at);
  const init = close < 0 || close - at > MANAGER_INIT_MAX ? '' : html.slice(at, close + 3);
  let out = `<html><body>\n${form}\n${init === '' ? '' : `<script>${init}</script>\n`}</body></html>`;
  for (const secret of secrets) if (secret.length >= 8) out = out.split(secret).join(SESSKEY_FORM_MARKER);
  return out;
}
