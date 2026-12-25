// Handing in, as the extension's window sees it (2.0.0): what stands between the chosen files and
// SIKOLA, and what may be said afterwards. Sending itself is write/submit.ts. Pure.

import type { SubmitResult } from '../write/submit';
import type { SubmissionForm } from '../write/submission-form';

/** A chosen file as far as the window needs it. `size` null: it could not be read. */
export interface HandInFile {
  name: string;
  size: number | null;
}

/** What the lecturer lets in. */
export interface HandInRules {
  /** Files already in the submission; a new one goes beside them. */
  fileCount: number;
  /** null: no limit of its own. */
  maxFiles: number | null;
  maxBytes: number | null;
  /** ".pdf", ".docx"; empty when any kind is fine. */
  accepted: readonly string[];
  /** Saving alone leaves a draft, and what was handed in cannot be changed any more. */
  drafts: boolean;
  /** What SIKOLA wants agreed to first, in its own words. Empty: nothing. */
  statement: string;
}

/** The rules of a form Sulo has read. Forms with drafts or a statement are not read by core yet; it calls those unsupported. */
export const rulesOf = (form: Pick<SubmissionForm, 'fileCount' | 'maxFiles' | 'maxBytes' | 'accepted'>): HandInRules => ({
  fileCount: form.fileCount,
  // The parser turns "no limit" into the largest number there is.
  maxFiles: form.maxFiles >= Number.MAX_SAFE_INTEGER ? null : form.maxFiles,
  maxBytes: form.maxBytes,
  accepted: form.accepted,
  drafts: false,
  statement: '',
});

/** What Sulo itself can carry in one go. */
export interface Carrier {
  maxFiles: number;
  maxBytes: number;
}

export type HandInProblem =
  | 'unreadable'
  | 'empty'
  | 'bad_name'
  | 'same_name'
  | 'over_sulo'
  | 'too_big'
  | 'wrong_type'
  | 'full'
  | 'too_many'
  /** Sulo sends one at a time so far, and more were dropped. */
  | 'one_at_a_time'
  | 'exists'
  | 'not_saved'
  | 'closed'
  | 'unsupported'
  /** Nothing was handed in: trying again is safe. */
  | 'failed'
  /** Nobody knows whether it arrived: never sent again by itself. */
  | 'cut_off'
  /** Saved, and SIKOLA counts the file, but its status was not read. */
  | 'unconfirmed'
  /** Saved, and SIKOLA calls it a draft: a second press, the student's own, hands it in. */
  | 'draft'
  | 'handed_in';

/** The name SIKOLA's file picker takes (the same rule as write/submission-form.ts and the phone). */
// eslint-disable-next-line no-control-regex
const FILE_NAME = /^[^\\/:*?"<>|\u0000-\u001f]{1,200}$/;

/** ".PDF" as written in the name, or empty. */
export const endingOf = (name: string): string => /\.[A-Za-z0-9]{1,10}$/.exec(name)?.[0] ?? '';

/** Another name for the same file. Its ending stays, because the lecturer's limits go by it. */
export function renamed(name: string, typed: string): string {
  const ending = endingOf(name);
  const text = typed.trim();
  const base = ending && text.toLowerCase().endsWith(ending.toLowerCase()) ? text.slice(0, -ending.length) : text;
  return base.trim() + ending;
}

/** The name without its ending, for the field it is changed in. */
export const nameWithoutEnding = (name: string): string => name.slice(0, name.length - endingOf(name).length);

export function nameProblem(names: readonly string[], place: number, typed: string): 'bad_name' | 'same_name' | null {
  const name = renamed(names[place]!, typed);
  if (name === endingOf(name) || !FILE_NAME.test(name)) return 'bad_name';
  return names.some((n, i) => i !== place && n === name) ? 'same_name' : null;
}

/** How many more files go in now; null when nobody sets a number. */
export function roomIn(rules: HandInRules, carrier: Carrier): number {
  return Math.min(carrier.maxFiles, rules.maxFiles === null ? carrier.maxFiles : Math.max(0, rules.maxFiles - rules.fileCount));
}

function problemOf(file: HandInFile, rules: HandInRules | null, carrier: Carrier): HandInProblem | null {
  if (file.size === null) return 'unreadable';
  if (file.size <= 0) return 'empty';
  if (!FILE_NAME.test(file.name)) return 'bad_name';
  if (rules?.maxBytes != null && file.size > rules.maxBytes) return 'too_big';
  if (file.size > carrier.maxBytes) return 'over_sulo';
  if (rules && rules.accepted.length > 0 && !rules.accepted.includes(endingOf(file.name).toLowerCase())) return 'wrong_type';
  return null;
}

/**
 * What stands in the way, one kind of trouble at a time, and which of the files it is about. Without `rules` only
 * what can be known before SIKOLA is asked anything. SIKOLA itself leaves out files beyond its number without a word,
 * so nothing may go that does not fit.
 */
export function obstacleOf(files: readonly HandInFile[], rules: HandInRules | null, carrier: Carrier): { problem: HandInProblem; which: number[] } | null {
  const all = files.map((_, i) => i);
  if (carrier.maxFiles === 1 && files.length > 1) return { problem: 'one_at_a_time', which: all };
  if (rules && rules.maxFiles !== null && rules.fileCount >= rules.maxFiles) return { problem: 'full', which: all };
  const problems = files.map((f) => problemOf(f, rules, carrier));
  const first = problems.find((p) => p !== null);
  if (first) return { problem: first, which: all.filter((i) => problems[i] === first) };
  const again = all.filter((i) => files.findIndex((f) => f.name === files[i]!.name) < i);
  if (again.length > 0) return { problem: 'same_name', which: again };
  return files.length > (rules ? roomIn(rules, carrier) : carrier.maxFiles) ? { problem: 'too_many', which: all } : null;
}

/**
 * What core's answer allows Sulo to say. "Terkumpul" is not among it: core sees the file in the form, not
 * SIKOLA's own status. A send that broke off after it began is never called safe to repeat.
 */
export function problemOfResult(result: SubmitResult): HandInProblem {
  switch (result.kind) {
    case 'submitted':
      return 'unconfirmed';
    case 'refused_file':
      return result.check === 'too_many' ? 'full' : result.check;
    case 'failed':
      // Refused by Sulo's own gate, or by SIKOLA at the upload: the form was not saved.
      if (/^(refused|upload):/.test(result.why) || result.why === 'not_a_task') return 'failed';
      return result.why === 'read_file' ? 'unreadable' : 'cut_off';
    default:
      return result.kind;
  }
}

/** Those everybody knows are named first, whatever order the form has them in. */
const KNOWN = ['PDF', 'Word', 'PowerPoint', 'Excel', 'JPG', 'PNG', 'ZIP'];
const KINDS: Record<string, string> = { '.doc': 'Word', '.docx': 'Word', '.xls': 'Excel', '.xlsx': 'Excel', '.ppt': 'PowerPoint', '.pptx': 'PowerPoint', '.jpg': 'JPG', '.jpeg': 'JPG' };
const rank = (kind: string) => (KNOWN.includes(kind) ? KNOWN.indexOf(kind) : KNOWN.length);

/** "PDF" from ".pdf", "Word" from ".docx"; empty without an ending. */
export const kindOf = (ending: string): string => KINDS[ending.toLowerCase()] ?? ending.slice(1).toUpperCase();
/** Each kind once, the known ones first. */
export const kindsOf = (accepted: readonly string[]): string[] => [...new Set(accepted.map(kindOf))].sort((a, b) => rank(a) - rank(b));

const MB = 1024 * 1024;
/** "3,1 MB", "812 KB". */
export function sizeLabel(bytes: number, intl: string): string {
  const whole = (n: number, digits: number) => new Intl.NumberFormat(intl, { maximumFractionDigits: digits }).format(n);
  return bytes < MB ? `${whole(Math.max(1, bytes / 1024), 0)} KB` : `${whole(bytes / MB, 1)} MB`;
}
