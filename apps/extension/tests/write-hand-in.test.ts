// Handing in from the 2.0.0 extension, end to end through the real gateway, against a made-up assignment that
// keeps files and a status (fake-assignment.ts). Nothing here reaches SIKOLA.
import { describe, expect, it } from 'vitest';
import { afterFailure, afterNetworkFailure, BACKOFF_KEY, holdsHandIn } from '@sulo/core/moodle/backoff';
import { calls } from '@sulo/core/moodle/calls';
import { BUDGET_KEY, readBudget } from '@sulo/core/moodle/budget';
import { createMoodleClient, type SubmitOutcome } from '@sulo/core/moodle/client';
import { DAILY_BUDGET } from '@sulo/core/moodle/limits';
import { WRITE_FEATURES } from '@sulo/core/moodle/write-calls';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import type { BackoffState, Task, UserId } from '@sulo/core/types';
import { readConfirmPage, readEditPage, readStatusPage } from '@sulo/core/write/hand-in-pages';
import type { HandInAnswer, HandInStep, PreparedForm } from '@sulo/core/write/hand-in';
import { checkSubmitStep, dropBody, handInBody, withdrawBody, saveBody, type SubmitStep } from '@sulo/core/write/submission-form';
import { checkHandInForCurrent, withdrawForCurrent, finishDraftForCurrent, handInForCurrent, prepareHandInForCurrent, sendStepForCurrent, submitInterrupted, type StepMessage } from '@sulo/core/write/submit-current';
import { messageSchema } from '@/lib/messages';
import { fakeAssignment, HAND_CMID, STATEMENT, type FakeOptions } from './fake-assignment';
import { memoryStore } from './helpers';

const USER = 7 as UserId;
const START = 1_795_000_000;
const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: START, write: Object.fromEntries(WRITE_FEATURES.map((f) => [f, { enabled: true }])) };
const task = (cmId: number, module = 'assign') => ({ eventId: cmId + 1, cmId, courseId: 1, name: 'Laporan', module, dueAt: null, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null }) as Task;

function setup(options: FakeOptions = {}, config: unknown = ON) {
  const sikola = fakeAssignment(options);
  const store = memoryStore({ [REMOTE_CONFIG_KEY]: config, [CURRENT_USER_KEY]: 7, [userKey(USER, 'tasks')]: [task(HAND_CMID), task(20, 'quiz')] });
  let now = START;
  const clock = { now: () => now, localDate: () => '2026-12-26', localHour: () => 10 };
  const client = createMoodleClient({ fetch: sikola.fetch, store, clock, baseUrl: 'https://sikola-v2.unhas.ac.id', getSesskey: async () => 'SESSKEY001' });
  // As the dashboard does it: one message per step, through the message schema.
  const writer = {
    submitStep: async (step: SubmitStep): Promise<SubmitOutcome> => {
      now += 1;
      const wire = step.kind === 'upload' ? { ...step, file: { name: step.file.name, type: step.file.type, base64: Buffer.from(step.file.bytes).toString('base64') } } : step;
      const message = messageSchema.parse(JSON.parse(JSON.stringify({ type: 'task/handInStep', cmid: HAND_CMID, step: wire }))) as unknown as { step: StepMessage };
      return sendStepForCurrent({ writer: client, store, clock }, HAND_CMID, message.step);
    },
  };
  const deps = { writer, store, clock };
  const steps: HandInStep[] = [];
  return {
    sikola,
    store,
    client,
    deps,
    steps,
    paused: async () => (await readBudget(store, clock)).pausedUntil,
    read: async () => (await prepareHandInForCurrent(deps, HAND_CMID)).read,
    send: (names: string[], o: { keep?: boolean; agreed?: string; prepared?: PreparedForm | null; size?: number; drop?: string[] } = {}): Promise<HandInAnswer> =>
      handInForCurrent(
        deps,
        HAND_CMID,
        { files: names.map((name, i) => ({ name, type: '', size: o.size ?? i + 3, read: async () => new Uint8Array(o.size ?? i + 3).fill(65) })), keep: o.keep ?? false, agreed: o.agreed ?? '', drop: o.drop },
        o.prepared ?? null,
        (s) => steps.push(s),
      ),
    finish: (agreed = '') => finishDraftForCurrent(deps, HAND_CMID, agreed),
    withdraw: (look = false) => withdrawForCurrent(deps, HAND_CMID, look),
    check: (sent: { name: string; size: number | null }[], gone?: string[]) => checkHandInForCurrent(deps, HAND_CMID, sent, gone),
    mark: () => submitInterrupted(store, HAND_CMID),
  };
}
const preparedOf = (r: Awaited<ReturnType<ReturnType<typeof setup>['read']>>) => (r.kind === 'ready' ? r.prepared : null);

describe('one tap', () => {
  it('hands several files in, one after another, saved once, and only then says so', async () => {
    const s = setup();
    const read = await s.read();
    expect(read).toMatchObject({ kind: 'ready', drafts: null, statement: '' });
    expect(await s.send(['a.pdf', 'b.docx'], { prepared: preparedOf(read) })).toEqual({ kind: 'handed_in' });
    expect(s.sikola.log).toEqual(['status', 'form', 'who', 'upload', 'who', 'upload', 'who', 'save', 'form', 'status']);
    expect(s.sikola.state).toMatchObject({ status: 'submitted', files: [{ name: 'a.pdf', size: 3 }, { name: 'b.docx', size: 4 }] });
    expect(s.steps).toEqual([{ step: 'file', at: 1 }, { step: 'file', at: 1 }, { step: 'file', at: 2 }, { step: 'saving' }, { step: 'makingSure' }]);
    expect(await s.mark()).toBe(false);
  });

  it('also hands the draft in where the lecturer uses drafts', async () => {
    const s = setup({ drafts: true });
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.status).toBe('submitted');
    expect(s.sikola.log.slice(-5)).toEqual(['status', 'confirm', 'who', 'handIn', 'status']);
  });

  it('keeps the draft when only that was asked for', async () => {
    const s = setup({ drafts: true, status: 'draft', files: [{ name: 'lama.pdf', size: 9 }] });
    expect(await s.read()).toMatchObject({ kind: 'ready', drafts: true, prepared: { form: { fileCount: 1 } } });
    expect(await s.send(['a.pdf'], { keep: true })).toEqual({ kind: 'draft', statement: '', elsewhere: false });
    expect(s.sikola.log).not.toContain('handIn');
    expect(s.sikola.state.status).toBe('draft');
    expect(await s.finish()).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.files).toHaveLength(2);
  });

  it('looks for the name SIKOLA gave the file', async () => {
    const s = setup();
    expect(await s.send(["Tugas A&B's.pdf"])).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.files[0]!.name).toBe('Tugas ABs.pdf');
  });
});

describe('the lecturer\'s statement', () => {
  it('is read in SIKOLA\'s own words, and never agreed to without the student', async () => {
    const s = setup({ statement: true });
    const read = await s.read();
    expect(read).toMatchObject({ kind: 'ready', drafts: false, statement: STATEMENT });
    expect(await s.send(['a.pdf'], { prepared: preparedOf(read) })).toEqual({ kind: 'problem', problem: 'failed' });
    expect(await s.send(['a.pdf'], { agreed: 'kalimat lain' })).toEqual({ kind: 'problem', problem: 'failed' });
    expect(s.sikola.log).not.toContain('upload');
    expect(await s.send(['a.pdf'], { agreed: STATEMENT })).toEqual({ kind: 'handed_in' });
  });
  it('comes up once the draft is there, when SIKOLA did not show it before', async () => {
    const s = setup({ statement: true, drafts: true });
    expect(await s.read()).toMatchObject({ drafts: null, statement: '' });
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'draft', statement: STATEMENT, elsewhere: false });
    expect(s.sikola.log).not.toContain('handIn');
    expect(await s.finish()).toMatchObject({ kind: 'draft', statement: STATEMENT });
    expect(s.sikola.state.status).toBe('draft');
    expect(await s.finish(STATEMENT)).toEqual({ kind: 'handed_in' });
  });
  it('is known beforehand for a draft that is there already', async () => {
    const s = setup({ statement: true, drafts: true, status: 'draft', files: [{ name: 'lama.pdf', size: 9 }] });
    expect(await s.read()).toMatchObject({ drafts: true, statement: STATEMENT });
    expect(await s.send(['a.pdf'], { agreed: STATEMENT })).toEqual({ kind: 'handed_in' });
  });
});

describe('changing what is handed in', () => {
  const lama = { name: 'lama.pdf', size: 9 };
  const dua = { name: 'dua.pdf', size: 8 };
  const handedIn = (files = [lama, dua], o: FakeOptions = {}) => setup({ status: 'submitted', files, ...o });

  it('replaces the very file chosen, also where only one fits, saved once', async () => {
    const s = handedIn([lama], { maxFiles: 1 });
    expect(await s.send(['baru.pdf'], { drop: ['lama.pdf'], prepared: preparedOf(await s.read()) })).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state).toMatchObject({ status: 'submitted', files: [{ name: 'baru.pdf', size: 3 }] });
    expect(s.sikola.log).toEqual(['status', 'form', 'who', 'drop', 'who', 'upload', 'who', 'save', 'form', 'status']);
  });
  it('takes a new version under the same name', async () => {
    const s = handedIn();
    expect(await s.send(['lama.pdf'], { drop: ['lama.pdf'] })).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.files).toEqual([dua, { name: 'lama.pdf', size: 3 }]);
  });
  it('removes one and leaves the others, but never the last', async () => {
    const s = handedIn();
    expect(await s.send([], { drop: ['lama.pdf'] })).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.files).toEqual([dua]);
    const before = s.sikola.log.length;
    expect(await s.send([], { drop: ['dua.pdf'] })).toEqual({ kind: 'problem', problem: 'failed' });
    expect(await s.send([])).toEqual({ kind: 'problem', problem: 'failed' });
    expect(await s.send([], { drop: ['lama.pdf'] })).toEqual({ kind: 'problem', problem: 'gone' });
    expect(s.sikola.log.slice(before)).toEqual(['form', 'form', 'form']);
    expect(s.sikola.state.files).toEqual([dua]);
  });
  it('changes nothing when it breaks off, or SIKOLA does not let the old file go', async () => {
    for (const [step, fault] of [['drop', 'never'], ['drop', 'lost'], ['drop', 'no'], ['drop', '500'], ['upload', 'never'], ['upload', 'lost']] as const) {
      const s = handedIn([lama], { maxFiles: 1 });
      s.sikola.faults.set(step, fault);
      expect(await s.send(['baru.pdf'], { drop: ['lama.pdf'] })).toEqual({ kind: 'problem', problem: 'failed' });
      expect(s.sikola.log).not.toContain('save');
      expect(s.sikola.state).toMatchObject({ status: 'submitted', files: [lama] });
      expect(await s.mark()).toBe(false);
    }
  });
  it('finds out by looking when the save is cut off', async () => {
    const lost = handedIn();
    lost.sikola.faults.set('save', 'lost');
    expect(await lost.send([], { drop: ['lama.pdf'] })).toEqual({ kind: 'handed_in' });
    const never = handedIn();
    never.sikola.faults.set('save', 'never');
    expect(await never.send([], { drop: ['lama.pdf'] })).toEqual({ kind: 'cut_off', sent: [], gone: ['lama.pdf'] });
    expect(await never.mark()).toBe(true);
    expect(await never.check([], ['lama.pdf'])).toEqual({ kind: 'problem', problem: 'not_saved' });
    expect(never.sikola.log.filter((l) => l === 'save')).toHaveLength(1);
    // The same name and size as before: the list alone proves nothing.
    const same = handedIn([{ name: 'lama.pdf', size: 3 }]);
    same.sikola.faults.set('save', 'never');
    expect(await same.send(['lama.pdf'], { drop: ['lama.pdf'] })).toEqual({ kind: 'problem', problem: 'unconfirmed' });
  });
  it('is over at the deadline and once there is a grade, in the page and in the worker', async () => {
    const step = { kind: 'drop', cmid: HAND_CMID, body: dropBody({ clientId: '5f2a9c0d1e3b4', draftItemId: 555001 }, 'lama.pdf') } as const;
    const late = handedIn();
    await late.store.set(userKey(USER, 'tasks'), [{ ...task(HAND_CMID), dueAt: START - 5 }]);
    const graded = handedIn();
    await graded.store.set(userKey(USER, 'taskGrades'), { [HAND_CMID]: { grade: { kind: 'graded', value: 80, max: 100 }, fetchedAt: START } });
    for (const s of [late, graded]) {
      expect(await s.send([], { drop: ['lama.pdf'] })).toEqual({ kind: 'problem', problem: 'closed' });
      expect(await sendStepForCurrent({ writer: s.client, store: s.store, clock: s.deps.clock }, HAND_CMID, step)).toMatchObject({ kind: 'refused' });
      expect(s.sikola.log).toEqual([]);
    }
    const locked = handedIn([lama, dua], { drafts: true });
    expect(await locked.send([], { drop: ['lama.pdf'] })).toMatchObject({ kind: 'problem' });
    expect(locked.sikola.state.files).toEqual([lama, dua]);
  });
  it('lets only the file manager\'s own request through', () => {
    const body = dropBody({ clientId: '5f2a9c0d1e3b4', draftItemId: 555001 }, 'Laporan & data (1).pdf');
    const ok = (b: string, cmid = HAND_CMID) => checkSubmitStep({ kind: 'drop', cmid, body: b });
    const swap = (key: string, value: string) => { const b = new URLSearchParams(body); b.set(key, value); return b.toString(); };
    expect(ok(body)).toBe(true);
    // "." is the whole folder.
    for (const [key, value] of [['filename', '.'], ['filename', '..'], ['filename', ''], ['filename', 'a/b.pdf'], ['filepath', '/x/'], ['itemid', '0'], ['sesskey', 'SESSKEY001'], ['client_id', 'x']] as const) expect(ok(swap(key, value)), `${key} ${value}`).toBe(false);
    expect(ok(`${body}&selected=x`)).toBe(false);
    expect(ok(`${body}&filename=b.pdf`)).toBe(false);
    expect(ok(body, 0)).toBe(false);
  });
});

describe('taking all of it back', () => {
  const files = [{ name: 'lama.pdf', size: 9 }];
  const handedIn = (o: FakeOptions = {}) => setup({ status: 'submitted', files, ...o });

  it('looks first, asks SIKOLA once, and believes only the status after it', async () => {
    const s = handedIn();
    expect(await s.withdraw()).toBe('withdrawn');
    expect(s.sikola.state).toMatchObject({ status: 'new', files: [] });
    expect(s.sikola.log).toEqual(['status', 'who', 'withdraw', 'status']);
    expect(await s.mark()).toBe(false);
    // Already gone: nothing is written again, and it can be handed in anew.
    expect(await s.withdraw()).toBe('withdrawn');
    expect(s.sikola.log.filter((l) => l === 'withdraw')).toHaveLength(1);
    expect(await s.send(['baru.pdf'])).toEqual({ kind: 'handed_in' });
  });
  it('leaves a group, a grade and a locked one alone', async () => {
    for (const [o, answer] of [[{ team: true }, 'group'], [{ graded: true }, 'graded'], [{ drafts: true }, 'closed'], [{ status: 'draft', drafts: true }, 'closed']] as const) {
      const s = handedIn(o);
      expect(await s.withdraw()).toBe(answer);
      expect(s.sikola.log).toEqual(['status']);
      expect(s.sikola.state.files).toEqual(files);
    }
  });
  it('takes back one of several attempts, but only when that row is all there is above the status', async () => {
    for (const attempts of ['Jumlah upaya', 'Attempt number', ' Attempt&nbsp;number\n']) {
      const s = handedIn({ attempts });
      expect(await s.withdraw()).toBe('withdrawn');
      expect(s.sikola.state.files).toEqual([]);
    }
    // A group with attempts, a group by another name, and a language nobody here reads.
    for (const o of [{ team: true, attempts: 'Attempt number' }, { attempts: 'Group' }, { attempts: 'Grup' }, { attempts: 'Nombre de tentatives' }]) {
      const s = handedIn(o);
      expect(await s.withdraw()).toBe('group');
      expect(s.sikola.log).toEqual(['status']);
    }
  });
  it('tells a try that broke off from one that did it', async () => {
    const lost = handedIn();
    lost.sikola.faults.set('withdraw', 'lost');
    expect(await lost.withdraw()).toBe('withdrawn');
    const never = handedIn();
    never.sikola.faults.set('withdraw', 'never');
    expect(await never.withdraw()).toBe('cut_off');
    expect(await never.mark()).toBe(true);
    expect(await never.withdraw(true)).toBe('failed');
    expect(await never.mark()).toBe(false);
    expect(never.sikola.log.filter((l) => l === 'withdraw')).toHaveLength(1);
    const unread = handedIn();
    unread.sikola.faults.set('status', '500');
    expect(await unread.withdraw()).toBe('failed');
    expect(unread.sikola.log).toEqual(['status']);
  });
  it('is over at the deadline and once there is a grade, and never for someone else', async () => {
    const late = handedIn();
    await late.store.set(userKey(USER, 'tasks'), [{ ...task(HAND_CMID), dueAt: START - 5 }]);
    const graded = handedIn();
    await graded.store.set(userKey(USER, 'taskGrades'), { [HAND_CMID]: { grade: { kind: 'graded', value: 80, max: 100 }, fetchedAt: START } });
    const open = handedIn();
    const step = (user: number) => ({ kind: 'withdraw', cmid: HAND_CMID, body: withdrawBody(HAND_CMID, user) }) as const;
    const post = (s: typeof late, user: number) => sendStepForCurrent({ writer: s.client, store: s.store, clock: s.deps.clock }, HAND_CMID, step(user));
    for (const s of [late, graded]) {
      expect(await s.withdraw()).toBe('closed');
      expect(await post(s, USER)).toMatchObject({ kind: 'refused' });
    }
    expect(await post(open, USER + 1)).toMatchObject({ kind: 'refused' });
    for (const s of [late, graded, open]) expect(s.sikola.log).toEqual([]);
    const body = withdrawBody(HAND_CMID, USER);
    expect(checkSubmitStep(step(USER))).toBe(true);
    for (const bad of [`${body}&x=1`, body.replace(String(HAND_CMID), '9'), body.replace('removesubmission', 'lock'), body.replace(/userid=\d+/, 'userid=0')]) expect(checkSubmitStep({ kind: 'withdraw', cmid: HAND_CMID, body: bad }), bad).toBe(false);
  });
});

describe('what never goes', () => {
  it('stops before any upload for a file the form does not take', async () => {
    const s = setup({ files: [{ name: 'lama.pdf', size: 9 }], status: 'submitted' });
    expect(await s.send(['a.pdf', 'b.zip'])).toEqual({ kind: 'problem', problem: 'wrong_type', which: [1] });
    expect(await s.send(['a.pdf', 'b.pdf', 'c.pdf'])).toEqual({ kind: 'problem', problem: 'too_many' });
    expect(await s.send(['a.pdf', 'lama.pdf'])).toEqual({ kind: 'problem', problem: 'exists', which: [1] });
    expect(s.sikola.log).toEqual(['form', 'form', 'form']);
  });
  it('saves nothing when one upload meets a file of its name or breaks off', async () => {
    const twice = setup();
    expect(await twice.send(['a&.pdf', 'a.pdf'])).toEqual({ kind: 'problem', problem: 'exists', which: [1] });
    const broken = setup();
    broken.sikola.faults.set('upload', 'never');
    expect(await broken.send(['a.pdf'])).toEqual({ kind: 'problem', problem: 'failed' });
    for (const s of [twice, broken]) {
      expect(s.sikola.log).not.toContain('save');
      expect(s.sikola.state).toMatchObject({ status: 'new', files: [] });
      expect(await s.mark()).toBe(false);
    }
  });
  it('knows a form that is gone from one that is only out of reach', async () => {
    expect(await setup({ drafts: true, status: 'submitted', files: [{ name: 'a.pdf', size: 1 }] }).read()).toEqual({ kind: 'problem', problem: 'handed_in' });
    expect(await setup({ closed: true }).read()).toEqual({ kind: 'problem', problem: 'closed' });
    expect(await setup({ extra: '<textarea name="onlinetext_editor[text]"></textarea>' }).read()).toEqual({ kind: 'problem', problem: 'unsupported' });
    expect(await setup({ userid: 8 }).read()).toEqual({ kind: 'problem', problem: 'unsupported' });
    const lost = setup();
    lost.sikola.faults.set('form', 'never');
    expect(await lost.read()).toEqual({ kind: 'problem', problem: 'failed' });
  });
  it('sends nothing with the maintainer\'s switch off, or for an activity that is not theirs', async () => {
    const off = setup({}, { ...ON, write: {} });
    expect(await off.read()).toEqual({ kind: 'problem', problem: 'failed' });
    expect(await off.send(['a.pdf'])).toEqual({ kind: 'problem', problem: 'failed' });
    const s = setup();
    const theirs = { writer: s.client, store: s.store, clock: s.deps.clock };
    expect(await sendStepForCurrent(theirs, 20, { kind: 'read', page: 'form', cmid: 20 })).toMatchObject({ kind: 'refused' });
    expect(await sendStepForCurrent(theirs, HAND_CMID, { kind: 'read', page: 'form', cmid: 20 })).toMatchObject({ kind: 'refused' });
    expect([...off.sikola.log, ...s.sikola.log]).toEqual([]);
  });
});

describe('a connection that breaks', () => {
  it('during the save: finds out by looking, and never saves twice', async () => {
    // Back at once: the look afterwards finds it.
    const arrived = setup();
    arrived.sikola.faults.set('save', 'lost');
    expect(await arrived.send(['a.pdf'])).toEqual({ kind: 'handed_in' });
    expect(arrived.sikola.log.filter((l) => l === 'save')).toHaveLength(1);
    expect(await arrived.mark()).toBe(false);

    // Still away: nobody knows yet, and "Cek lagi" may ask as soon as the student is back.
    const away = setup();
    const form = preparedOf(await away.read());
    away.sikola.faults.set('save', 'lost');
    away.sikola.faults.set('form', 'never');
    expect(await away.send(['a.pdf'], { prepared: form })).toEqual({ kind: 'cut_off', sent: [{ name: 'a.pdf', size: 3 }] });
    expect(await away.mark()).toBe(true);
    expect(await away.check([{ name: 'a.pdf', size: 3 }])).toEqual({ kind: 'handed_in' });
    expect(away.sikola.log.filter((l) => l === 'save')).toHaveLength(1);
    expect(await away.mark()).toBe(false);

    // It never arrived. The first look is too soon to be sure; the next one is.
    const not = setup({ status: 'submitted', files: [{ name: 'lama.pdf', size: 9 }] });
    not.sikola.faults.set('save', 'never');
    expect(await not.send(['a.pdf'])).toMatchObject({ kind: 'cut_off' });
    // Still "submitted" from before, but the new file is not there.
    expect(await not.check([{ name: 'a.pdf', size: 3 }])).toEqual({ kind: 'problem', problem: 'not_saved' });
    expect(not.sikola.log.filter((l) => l === 'save')).toHaveLength(1);
  });
  it('is the student\'s own line: it starts no wait, and one that a sync started does not hold a hand-in', async () => {
    const s = setup();
    s.sikola.faults.set('upload', 'never');
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'problem', problem: 'failed' });
    expect(await s.store.get(BACKOFF_KEY)).toBeUndefined();
    const held = { failures: 0, network: 2, nextAllowedAt: START + 9999 };
    await s.store.set(BACKOFF_KEY, held);
    expect(await s.client.callBatch([calls.sessionTimeRemaining()])).toMatchObject({ kind: 'refused', reason: 'BACKING_OFF' });
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'handed_in' });
  });
  it('is told apart from a SIKOLA in trouble, however long either lasts', () => {
    const net = (state: BackoffState) => afterNetworkFailure(state, START);
    const idle: BackoffState = { failures: 0, nextAllowedAt: 0 };
    expect([net(idle), net(net(idle)), net(net(net(idle))), net(net(net(net(idle))))].map((b) => holdsHandIn(b, START))).toEqual([false, false, false, false]);
    const down = afterFailure(idle, START);
    expect([down, net(down), net(net(down)), net(net(net(down))), afterFailure(net(net(idle)), START)].map((b) => holdsHandIn(b, START))).toEqual([true, true, true, true, true]);
    expect(holdsHandIn(down, down.nextAllowedAt)).toBe(false);
  });
  it('repeated by the browser itself: believes the list of files, not the refusal of the second save', async () => {
    const s = setup();
    s.sikola.faults.set('save', 'twice');
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'handed_in' });
  });
  it('while the draft is handed in: looks at the status alone', async () => {
    const s = setup({ drafts: true });
    s.sikola.faults.set('handIn', 'lost');
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'handed_in' });
    expect(s.sikola.log.filter((l) => l === 'handIn')).toHaveLength(1);
  });
  it('signed out in the middle is never called handed in', async () => {
    const s = setup();
    s.sikola.faults.set('save', 'login');
    expect((await s.send(['a.pdf'])).kind).toBe('problem');
    const later = setup();
    later.sikola.faults.set('status', 'login');
    expect(await later.send(['a.pdf'])).toMatchObject({ kind: 'cut_off' });
  });
});

describe('a group that has to hand in together', () => {
  it('is told to look on SIKOLA instead of pressing again', async () => {
    const s = setup({ drafts: true, team: true });
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'draft', statement: '', elsewhere: true });
    expect(s.sikola.log.filter((l) => l === 'handIn')).toHaveLength(1);
  });
});

describe('Sulo\'s own limits on requests', () => {
  const day = { date: '2026-12-26', used: DAILY_BUDGET, pausedUntil: START + 9999 };
  it('never hold a hand-in, and it takes nothing from the day', async () => {
    const s = setup({ drafts: true, maxFiles: 20 });
    await s.store.set(BUDGET_KEY, day);
    const read = await s.read();
    const names = Array.from({ length: 20 }, (_, i) => `file-${i + 1}.pdf`);
    expect(await s.send(names, { prepared: preparedOf(read) })).toEqual({ kind: 'handed_in' });
    expect(s.sikola.state.files).toHaveLength(20);
    expect(await readBudget(s.store, s.deps.clock)).toEqual({ ...day, bySource: { submit: s.sikola.log.length } });
  });
  it('still hold everything else, and a struggling SIKOLA still holds a hand-in', async () => {
    const s = setup();
    await s.store.set(BUDGET_KEY, day);
    expect(await s.client.callBatch([calls.sessionTimeRemaining()])).toMatchObject({ kind: 'refused', reason: 'BUDGET_EXHAUSTED' });
    await s.store.set(BACKOFF_KEY, { failures: 1, nextAllowedAt: START + 9999 });
    expect(await s.send(['a.pdf'])).toEqual({ kind: 'problem', problem: 'failed' });
    expect(s.sikola.log).toEqual([]);
  });
});

describe('the steps the gateway accepts', () => {
  const form = { cmid: 5, lastModified: 1, draftItemId: 9, fileCount: 0, maxFiles: 3, maxBytes: null, accepted: [], uploadRepoId: 5, contextId: 3, clientId: 'abcdef1' };
  it('takes what Sulo builds and nothing else', () => {
    const ok = (step: unknown) => checkSubmitStep(step as SubmitStep);
    expect(ok({ kind: 'handIn', cmid: 5, body: handInBody(5, 'x') })).toBe(true);
    expect(ok({ kind: 'handIn', cmid: 5, body: handInBody(5, 'x', true), agreed: true })).toBe(true);
    expect(ok({ kind: 'save', cmid: 5, body: saveBody(form, 'x', true), agreed: true })).toBe(true);
    expect(ok({ kind: 'read', page: 'confirm', cmid: 5 })).toBe(true);
    // A statement goes along exactly when the student agreed.
    expect(ok({ kind: 'handIn', cmid: 5, body: handInBody(5, 'x', true) })).toBe(false);
    expect(ok({ kind: 'handIn', cmid: 5, body: handInBody(5, 'x'), agreed: true })).toBe(false);
    expect(ok({ kind: 'save', cmid: 5, body: saveBody(form, 'x', true) })).toBe(false);
    expect(ok({ kind: 'handIn', cmid: 6, body: handInBody(5, 'x') })).toBe(false);
    expect(ok({ kind: 'handIn', cmid: 5, body: `${handInBody(5, 'x')}&userid=8` })).toBe(false);
    expect(ok({ kind: 'handIn', cmid: 5, body: handInBody(5, 'x').replace('confirmsubmit', 'submitotherforgrading') })).toBe(false);
    expect(ok({ kind: 'read', page: 'removesubmissionconfirm', cmid: 5 })).toBe(false);
    expect(ok({ kind: 'read', page: 'toString', cmid: 5 })).toBe(false);
  });
});

describe('reading the pages', () => {
  it('does not guess on a page it does not know', () => {
    expect(readStatusPage('<p>submissionstatussubmitted</p>')).toBeNull();
    expect(readConfirmPage('<form class="mform"><input name="id" value="1"></form>', 1)).toBeNull();
    expect(readEditPage('<html></html>', 1, USER)).toEqual({ kind: 'closed' });
  });
});
