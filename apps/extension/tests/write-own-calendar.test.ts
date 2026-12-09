import { describe, expect, it } from 'vitest';
import type { MoodleCall } from '@sulo/core/moodle/calls';
import type { MoodleWriter, WriteOutcome } from '@sulo/core/moodle/client';
import { SESSKEY_FORM_MARKER, checkWrite } from '@sulo/core/moodle/write-calls';
import { PREFS_KEY } from '@sulo/core/prefs';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY, readUser } from '@sulo/core/storage';
import type { OwnTask } from '@sulo/core/tasks/own';
import type { UnixSeconds, UserId } from '@sulo/core/types';
import { timeParts, userEventForm } from '@sulo/core/write/calendar-form';
import { ownTaskChanges, ownTaskToSikolaCalendar } from '@sulo/core/write/own-calendar';
import { fixedClock, memoryStore } from './helpers';

const NOW = 1_795_000_000;
const USER = 7 as UserId;
const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: { calendar: { enabled: true } } };
// 9 Dec 2026, 16:30 in Makassar (UTC+8) is 08:30 UTC.
const DUE = Date.UTC(2026, 11, 9, 8, 30) / 1000;
const own = (patch: Partial<OwnTask> = {}): OwnTask => ({ id: -5, title: 'Presentasi', courseId: null, dueAt: DUE as UnixSeconds, createdAt: NOW as UnixSeconds, ...patch });

/** A writer answering creates with event ids 900, 901, ... at the asked minute (or a shifted one). */
function writer(opts: { shift?: number; fail?: WriteOutcome } = {}) {
  const sent: MoodleCall[] = [];
  let next = 900;
  const w: Pick<MoodleWriter, 'callWrite'> = {
    callWrite: async (call) => {
      sent.push(call);
      if (opts.fail) return opts.fail;
      if (call.methodname === 'core_calendar_delete_calendar_events') return { kind: 'ok', data: null };
      return { kind: 'ok', data: { event: { id: next++, timestart: DUE + (opts.shift ?? 0) } } };
    },
  };
  return { w, sent };
}

function setup(opts: { pref?: boolean; config?: unknown } = {}) {
  const store = memoryStore({ [REMOTE_CONFIG_KEY]: opts.config ?? ON, [CURRENT_USER_KEY]: USER, [PREFS_KEY]: { ownToSikolaCalendar: opts.pref ?? true } });
  return { store, clock: fixedClock('2026-12-09', 10, NOW) };
}

describe('the SIKOLA calendar form', () => {
  it('writes the time as Makassar wall-clock parts, whatever the zone of the device', () => {
    expect(timeParts(DUE as UnixSeconds)).toEqual({ day: 9, month: 12, year: 2026, hour: 16, minute: 30 });
  });

  it('is a new user event only, with the marker where the sesskey goes, and passes the write check', () => {
    const form = new URLSearchParams(userEventForm(USER, 'Presentasi', DUE as UnixSeconds));
    expect(form.get('eventtype')).toBe('user');
    expect(form.get('id')).toBe('0');
    expect(form.get('userid')).toBe('7');
    expect(form.getAll('sesskey')).toEqual([SESSKEY_FORM_MARKER]);
    expect(form.get('timestart[hour]')).toBe('16');
    expect(form.has('courseid')).toBe(false);
    expect(checkWrite({ methodname: 'core_calendar_submit_create_update_form', args: { formdata: form.toString() } })).toBe('calendar');
  });
});

describe('added tasks in the SIKOLA calendar', () => {
  it('creates an event for a new task with a due time and remembers it', async () => {
    const { store, clock } = setup();
    const { w, sent } = writer();
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own())).toBe('sent');
    expect(sent.map((c) => c.methodname)).toEqual(['core_calendar_submit_create_update_form']);
    expect((await readUser(store, USER, 'sikolaWrites')).calendar).toEqual({ '-5': 900 });
  });

  it('replaces the event when the name or time changes, and leaves it for other edits', async () => {
    const { store, clock } = setup();
    const { w, sent } = writer();
    await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own());
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, own(), own({ courseId: 3 as never }))).toBe('skipped');
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, own(), own({ title: 'Presentasi akhir' }))).toBe('sent');
    expect(sent.map((c) => c.methodname)).toEqual(['core_calendar_submit_create_update_form', 'core_calendar_delete_calendar_events', 'core_calendar_submit_create_update_form']);
    expect(sent[1]?.args).toEqual({ events: [{ eventid: 900, repeat: false }] });
    expect((await readUser(store, USER, 'sikolaWrites')).calendar).toEqual({ '-5': 901 });
  });

  it('deletes only the event it made, when the task is deleted or loses its due time', async () => {
    const { store, clock } = setup();
    const { w, sent } = writer();
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own({ dueAt: null }))).toBe('skipped');
    await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own());
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, own(), null)).toBe('sent');
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, own(), null)).toBe('skipped');
    expect(sent.map((c) => c.methodname)).toEqual(['core_calendar_submit_create_update_form', 'core_calendar_delete_calendar_events']);
    expect((await readUser(store, USER, 'sikolaWrites')).calendar).toEqual({});
  });

  it('takes an event back out when SIKOLA read the time in another zone', async () => {
    const { store, clock } = setup();
    const { w, sent } = writer({ shift: 3600 });
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own())).toBe('refused');
    expect(sent.map((c) => c.methodname)).toEqual(['core_calendar_submit_create_update_form', 'core_calendar_delete_calendar_events']);
    expect((await readUser(store, USER, 'sikolaWrites')).calendar).toEqual({});
  });

  it('keeps the link and makes no new event when the delete could not be sent', async () => {
    const { store, clock } = setup();
    await ownTaskToSikolaCalendar({ writer: writer().w, store, clock }, null, own());
    const { w, sent } = writer({ fail: { kind: 'network_error' } as WriteOutcome });
    expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, own(), own({ title: 'Baru' }))).toBe('failed');
    expect(sent).toHaveLength(1);
    expect((await readUser(store, USER, 'sikolaWrites')).calendar).toEqual({ '-5': 900 });
  });

  it('sends nothing unless the user chose it and the maintainer allows it', async () => {
    for (const opts of [{ pref: false }, { config: { ...ON, write: {} } }]) {
      const { store, clock } = setup(opts);
      const { w, sent } = writer();
      expect(await ownTaskToSikolaCalendar({ writer: w, store, clock }, null, own())).toBe('skipped');
      expect(sent).toHaveLength(0);
    }
  });
});

describe('which added tasks an edit touched', () => {
  it('pairs added, edited and removed tasks, and leaves the untouched ones out', () => {
    const a = own({ id: -1 });
    const b = own({ id: -2 });
    const c = own({ id: -3 });
    const b2 = { ...b, title: 'Baru' };
    expect(ownTaskChanges([a, b], [a, b2, c])).toEqual([[b, b2], [null, c]]);
    expect(ownTaskChanges([a, b], [a])).toEqual([[b, null]]);
    expect(ownTaskChanges([a], [a])).toEqual([]);
  });
});
