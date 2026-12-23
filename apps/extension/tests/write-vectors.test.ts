// The shared write vectors (packages/core/src/moodle/write-vectors.json): what
// the phone's native gate lets through. Kotlin (SikolaRequestWriteTest) and
// Swift (SuloTests) run the same file. Regenerate with UPDATE_WRITE_VECTORS=1.

import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { writeOfBody } from '@sulo/core/moodle/write-calls';

const FILE = new URL('../../../packages/core/src/moodle/write-vectors.json', import.meta.url);
const M = 'SESSKEYNATIVE';
const one = (methodname: string, args: unknown, extra: Record<string, unknown> = {}) => JSON.stringify([{ index: 0, methodname, args, ...extra }]);
const form = (fields: string) => `id=0&userid=7&modulename=&instance=0&visible=1&sesskey=${M}&_qf__core_calendar_local_event_forms_create=1&${fields}`;

const cases: { name: string; body: string }[] = [
  { name: 'notification read', body: one('core_message_mark_notification_read', { notificationid: 31, timeread: 1795000000 }) },
  { name: 'completion on', body: one('core_completion_update_activity_completion_status_manually', { cmid: 55, completed: true }) },
  { name: 'completion off', body: one('core_completion_update_activity_completion_status_manually', { cmid: 55, completed: false }) },
  { name: 'calendar user event', body: one('core_calendar_submit_create_update_form', { formdata: form('eventtype=user&name=Laporan') }) },
  { name: 'calendar delete', body: one('core_calendar_delete_calendar_events', { events: [{ eventid: 9, repeat: false }] }) },
  // Refused.
  { name: 'a read function is not a write', body: one('core_session_time_remaining', {}) },
  { name: 'two calls', body: JSON.stringify([{ index: 0, methodname: 'core_message_mark_notification_read', args: { notificationid: 1, timeread: 0 } }, { index: 1, methodname: 'core_message_mark_notification_read', args: { notificationid: 2, timeread: 0 } }]) },
  { name: 'empty batch', body: '[]' },
  { name: 'not json', body: 'nope' },
  { name: 'an extra key on the call', body: one('core_message_mark_notification_read', { notificationid: 31, timeread: 0 }, { extra: 1 }) },
  { name: 'index not 0', body: JSON.stringify([{ index: 1, methodname: 'core_message_mark_notification_read', args: { notificationid: 31, timeread: 0 } }]) },
  { name: 'an extra argument', body: one('core_completion_update_activity_completion_status_manually', { cmid: 55, completed: true, userid: 8 }) },
  { name: 'completed as a number', body: one('core_completion_update_activity_completion_status_manually', { cmid: 55, completed: 1 }) },
  { name: 'cmid zero', body: one('core_completion_update_activity_completion_status_manually', { cmid: 0, completed: true }) },
  { name: 'cmid as text', body: one('core_completion_update_activity_completion_status_manually', { cmid: '55', completed: true }) },
  { name: 'negative timeread', body: one('core_message_mark_notification_read', { notificationid: 31, timeread: -1 }) },
  { name: 'a course event', body: one('core_calendar_submit_create_update_form', { formdata: form('eventtype=course&courseid=3&name=x').replace('eventtype=user', '') }) },
  { name: 'a user event with a course id', body: one('core_calendar_submit_create_update_form', { formdata: form('eventtype=user&courseid=3&name=x') }) },
  { name: 'an existing event (update)', body: one('core_calendar_submit_create_update_form', { formdata: form('eventtype=user&name=x').replace('id=0', 'id=44') }) },
  { name: 'a real sesskey in the form', body: one('core_calendar_submit_create_update_form', { formdata: form('eventtype=user&name=x').replace(`sesskey=${M}`, 'sesskey=SESSKEY1234') }) },
  { name: 'two sesskeys in the form', body: one('core_calendar_submit_create_update_form', { formdata: `${form('eventtype=user&name=x')}&sesskey=${M}` }) },
  { name: 'no event type', body: one('core_calendar_submit_create_update_form', { formdata: form('name=x') }) },
  { name: 'delete a series', body: one('core_calendar_delete_calendar_events', { events: [{ eventid: 9, repeat: true }] }) },
  { name: 'delete two', body: one('core_calendar_delete_calendar_events', { events: [{ eventid: 9, repeat: false }, { eventid: 10, repeat: false }] }) },
  { name: 'save a submission', body: one('mod_assign_save_submission', { assignmentid: 1, plugindata: {} }) },
  { name: 'a quiz attempt', body: one('mod_quiz_process_attempt', { attemptid: 1 }) },
  { name: 'mark all notifications', body: one('core_message_mark_all_notifications_as_read', { useridto: 7 }) },
];

const compute = () => ({ marker: M, cases: cases.map((c) => ({ ...c, allowed: writeOfBody(c.body, M) })) });

describe('write vectors', () => {
  const fresh = compute();
  if (process.env.UPDATE_WRITE_VECTORS === '1') writeFileSync(FILE, `${JSON.stringify(fresh, null, 1)}\n`);
  it('the reference still gives the stored vectors (Kotlin and Swift read the same file)', () => {
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(fresh);
  });
  it('lets exactly the five allowed bodies through', () => {
    expect(fresh.cases.filter((c) => c.allowed !== null).map((c) => c.name)).toEqual(['notification read', 'completion on', 'completion off', 'calendar user event', 'calendar delete']);
  });
});
