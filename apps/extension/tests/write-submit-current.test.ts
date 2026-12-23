import { describe, expect, it } from 'vitest';
import type { MoodleWriter, SubmitOutcome } from '@sulo/core/moodle/client';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import type { Task, UserId } from '@sulo/core/types';
import type { SubmitStep } from '@sulo/core/write/submission-form';
import { clearSubmitInterrupted, decodeFile, MESSAGE_FILE_MAX_BYTES, prepareForCurrent, submitBytesForCurrent, submitForCurrent, submitInterrupted } from '@sulo/core/write/submit-current';
import { memoryStore } from './helpers';
import { formPage } from './submit-fixture';

const USER = 7 as UserId;

const NOW = 1_795_000_000;
const clock = { now: () => NOW };

const task = (cmId: number, module: string, dueAt: number | null = null): Task =>
  ({ eventId: cmId + 1, cmId, courseId: 1, name: 'Laporan', module, dueAt, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null }) as Task;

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
    expect(await prepareForCurrent({ writer, store, clock }, 20)).toEqual({ kind: 'failed', why: 'not_a_task' });
    expect(await prepareForCurrent({ writer, store, clock }, 99)).toEqual({ kind: 'failed', why: 'not_a_task' });
    expect(steps).toHaveLength(0);
    await prepareForCurrent({ writer, store, clock }, 10);
    expect(steps).toEqual([{ kind: 'form', cmid: 10 }]);
  });

  it('sends nothing without a signed-in student, or for a file that is not base64', async () => {
    const { steps, writer } = setup();
    const empty = memoryStore();
    expect((await submitForCurrent({ writer, store: empty, clock }, 10, { name: 'a.pdf', type: '', base64: 'QQ==' })).kind).toBe('failed');
    const { store } = setup();
    expect(await submitForCurrent({ writer, store, clock }, 10, { name: 'a.pdf', type: '', base64: 'not base64!' })).toEqual({ kind: 'refused_file', check: 'too_big' });
    expect(steps).toHaveLength(0);
  });

  it('decodes base64 and refuses more than a message can carry', () => {
    expect([...decodeFile('QUJD')!]).toEqual([65, 66, 67]);
    expect(decodeFile('A'.repeat(Math.ceil(MESSAGE_FILE_MAX_BYTES / 3) * 4 + 4))).toBeNull();
  });

  it('tells the confirmation what Sulo already knows: graded, or past its due time (no extra request)', async () => {
    const page: Pick<MoodleWriter, 'submitStep'> = { submitStep: async () => ({ kind: 'page', html: formPage({ cmid: 30 }) }) as SubmitOutcome };
    const graded = { [userKey(USER, 'taskGrades')]: { 30: { fetchedAt: NOW - 60, requestAt: NOW - 60, grade: { kind: 'graded', text: '90.00 (A)', got: 90, max: 100, letter: 'A' } } } };
    const store = memoryStore({ [CURRENT_USER_KEY]: USER, [userKey(USER, 'tasks')]: [task(30, 'assign', NOW - 3600)], ...graded });
    const read = await prepareForCurrent({ writer: page, store, clock }, 30);
    expect(read.kind === 'ready' && read.facts).toEqual({ graded: true, late: true });

    const fresh = memoryStore({ [CURRENT_USER_KEY]: USER, [userKey(USER, 'tasks')]: [task(30, 'assign', NOW + 3600)] });
    const open = await prepareForCurrent({ writer: page, store: fresh, clock }, 30);
    expect(open.kind === 'ready' && open.facts).toEqual({ graded: false, late: false });

    const undated = memoryStore({ [CURRENT_USER_KEY]: USER, [userKey(USER, 'tasks')]: [task(30, 'assign')] });
    const none = await prepareForCurrent({ writer: page, store: undated, clock }, 30);
    expect(none.kind === 'ready' && none.facts).toEqual({ graded: false, late: false });
  });

  it('leaves a mark while sending, so a send cut off by a closed app is told on the next open (ids only)', async () => {
    const store = memoryStore({ [CURRENT_USER_KEY]: USER, [userKey(USER, 'tasks')]: [task(30, 'assign')] });
    let markDuringSend: unknown = 'unread';
    const writer: Pick<MoodleWriter, 'submitStep'> = {
      submitStep: async () => {
        markDuringSend = await submitInterrupted(store, 30);
        return { kind: 'transport_error' } as unknown as SubmitOutcome;
      },
    };
    expect(await submitInterrupted(store, 30)).toBe(false);
    await submitBytesForCurrent({ writer, store, clock }, 30, { name: 'laporan.pdf', type: 'application/pdf', bytes: new Uint8Array([1]) });
    expect(markDuringSend).toBe(true);
    // An answer of any kind clears it: only a send that never came back leaves it.
    expect(await submitInterrupted(store, 30)).toBe(false);

    await store.set(userKey(USER, 'sikolaWrites'), { noCompletion: [], calendar: {}, submitting: { cmid: 30, at: NOW - 60 } });
    expect(await submitInterrupted(store, 30)).toBe(true);
    expect(await submitInterrupted(store, 31)).toBe(false);
    expect(JSON.stringify(await store.get(userKey(USER, 'sikolaWrites')))).not.toContain('laporan');
    await clearSubmitInterrupted(store, 30);
    expect(await submitInterrupted(store, 30)).toBe(false);
  });
});
