// Golden vectors for the Kotlin core (native/core), module 16: handing in, changing what is handed in, and taking
// it back, as the 2.0.0 extension does it (write/hand-in.ts, write/withdraw.ts). Whole actions go through the real
// client against an assignment that exists only here (fake-assignment.ts); every request, answer and result is
// written down. Nothing reaches SIKOLA and all data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/hand-in.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ACCOUNT_PENDING_KEY } from '@sulo/core/account/pending';
import { localDateKey } from '@sulo/core/format/time';
import { BACKOFF_KEY } from '@sulo/core/moodle/backoff';
import { createMoodleClient } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { SESSKEY_FORM_MARKER, WRITE_FEATURES } from '@sulo/core/moodle/write-calls';
import { createScheduler } from '@sulo/core/net/scheduler';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY } from '@sulo/core/storage';
import type { Clock, UserId } from '@sulo/core/types';
import type { HandInStep, PreparedForm, StoredFile } from '@sulo/core/write/hand-in';
import { readConfirmPage, readEditPage, readStatusPage } from '@sulo/core/write/hand-in-pages';
import { checkSubmitStep, dropBody, handInBody, saveBody, withdrawBody, type SubmissionForm, type SubmitStep } from '@sulo/core/write/submission-form';
import { checkHandInForCurrent, finishDraftForCurrent, handInForCurrent, prepareHandInForCurrent, submitInterrupted, withdrawForCurrent } from '@sulo/core/write/submit-current';
import { fakeAssignment, HAND_CMID, STATEMENT, type FakeOptions } from './fake-assignment';
import { memoryStore } from './helpers';
import { formPage } from './submit-fixture';

const FILE = new URL('../../../native/core/vektor/hand-in.json', import.meta.url);
const NOW = Date.UTC(2026, 10, 13, 2, 0) / 1000; // Fri 13 Nov 2026, 10.00 in Makassar
const USER = 7 as UserId;
const ID = HAND_CMID;

const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: Object.fromEntries(WRITE_FEATURES.map((f) => [f, { enabled: true }])) };
const task = (cmId: number, module = 'assign', dueAt: number | null = NOW + 86_400) => ({ eventId: cmId + 1, cmId, courseId: 3, name: 'Laporan', module, dueAt, url: '', overdue: false, firstSeenAt: NOW, lastSeenAt: NOW, missingSince: null });
const grade = { [ID]: { fetchedAt: NOW, requestAt: NOW, grade: { kind: 'graded', text: '90', got: 90, max: 100, letter: null } } };
const BASE: Record<string, unknown> = { [REMOTE_CONFIG_KEY]: ON, [CURRENT_USER_KEY]: USER, 'u:7:tasks': [task(ID), task(20, 'quiz')] };

// ---------- Whole actions ----------

type Fault = 'lost' | 'never' | 'twice' | 'login' | '500' | 'no';
type Action = (
  | { do: 'prepare' }
  | { do: 'handIn'; files: { name: string; type: string; size: number }[]; drop: string[]; keep: boolean; agreed: string; prepared: boolean }
  | { do: 'finish'; agreed: string }
  | { do: 'withdraw' }
  | { do: 'lookWithdrawn' }
  | { do: 'check'; sent: StoredFile[]; gone: string[] }
) & { cmid: number };
interface Step {
  action: Action;
  faults?: Record<string, Fault>;
}
interface Story {
  name: string;
  options?: FakeOptions;
  patch?: Record<string, unknown>;
  confirm?: boolean;
  steps: Step[];
}

const send = (names: string[], o: { drop?: string[]; keep?: boolean; agreed?: string; prepared?: boolean; size?: number; type?: string; cmid?: number } = {}): Action => ({
  do: 'handIn', cmid: o.cmid ?? ID, files: names.map((name, i) => ({ name, type: o.type ?? '', size: o.size ?? i + 3 })), drop: o.drop ?? [], keep: o.keep ?? false, agreed: o.agreed ?? '', prepared: o.prepared ?? false,
});
const prepare: Action = { do: 'prepare', cmid: ID };
const finish = (agreed = ''): Action => ({ do: 'finish', cmid: ID, agreed });
const withdraw: Action = { do: 'withdraw', cmid: ID };
const lookWithdrawn: Action = { do: 'lookWithdrawn', cmid: ID };
const check = (sent: StoredFile[], gone: string[] = []): Action => ({ do: 'check', cmid: ID, sent, gone });

const lama = { name: 'lama.pdf', size: 9 };
const dua = { name: 'dua.pdf', size: 8 };
const inIt = (files: { name: string; size: number }[], o: FakeOptions = {}): FakeOptions => ({ status: 'submitted', files, ...o });

function stories(): Story[] {
  const one = (name: string, action: Action, options?: FakeOptions, faults?: Record<string, Fault>, after: Action[] = []): Story => ({ name, options, steps: [{ action, faults }, ...after.map((a) => ({ action: a }))] });
  const faults: Fault[] = ['never', 'lost', 'login', '500'];
  const closedDoors = (name: string, action: Action): Story[] =>
    ([
      ['switches off', { [REMOTE_CONFIG_KEY]: { ...ON, write: {} } }],
      ['Sulo off', { [REMOTE_CONFIG_KEY]: { ...ON, enabled: false } }],
      ['no account', { [CURRENT_USER_KEY]: undefined }],
      ['account pending', { [ACCOUNT_PENDING_KEY]: { userId: 99, detectedAt: NOW, lastCheckAt: NOW, deferredAt: null } }],
      ['signed out', { [SESSION_KEY]: { state: 'EXPIRED', userId: 7, checkedAt: NOW } }],
      ['SIKOLA struggles', { [BACKOFF_KEY]: { failures: 1, nextAllowedAt: NOW + 9999 } }],
    ] as const).map(([why, patch]) => ({ name: `${name}: ${why}`, options: inIt([lama, dua]), patch, steps: [{ action }] }));
  const late = { 'u:7:tasks': [task(ID, 'assign', NOW - 5)] };
  return [
    one('one file', send(['laporan.pdf'], { type: 'application/pdf' })),
    { name: 'several files after the confirmation', steps: [{ action: prepare }, { action: send(['a.pdf', 'b.docx'], { prepared: true }) }] },
    one('a draft is handed in too', send(['a.pdf']), { drafts: true }),
    { name: 'only a draft, then handed in', options: { drafts: true, status: 'draft', files: [lama] }, steps: [{ action: prepare }, { action: send(['a.pdf'], { keep: true }) }, { action: finish() }] },
    one('the name SIKOLA gives', send(["Tugas A&B's.pdf"])),

    { name: 'a statement on the form', options: { statement: true }, steps: [{ action: prepare }, { action: send(['a.pdf'], { prepared: true }) }, { action: send(['a.pdf'], { agreed: 'kalimat lain' }) }, { action: send(['a.pdf'], { agreed: STATEMENT }) }] },
    { name: 'a statement after the draft', options: { statement: true, drafts: true }, steps: [{ action: prepare }, { action: send(['a.pdf']) }, { action: finish() }, { action: finish('kalimat lain') }, { action: finish(STATEMENT) }] },
    { name: 'a statement for a draft that is there', options: { statement: true, drafts: true, status: 'draft', files: [lama] }, steps: [{ action: prepare }, { action: send(['a.pdf'], { agreed: STATEMENT }) }] },

    { name: 'replaced where one fits', options: inIt([lama], { maxFiles: 1 }), steps: [{ action: prepare }, { action: send(['baru.pdf'], { drop: ['lama.pdf'], prepared: true }) }] },
    one('replaced under the same name', send(['lama.pdf'], { drop: ['lama.pdf'] }), inIt([lama, dua])),
    one('removed, but never the last', send([], { drop: ['lama.pdf'] }), inIt([lama, dua]), undefined, [send([], { drop: ['dua.pdf'] }), send([]), send([], { drop: ['lama.pdf'] }), send([], { drop: ['dua.pdf', 'dua.pdf'] })]),
    ...([...faults, 'no'] as Fault[]).map((f) => one(`the old file does not go: ${f}`, send(['baru.pdf'], { drop: ['lama.pdf'] }), inIt([lama], { maxFiles: 1 }), { drop: f })),
    one('removed, the save is lost', send([], { drop: ['lama.pdf'] }), inIt([lama, dua]), { save: 'lost' }),
    one('removed, the save never arrives', send([], { drop: ['lama.pdf'] }), inIt([lama, dua]), { save: 'never' }, [check([], ['lama.pdf'])]),
    one('same name and size, nobody can tell', send(['lama.pdf'], { drop: ['lama.pdf'] }), inIt([{ name: 'lama.pdf', size: 3 }]), { save: 'never' }),
    { name: 'no change after the deadline', options: inIt([lama, dua]), patch: late, steps: [{ action: prepare }, { action: send([], { drop: ['lama.pdf'] }) }, { action: withdraw }, { action: send(['a.pdf']) }] },
    { name: 'no change after a grade', options: inIt([lama, dua]), patch: { 'u:7:taskGrades': grade }, steps: [{ action: prepare }, { action: send([], { drop: ['lama.pdf'] }) }, { action: withdraw }] },
    one('no change once it is locked', send([], { drop: ['lama.pdf'] }), inIt([lama, dua], { drafts: true })),

    one('taken back, then handed in anew', withdraw, inIt([lama]), undefined, [withdraw, lookWithdrawn, send(['baru.pdf'])]),
    one('taking back: a group', withdraw, inIt([lama], { team: true })),
    one('taking back: one of several attempts', withdraw, inIt([lama], { attempts: 'Jumlah upaya' })),
    one('taking back: a group with attempts', withdraw, inIt([lama], { team: true, attempts: 'Attempt number' })),
    one('taking back: a row nobody knows', withdraw, inIt([lama], { attempts: 'Nombre de tentatives' })),
    one('taking back: graded', withdraw, inIt([lama], { graded: true })),
    one('taking back: locked', withdraw, inIt([lama], { drafts: true })),
    one('taking back: a draft', withdraw, { status: 'draft', drafts: true, files: [lama] }),
    ...faults.map((f) => one(`taking back: ${f}`, withdraw, inIt([lama]), { withdraw: f }, [lookWithdrawn])),
    ...faults.map((f) => one(`taking back, the first look: ${f}`, withdraw, inIt([lama]), { status: f })),
    ...faults.map((f) => one(`taking back, who: ${f}`, withdraw, inIt([lama]), { who: f })),

    one('files that do not fit', send(['a.pdf', 'b.zip']), inIt([lama]), undefined, [send(['a.pdf', 'b.pdf', 'c.pdf']), send(['a.pdf', 'lama.pdf']), send(['a.pdf', 'b.pdf'], { size: 0 }), send(['a.pdf'], { size: 10 * 1024 * 1024 + 1 })]),
    one('full', send(['a.pdf']), inIt([lama, dua], { maxFiles: 2 })),
    one('two names that become one', send(['a&.pdf', 'a.pdf'])),
    { name: 'prepare: handed in and locked', options: inIt([lama], { drafts: true }), steps: [{ action: prepare }] },
    { name: 'prepare: closed', options: { closed: true }, steps: [{ action: prepare }, { action: send(['a.pdf']) }] },
    { name: 'prepare: online text', options: { extra: '<textarea name="onlinetext_editor[text]"></textarea>' }, steps: [{ action: prepare }, { action: send(['a.pdf']) }] },
    { name: 'prepare: a form of someone else', options: { userid: 8 }, steps: [{ action: prepare }, { action: send(['a.pdf']) }] },
    ...(['form', 'status'] as const).flatMap((page) => faults.map((f) => one(`prepare, ${page}: ${f}`, prepare, {}, { [page]: f }))),
    one('prepare, the question: never', prepare, { drafts: true, statement: true, status: 'draft', files: [lama] }, { confirm: 'never' }),

    ...(['form', 'who', 'upload', 'save', 'status'] as const).flatMap((at) => faults.map((f) => one(`hand in, ${at}: ${f}`, send(['a.pdf']), {}, { [at]: f }, [check([{ name: 'a.pdf', size: 3 }])]))),
    one('hand in, saved twice by the network', send(['a.pdf']), {}, { save: 'twice' }),
    { name: 'the save and the look are both lost', steps: [{ action: prepare }, { action: send(['a.pdf'], { prepared: true }), faults: { save: 'lost', form: 'never' } }, { action: check([{ name: 'a.pdf', size: 3 }]) }] },
    one('still handed in from before, without the new file', send(['a.pdf']), inIt([lama]), { save: 'never' }, [check([{ name: 'a.pdf', size: 3 }]), check([{ name: 'lama.pdf', size: null }]), check([lama])]),
    ...(['confirm', 'handIn'] as const).flatMap((at) => faults.map((f) => one(`the draft, ${at}: ${f}`, send(['a.pdf']), { drafts: true }, { [at]: f }, [finish()]))),
    one('a group that hands in together', send(['a.pdf']), { drafts: true, team: true }, undefined, [finish()]),
    { name: 'signed out for sure', confirm: true, steps: [{ action: send(['a.pdf']), faults: { upload: 'login' } }] },
    ...[20, 0, 99].map((cmid) => ({ name: `activity ${cmid}`, steps: ([{ do: 'prepare' }, send(['a.pdf']), { do: 'finish', agreed: '' }, withdraw, lookWithdrawn, check([lama])] as Action[]).map((a) => ({ action: { ...a, cmid } as Action })) })),
    ...closedDoors('prepare', prepare), ...closedDoors('hand in', send(['a.pdf'])), ...closedDoors('finish', finish()), ...closedDoors('take back', withdraw), ...closedDoors('look', check([lama])),
  ];
}

/** One client over an assignment that the actions change, one after another. */
function world({ options, patch, confirm }: Story) {
  const sikola = fakeAssignment(options);
  const first = Object.fromEntries(Object.entries({ ...BASE, ...patch }).filter(([, v]) => v !== undefined));
  const store = memoryStore(first);
  let now = NOW;
  const clock: Clock = { now: () => now, localDate: () => localDateKey(now, 'Asia/Makassar'), localHour: () => 10 };
  let sent: unknown[] = [];
  let answers: unknown[] = [];
  const fetch: typeof sikola.fetch = async (url, init) => {
    const body = init?.body;
    const file = body instanceof FormData ? (body.get('repo_upload_file') as File) : null;
    const upload = body instanceof FormData ? { first: [...body.keys()][0], name: file!.name, type: file!.type, size: file!.size, fields: [...body.entries()].filter(([, v]) => typeof v === 'string') } : null;
    sent.push({ url: String(url), method: init?.method ?? 'GET', type: new Headers(init?.headers).get('content-type'), body: typeof body === 'string' ? body : null, upload });
    try {
      const answer = await sikola.fetch(url, init);
      answers.push({ status: answer.status, type: answer.headers.get('content-type'), body: await answer.clone().text() });
      return answer;
    } catch (e) {
      answers.push({ fail: 'network' });
      throw e;
    }
  };
  const scheduler = createScheduler({ fetch, store, clock, random: () => 1 });
  const writer = createMoodleClient({ fetch, store, clock, scheduler, baseUrl: 'https://sikola-v2.unhas.ac.id', getSesskey: async () => 'SESSKEY001', ...(confirm ? { confirmLogin: { wait: async () => undefined } } : {}) });
  const deps = { writer, store, clock };
  let prepared: PreparedForm | null = null;
  let told: HandInStep[] = [];

  const run = async (a: Action): Promise<unknown> => {
    if (a.do === 'prepare') {
      const { read, facts } = await prepareHandInForCurrent(deps, a.cmid);
      prepared = read.kind === 'ready' ? read.prepared : null;
      return { ...read, facts };
    }
    if (a.do === 'handIn') {
      const files = a.files.map((f) => ({ ...f, read: async () => new Uint8Array(f.size) }));
      return handInForCurrent(deps, a.cmid, { files, drop: a.drop, keep: a.keep, agreed: a.agreed }, a.prepared ? prepared : null, (s) => told.push(s));
    }
    if (a.do === 'finish') return finishDraftForCurrent(deps, a.cmid, a.agreed);
    if (a.do === 'check') return checkHandInForCurrent(deps, a.cmid, a.sent, a.gone);
    return withdrawForCurrent(deps, a.cmid, a.do === 'lookWithdrawn');
  };
  return {
    first,
    store,
    async act({ action, faults }: Step) {
      sent = [];
      answers = [];
      told = [];
      for (const [name, fault] of Object.entries(faults ?? {})) sikola.faults.set(name, fault);
      const result = await run(action);
      sikola.faults.clear();
      now += 900;
      return { action, answers, sent, result, told, mark: await submitInterrupted(store, action.cmid) };
    },
  };
}

async function told() {
  const out = [];
  for (const story of stories()) {
    const w = world(story);
    const steps = [];
    for (const step of story.steps) steps.push(await w.act(step));
    const end: Record<string, unknown> = {};
    for (const key of await w.store.keys('')) end[key] = await w.store.get(key);
    out.push({ in: { name: story.name, store: w.first, sesskey: 'SESSKEY001', confirm: story.confirm ?? false, steps }, out: end });
  }
  return out;
}

// ---------- The pages ----------

/** What the made-up assignment shows, in the states that matter. */
async function pagesOf(query: string, all: FakeOptions[]): Promise<string[]> {
  return Promise.all(all.map(async (o) => (await fakeAssignment(o).fetch(`https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=${ID}${query}`)).text()));
}

async function pages() {
  const states: FakeOptions[] = [{}, { statement: true }, inIt([lama, dua]), inIt([lama], { graded: true }), inIt([lama], { team: true }), { status: 'draft', drafts: true, files: [lama] }, { userid: 8 }, { closed: true }];
  const edit = await pagesOf('&action=editsubmission', states);
  const status = await pagesOf('', states);
  const rows = await pagesOf('', ['Jumlah upaya', 'Attempt number', ' <b>Attempt</b>&nbsp;number\n', 'attempt number', 'Attempt number x', 'Grup', ''].flatMap((attempts) => [inIt([lama], { attempts }), inIt([lama], { team: true, attempts })]));
  const confirm = await pagesOf('&action=submit', [{ files: [lama] }, { files: [lama], statement: true }, {}]);
  const [plain, asked, held] = edit as [string, string, string];
  const cut = (page: string, ...pairs: [string, string][]) => pairs.map(([from, to]) => page.replace(from, to));
  const box = '<input type="checkbox" name="submissionstatement" value="1">';
  const edits = [
    ...edit, '', '<html></html>', formPage(), formPage({ files: 0 }), formPage({ extra: `${box}<div class="form-control-feedback">x</div>` }), formPage({ extra: `${box}<p>Saya&nbsp;setuju<br>dan   jujur &#8212; ya</p>` }), formPage({ extra: `<label>Sebelum</label>${box}` }),
    ...cut(asked, ['&amp;', '&'], ['form-control-feedback', 'other'], ['type="checkbox"', 'TYPE="checkbox"'], ['<span id="id_submissionstatement_description">', '<span title="a > b">']),
    ...cut(held, ['"list":[', '"list":5,"x":['], ['"list":[', '"list":[null,7,{"filename":5},{"filename":"map","type":"folder"},{"filename":"b.pdf"},{"filename":"c.pdf","size":null},{"filename":"d.pdf","size":""},{"filename":"e.pdf","size":"12"},{"filename":"f.pdf","size":"x"},'], ['M.form_filemanager.init', 'M.form_filemanager.unit'], ['"list":[', '"list":['.repeat(2)], ['lama.pdf', 'kurung } { \\\\" [.pdf']),
    ...cut(plain, ['value="7"', 'value="70"'], ['value="7"', "value='7'"], ['<input name="userid" type="hidden" value="7" />', '<input value="7" type="hidden" name="userid">'], ['<input name="userid" type="hidden" value="7" />', '']),
  ];
  const handed = status[2]!;
  const statuses = [
    ...status, ...rows, handed.replace(/<th>.*?<\/th>/g, ''), rows[2]!.replace('</th>', ''), '', '<p>submissionstatussubmitted</p>', ...cut(handed, ['submissionstatustable', 'submissionstatustables'], ['class="submissionstatustable"', 'class="box submissionstatustable x"'], ['submissionstatussubmitted cell', 'submissionstatusreopened cell'], ['submissionstatussubmitted cell', 'submissionstatusmarked cell'], ['</tr>', ''], ['</tr>', '</TR>']),
    ...cut(status[5]!, ['name="action" value="submit"', 'value="submit" name="action"'], ['value="submit"', 'value="other"'], ['<h2>', `<a href="/mod/assign/view.php?id=${ID}&amp;action=submit">x</a><h2>`], ['value="submit"', 'value="x"'], ['value="submit"', 'value="submitter"']),
    `<a href="view.php?id=1&amp;action=removesubmissionconfirm">x</a>${status[1]!}`, `<a href="/mod/assign/view.php?id=1&action=submit&x=1">x</a>${status[1]!}`, `<a href="/mod/assign/view.php?id=1&action=submits">x</a>${status[1]!}`,
  ];
  const confirms = [
    ...confirm, '', '<form class="mform"><input name="id" value="1"></form>',
    ...cut(confirm[0]!, [`value="${ID}"`, 'value="1"'], ['confirmsubmit', 'submit'], ['name="cancel"', 'name="other"'], ['<form ', '<form id="search"><input name="q"></form><form '], ['</form>', ''], ['<input name="id"', '<input value="no name"><input name="id"']),
    ...cut(confirm[1]!, ['Tugas ini hasil', '<input name="x">'], ['form-control-feedback', 'other']),
  ];
  return {
    editPages: each(edits, (html) => {
      const read = readEditPage(html, ID, USER);
      return read.kind === 'form' && read.form.maxFiles === Number.MAX_SAFE_INTEGER ? { ...read, form: { ...read.form, maxFiles: -1 } } : read;
    }),
    statusPages: each(statuses, readStatusPage),
    confirmPages: each(confirms, (html) => readConfirmPage(html, ID)),
  };
}

// ---------- The steps the gate lets through ----------

function steps() {
  const form: SubmissionForm = { cmid: ID, lastModified: 1, draftItemId: 555001, fileCount: 0, maxFiles: 3, maxBytes: null, accepted: [], uploadRepoId: 5, contextId: 3, clientId: '5f2a9c0d1e3b4' };
  const with_ = (body: string, key: string, value: string) => { const b = new URLSearchParams(body); b.set(key, value); return b.toString(); };
  const post = (kind: string, body: string, o: { cmid?: number; agreed?: boolean } = {}) => ({ kind, cmid: o.cmid ?? ID, body, ...(o.agreed ? { agreed: true } : {}) });
  const drop = dropBody(form, 'Laporan & data (1).pdf');
  const back = withdrawBody(ID, USER);
  const hand = handInBody(ID, 'x');
  const handAgreed = handInBody(ID, 'x', true);
  const list: Record<string, unknown>[] = [
    ...['form', 'status', 'confirm'].flatMap((page) => [ID, 1, 0, -1].map((cmid) => ({ kind: 'read', page, cmid }))),
    post('save', saveBody(form, 'x')), post('save', saveBody(form, 'x', true), { agreed: true }), post('save', saveBody(form, 'x', true)), post('save', saveBody(form, 'x'), { agreed: true }), post('save', with_(saveBody(form, 'x', true), 'submissionstatement', '0'), { agreed: true }),
    post('handIn', hand), post('handIn', handAgreed, { agreed: true }), post('handIn', handAgreed), post('handIn', hand, { agreed: true }), post('handIn', hand, { cmid: 6 }), post('handIn', handInBody(0, 'x'), { cmid: 0 }), post('handIn', `${hand}&userid=8`), post('handIn', hand.replace('confirmsubmit', 'submitotherforgrading')), post('handIn', with_(hand, 'sesskey', 'SESSKEY001')), post('handIn', with_(hand, '_qf__mod_assign_confirm_submission_form', '0')), post('handIn', saveBody(form, 'x')), post('save', hand),
    post('drop', drop), post('drop', drop, { cmid: 0 }), post('drop', `${drop}&selected=x`), post('drop', `${drop}&filename=b.pdf`),
    ...[['filename', '.'], ['filename', '..'], ['filename', '...'], ['filename', '.a'], ['filename', ''], ['filename', 'a/b.pdf'], ['filename', 'x'.repeat(201)], ['filepath', '/x/'], ['itemid', '0'], ['itemid', 'x'], ['sesskey', 'SESSKEY001'], ['client_id', 'x'], ['client_id', 'ABCDEF1'], ['client_id', 'abcde']].map(([k, v]) => post('drop', with_(drop, k!, v!))),
    post('withdraw', back), post('withdraw', withdrawBody(ID, 0)), post('withdraw', withdrawBody(9, USER)), post('withdraw', withdrawBody(0, USER), { cmid: 0 }), post('withdraw', `${back}&x=1`), post('withdraw', back.replace('removesubmission', 'lock')), post('withdraw', with_(back, 'sesskey', 'x')), post('withdraw', ''),
  ];
  return each(list, (s) => checkSubmitStep(s as unknown as SubmitStep));
}

const build = async () => ({ marker: SESSKEY_FORM_MARKER, ...(await pages()), steps: steps(), stories: await told() });

/** One case per line, so a changed answer is one changed line. */
const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('golden vectors for the Kotlin core: handing in', () => {
  it('TypeScript still answers what the file says', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(JSON.parse(text));
  });
});
