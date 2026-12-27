import { describe, expect, it } from 'vitest';
import type { MoodleClient, MoodleWriter, PageOutcome, SubmitOutcome } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import { parseTaskPage } from '@sulo/core/tasks/details';
import { DETAILS_FRESH_SEC, DETAILS_RETRY_SEC, detailsOutdated, taskDetailsForCurrent } from '@sulo/core/tasks/details-service';
import { readUser } from '@sulo/core/storage';
import { fakeAssignment, HAND_CMID } from './fake-assignment';
import { memoryStore } from './helpers';

const HOST = 'https://sikola-v2.unhas.ac.id';
const AREA = `${HOST}/pluginfile.php/3001/mod_assign/introattachment/0`;
const intro = (inside: string) => `<div class="activity-header"><div class="activity-description" id="intro"><div class="no-overflow">${inside}</div></div></div>`;
const button = `<form method="get" action="${HOST}/mod/assign/view.php"><input type="hidden" name="id" value="${HAND_CMID}"><input type="hidden" name="action" value="editsubmission"><button type="submit">apa pun</button></form>`;
const timed = `<a class="btn btn-primary" href="${HOST}/mod/assign/view.php?id=${HAND_CMID}&amp;action=editsubmission&amp;begin=1">apa pun</a>`;

describe('what a lecturer wrote', () => {
  it('keeps paragraphs, list lines and links, without markup', () => {
    const page = parseTaskPage(intro(`<p>Tulis &amp; <b>jelaskan</b>\n jawabanmu.<br>Baca <a href="https://example.org/bab">bab 2</a> dulu.</p><ul><li>Satu</li><li>Dua</li></ul><script>x()</script>`));
    expect(page.text).toEqual([[{ text: 'Tulis & jelaskan jawabanmu.' }], [{ text: 'Baca ' }, { text: 'bab 2', href: 'https://example.org/bab' }, { text: ' dulu.' }], [{ text: 'Satu' }], [{ text: 'Dua' }]]);
    expect(page).toMatchObject({ files: [], pictures: false, opens: null });
  });
  it('keeps no address that could do harm or carries a session', () => {
    const page = parseTaskPage(intro(`<p><a href="javascript:alert(1)">a</a> <a href="${HOST}/x.php?sesskey=abc">b</a> <a href="http://example.org">c</a></p>`));
    expect(JSON.stringify(page.text)).not.toMatch(/href/);
  });
  it('lists the files that come with it, once each, and not their dates as text', () => {
    const page = parseTaskPage(
      intro(`<p>Kerjakan lembar ini.</p><div id="assign_files_tree1"><ul><li><div><div class="fileuploadsubmission"><img class="icon" src="${HOST}/theme/image.php/x/f/pdf"> <a href="${AREA}/Lembar%20Kerja.pdf?forcedownload=1">Lembar Kerja.pdf</a></div><div class="fileuploadsubmissiontime">1 Des</div></div></li></ul></div>`),
    );
    expect(page).toMatchObject({ text: [[{ text: 'Kerjakan lembar ini.' }]], files: [{ name: 'Lembar Kerja.pdf', url: `${AREA}/Lembar%20Kerja.pdf?forcedownload=1` }], pictures: false });
  });
  it('says there are pictures, and how the form opens', () => {
    expect(parseTaskPage(intro(`<img src="${HOST}/pluginfile.php/1/mod_assign/intro/a.png">`)).pictures).toBe(true);
    expect(parseTaskPage(button).opens).toBe('form');
    expect(parseTaskPage(timed).opens).toBe('timed');
    expect(parseTaskPage('<p>tidak ada</p>')).toEqual({ text: [], files: [], pictures: false, opens: null });
  });
});

const NOW = Date.UTC(2026, 11, 27, 4, 0) / 1000;
const task = { eventId: 1, cmId: HAND_CMID, courseId: 1, name: 'Tugas Biasa', module: 'assign', dueAt: NOW + 86_400, url: `${HOST}/mod/assign/view.php?id=${HAND_CMID}`, overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null };

async function setup(view: string, o: Parameters<typeof fakeAssignment>[0] = {}, extra: { form?: SubmitOutcome; user?: number; missing?: boolean; past?: boolean; page?: () => string } = {}) {
  const store = memoryStore({ [CURRENT_USER_KEY]: 7, [userKey(7, 'tasks')]: [{ ...task, missingSince: extra.missing ? NOW : null, dueAt: extra.past ? NOW - 10 : task.dueAt }], [SESSION_KEY]: { state: 'OK', userId: 7, checkedAt: NOW } });
  const asked: string[] = [];
  const sikola = fakeAssignment(o);
  let now = NOW;
  const client: MoodleClient & Pick<MoodleWriter, 'submitStep'> = {
    callBatch: async () => ({ kind: 'network_error' }),
    fetchPage: async (path): Promise<PageOutcome> => (asked.push(path), { kind: 'ok', html: `<div data-userid="${extra.user ?? 7}"></div>${extra.page?.() ?? view}` }),
    submitStep: async (step) => {
      asked.push(step.kind === 'read' ? step.page : step.kind);
      if (extra.form) return extra.form;
      return { kind: 'page', html: await (await sikola.fetch(`${HOST}/mod/assign/view.php?id=${HAND_CMID}&action=editsubmission`)).text() } as SubmitOutcome;
    },
  };
  const deps = { client, store, clock: { now: () => now, localDate: () => '2026-12-27', localHour: () => 12 } };
  return { asked, read: () => taskDetailsForCurrent(deps, HAND_CMID), kept: async () => (await readUser(store, 7, 'taskDetails'))[String(HAND_CMID)], state: () => readUser(store, 7, 'taskState'), later: (s: number) => void (now += s) };
}

describe('a task that is opened', () => {
  it('reads its page and the limits once a day', async () => {
    const t = await setup(intro('<p>Kerjakan.</p>') + button);
    expect(await t.read()).toEqual({ status: 'ok' });
    expect(t.asked).toEqual([`/mod/assign/view.php?id=${HAND_CMID}`, 'form']);
    expect(await t.kept()).toMatchObject({ text: [[{ text: 'Kerjakan.' }]], rules: { maxFiles: 3, maxBytes: 10 * 1024 * 1024, accepted: ['.pdf', '.docx'] }, elsewhere: false });
    t.later(DETAILS_FRESH_SEC - 1);
    await t.read();
    expect(t.asked).toHaveLength(2);
    t.later(1);
    await t.read();
    expect(t.asked).toHaveLength(4);
  });
  it('never opens the form of a timed task, a closed one, or one that is not open any more', async () => {
    for (const [view, missing, elsewhere] of [[timed, false, true], ['', false, false], [button, true, false]] as const) {
      const t = await setup(view, {}, { missing, past: missing });
      await t.read();
      expect(t.asked).toHaveLength(1);
      expect(await t.kept()).toMatchObject({ rules: null, elsewhere });
    }
  });
  it('looks at the form of one handed in before it is due, and again once it was sent from here', async () => {
    const t = await setup(button, {}, { missing: true });
    await t.read();
    expect(t.asked).toHaveLength(2);
    expect(await t.kept()).toMatchObject({ rules: { maxFiles: 3 } });
    const map = detailsOutdated({ [String(HAND_CMID)]: (await t.kept())! }, HAND_CMID);
    expect(map[String(HAND_CMID)]).toMatchObject({ until: 0, rules: { maxFiles: 3 } });
    expect(detailsOutdated(map, 999)).toBe(map);
  });
  it('learns from the page that it was handed in there', async () => {
    const table = (code: string) => `<table class="submissionstatustable"><tr><td class="submissionstatus${code}">apa pun</td></tr></table>`;
    for (const [view, missing, known] of [[table('submitted'), true, true], [table('draft'), true, false], ['', true, false], [table('submitted'), false, false]] as const) {
      const t = await setup(view, {}, { missing });
      await t.read();
      expect(Boolean((await t.state())['1'])).toBe(known);
    }
  });
  it('forgets the limits once SIKOLA offers no form any more', async () => {
    const o = { view: button };
    const t = await setup('', {}, { missing: true, page: () => o.view });
    await t.read();
    expect((await t.kept())?.rules).not.toBeNull();
    o.view = '';
    t.later(DETAILS_FRESH_SEC);
    await t.read();
    expect((await t.kept())?.rules).toBeNull();
  });
  it('sends a task with text to type to SIKOLA', async () => {
    const t = await setup(button, { extra: '<textarea name="onlinetext_editor[text]"></textarea>' });
    await t.read();
    expect(await t.kept()).toMatchObject({ rules: null, elsewhere: true });
  });
  it('keeps the words when the form does not come, and asks for it again sooner', async () => {
    const t = await setup(intro('<p>Kerjakan.</p>') + button, {}, { form: { kind: 'network_error' } as SubmitOutcome });
    await t.read();
    expect(await t.kept()).toMatchObject({ text: [[{ text: 'Kerjakan.' }]], rules: null, until: NOW + DETAILS_RETRY_SEC });
  });
  it('keeps nothing of a page for another account', async () => {
    const t = await setup(intro('<p>Rahasia</p>'), {}, { user: 9 });
    expect(await t.read()).toEqual({ status: 'failed', reason: 'account_mismatch' });
    expect(await t.kept()).toBeUndefined();
  });
});
