import { describe, expect, it } from 'vitest';
import type { MoodleWriter, SubmitOutcome } from '@sulo/core/moodle/client';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import type { Task, UserId } from '@sulo/core/types';
import type { SubmitStep } from '@sulo/core/write/submission-form';
import { decodeFile, MESSAGE_FILE_MAX_BYTES, prepareForCurrent, submitForCurrent } from '@sulo/core/write/submit-current';
import { memoryStore } from './helpers';

const USER = 7 as UserId;

const task = (cmId: number, module: string): Task =>
  ({ eventId: cmId + 1, cmId, courseId: 1, name: 'Laporan', module, dueAt: null, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null }) as Task;

function setup() {
  const store = memoryStore({ [CURRENT_USER_KEY]: USER, [userKey(USER, 'tasks')]: [task(10, 'assign'), task(20, 'quiz')] });
  const steps: SubmitStep[] = [];
  const writer: Pick<MoodleWriter, 'submitStep'> = {
    submitStep: async (step) => {
      steps.push(step);
      return { kind: 'transport_error' } as unknown as SubmitOutcome;
    },
  };
  return { store, steps, writer };
}

describe('handing in for the signed-in student', () => {
  it('reads the form only for their own assignment', async () => {
    const { store, steps, writer } = setup();
    expect(await prepareForCurrent({ writer, store }, 20)).toEqual({ kind: 'failed', why: 'not_a_task' });
    expect(await prepareForCurrent({ writer, store }, 99)).toEqual({ kind: 'failed', why: 'not_a_task' });
    expect(steps).toHaveLength(0);
    await prepareForCurrent({ writer, store }, 10);
    expect(steps).toEqual([{ kind: 'form', cmid: 10 }]);
  });

  it('sends nothing without a signed-in student, or for a file that is not base64', async () => {
    const { steps, writer } = setup();
    const empty = memoryStore();
    expect((await submitForCurrent({ writer, store: empty }, 10, { name: 'a.pdf', type: '', base64: 'QQ==' })).kind).toBe('failed');
    const { store } = setup();
    expect(await submitForCurrent({ writer, store }, 10, { name: 'a.pdf', type: '', base64: 'not base64!' })).toEqual({ kind: 'refused_file', check: 'too_big' });
    expect(steps).toHaveLength(0);
  });

  it('decodes base64 and refuses more than a message can carry', () => {
    expect([...decodeFile('QUJD')!]).toEqual([65, 66, 67]);
    expect(decodeFile('A'.repeat(Math.ceil(MESSAGE_FILE_MAX_BYTES / 3) * 4 + 4))).toBeNull();
  });
});
