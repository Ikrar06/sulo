import { describe, expect, it } from 'vitest';
import type { MoodleCall } from '@sulo/core/moodle/calls';
import type { MoodleWriter, WriteOutcome } from '@sulo/core/moodle/client';
import { PREFS_KEY } from '@sulo/core/prefs';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY, readUser, writeUser } from '@sulo/core/storage';
import type { Task, UserId } from '@sulo/core/types';
import { completionToSikola } from '@sulo/core/write/completion';
import { fixedClock, memoryStore } from './helpers';

const NOW = 1_795_000_000;
const USER = 7 as UserId;
const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: { completion: { enabled: true } } };
const task = (eventId: number, cmId: number | null, module = 'assign'): Task => ({ eventId, cmId, courseId: 3, name: 'T', module, dueAt: NOW, url: '', overdue: false, firstSeenAt: NOW, lastSeenAt: NOW, missingSince: null }) as Task;

function writer(outcome: WriteOutcome = { kind: 'ok', data: { status: true } }) {
  const sent: MoodleCall[] = [];
  const w: Pick<MoodleWriter, 'callWrite'> = { callWrite: async (call) => (sent.push(call), outcome) };
  return { w, sent };
}

async function setup(opts: { pref?: boolean; config?: unknown } = {}) {
  const store = memoryStore({ [REMOTE_CONFIG_KEY]: opts.config ?? ON, [CURRENT_USER_KEY]: USER, [PREFS_KEY]: { doneToSikola: opts.pref ?? true } });
  await writeUser(store, USER, 'tasks', [task(1, 55), task(2, null), task(-3, null, 'own')]);
  return { store, clock: fixedClock('2026-12-09', 10, NOW) };
}

describe('ticking SIKOLA completion when a done mark settles', () => {
  it('ticks and unticks the activity of a SIKOLA task', async () => {
    const { store, clock } = await setup();
    const { w, sent } = writer();
    expect(await completionToSikola({ writer: w, store, clock }, 1, true)).toBe('sent');
    expect(await completionToSikola({ writer: w, store, clock }, 1, false)).toBe('sent');
    expect(sent.map((c) => c.args)).toEqual([{ cmid: 55, completed: true }, { cmid: 55, completed: false }]);
  });

  it('remembers an activity SIKOLA refuses (automatic or no completion) and never tries it again', async () => {
    const { store, clock } = await setup();
    const { w, sent } = writer({ kind: 'write_error', errorcode: 'cannotmanualctrack' });
    expect(await completionToSikola({ writer: w, store, clock }, 1, true)).toBe('refused');
    expect(await completionToSikola({ writer: w, store, clock }, 1, false)).toBe('skipped');
    expect(sent).toHaveLength(1);
    expect((await readUser(store, USER, 'sikolaWrites')).noCompletion).toEqual([55]);
  });

  it('sends nothing unless the user chose it and the maintainer allows it, or for an added task or one without an activity', async () => {
    for (const [opts, eventId] of [[{ pref: false }, 1], [{ config: { ...ON, write: {} } }, 1], [{}, 2], [{}, -3], [{}, 404]] as const) {
      const { store, clock } = await setup(opts);
      const { w, sent } = writer();
      expect(await completionToSikola({ writer: w, store, clock }, eventId, true)).toBe('skipped');
      expect(sent).toHaveLength(0);
    }
  });
});
