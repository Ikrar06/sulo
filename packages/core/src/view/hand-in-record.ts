// What Sulo saw become of a task (2.0.0): SIKOLA said "submitted", after a hand-in from the extension or on the
// task's own page, or it keeps the files as a draft. It stands beside the student's own notes in `taskState`, so it goes wherever they go: with the
// task, with the account, and never to SIKOLA. Pure.

import type { TaskItem } from '../dashboard/tasks';
import { getTaskState, type TaskStateMap } from '../tasks/local-state';
import type { Task, TaskLocalState, UnixSeconds } from '../types';

export interface KeptFile {
  name: string;
  size: number;
}

export interface HandInRecord {
  /** null: handed in on SIKOLA itself, so Sulo knows neither when nor which files. */
  at: UnixSeconds | null;
  /** On SIKOLA, but not handed in yet. */
  draft: boolean;
  /** Only SIKOLA itself can hand the draft in (a group that has to do it together). */
  elsewhere: boolean;
  files: KeptFile[];
}

type WithRecord = TaskLocalState & { handIn?: HandInRecord | null };

/** Enough for any assignment; a list is only kept to be shown. */
const FILES_MAX = 100;

/** As far as it still holds: SIKOLA's own calendar, read since, has the last word. */
export function recordOf({ state, status, task }: Pick<TaskItem, 'state' | 'status' | 'task'>): HandInRecord | null {
  const record = (state as WithRecord).handIn ?? null;
  if (record === null) return null;
  const waiting = task.missingSince === null;
  // A draft that is gone from the calendar was handed in on SIKOLA, and a task that is back was taken back there.
  return record.draft === waiting && status !== 'inactive' ? record : null;
}

const write = (map: TaskStateMap, eventId: number, handIn: HandInRecord | null): TaskStateMap => ({ ...map, [String(eventId)]: { ...getTaskState(map, eventId), handIn } as WithRecord });

/** `added`: what was sent just now, beside a draft that was there. */
export function keepRecord(map: TaskStateMap, eventId: number, { files: added, ...now }: HandInRecord): TaskStateMap {
  const before = (getTaskState(map, eventId) as WithRecord).handIn;
  const files = before?.draft ? filesTogether(before.files, added) : [...added];
  return write(map, eventId, { ...now, files: files.slice(0, FILES_MAX).map(({ name, size }) => ({ name, size })) });
}

/** SIKOLA's own page says "submitted" of a task that is gone from its list; what Sulo already knows of it stays. */
export function keepSeen(map: TaskStateMap, task: Pick<Task, 'eventId' | 'missingSince'>): TaskStateMap {
  const known = (getTaskState(map, task.eventId) as WithRecord).handIn;
  return task.missingSince === null || (known && !known.draft) ? map : write(map, task.eventId, { at: null, draft: false, elsewhere: false, files: [] });
}

/** The draft is not on SIKOLA any more. */
export const forgetRecord = (map: TaskStateMap, eventId: number): TaskStateMap => ((getTaskState(map, eventId) as WithRecord).handIn ? write(map, eventId, null) : map);

/** Handed in, and not due yet: SIKOLA may still let the files be changed. */
export const waitsAfterHandIn = ({ missingSince, pastWindow, dueAt }: Pick<Task, 'missingSince' | 'pastWindow' | 'dueAt'>, now: UnixSeconds): boolean =>
  missingSince !== null && !pastWindow && dueAt !== null && dueAt > now;

/**
 * What can still be done about a task that is handed in: `add` where there is room for one more file, `change`
 * where there is none, but a file can still be replaced, null where nothing can. `maxFiles` undefined: SIKOLA offers no
 * form, or Sulo has not seen it.
 */
export function changeAfterHandIn(item: Pick<TaskItem, 'state' | 'status' | 'task' | 'graded' | 'gradeRead' | 'personalDue'>, maxFiles: number | null | undefined, now: UnixSeconds): 'add' | 'change' | null {
  if (maxFiles === undefined || item.status === 'inactive' || item.personalDue || item.graded || item.gradeRead !== null || !waitsAfterHandIn(item.task, now)) return null;
  // Handed in on SIKOLA itself: at least one file is there.
  const there = Math.max(1, recordOf(item)?.files.length ?? 1);
  return maxFiles === null || there < maxFiles ? 'add' : 'change';
}

/** Everything that is there after `added` went beside `before`. */
export const filesTogether = (before: readonly KeptFile[], added: readonly KeptFile[]): KeptFile[] => [...before.filter((f) => !added.some((a) => a.name === f.name)), ...added];
