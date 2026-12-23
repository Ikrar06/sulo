import { describe, expect, it } from 'vitest';
import type { MoodleCall } from '@sulo/core/moodle/calls';
import type { MoodleWriter, WriteOptions, WriteOutcome } from '@sulo/core/moodle/client';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY, readUser, writeUser } from '@sulo/core/storage';
import type { ChangeLogEntry, UserId } from '@sulo/core/types';
import { markNotificationReadOnSikola } from '@sulo/core/write/notification-read';
import { fixedClock, memoryStore } from './helpers';

const NOW = 1_795_000_000;
const USER = 7 as UserId;
const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: { notificationsRead: { enabled: true } } };

const note = (id: string, notificationId: number, read: boolean): ChangeLogEntry =>
  ({
    id,
    at: NOW,
    notify: true,
    seen: false,
    opens: 0,
    change: { kind: 'forum', courseId: null, notification: { id: notificationId, subject: 's', component: 'mod_forum', eventtype: 'posts', timecreated: NOW, read, contexturl: null } },
  }) as ChangeLogEntry;

function fakeWriter(outcome: WriteOutcome = { kind: 'ok', data: { notificationid: 1 } }) {
  const sent: { call: MoodleCall; options: WriteOptions }[] = [];
  const writer: Pick<MoodleWriter, 'callWrite'> = {
    callWrite: async (call, options) => {
      sent.push({ call, options });
      return outcome;
    },
  };
  return { writer, sent };
}

async function setup(config: unknown = ON) {
  const store = memoryStore({ [REMOTE_CONFIG_KEY]: config, [CURRENT_USER_KEY]: USER });
  await writeUser(store, USER, 'changes', [note('note:31', 31, false), note('note:32', 32, true), { ...note('task:1:added', 0, false), change: { kind: 'task_added' } } as unknown as ChangeLogEntry]);
  return { store, clock: fixedClock('2026-12-09', 10, NOW) };
}

describe('marking a SIKOLA notification read when its news is opened', () => {
  it('sends one write for an unread notification, as the current user, and remembers it', async () => {
    const { store, clock } = await setup();
    const { writer, sent } = fakeWriter();
    expect(await markNotificationReadOnSikola({ writer, store, clock }, 'note:31')).toBe('sent');
    expect(sent).toEqual([{ call: { methodname: 'core_message_mark_notification_read', args: { notificationid: 31, timeread: NOW } }, options: { source: 'manual', expectUser: USER } }]);
    expect(await markNotificationReadOnSikola({ writer, store, clock }, 'note:31')).toBe('skipped');
    expect(sent).toHaveLength(1);
  });

  it('never retries by itself after a failure', async () => {
    const { store, clock } = await setup();
    const { writer, sent } = fakeWriter({ kind: 'network_error' });
    expect(await markNotificationReadOnSikola({ writer, store, clock }, 'note:31')).toBe('failed');
    expect(await markNotificationReadOnSikola({ writer, store, clock }, 'note:31')).toBe('skipped');
    expect(sent).toHaveLength(1);
    const entry = (await readUser(store, USER, 'changes')).find((e) => e.id === 'note:31')!;
    expect(entry.change.kind === 'forum' && entry.change.notification.read).toBe(true);
  });

  it('sends nothing for a read notification, a task, an unknown id, or while the feature is off', async () => {
    for (const id of ['note:32', 'task:1:added', 'note:999']) {
      const { store, clock } = await setup();
      const { writer, sent } = fakeWriter();
      expect(await markNotificationReadOnSikola({ writer, store, clock }, id)).toBe('skipped');
      expect(sent).toHaveLength(0);
    }
    const { store, clock } = await setup({ ...ON, write: {} });
    const { writer, sent } = fakeWriter();
    expect(await markNotificationReadOnSikola({ writer, store, clock }, 'note:31')).toBe('skipped');
    expect(sent).toHaveLength(0);
  });
});
