// What the 2.0.0 hand-in reads of an assignment's own pages (Moodle 4.4, mod_assign): the submission form with
// the files in it, how the submission stands, and the page that asks before a draft is handed in. Statuses are
// told by the codes in the markup, never by their words. Text level, no DOM, pure.

import { decodeEntities } from '../html/tree';
import type { UserId } from '../types';
import { parseSubmissionForm, STATEMENT_FIELD, type SubmissionForm } from './submission-form';

/** A file as SIKOLA holds it. `size` null: SIKOLA does not say. */
export interface StoredFile {
  name: string;
  size: number | null;
}

export type EditRead =
  | {
      kind: 'form';
      form: SubmissionForm;
      /** The files in the submission; null when the page does not list them. */
      files: StoredFile[] | null;
      /** What the lecturer wants agreed to, in SIKOLA's words; empty when nothing. */
      statement: string;
    }
  | { kind: 'closed' }
  | { kind: 'unsupported' };

const INIT = 'M.form_filemanager.init';

/** Where the JSON object starting at `start` ends (exclusive), minding strings; -1 when it never does. */
function objectEnd(text: string, start: number): number {
  let depth = 0;
  let quoted = false;
  for (let i = start; i < text.length; i += 1) {
    const c = text[i];
    if (quoted) {
      if (c === '\\') i += 1;
      else if (c === '"') quoted = false;
    } else if (c === '"') quoted = true;
    else if (c === '{') depth += 1;
    else if (c === '}' && (depth -= 1) === 0) return i + 1;
  }
  return -1;
}

/**
 * The file manager's list of files, and the page without it: the list comes first in the manager's options and
 * grows with every file, while submission-form.ts only looks at the options' beginning.
 */
function takeFiles(html: string): { files: StoredFile[] | null; rest: string } {
  const none = { files: null, rest: html };
  const at = html.indexOf(INIT);
  const start = at < 0 ? -1 : html.indexOf('{', at);
  const end = start < 0 ? -1 : objectEnd(html, start);
  if (end < 0) return none;
  let options: { list?: unknown; filecount?: unknown };
  try {
    options = JSON.parse(html.slice(start, end)) as typeof options;
  } catch {
    return none;
  }
  if (!Array.isArray(options.list)) return none;
  const files: StoredFile[] = [];
  for (const item of options.list as unknown[]) {
    const { filename, size, type } = (item ?? {}) as { filename?: unknown; size?: unknown; type?: unknown };
    if (type === 'folder' || typeof filename !== 'string') continue;
    files.push({ name: filename, size: size !== null && size !== '' && Number.isFinite(Number(size)) ? Number(size) : null });
  }
  return { files, rest: html.slice(0, start) + JSON.stringify({ ...options, list: [] }) + html.slice(end) };
}

const STATEMENT = new RegExp(`<input\\b[^>]*\\bname="${STATEMENT_FIELD}"[^>]*>`, 'i');

/** The words beside the statement's box: empty without a box, null when there is a box but no words to show. */
function statementIn(form: string): string | null {
  const box = STATEMENT.exec(form);
  if (!box) return '';
  const after = form.slice(box.index + box[0].length);
  const stop = after.search(/form-control-feedback|<(input|textarea|select|button)\b|<\/form>/i);
  // Cut inside the tag that carries the class: what is left of it is not text.
  const raw = (stop < 0 ? after : after.slice(0, stop)).replace(/<[^<>]*$/, '');
  const words = decodeEntities(raw.replace(/<\/?(p|div|br|li|ul|ol|h\d)\b[^>]*>/gi, ' ').replace(/<[^>]*>/g, '')).replace(/\s+/g, ' ').trim();
  return words === '' ? null : words;
}

/** The submission form of this very account; another one's is no form of ours. */
export function readEditPage(html: string, cmid: number, user: UserId): EditRead {
  const { files, rest } = takeFiles(html);
  const statement = statementIn(rest);
  // A box nobody can read is never ticked for the student.
  if (statement === null) return { kind: 'unsupported' };
  const read = parseSubmissionForm(rest.replace(STATEMENT, ''), cmid);
  if (read.kind !== 'form') return { kind: read.kind };
  if (!new RegExp(`<input\\b(?=[^>]*\\bname="userid")(?=[^>]*\\bvalue="${user}")[^>]*>`, 'i').test(rest)) return { kind: 'unsupported' };
  return { kind: 'form', form: read.form, files, statement };
}

export interface StatusRead {
  /** ASSIGN_SUBMISSION_STATUS_*, or "none" while there is no submission. */
  code: 'submitted' | 'draft' | 'reopened' | 'none';
  /** SIKOLA offers "Submit assignment": the lecturer uses drafts, and this one can be handed in. */
  canHandIn: boolean;
  /** SIKOLA offers "Remove submission". */
  canWithdraw: boolean;
  graded: boolean;
  /** Surely the student's own: a group's name would stand above the status. */
  alone: boolean;
}

/** SIKOLA's name for the row that counts the attempts. It looks like a group's row in everything but this. */
const ATTEMPT_ROWS = new Set(['Attempt number', 'Jumlah upaya']);

/** Nothing above the status, or only the count of attempts. Any other row, or a language not known here, is not sure. */
function isAlone(aboveStatus: string): boolean {
  const names = [...aboveStatus.matchAll(/<th\b[^>]*>([\s\S]*?)<\/th>/gi)].map((m) => decodeEntities(m[1]!.replace(/<[^>]*>/g, '')).replace(/\s+/g, ' ').trim());
  return names.length === 1 || (names.length === 2 && ATTEMPT_ROWS.has(names[0]!));
}

/** How the submission stands, from the assignment's own page; null when the page does not show it. */
export function readStatusPage(html: string): StatusRead | null {
  const at = html.search(/class="[^"]*\bsubmissionstatustable\b/);
  if (at < 0) return null;
  const table = html.slice(at);
  const STATUS = /class="[^"]*\bsubmissionstatus(submitted|draft|reopened)\b/;
  const status = STATUS.exec(table);
  const code = status?.[1] as StatusRead['code'] | undefined;
  const canHandIn = /<input\b(?=[^>]*\bname="action")(?=[^>]*\bvalue="submit")[^>]*>/i.test(html) || /\/mod\/assign\/view\.php\?id=\d+&(amp;)?action=submit["&]/.test(html);
  return {
    code: code ?? 'none',
    canHandIn,
    canWithdraw: /<input\b(?=[^>]*\bname="action")(?=[^>]*\bvalue="removesubmissionconfirm")[^>]*>/i.test(html) || /[?&;]action=removesubmissionconfirm\b/.test(html),
    graded: /class="[^"]*\bsubmissiongraded\b/.test(table),
    alone: status !== null && isAlone(table.slice(0, status.index)),
  };
}

const CONFIRM_MARK = '_qf__mod_assign_confirm_submission_form';
const CONFIRM_FIELDS = new Set(['id', 'action', 'sesskey', CONFIRM_MARK, STATEMENT_FIELD, 'submitbutton', 'cancel']);

/** SIKOLA's question before a draft is handed in, or null when it does not ask it, or asks for more than Sulo knows. */
export function readConfirmPage(html: string, cmid: number): { statement: string } | null {
  const form = (html.match(/<form\b[\s\S]*?<\/form>/gi) ?? []).find((f) => f.includes(`name="${CONFIRM_MARK}"`));
  if (!form) return null;
  const fields = new Map((form.match(/<(input|textarea|select)\b[^>]*>/gi) ?? []).map((tag) => [/\bname="([^"]*)"/i.exec(tag)?.[1] ?? '', /\bvalue="([^"]*)"/i.exec(tag)?.[1] ?? '']));
  fields.delete('');
  if ([...fields.keys()].some((name) => !CONFIRM_FIELDS.has(name)) || fields.get('id') !== String(cmid) || fields.get('action') !== 'confirmsubmit') return null;
  const statement = statementIn(form);
  return statement === null ? null : { statement };
}
