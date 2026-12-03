import { describe, expect, it } from 'vitest';
import { readShownLog, recordShown, SHOWN_LOG_KEY, SHOWN_LOG_MAX, shownEntry } from '@sulo/core/reminders/shown-log';
import type { Notice } from '@sulo/core/reminders/plan';
import type { Task } from '@sulo/core/types';
import { memoryStore } from './helpers';

const task = { eventId: 7, name: 'Laporan rahasia', dueAt: 1_796_180_000 } as Task;

describe('the log of shown notifications', () => {
  it('keeps the kind and a reminder\'s stage, and nothing that names the task', () => {
    const stage = shownEntry({ kind: 'task', key: 't:7:180:1796180000', task, snoozed: false }, 100);
    expect(stage).toEqual({ at: 100, kind: 'task', stage: '180' });
    expect(shownEntry({ kind: 'task', key: 't:7:snooze:1796170000', task, snoozed: true }, 100)).toEqual({ at: 100, kind: 'task', stage: 'snooze' });
    expect(shownEntry({ kind: 'summary', key: 'sum:100', count: 3, nearest: task } as Notice, 100)).toEqual({ at: 100, kind: 'summary' });
    expect(JSON.stringify(stage)).not.toContain('Laporan');
  });

  it('newest first, 20 at most', async () => {
    const store = memoryStore();
    for (let i = 0; i < 25; i += 1) await recordShown(store, [{ at: i, kind: 'changes' }]);
    const log = await readShownLog(store);
    expect(log).toHaveLength(SHOWN_LOG_MAX);
    expect(log[0]!.at).toBe(24);
  });

  it('an unreadable log counts as empty', async () => {
    expect(await readShownLog(memoryStore({ [SHOWN_LOG_KEY]: 'x' }))).toEqual([]);
    expect(await readShownLog(memoryStore({ [SHOWN_LOG_KEY]: [{ at: 1, kind: 'other' }, null] }))).toEqual([]);
  });
});
