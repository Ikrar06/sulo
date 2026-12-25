// What stands between chosen files and SIKOLA, and what may be said afterwards (view/hand-in.ts).
import { describe, expect, it } from 'vitest';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import { fileKindOf } from '@sulo/core/view/file-kind';
import { kindsOf, nameProblem, nameWithoutEnding, obstacleOf, problemOfResult, renamed, roomIn, rulesOf, sizeLabel, type HandInRules } from '@sulo/core/view/hand-in';
import { nextTask } from '@sulo/core/view/task-list';

const MB = 1024 * 1024;
const one = { maxFiles: 1, maxBytes: 40 * MB };
const many = { maxFiles: 20, maxBytes: 40 * MB };
const rules = (o: Partial<HandInRules> = {}): HandInRules => ({ fileCount: 0, maxFiles: 3, maxBytes: 10 * MB, accepted: ['.pdf', '.docx'], drafts: false, statement: '', ...o });
const file = (name: string, size: number | null = 3 * MB) => ({ name, size });
const check = (names: ReturnType<typeof file>[], r: HandInRules | null = rules(), carrier = many) => obstacleOf(names, r, carrier);

describe('before anything is sent', () => {
  it('lets through what fits', () => {
    expect(check([file('a.pdf'), file('b.DOCX')])).toBeNull();
    expect(check([file('a.exe', 30 * MB)], null)).toBeNull();
  });
  it('names one kind of trouble at a time, and whose it is', () => {
    expect(check([file('a.pdf'), file('b.zip'), file('c.pdf', 0), file('d.zip')])).toEqual({ problem: 'wrong_type', which: [1, 3] });
    expect(check([file('a.pdf', null)])).toEqual({ problem: 'unreadable', which: [0] });
    expect(check([file('a.pdf', 11 * MB)])).toEqual({ problem: 'too_big', which: [0] });
    expect(check([file('a.pdf', 41 * MB)], rules({ maxBytes: null }))).toEqual({ problem: 'over_sulo', which: [0] });
    expect(check([file('a:b.pdf')])).toEqual({ problem: 'bad_name', which: [0] });
    expect(check([file('a.pdf'), file('a.pdf')])).toEqual({ problem: 'same_name', which: [1] });
    expect(check([file('a')])).toEqual({ problem: 'wrong_type', which: [0] });
  });
  it('counts the files already there', () => {
    expect(check([file('a.pdf')], rules({ fileCount: 3 }))).toEqual({ problem: 'full', which: [0] });
    expect(check([file('a.pdf'), file('b.pdf')], rules({ fileCount: 2 }))).toEqual({ problem: 'too_many', which: [0, 1] });
    expect(roomIn(rules({ fileCount: 1 }), many)).toBe(2);
    expect(roomIn(rules({ maxFiles: null }), many)).toBe(20);
  });
  it('never sends a part of what was dropped while Sulo takes one file at a time', () => {
    expect(check([file('a.pdf'), file('b.pdf')], null, one)).toEqual({ problem: 'one_at_a_time', which: [0, 1] });
    expect(check([file('a.pdf')], rules(), one)).toBeNull();
  });
  it('reads "no limit" from a form', () => {
    expect(rulesOf({ fileCount: 0, maxFiles: Number.MAX_SAFE_INTEGER, maxBytes: null, accepted: [] }).maxFiles).toBeNull();
  });
});

describe('another name', () => {
  it('keeps the ending', () => {
    expect(renamed('Laporan.PDF', ' Kelompok 3 ')).toBe('Kelompok 3.PDF');
    expect(renamed('Laporan.pdf', 'Kelompok 3.pdf')).toBe('Kelompok 3.pdf');
    expect(nameWithoutEnding('data.uji.xlsx')).toBe('data.uji');
  });
  it('refuses an empty, impossible or taken one', () => {
    const all = ['a.pdf', 'b.pdf'];
    expect([nameProblem(all, 0, ' '), nameProblem(all, 0, 'x/y'), nameProblem(all, 0, 'b'), nameProblem(all, 0, 'a'), nameProblem(all, 0, 'c')]).toEqual(['bad_name', 'bad_name', 'same_name', null, null]);
  });
});

describe('after sending', () => {
  it('never says handed in, because core does not read the status', () => {
    expect(problemOfResult({ kind: 'submitted' })).toBe('unconfirmed');
  });
  it('calls a repeat safe only when nothing can have been saved', () => {
    const why = (w: string) => problemOfResult({ kind: 'failed', why: w });
    expect(['refused:budget', 'upload:maxbytes', 'not_a_task'].map(why)).toEqual(['failed', 'failed', 'failed']);
    expect(['network', 'threw', 'no_answer', 'http'].map(why)).toEqual(['cut_off', 'cut_off', 'cut_off', 'cut_off']);
    expect(why('read_file')).toBe('unreadable');
    expect(problemOfResult({ kind: 'refused_file', check: 'too_many' })).toBe('full');
    expect(problemOfResult({ kind: 'closed' })).toBe('closed');
  });
});

describe('its picture', () => {
  it('goes by the ending, as on the phone', () => {
    expect(['a.pdf', 'b.JPG', 'c.docx', 'd.pptx', 'e.xlsx', 'f.zip', 'g'].map(fileKindOf)).toEqual(['pdf', 'picture', 'document', 'slides', 'spreadsheet', 'other', 'other']);
  });
});

describe('what is next', () => {
  const task = (eventId: number, dueAt: number | null, status = 'pending') => ({ status, task: { eventId, dueAt } }) as unknown as TaskItem;
  it('is the nearest deadline ahead, and a late one only when nothing else waits', () => {
    const late = task(1, 50);
    const all = [late, task(2, 300), task(3, 200), task(4, 150, 'done'), task(5, null), task(6, 120)];
    expect(nextTask(all, all[5]!, 100)?.task.eventId).toBe(3);
    expect(nextTask([late, all[1]!], all[1]!, 100)?.task.eventId).toBe(1);
    expect(nextTask([late], late, 100)).toBeNull();
  });
});

describe('in words', () => {
  const w = submitWords('id');
  it('writes limits like the phone', () => {
    expect(w.limits(3, kindsOf(['.docx', '.pdf', '.doc']), '10 MB', false)).toBe('sampai 3 file PDF atau Word, paling besar 10 MB per file');
    expect(w.limits(1, [], '40 MB', true)).toBe('satu file jenis apa saja, paling besar 40 MB lewat Sulo');
    expect(w.kinds(kindsOf(['.zip', '.pdf', '.png', '.rar', '.docx']))).toBe('PDF, Word, PNG, dan beberapa jenis lain');
  });
  it('never cuts the number of files off', () => {
    expect(w.names(['a.pdf', 'b.pdf'])).toBe('a.pdf dan b.pdf');
    expect(w.names(['a.pdf', 'b.pdf', 'c.pdf'])).toBe('a.pdf dan\u00a02\u00a0lagi');
  });
  it('writes sizes', () => {
    expect([sizeLabel(3.14 * MB, 'id-ID'), sizeLabel(812 * 1024, 'id-ID'), sizeLabel(10, 'id-ID'), sizeLabel(10 * MB, 'en-US')]).toEqual(['3,1 MB', '812 KB', '1 KB', '10 MB']);
  });
});
