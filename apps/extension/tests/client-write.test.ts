import { describe, expect, it } from 'vitest';
import { ACCOUNT_PENDING_KEY } from '@sulo/core/account/pending';
import { createMoodleClient, type MoodleClientDeps } from '@sulo/core/moodle/client';
import { SESSKEY_FORM_MARKER, checkWrite, writeAllowed, writeCalls, WRITE_FEATURES } from '@sulo/core/moodle/write-calls';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY } from '@sulo/core/storage';
import { fakeFetch, fixedClock, jsonResponse, memoryStore, type RecordedCall } from './helpers';

const BASE = 'https://sikola-v2.unhas.ac.id';
const NOW = 1_794_000_000;
const ALL_ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: Object.fromEntries(WRITE_FEATURES.map((f) => [f, { enabled: true }])) };
const methods = (c: RecordedCall) => (JSON.parse(String(c.init?.body)) as { methodname: string }[]).map((x) => x.methodname);

function setup(initial: Record<string, unknown> = {}, respond?: (call: RecordedCall) => Response, extra: Partial<MoodleClientDeps> = {}) {
  const store = memoryStore({ [REMOTE_CONFIG_KEY]: ALL_ON, [CURRENT_USER_KEY]: 7, ...initial });
  const fetch = fakeFetch(
    respond ??
      ((call) => {
        const [m] = methods(call);
        return jsonResponse([m === 'core_session_time_remaining' ? { error: false, data: { userid: 7, timeremaining: 100 } } : { error: false, data: { status: true } }]);
      }),
  );
  const deps: MoodleClientDeps = { fetch, store, clock: fixedClock('2026-12-09', 10, NOW), baseUrl: BASE, getSesskey: async () => 'SESSKEY001', ...extra };
  return { client: createMoodleClient(deps), store, fetch };
}

describe('the write allowlist (owner decision, 9 Dec 2026)', () => {
  it('accepts the four session writes with exact arguments only', () => {
    expect(checkWrite(writeCalls.markNotificationRead(12, NOW))).toBe('notificationsRead');
    expect(checkWrite(writeCalls.setCompletion(55, true))).toBe('completion');
    expect(checkWrite(writeCalls.deleteEvent(9))).toBe('calendar');
    expect(checkWrite(writeCalls.createUserEvent('id=0&eventtype=user&name=x'))).toBe('calendar');
  });

  it('refuses unknown functions, extra keys, other event types and quiz or submission functions', () => {
    expect(checkWrite({ methodname: 'mod_quiz_process_attempt', args: {} })).toBeNull();
    expect(checkWrite({ methodname: 'mod_assign_save_submission', args: {} })).toBeNull();
    expect(checkWrite({ methodname: 'core_completion_update_activity_completion_status_manually', args: { cmid: 5, completed: true, userid: 8 } })).toBeNull();
    expect(checkWrite(writeCalls.createUserEvent('id=0&eventtype=course&courseid=3&name=x'))).toBeNull();
    expect(checkWrite(writeCalls.createUserEvent('id=44&eventtype=user&name=x'))).toBeNull();
    expect(checkWrite({ methodname: 'core_calendar_delete_calendar_events', args: { events: [{ eventid: 1, repeat: true }] } })).toBeNull();
    expect(checkWrite(writeCalls.markNotificationRead(0, NOW))).toBeNull();
  });

  it('is off unless the config says true, per feature', () => {
    const base = { enabled: true };
    expect(writeAllowed(base, 'completion')).toBe(false);
    expect(writeAllowed({ ...base, write: { completion: { enabled: 'true' } } }, 'completion')).toBe(false);
    expect(writeAllowed({ ...base, write: { completion: { enabled: true } } }, 'completion')).toBe(true);
    expect(writeAllowed({ ...base, write: { completion: { enabled: true } } }, 'calendar')).toBe(false);
    expect(writeAllowed({ enabled: false, write: { completion: { enabled: true } } }, 'completion')).toBe(false);
  });
});

describe('callWrite', () => {
  it('puts the real sesskey in a calendar form in the extension, and leaves the marker for the native side of the phone', async () => {
    const formOf = (c: RecordedCall | undefined) => new URLSearchParams((JSON.parse(String(c?.init?.body)) as { args: { formdata: string } }[])[0]?.args.formdata);
    const call = writeCalls.createUserEvent(`id=0&eventtype=user&name=x&sesskey=${SESSKEY_FORM_MARKER}`);
    const ext = setup();
    await ext.client.callWrite(call, { source: 'manual', expectUser: 7 as never });
    expect(formOf(ext.fetch.calls[1]).get('sesskey')).toBe('SESSKEY001');
    const phone = setup({}, undefined, { nativeFormSesskey: true });
    await phone.client.callWrite(call, { source: 'manual', expectUser: 7 as never });
    expect(formOf(phone.fetch.calls[1]).get('sesskey')).toBe(SESSKEY_FORM_MARKER);
  });

  it('asks who is signed in first, alone, then sends the one write', async () => {
    const { client, fetch } = setup();
    expect(await client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'ok', data: { status: true } });
    expect(fetch.calls.map(methods)).toEqual([['core_session_time_remaining'], ['core_completion_update_activity_completion_status_manually']]);
  });

  it('writes nothing when SIKOLA names another account', async () => {
    const { client, fetch } = setup({}, () => jsonResponse([{ error: false, data: { userid: 99, timeremaining: 100 } }]));
    expect(await client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'account_mismatch' });
    expect(fetch.calls).toHaveLength(1);
  });

  it('sends nothing while another account waits for an answer, or for a user other than the shown one', async () => {
    const pending = setup({ [ACCOUNT_PENDING_KEY]: { userId: 99, since: NOW } });
    expect(await pending.client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'account_mismatch' });
    expect(pending.fetch.calls).toHaveLength(0);
    const other = setup();
    expect(await other.client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 8 as never })).toEqual({ kind: 'account_mismatch' });
    expect(other.fetch.calls).toHaveLength(0);
  });

  it('sends nothing when the feature switch is off, the call is not allowed, or it is not the user’s tap', async () => {
    const off = setup({ [REMOTE_CONFIG_KEY]: { ...ALL_ON, write: {} } });
    expect(await off.client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'refused', reason: 'DISABLED_REMOTELY' });
    const { client, fetch } = setup();
    expect(await client.callWrite({ methodname: 'mod_assign_save_submission', args: {} }, { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'refused', reason: 'NOT_ALLOWLISTED' });
    expect(await client.callWrite(writeCalls.setCompletion(55, true), { source: 'background' as 'manual', expectUser: 7 as never })).toEqual({ kind: 'refused', reason: 'NOT_ALLOWLISTED' });
    expect(off.fetch.calls.length + fetch.calls.length).toBe(0);
  });

  it('reports SIKOLA refusing the write by its code, and never sends it twice', async () => {
    const { client, fetch } = setup({}, (call) =>
      jsonResponse([methods(call)[0] === 'core_session_time_remaining' ? { error: false, data: { userid: 7, timeremaining: 100 } } : { error: true, exception: { errorcode: 'nopermissions', message: 'x' } }]),
    );
    expect(await client.callWrite(writeCalls.setCompletion(55, true), { source: 'manual', expectUser: 7 as never })).toEqual({ kind: 'write_error', errorcode: 'nopermissions' });
    expect(fetch.calls).toHaveLength(2);
  });
});
