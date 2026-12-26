// What Sulo saw become of a task handed in from the extension (2.0.0): SIKOLA said "submitted", or it keeps the
// files as a draft. It stands beside the student's own notes in `taskState`, so it goes wherever they go: with the
// task, with the account, and never to SIKOLA. Pure.

import type { TaskItem } from '../dashboard/tasks';
import { getTaskState, type TaskStateMap } from '../tasks/local-state';
import type { TaskLocalState, UnixSeconds } from '../types';

export interface KeptFile {
  name: string;
  size: number;
}

export interface HandInRecord {
  at: UnixSeconds;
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
  const files = before?.draft ? [...before.files.filter((f) => !added.some((a) => a.name === f.name)), ...added] : [...added];
  return write(map, eventId, { ...now, files: files.slice(0, FILES_MAX).map(({ name, size }) => ({ name, size })) });
}

/** The draft is not on SIKOLA any more. */
export const forgetRecord = (map: TaskStateMap, eventId: number): TaskStateMap => ((getTaskState(map, eventId) as WithRecord).handIn ? write(map, eventId, null) : map);
