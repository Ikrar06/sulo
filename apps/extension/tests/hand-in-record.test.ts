import { describe, expect, it } from 'vitest';
import { getTaskState, setDone, setNote, type TaskStateMap } from '@sulo/core/tasks/local-state';
import type { Task } from '@sulo/core/types';
import { changeAfterHandIn, filesTogether, forgetRecord, keepRecord, keepSeen, recordOf } from '@sulo/core/view/hand-in-record';
import { taskWords } from '@sulo/core/i18n/ext2-tasks';
import { groupOf } from '@sulo/core/view/task-list';
import { statusWord } from '@sulo/core/view/task-words';

const ID = 7;
const AT = 1_795_000_000;
const pdf = { name: 'laporan.pdf', size: 2000 };
const zip = { name: 'data.zip', size: 9000 };
const item = (map: TaskStateMap, missingSince: number | null, status: 'pending' | 'submitted' | 'done') => ({ state: getTaskState(map, ID), status, graded: false, task: { eventId: ID, module: 'assign', dueAt: AT, missingSince } as Task });
const w = taskWords('id');

describe('what became of a hand-in', () => {
  it('is "Terkumpul" only where SIKOLA said so, and "mungkin" otherwise', () => {
    const sent = keepRecord({}, ID, { at: AT, draft: false, elsewhere: false, files: [pdf] });
    expect(statusWord(item(sent, AT, 'submitted'), w)).toBe('Terkumpul');
    expect(groupOf(item(sent, AT, 'submitted') as never, new Set(), AT, 'UTC')).toBe('handedIn');
    expect(statusWord(item({}, AT, 'submitted'), w)).toBe('Mungkin terkumpul');
  });

  it('is sure of what SIKOLA itself says, and keeps what was known already', () => {
    const gone = { eventId: ID, missingSince: AT };
    const seen = keepSeen({}, gone);
    expect(statusWord(item(seen, AT, 'submitted'), w)).toBe('Terkumpul');
    expect(recordOf(item(seen, AT, 'submitted'))).toEqual({ at: null, draft: false, elsewhere: false, files: [] });
    const sent = keepRecord({}, ID, { at: AT, draft: false, elsewhere: false, files: [pdf] });
    expect(keepSeen(sent, gone)).toBe(sent);
    expect(keepSeen(sent, { ...gone, missingSince: null })).toBe(sent);
    // A draft that was handed in there.
    expect(recordOf(item(keepSeen(keepRecord({}, ID, { at: AT, draft: true, elsewhere: false, files: [pdf] }), gone), AT, 'submitted'))?.draft).toBe(false);
  });

  it('gives way to SIKOLA: a task that is back is waiting again', () => {
    const sent = keepRecord({}, ID, { at: AT, draft: false, elsewhere: false, files: [pdf] });
    expect(recordOf(item(sent, null, 'pending'))).toBeNull();
    const draft = keepRecord({}, ID, { at: AT, draft: true, elsewhere: false, files: [pdf] });
    expect(recordOf(item(draft, AT, 'submitted'))).toBeNull();
  });

  it('adds to a draft, and stays through notes and ticks', () => {
    let map = keepRecord({}, ID, { at: AT, draft: true, elsewhere: false, files: [pdf] });
    map = setDone(setNote(map, ID, 'x'), ID, true);
    expect(statusWord(item(map, null, 'done'), w)).toBe('Masih draf');
    map = keepRecord(map, ID, { at: AT + 5, draft: false, elsewhere: false, files: [{ ...pdf, size: 1 }, zip] });
    expect(recordOf(item(map, AT, 'submitted'))).toEqual({ at: AT + 5, draft: false, elsewhere: false, files: [{ ...pdf, size: 1 }, zip] });
    expect(getTaskState(map, ID).note).toBe('x');
    // A second send after one that was handed in starts its own list.
    expect(recordOf(item(keepRecord(map, ID, { at: AT, draft: false, elsewhere: false, files: [pdf] }), AT, 'submitted'))?.files).toEqual([pdf]);
  });

  it('can be forgotten, and changes nothing where there was none', () => {
    const map = keepRecord({}, ID, { at: AT, draft: true, elsewhere: false, files: [pdf] });
    expect(recordOf(item(forgetRecord(map, ID), null, 'pending'))).toBeNull();
    const empty = {};
    expect(forgetRecord(empty, ID)).toBe(empty);
  });

  it('can be changed until it is due, unless it was graded', () => {
    const sent = keepRecord({}, ID, { at: AT, draft: false, elsewhere: false, files: [pdf] });
    const it = { ...item(sent, AT - 50, 'submitted'), gradeRead: null, personalDue: false };
    const now = AT - 10;
    expect(changeAfterHandIn(it, 3, now)).toBe('add');
    expect(changeAfterHandIn(it, null, now)).toBe('add');
    // Full: nothing can be added, only replaced.
    expect(changeAfterHandIn(it, 1, now)).toBe('change');
    // Handed in on SIKOLA itself: how many there are is not known, but there is one.
    expect(changeAfterHandIn({ ...it, state: getTaskState({}, ID) }, 1, now)).toBe('change');
    expect(changeAfterHandIn({ ...it, state: getTaskState({}, ID) }, 2, now)).toBe('add');
    expect(changeAfterHandIn(it, undefined, now)).toBeNull();
    expect(changeAfterHandIn(it, 3, AT)).toBeNull();
    expect(changeAfterHandIn({ ...it, graded: true }, 3, now)).toBeNull();
    expect(changeAfterHandIn({ ...it, task: { ...it.task, missingSince: null }, status: 'pending' }, 3, now)).toBeNull();
    expect(changeAfterHandIn({ ...it, task: { ...it.task, pastWindow: true } }, 3, now)).toBeNull();
    expect(filesTogether([pdf], [zip, { ...pdf, size: 1 }])).toEqual([zip, { ...pdf, size: 1 }]);
  });
});
