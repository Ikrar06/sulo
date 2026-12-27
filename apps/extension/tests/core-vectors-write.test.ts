// Golden vectors for the Kotlin core (native/core), module 3: what Sulo may
// write to SIKOLA. The rules one by one, then whole actions (a tick, an opened
// notification, an own task in the calendar, a file handed in) through the
// real client, with every request, the stored data and the result written down.
// No network: every answer is written here. All data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/write.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ACCOUNT_PENDING_KEY } from '@sulo/core/account/pending';
import { localDateKey } from '@sulo/core/format/time';
import type { MoodleCall } from '@sulo/core/moodle/calls';
import { createMoodleClient } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { checkWrite, SESSKEY_FORM_MARKER, WRITE_FEATURES, writeAllowed, writeCalls } from '@sulo/core/moodle/write-calls';
import { createScheduler } from '@sulo/core/net/scheduler';
import { PREFS_KEY } from '@sulo/core/prefs';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY } from '@sulo/core/storage';
import { gradedCmIds } from '@sulo/core/tasks/grade-view';
import type { OwnTask } from '@sulo/core/tasks/own';
import type { Clock, UserId } from '@sulo/core/types';
import { userEventForm } from '@sulo/core/write/calendar-form';
import { completionToSikola } from '@sulo/core/write/completion';
import { markNotificationReadOnSikola } from '@sulo/core/write/notification-read';
import { ownTaskToSikolaCalendar } from '@sulo/core/write/own-calendar';
import { checkFile, checkSubmitStep, parseSubmissionForm, readUploadAnswer, saveBody, SUBMIT_MAX_BYTES, uploadFields, type SubmissionForm, type SubmitStep } from '@sulo/core/write/submission-form';
import { prepareForCurrent, submitBytesForCurrent } from '@sulo/core/write/submit-current';
import { memoryStore } from './helpers';
import { CMID, formPage } from './submit-fixture';

const FILE = new URL('../../../native/core/vektor/write.json', import.meta.url);
const ZONE = 'Asia/Makassar';
const NOW = Date.UTC(2026, 10, 13, 2, 0) / 1000; // Fri 13 Nov 2026, 10.00 in Makassar
const USER = 7 as UserId;
const DUE = NOW + 86_400 + 30;

const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

// ---------- Rules ----------

const on = (...features: readonly string[]) => ({ enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: Object.fromEntries(features.map((f) => [f, { enabled: true }])) });
const ALL = on(...WRITE_FEATURES);

function switches() {
  const configs: unknown[] = [
    ALL, { ...ALL, enabled: false }, { enabled: true }, { enabled: true, write: null }, { enabled: true, write: [] }, { enabled: true, write: 'x' }, { enabled: true, write: {} },
    ...['true', 1, null, false, {}, [true]].map((enabled) => ({ enabled: true, write: { completion: { enabled } } })),
    { enabled: true, write: { completion: true, calendar: [], submit: { enabled: true } } }, on('completion'), on('attendance', 'submit'),
  ];
  return each(configs, (config) => WRITE_FEATURES.filter((f) => writeAllowed(config as never, f)));
}

function callsChecked() {
  const f = 'id=0&eventtype=user&name=x';
  const forms = [
    f, 'eventtype=user', 'id=0', '', 'id=00&eventtype=user', 'id=0&eventtype=User', 'id=0&eventtype=user&eventtype=course', 'id=0&eventtype=course&eventtype=user', 'id=0&id=5&eventtype=user', 'id=5&id=0&eventtype=user',
    `${f}&courseid=`, `${f}&groupid=3`, `${f}&categoryid=3`, `${f}&course%69d=3`, `${f}&CourseId=3`, 'i%64=0&eventtype=us%65r', `${f}&repeat=1`, `${f}${'y'.repeat(4000 - f.length)}`, `${f}${'y'.repeat(4001 - f.length)}`,
  ];
  const list: MoodleCall[] = [
    writeCalls.markNotificationRead(31, NOW), writeCalls.setCompletion(55, true), writeCalls.setCompletion(55, false), writeCalls.deleteEvent(9), ...forms.map((x) => writeCalls.createUserEvent(x)),
    ...[0, -1, 1.5, '31', null, true, 9007199254740991, 9007199254740992].map((notificationid) => ({ methodname: 'core_message_mark_notification_read', args: { notificationid, timeread: 0 } })),
    ...[0, -1, 0.5, '1', null].map((timeread) => ({ methodname: 'core_message_mark_notification_read', args: { notificationid: 31, timeread } })),
    { methodname: 'core_message_mark_notification_read', args: { notificationid: 31 } },
    { methodname: 'core_message_mark_notification_read', args: { notificationid: 31, timeread: 0, useridto: 8 } },
    ...[1, 0, 'true', null].map((completed) => ({ methodname: 'core_completion_update_activity_completion_status_manually', args: { cmid: 5, completed } })),
    { methodname: 'core_completion_update_activity_completion_status_manually', args: { cmid: 5, completed: true, userid: 8 } },
    { methodname: 'core_calendar_submit_create_update_form', args: { formdata: 5 } },
    { methodname: 'core_calendar_submit_create_update_form', args: { formdata: f, x: 1 } },
    ...[[], [{ eventid: 1, repeat: true }], [{ eventid: 1 }], [{ eventid: 0, repeat: false }], [{ eventid: 1, repeat: false, x: 1 }], [{ eventid: 1, repeat: false }, { eventid: 2, repeat: false }], null, {}].map((events) => ({ methodname: 'core_calendar_delete_calendar_events', args: { events } })),
    ...['core_session_touch', 'core_session_time_remaining', 'mod_assign_save_submission', 'mod_assign_submit_for_grading', 'mod_quiz_process_attempt', 'mod_quiz_start_attempt', 'core_message_mark_all_notifications_as_read', 'toString', '__proto__', ''].map((methodname) => ({ methodname, args: {} })),
  ];
  return each(list, checkWrite);
}

function eventForms() {
  const names = ['Presentasi', 'Laporan 50% + revisi & catatan', 'Tugas "akhir"; é 你好 🙂', '', "~!*()'-._", 'a'.repeat(300)];
  const times = [DUE, 0, Date.UTC(2026, 11, 31, 15, 59) / 1000, Date.UTC(2026, 11, 31, 16, 0) / 1000, Date.UTC(2028, 1, 28, 16, 0) / 1000, NOW + 59];
  return each([...names.map((name) => ({ name, at: DUE })), ...times.map((at) => ({ name: 'x', at }))], (i) => userEventForm(USER, i.name, i.at));
}

function forms() {
  const p = formPage();
  const cut = (from: string, to: string) => p.replace(from, to);
  const pages = [
    p, formPage({ files: 0 }), formPage({ files: 12 }), formPage({ cmid: 1 }), '', '<html><div class="alert">closed</div></html>',
    formPage({ extra: '<textarea name="onlinetext_editor[text]"></textarea>' }), formPage({ extra: '<input type="checkbox" name="submissionstatement" value="1" />' }), formPage({ extra: '<select name="x"><option></select>' }),
    formPage({ extra: '<input type="hidden" value="no name" /><input name="" />' }), formPage({ extra: '<button name="other">x</button>' }), formPage({ extra: '<INPUT NAME="x">' }),
    cut('class="mform"', 'class="mform full"'), cut('class="mform"', 'class="xmform"'), cut('class="mform"', "class='mform'"), cut('<form ', '<FORM '), cut('</form>', ''), `<form class="search"><input name="q"></form>${p}`, `<form class="mform"><input name="q"></form>${p}`,
    cut('value="savesubmission"', 'value="editsubmission"'), cut('name="action" ', ''), cut('value="1790000000"', 'value="0"'), cut('value="1790000000"', 'value=""'), cut('value="1790000000"', 'value="-5"'), cut('value="1790000000"', 'value="soon"'), cut('name="lastmodified"', 'title="x"'),
    cut('name="_qf__mod_assign_submission_form"', 'name="_qf__other"'), cut('value="555001"', 'value="555002"'), cut('value="555001"', 'value="0"'), cut('value="555001"', 'value="1234567890123"'),
    cut('M.form_filemanager.init', 'M.other.init'), cut('"itemid":555001', '"itemid":"555001"'), cut('"maxfiles":"10"', '"maxfiles":-1'), cut('"maxfiles":"10"', '"maxfiles":1'), cut('"maxfiles":"10",', ''),
    cut('"maxbytes":104857600', '"maxbytes":"1048576"'), cut('"maxbytes":104857600', '"maxbytes":-1'), cut('"maxbytes":104857600', '"maxbytes":0'), cut('"maxbytes":104857600,', ''),
    cut('[".pdf",".docx"]', '[]'), cut('[".pdf",".docx"]', '[".PDF","image/png",".tar.gz",".x"]'), cut('"accepted_types":[".pdf",".docx"],', ''), cut('"accepted_types":[".pdf",".docx"]', '"accepted_types":"*"'),
    cut('"type":"upload"', '"type":"url"'), cut('"5":{"id":"5"', '"5":{"id":5'), cut('"context":{"id":3001', '"ctx_id":3002,"context":{"idx":3001'), cut('"context":{"id":3001', '"context":{"idx":3001'), cut('5f2a9c0d1e3b4', 'XYZ'), cut('5f2a9c0d1e3b4', '5f2a9'), cut('"filecount":1,', ''),
    cut('M.form_filemanager.init(Y, {', `M.form_filemanager.init(Y, {"pad":"${'z'.repeat(20_000)}",`),
  ];
  return each(pages, (html) => {
    const read = parseSubmissionForm(html, CMID);
    // No limit is the largest number of each language; written as -1 so both can say it.
    return read.kind === 'form' && read.form.maxFiles === Number.MAX_SAFE_INTEGER ? { ...read, form: { ...read.form, maxFiles: -1 } } : read;
  });
}

const FORM = (parseSubmissionForm(formPage(), CMID) as { form: SubmissionForm }).form;

function files() {
  const some = [{}, { fileCount: 9 }, { fileCount: 10 }, { maxFiles: 0 }, { maxBytes: 1000 }, { maxBytes: null }, { accepted: [] }].map((patch) => ({ ...FORM, ...patch }));
  const picked = [['laporan.pdf', 1000], ['laporan.PDF', 1001], ['laporan.exe', 1], ['laporan', 1], ['laporan.pdf.zip', 1], ['laporan.', 1], ['.pdf', 1], ['laporan.pdf ', 1], ['a.docx', 104857600], ['a.docx', 104857601], ['a.pdf', 0], ['a.pdf', -1], ['a.abcdefghijk', 1], ['a.pdf\n', 1], ['a.pdé', 1]] as const;
  return each(some.flatMap((form) => picked.map(([name, size]) => ({ form, name, size }))), (i) => checkFile(i.form, i));
}

function steps() {
  const fields = uploadFields(FORM, 'Laporan 2.pdf');
  const at = (key: string, value: string) => fields.map(([k, v]) => [k, k === key ? value : v] as [string, string]);
  const upload = (f: [string, string][], name = 'Laporan 2.pdf', size = 10): unknown => ({ kind: 'upload', fields: f, name, size });
  const names = ['a', 'é你 🙂.pdf', 'x'.repeat(200), 'x'.repeat(201), '', 'a/b', 'a\\b', 'a:b', 'a*', 'a?', 'a"', 'a<', 'a>', 'a|', 'a\u0000', 'a\u001f', 'a\n', 'a\u007f', '..', ' '];
  const body = saveBody(FORM, 'Simpan');
  const save = (b: string, cmid: number = CMID) => ({ kind: 'save', cmid, body: b });
  const list = [
    ...[1, CMID, 0, -1].map((cmid) => ({ kind: 'form', cmid })),
    ...names.map((n) => upload(uploadFields(FORM, n), n)), upload(fields, 'Laporan 2.pdf', 0), upload(fields, 'Laporan 2.pdf', SUBMIT_MAX_BYTES), upload(fields, 'Laporan 2.pdf', SUBMIT_MAX_BYTES + 1),
    ...[['itemid', '+1'], ['itemid', '1234567890123'], ['itemid', ' 1'], ['itemid', '1\n'], ['itemid', '٣'], ['repo_id', ''], ['ctx_id', '1.5'], ['client_id', 'anything'], ['maxbytes', 'x'], ['license', 'cc'], ['sesskey', ''], ['sesskey', `${SESSKEY_FORM_MARKER} `], ['savepath', '/a']].map(([k, v]) => upload(at(k!, v!))),
    upload([...fields.slice(0, 13), fields[12]!]), upload([]),
    save(body), save(body, 1), save(''), save(`${body}&`), save(`&${body}`), save(body.replace('id=4242', 'id=04242'), CMID), save(body.replace('id=4242', 'i%64=4242')), save(body.replace('savesubmission', 'submit')), save(body.replace('form=1', 'form=0')), save(body.replace('=555001', '=')), save(body.replace('submitbutton', 'cancel')), save(body.replace('lastmodified=1790000000', 'lastmodified=x')),
  ];
  return each(list, (s) => {
    const x = s as { kind: string; cmid: number; body: string; fields: [string, string][]; name: string; size: number };
    const step = x.kind === 'upload' ? { kind: 'upload', fields: x.fields, file: { name: x.name, type: '', bytes: { byteLength: x.size } } } : x;
    return checkSubmitStep(step as unknown as SubmitStep);
  });
}

const uploadAnswers = () =>
  each([null, 5, 'x', [], {}, { event: 'fileexists' }, { event: 'fileexists', error: 'x' }, { event: 'other', file: 'a', id: 1 }, { error: 'Too big', errorcode: 'maxbytes' }, { error: 'Too big' }, { error: 'x', errorcode: 5 }, { error: '' }, { error: null, file: 'a', id: 1 }, { file: 'a', id: 1 }, { file: 'a', id: '1' }, { file: 'a', id: null }, { file: 'a' }, { file: 5, id: 1 }, { id: 1 }], readUploadAnswer);

function graded() {
  const note = (contexturl: string | null, kind = 'grade_feedback') => ({ id: 'x', at: NOW, notify: false, seen: false, opens: 0, change: { kind, courseId: null, notification: { id: 1, subject: 's', component: 'mod_assign', eventtype: 'assign_notification', timecreated: NOW, read: false, contexturl } } });
  const a = 'https://sikola-v2.unhas.ac.id/mod/assign/view.php';
  const grade = (kind: string) => ({ fetchedAt: NOW, requestAt: NOW, grade: kind === 'graded' ? { kind, text: '90', got: 90, max: null, letter: null } : { kind } });
  const inputs = [
    { changes: [], answers: {} },
    { changes: [note(`${a}?id=5`), note(`${a}?id=6`, 'forum'), note(null), note(`${a}?id=x`), note(`${a}?id=12345678901`), note(`${a}?userid=1&id=8`), note('https://sikola-v2.unhas.ac.id/mod/quiz/view.php?id=9'), note('nope')], answers: {} },
    { changes: [], answers: { 3: grade('graded'), 4: grade('not_graded'), 5: grade('not_shown'), 6: { fetchedAt: null, requestAt: NOW, grade: null } } },
  ];
  return each(inputs, (i) => [...gradedCmIds(i.changes as never, i.answers as never)].sort((x, y) => x - y));
}

// ---------- Whole actions ----------

type Answer = { status: number; type: string | null; body: string } | { fail: 'network' | 'timeout' };
const JSON_TYPE = 'application/json; charset=utf-8';
const json = (body: unknown): Answer => ({ status: 200, type: JSON_TYPE, body: JSON.stringify(body) });
const html = (body: string): Answer => ({ status: 200, type: 'text/html; charset=utf-8', body });
const status = (code: number): Answer => ({ status: code, type: 'text/html', body: 'x' });
const ok = (data: unknown) => json([{ error: false, data }]);
const err = (errorcode: string) => json([{ error: true, exception: { errorcode, message: 'x' } }]);
const me = ok({ userid: 7, timeremaining: 100 });

function respond(a: Answer): Response {
  if ('fail' in a) throw a.fail === 'timeout' ? new DOMException('timed out', 'TimeoutError') : new TypeError('Failed to fetch');
  const bare = a.status >= 300 && a.status < 400;
  return new Response(bare ? null : a.body, { status: a.status, headers: a.type === null ? {} : { 'content-type': a.type } });
}

const task = (eventId: number, cmId: number | null, module = 'assign', dueAt: number | null = DUE) => ({ eventId, cmId, courseId: 3, name: 'Laporan', module, dueAt, url: '', overdue: false, firstSeenAt: NOW, lastSeenAt: NOW, missingSince: null });
const news = (id: number, kind: string, read: boolean) => ({ id: `note:${id}`, at: NOW, notify: true, seen: false, opens: 2, change: { kind, courseId: 3, notification: { id, subject: 's', component: 'mod_forum', eventtype: 'posts', timecreated: NOW, read, contexturl: `https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=${CMID}` } } });
const other = [
  { kind: 'renamed', courseId: 3, cmId: 8, module: 'page', from: 'Bab 1', to: 'Bab 2', url: null, since: NOW - 5 },
  { kind: 'due_changed', courseId: 3, eventId: 4, cmId: null, name: 'Laporan', from: null, to: DUE, url: 'u' },
  { kind: 'neosia_grade', courseId: null, key: 'k-20261', name: 'Kalkulus' },
].map((change, i) => ({ id: `other:${i}`, at: NOW, notify: false, seen: true, opens: 0, change }));

const BASE: Record<string, unknown> = {
  [REMOTE_CONFIG_KEY]: ALL,
  [CURRENT_USER_KEY]: USER,
  [PREFS_KEY]: { doneToSikola: true, ownToSikolaCalendar: true },
  'u:7:tasks': [task(1, 55), task(2, null), task(3, 60, 'own'), task(4, CMID), task(5, 61, 'quiz')],
  'u:7:changes': [news(31, 'forum', false), news(32, 'grade_feedback', true), news(33, 'other_notification', false), ...other],
};

type Action =
  | { do: 'completion'; eventId: number; done: boolean }
  | { do: 'news'; id: string }
  | { do: 'calendar'; before: OwnTask | null; after: OwnTask | null }
  | { do: 'prepare'; cmid: number }
  | { do: 'handIn'; cmid: number; name: string; type: string; size: number };

/** One client over a store that the actions change, one after another. */
function world(store: Record<string, unknown>, sesskey: string | null, confirm: boolean) {
  const kept = memoryStore(store);
  let answers: Answer[] = [];
  let sent: unknown[] = [];
  let now = NOW;
  const clock: Clock = { now: () => now, localDate: () => localDateKey(now, ZONE), localHour: () => 10 };
  const fetch = async (url: string, init?: RequestInit) => {
    const body = init?.body;
    const file = body instanceof FormData ? (body.get('repo_upload_file') as File) : null;
    const upload = body instanceof FormData ? { first: [...body.keys()][0], name: file!.name, type: file!.type, size: file!.size, fields: [...body.entries()].filter(([, v]) => typeof v === 'string') } : null;
    sent.push({ url, method: init?.method ?? 'GET', type: new Headers(init?.headers).get('content-type'), body: typeof body === 'string' ? body : null, upload });
    const answer = answers.shift();
    if (!answer) throw new Error('the scenario has no answer left');
    return respond(answer);
  };
  const scheduler = createScheduler({ fetch, store: kept, clock, random: () => 1 });
  const writer = createMoodleClient({ fetch, store: kept, clock, scheduler, baseUrl: 'https://sikola-v2.unhas.ac.id', getSesskey: async () => sesskey, ...(confirm ? { confirmLogin: { wait: async () => undefined } } : {}) });
  const deps = { writer, store: kept, clock };
  const run = async (a: Action): Promise<unknown> => {
    if (a.do === 'completion') return completionToSikola(deps, a.eventId, a.done);
    if (a.do === 'news') return markNotificationReadOnSikola(deps, a.id);
    if (a.do === 'calendar') return ownTaskToSikolaCalendar(deps, a.before, a.after);
    if (a.do === 'prepare') return prepareForCurrent(deps, a.cmid);
    return submitBytesForCurrent(deps, a.cmid, { name: a.name, type: a.type, bytes: new Uint8Array(a.size) });
  };
  return {
    kept,
    async act(action: Action, given: Answer[]) {
      answers = [...given];
      sent = [];
      const result = await run(action);
      // A quarter of an hour between two taps, or the loop guard steps in.
      now += 900;
      return { result, sent, unused: answers.length };
    },
  };
}

interface Story {
  name: string;
  patch?: Record<string, unknown>;
  sesskey?: string | null;
  confirm?: boolean;
  steps: { action: Action; answers: Answer[] }[];
}

const own = (patch: Partial<OwnTask> = {}): OwnTask => ({ id: -5, title: 'Presentasi & laporan', courseId: null, dueAt: DUE, createdAt: NOW, ...patch }) as OwnTask;
const tick: Extract<Action, { do: 'completion' }> = { do: 'completion', eventId: 1, done: true };
const handIn: Extract<Action, { do: 'handIn' }> = { do: 'handIn', cmid: CMID, name: 'laporan.pdf', type: 'application/pdf', size: 4 };
const stored = json({ url: 'x', id: 555001, file: 'laporan.pdf' });
const MINUTE = Math.floor(DUE / 60) * 60;

function stories(): Story[] {
  const login = err('servicerequireslogin');
  // What can go wrong at one request, the same for every one of them.
  const bad: [string, Answer][] = [
    ['network', { fail: 'network' }], ['timeout', { fail: 'timeout' }], ['500', status(500)], ['403', status(403)], ['429', status(429)], ['redirect', status(303)], ['html', html('<html>x</html>')], ['json object', json({ error: 'x', errorcode: 'servicerequireslogin' })],
    ['bad sesskey', json({ error: 'x', errorcode: 'invalidsesskey' })], ['refused', err('nopermissions')], ['login', login], ['not json', { status: 200, type: JSON_TYPE, body: '<' }], ['empty list', json([])],
  ];
  const first = (action: Action, name: string): Story[] => [
    ...bad.map(([why, a]) => ({ name: `${name}: who, ${why}`, steps: [{ action, answers: [a] }] })),
    { name: `${name}: another account`, steps: [{ action, answers: [ok({ userid: 99, timeremaining: 1 })] }] },
    { name: `${name}: no account named`, steps: [{ action, answers: [ok({ timeremaining: 1 })] }] },
    { name: `${name}: no sesskey`, sesskey: null, steps: [{ action, answers: [] }] },
    { name: `${name}: account pending`, patch: { [ACCOUNT_PENDING_KEY]: { userId: 99, detectedAt: NOW, lastCheckAt: NOW, deferredAt: null } }, steps: [{ action, answers: [] }] },
    { name: `${name}: signed out`, patch: { [SESSION_KEY]: { state: 'EXPIRED', userId: 7, checkedAt: NOW } }, steps: [{ action, answers: [] }] },
    { name: `${name}: switches off`, patch: { [REMOTE_CONFIG_KEY]: { ...ALL, write: {} } }, steps: [{ action, answers: [] }] },
    { name: `${name}: Sulo off`, patch: { [REMOTE_CONFIG_KEY]: { ...ALL, enabled: false } }, steps: [{ action, answers: [] }] },
    { name: `${name}: no account`, patch: { [CURRENT_USER_KEY]: undefined }, steps: [{ action, answers: [] }] },
    { name: `${name}: login twice`, confirm: true, steps: [{ action, answers: [login, login] }] },
    { name: `${name}: login once`, confirm: true, steps: [{ action, answers: [login, me] }] },
  ];
  const second = (action: Action, name: string, before: Answer[]): Story[] => [
    ...bad.map(([why, a]) => ({ name: `${name}, ${why}`, steps: [{ action, answers: [...before, a] }] })),
    { name: `${name}, login page twice`, confirm: true, steps: [{ action, answers: [...before, status(303), login] }] },
    { name: `${name}, login page once`, confirm: true, steps: [{ action, answers: [...before, status(303), me] }] },
  ];
  const create: Action = { do: 'calendar', before: null, after: own() };
  const made = (id: number, at = MINUTE) => ok({ event: { id, timestart: at } });
  const linked = { 'u:7:sikolaWrites': { noCompletion: [], calendar: { '-5': 900 } } };
  const change = (before: OwnTask | null, after: OwnTask | null): Action => ({ do: 'calendar', before, after });
  const opened = [me, html(formPage())];
  const page = (extra: Parameters<typeof formPage>[0]) => [me, html(formPage(extra))];
  const sentAll = [...opened, me, stored, me, status(303)];
  return [
    { name: 'tick, untick', steps: [{ action: tick, answers: [me, ok({ status: true })] }, { action: { ...tick, done: false }, answers: [me, ok({ status: true })] }] },
    { name: 'a refused activity is never tried again', steps: [{ action: tick, answers: [me, err('cannotmanualctrack')] }, { action: tick, answers: [] }, { action: { do: 'completion', eventId: 5, done: true }, answers: [me, err('cannotmanualctrack')] }] },
    ...[2, 3, 404].map((eventId) => ({ name: `tick: task ${eventId}`, steps: [{ action: { do: 'completion', eventId, done: true } as Action, answers: [] }] })),
    { name: 'not chosen', patch: { [PREFS_KEY]: {} }, steps: [{ action: tick, answers: [] }, { action: create, answers: [] }] },
    { name: 'odd preferences', patch: { [PREFS_KEY]: { doneToSikola: 'true', ownToSikolaCalendar: 1 } }, steps: [{ action: tick, answers: [] }, { action: create, answers: [] }] },
    ...first(tick, 'tick'), ...second(tick, 'tick: write', [me]),

    ...['note:31', 'note:33'].map((id) => ({ name: `news ${id}`, steps: [{ action: { do: 'news', id } as Action, answers: [me, ok({ notificationid: 1 })] }, { action: { do: 'news', id } as Action, answers: [] }] })),
    ...['note:32', 'note:99', 'other:0'].map((id) => ({ name: `news ${id}`, steps: [{ action: { do: 'news', id } as Action, answers: [] }] })),
    ...second({ do: 'news', id: 'note:31' }, 'news: write', [me]),

    { name: 'own task: made, renamed, moved, deleted', steps: [
      { action: create, answers: [me, made(900)] },
      { action: change(own(), own({ courseId: 3 as never })), answers: [] },
      { action: change(own(), own({ dueAt: DUE + 10 as never })), answers: [] },
      { action: change(own(), own({ title: 'Baru' })), answers: [me, ok(null), me, made(901)] },
      { action: change(own({ title: 'Baru' }), own({ title: 'Baru', dueAt: DUE + 60 as never })), answers: [me, ok({}), me, made(902, MINUTE + 60)] },
      { action: change(own({ dueAt: DUE + 60 as never }), null), answers: [me, ok(null)] },
      { action: change(own(), null), answers: [] },
    ] },
    { name: 'own task: loses its time, then gets one', patch: linked, steps: [{ action: change(own(), own({ dueAt: null })), answers: [me, ok(null)] }, { action: change(own({ dueAt: null }), own({ dueAt: null })), answers: [] }, { action: change(own({ dueAt: null }), own()), answers: [me, made(903)] }] },
    { name: 'own task: nothing', steps: [{ action: change(null, null), answers: [] }] },
    { name: 'own task: the event was already gone', patch: linked, steps: [{ action: change(own(), null), answers: [me, err('invalidrecord')] }] },
    { name: 'own task: read in another zone', steps: [{ action: create, answers: [me, made(900, MINUTE + 3600), me, ok(null)] }] },
    { name: 'own task: read in another zone, not removed', steps: [{ action: create, answers: [me, made(900, MINUTE + 3600), { fail: 'network' }] }] },
    ...[null, {}, { validationerror: true }, { validationerror: 1, event: { id: 1, timestart: MINUTE } }, { event: { id: '1', timestart: MINUTE } }, { event: { id: 1 } }, { event: null }, { validationerror: false, event: { id: 8, timestart: MINUTE } }].map((data, i) => ({ name: `own task: answer ${i}`, steps: [{ action: create, answers: [me, ok(data)] }] })),
    ...second(create, 'own task: create', [me]),
    ...second(change(own(), own({ title: 'Baru' })), 'own task: replace', [me]).map((s) => ({ ...s, patch: linked, steps: s.steps.map((x) => ({ ...x, answers: s.name.endsWith('refused') || s.name.endsWith(', login') ? [...x.answers, me, made(905)] : x.answers })) })),

    { name: 'prepare', steps: [{ action: { do: 'prepare', cmid: CMID }, answers: opened }] },
    { name: 'prepare: late and graded', patch: { 'u:7:tasks': [task(4, CMID, 'assign', NOW - 1)], 'u:7:taskGrades': { [CMID]: { fetchedAt: NOW, requestAt: NOW, grade: { kind: 'graded', text: '90', got: 90, max: 100, letter: null } } }, 'u:7:changes': [] }, steps: [{ action: { do: 'prepare', cmid: CMID }, answers: opened }] },
    { name: 'prepare: due now', patch: { 'u:7:tasks': [task(4, CMID, 'assign', NOW)], 'u:7:changes': [] }, steps: [{ action: { do: 'prepare', cmid: CMID }, answers: opened }] },
    { name: 'prepare: closed', steps: [{ action: { do: 'prepare', cmid: CMID }, answers: [me, html('<html>closed</html>')] }] },
    { name: 'prepare: online text', steps: [{ action: { do: 'prepare', cmid: CMID }, answers: page({ extra: '<textarea name="onlinetext_editor[text]"></textarea>' }) }] },
    ...[61, 60, 0, 99].map((cmid) => ({ name: `prepare: activity ${cmid}`, steps: [{ action: { do: 'prepare', cmid } as Action, answers: [] }, { action: { ...handIn, cmid } as Action, answers: [] }] })),
    ...second({ do: 'prepare', cmid: CMID }, 'prepare: form', [me]),

    { name: 'hand in', steps: [{ action: handIn, answers: [...sentAll, ...page({ files: 2 })] }] },
    { name: 'hand in: type unknown', steps: [{ action: { ...handIn, type: '' }, answers: [...sentAll, ...page({ files: 2 })] }] },
    { name: 'hand in: not counted', steps: [{ action: handIn, answers: [...sentAll, ...opened] }] },
    { name: 'hand in: two more', steps: [{ action: handIn, answers: [...sentAll, ...page({ files: 3 })] }] },
    { name: 'hand in: closed afterwards', steps: [{ action: handIn, answers: [...sentAll, me, html('x')] }] },
    { name: 'hand in: cut off at the last look', steps: [{ action: handIn, answers: [...sentAll, { fail: 'network' }] }] },
    { name: 'hand in: name exists', steps: [{ action: handIn, answers: [...opened, me, json({ event: 'fileexists' })] }] },
    { name: 'hand in: SIKOLA refuses the file', steps: [{ action: handIn, answers: [...opened, me, json({ error: 'x', errorcode: 'maxbytesfile' })] }] },
    { name: 'hand in: form again', steps: [{ action: handIn, answers: [...opened, me, stored, me, html('x')] }] },
    ...[{ name: 'a.exe' }, { size: 0 }, { name: 'a.pdf\n' }].map((p, i) => ({ name: `hand in: wrong file ${i}`, steps: [{ action: { ...handIn, ...p } as Action, answers: opened }] })),
    { name: 'hand in: a path in the name', steps: [{ action: { ...handIn, name: 'a/b.pdf' }, answers: opened }] },
    { name: 'hand in: full', steps: [{ action: handIn, answers: page({ files: 10 }) }] },
    ...first(handIn, 'hand in'),
    ...second(handIn, 'hand in: form', [me]),
    ...second(handIn, 'hand in: upload', [...opened, me]),
    ...second(handIn, 'hand in: save', [...opened, me, stored, me]),
  ];
}

async function told() {
  const out = [];
  for (const story of stories()) {
    const store = Object.fromEntries(Object.entries({ ...BASE, ...story.patch }).filter(([, v]) => v !== undefined));
    const w = world(store, story.sesskey === undefined ? 'SESSKEY001' : story.sesskey, story.confirm ?? false);
    const steps = [];
    for (const step of story.steps) {
      const done = await w.act(step.action, step.answers);
      expect(done.unused, story.name).toBe(0);
      steps.push({ ...step, result: done.result, sent: done.sent });
    }
    const end: Record<string, unknown> = {};
    for (const key of await w.kept.keys('')) end[key] = await w.kept.get(key);
    out.push({ in: { name: story.name, store, sesskey: story.sesskey === undefined ? 'SESSKEY001' : story.sesskey, confirm: story.confirm ?? false, steps }, out: end });
  }
  return out;
}

const build = async () => ({
  marker: SESSKEY_FORM_MARKER,
  switches: switches(),
  calls: callsChecked(),
  eventForms: eventForms(),
  forms: forms(),
  files: files(),
  steps: steps(),
  uploadAnswers: uploadAnswers(),
  graded: graded(),
  stories: await told(),
});

/** One case per line, so a changed answer is one changed line. */
const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('golden vectors for the Kotlin core: writing', () => {
  it('TypeScript still answers what the file says', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(JSON.parse(text));
  });
});
