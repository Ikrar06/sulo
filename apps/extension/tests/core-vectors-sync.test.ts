// Golden vectors for the Kotlin core (native/core), module 5: whole weeks of syncs, attendance and grade reads against
// a made-up SIKOLA that changes, answers badly, ends sessions and signs in another account. The real client runs over
// it; every request, every outcome and every change of the store is written down, and the Kotlin core must do the same
// with the same answers. All data is invented. Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/sync.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { switchUser } from '@sulo/core/storage';
import { createMoodleClient } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { createScheduler } from '@sulo/core/net/scheduler';
import { refreshPresensiForCurrent } from '@sulo/core/presensi/service';
import { localParts } from '@sulo/core/reminders/zoned';
import type { IdleState } from '@sulo/core/schedule';
import { runSync } from '@sulo/core/sync/run-sync';
import { courseGradesForCurrent, taskGradeForCurrent } from '@sulo/core/tasks/grade-service';
import { gradeSweep, SWEEP_OPEN } from '@sulo/core/tasks/grade-sweep';
import type { Clock, SyncTrigger } from '@sulo/core/types';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/sync.json', import.meta.url);
const BASE = 'https://sikola-v2.unhas.ac.id';
const ZONE = 'Asia/Makassar';
const NOW = 1_794_535_200;
const HOUR = 3600;
const DAY = 86_400;

function randomFrom(seed: number) {
  let s = seed;
  const next = () => {
    s = (s + 0x6d2b79f5) | 0;
    let t = Math.imul(s ^ (s >>> 15), 1 | s);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  return { next, pick: <T,>(list: readonly T[]): T => list[Math.floor(next() * list.length)]!, chance: (p: number) => next() < p };
}
type Random = ReturnType<typeof randomFrom>;

type Answer = { status: number; type: string; body: string } | { fail: 'network' | 'timeout' };
const json = (body: unknown): Answer => ({ status: 200, type: 'application/json; charset=utf-8', body: typeof body === 'string' ? body : JSON.stringify(body) });
const html = (body: string): Answer => ({ status: 200, type: 'text/html; charset=utf-8', body });

interface Cm { id: number; module: string; name: string; visible: boolean; uservisible: boolean; grade: string }
interface Course { id: number; fullname: string; enddate: number; inProgress: boolean; cms: Cm[]; error: string | null; reportHidden: boolean }
interface Event { id: number; cm: number; course: number; name: string; module: string; timesort: number }

/** SIKOLA as one student sees it. */
function sikola(r: Random) {
  let nextId = 700;
  const cm = (module: string): Cm => ({ id: (nextId += 1), module, name: `${module} ${nextId}`, visible: true, uservisible: r.chance(0.85), grade: r.pick(['-', '-', '88.00 / 100.00 (A)', '70,00', '']) });
  const course = (id: number): Course => ({
    id, fullname: `${r.pick(['KIMIA DASAR', 'MEKANIKA TANAH II', 'STATISTIKA I'])} ${r.pick(['A', 'B'])} [23D0123${id}X]`.replace(/X\]$/, '1]'), enddate: r.pick([0, NOW + 60 * DAY, NOW - 40 * DAY]), inProgress: r.chance(0.75),
    cms: [...(r.chance(0.6) ? [cm('attendance')] : []), cm('assign'), cm(r.pick(['resource', 'forum', 'label', 'quiz']))], error: null, reportHidden: r.chance(0.15),
  });
  const w = {
    user: 7, courses: [401, 402, 403, 404, 405, 406].slice(0, 3 + Math.floor(r.next() * 4)).map(course), events: [] as Event[], notes: [] as { id: number; component: string; eventtype: string; contexturl: string | null; customdata: string }[],
    now: NOW, trouble: 0.12,
  };
  const withItems = () => w.courses.filter((c) => c.cms.length > 0);
  const event = (): void => {
    if (withItems().length === 0) return;
    const c = r.pick(withItems());
    const own = r.pick(c.cms);
    w.events.push({ id: (nextId += 1), cm: own.id, course: c.id, name: own.name, module: own.module, timesort: w.now + Math.floor((r.next() * 20 - 4) * DAY) });
  };
  const note = (): void => {
    if (withItems().length === 0) return;
    const c = r.pick(withItems());
    const [component, eventtype] = r.pick([['mod_assign', 'assign_notification'], ['mod_forum', 'posts'], ['moodle', 'newlogin']] as const);
    w.notes.unshift({ id: (nextId += 1), component, eventtype, contexturl: r.pick([null, `${BASE}/mod/assign/view.php?id=${r.pick(c.cms).id}`]), customdata: JSON.stringify({ courseid: String(c.id) }) });
  };
  event(); event(); event(); note();

  /** Something happens on campus. */
  const change = () => {
    const c = r.pick(w.courses);
    r.pick([
      () => c.cms.push(cm(r.pick(['assign', 'resource', 'quiz', 'label', 'attendance']))),
      () => void (c.cms = c.cms.filter((_, i) => i !== 0)),
      () => { const x = r.pick(c.cms.length ? c.cms : [cm('page')]); x.name = `${x.name} baru`; },
      () => { const x = r.pick(c.cms.length ? c.cms : [cm('page')]); x.visible = !x.visible; },
      () => { const x = r.pick(c.cms.length ? c.cms : [cm('page')]); x.grade = r.pick(['95.00 / 100.00', 'Sangat baik', '-']); },
      event, event,
      () => { const e = w.events[0]; if (e) e.timesort += r.pick([DAY, -DAY, 5 * DAY]); },
      () => void w.events.shift(),
      () => { note(); note(); },
      () => { for (let i = 0; i < 11; i += 1) note(); },
      () => void (c.error = r.pick([null, 'notenrolled', 'coursehidden', 'dbconnectionfailed'])),
      () => { for (const x of w.courses) x.error = r.pick([null, 'dbconnectionfailed']); },
      () => void (c.inProgress = !c.inProgress),
      () => { if (w.courses.length < 7) w.courses.push(course(410 + w.courses.length)); },
    ])();
  };

  const state = (c: Course) => JSON.stringify({
    course: { id: String(c.id) },
    section: [{ id: '1', number: 0, title: 'Umum', cmlist: c.cms.map((x) => String(x.id)), visible: true, current: false }],
    cm: c.cms.map((x) => ({ id: String(x.id), name: x.name, module: x.module, modname: 'x', visible: x.visible, uservisible: x.uservisible, sectionid: '1', ...(x.module === 'label' ? {} : { url: `${BASE}/mod/${x.module}/view.php?id=${x.id}` }) })),
  });
  const visibleEvents = (from: number) => w.events.filter((e) => e.timesort >= from).sort((a, b) => a.timesort - b.timesort || a.id - b.id);
  const answer = (call: { methodname: string; args: Record<string, unknown> }): unknown => {
    switch (call.methodname) {
      case 'core_session_time_remaining': return { userid: w.user, timeremaining: 7000 };
      case 'core_calendar_get_action_events_by_timesort':
        return { events: visibleEvents(Number(call.args.timesortfrom)).map((e) => ({ id: e.id, name: `${e.name} is due`, activityname: e.name, modulename: e.module, instance: e.cm, timesort: e.timesort, overdue: e.timesort < w.now, course: { id: e.course }, url: `${BASE}/mod/${e.module}/view.php?id=${e.cm}`, eventtype: 'due', action: null })), firstid: null, lastid: null };
      case 'message_popup_get_popup_notifications':
        return { notifications: w.notes.slice(0, Number(call.args.limit)).map((n) => ({ ...n, subject: `Kabar ${n.id}`, timecreated: w.now - 60, read: false })), unreadcount: w.notes.length };
      case 'core_courseformat_get_state': return state(w.courses.find((c) => c.id === Number(call.args.courseid))!);
      default:
        return { courses: w.courses.filter((c) => call.args.classification === 'all' || c.inProgress).map((c) => ({ id: c.id, fullname: c.fullname, shortname: `K${c.id}`, startdate: NOW - 90 * DAY, enddate: c.enddate, isfavourite: false, hidden: false, viewurl: 'x' })), nextoffset: 0 };
    }
  };
  /** Moodle stops at the first call that fails; what comes after has no answer. */
  const batch = (calls: { methodname: string; args: Record<string, unknown> }[]): Answer => {
    const out: unknown[] = [];
    for (const [i, call] of calls.entries()) {
      const c = call.methodname === 'core_courseformat_get_state' ? w.courses.find((x) => x.id === Number(call.args.courseid)) : null;
      const code = c === undefined ? 'invalidrecord' : (c?.error ?? (i === 0 && r.chance(w.trouble / 6) ? r.pick(['sitepolicynotagreed', 'codeyanglain']) : null));
      if (code) { out.push({ error: true, exception: { errorcode: code, message: 'x' } }); break; }
      out.push({ error: false, data: r.chance(w.trouble / 5) ? r.pick([null, {}, 'rusak', []]) : answer(call) });
    }
    return json(out);
  };
  const page = (url: URL): Answer => {
    if (r.chance(w.trouble / 4)) return html('<html><body>Halaman lain</body></html>');
    const nav = r.chance(w.trouble / 4) ? '' : `<div data-userid="${r.chance(w.trouble / 8) ? 9 : w.user}"></div>`;
    const id = Number(url.searchParams.get('id'));
    if (url.pathname === '/mod/attendance/view.php') {
      if (url.searchParams.has('mode')) {
        const rows = w.courses.flatMap((c) => c.cms.filter((x) => x.module === 'attendance').slice(0, 1).map((x) => `<tr><td class="colcourse"><a href="${BASE}/course/view.php?id=${c.id}">M</a></td><td class="colatt"><a href="${BASE}/mod/attendance/view.php?id=${x.id}&amp;view=5">P</a></td><td class="colsessionscompleted">${id % 5}</td><td class="colpointssessionscompleted">${id % 5} / 5</td><td class="colpercentagesessionscompleted">${(id % 5) * 20},0%</td></tr>`));
        return html(`${nav}<table><tr><th class="colsessionscompleted">x</th><th class="colcourse">y</th></tr>${rows.join('')}</table>`);
      }
      return html(`${nav}<table><tr><th class="datecol">D</th><th class="statuscol">S</th></tr><tbody><tr><td>Wed 11.11.26<br>7:30AM - 10AM</td><td>Hadir</td></tr></tbody></table>`);
    }
    if (url.pathname === '/grade/report/user/index.php') {
      const c = w.courses.find((x) => x.id === id);
      if (!c || c.reportHidden) return html(`${nav}<p>Tidak ada laporan</p>`);
      const rows = c.cms.filter((x) => x.module === 'assign').map((x) => `<tr><th class="column-itemname"><a href="${BASE}/mod/assign/view.php?id=${x.id}">${x.name}</a></th><td class="column-grade">${x.grade}</td></tr>`);
      return html(`${nav}<table class="user-grade"><tr><th class="column-grade">G</th></tr>${rows.join('')}</table>`);
    }
    const x = w.courses.flatMap((c) => c.cms).find((y) => y.id === id);
    return html(`${nav}<table><tr><td class="submission${x?.grade === '-' ? 'not' : ''}graded">x</td></tr></table>${x && x.grade !== '-' ? `<div class="feedbacktable"><table><tr><th>Nilai</th><td>${x.grade}</td></tr></table></div>` : ''}`);
  };
  const respond = (url: string, body: unknown): Answer => {
    if (r.chance(w.trouble)) {
      return r.pick<Answer>([{ fail: 'network' }, { fail: 'timeout' }, { status: 503, type: 'text/html', body: 'x' }, { status: 404, type: 'text/html', body: 'x' }, json([{ error: true, exception: { errorcode: 'servicerequireslogin', message: 'x' } }]), json([{ error: true, exception: { errorcode: 'invalidsesskey', message: 'x' } }]), html('<html>x</html>')]);
    }
    return Array.isArray(body) ? batch(body as never) : page(new URL(url));
  };
  return { w, change, respond };
}

interface Step {
  op: 'sync' | 'recap' | 'detail' | 'task' | 'course' | 'sweep' | 'put' | 'use';
  trigger?: SyncTrigger;
  idle?: IdleState;
  list?: boolean;
  watch?: { activeMinutes: number; idleMinutes: number };
  id?: number;
  again?: boolean;
  key?: string;
  value?: unknown;
}

const GAPS = [1, 30, 119, 121, 600, 14 * 60, 40 * 60, HOUR + 60, 3 * HOUR, 6 * HOUR + 60, 9 * HOUR, 25 * HOUR];

async function story(seed: number, length: number) {
  const r = randomFrom(seed);
  const campus = sikola(r);
  if (seed % 5 === 0) campus.w.trouble = 0;
  const store = memoryStore();
  let now = NOW;
  let answers: Answer[] = [];
  let sent: unknown[] = [];
  const clock: Clock = { now: () => now, localDate: () => localParts(now, ZONE).dateKey, localHour: () => Math.floor(localParts(now, ZONE).minuteOfDay / 60) };
  const fetch = async (url: string, init?: RequestInit) => {
    const body = typeof init?.body === 'string' ? (JSON.parse(init.body) as { methodname: string; args: unknown }[]) : null;
    const answer = campus.respond(url, body);
    sent.push({ url, calls: body?.map((c) => [c.methodname, c.args]) ?? null });
    answers.push(answer);
    if ('fail' in answer) throw answer.fail === 'timeout' ? new DOMException('timed out', 'TimeoutError') : new TypeError('Failed to fetch');
    return new Response(answer.body, { status: answer.status, headers: { 'content-type': answer.type } });
  };
  const client = createMoodleClient({ fetch, store, clock, scheduler: createScheduler({ fetch, store, clock, random: () => 1 }), baseUrl: BASE, getSesskey: async () => 'SESSKEY001', confirmLogin: { wait: async () => undefined } });
  const deps = { client, store, clock };

  const read = (key: string) => store.dump()[key] as never;
  const courseId = () => r.pick([...campus.w.courses.map((c) => c.id), 999]);
  const taskCm = () => { const known = ((read(`u:${campus.w.user}:tasks`) ?? []) as { cmId: number | null }[]).flatMap((t) => t.cmId ?? []); return r.pick([...known, 12]); };
  const next = (index: number): Step => {
    if (index === 0) return { op: 'sync', trigger: r.pick(['onboarding', 'manual', 'relogin'] as const) };
    const x = r.next();
    if (x < 0.55) {
      const trigger = r.pick(['background', 'background', 'manual', 'manual', 'startup', 'idle', 'onboarding', 'sesskey', 'relogin', 'watch', 'watch', 'popup'] as const);
      return { op: 'sync', trigger, idle: r.pick(['active', 'active', 'active', 'idle', 'locked', undefined] as const), ...(r.chance(0.1) ? { list: true } : {}), ...(trigger === 'watch' && r.chance(0.3) ? { watch: { activeMinutes: 60, idleMinutes: 120 } } : {}) };
    }
    if (x < 0.62) return { op: 'recap', again: r.chance(0.5) };
    if (x < 0.69) return { op: 'detail', id: courseId(), again: r.chance(0.5) };
    if (x < 0.76) return { op: 'task', id: taskCm(), again: r.chance(0.5) };
    if (x < 0.82) return { op: 'course', id: courseId(), again: r.chance(0.5) };
    if (x < 0.88) return { op: 'sweep' };
    if (x < 0.92) return { op: 'use' };
    // Signing in again, as the app does it.
    if (x < 0.96) return { op: 'put', key: SESSION_KEY, value: { state: 'UNKNOWN', updatedAt: now, userId: null } };
    // What the user, or an earlier day, left in the store.
    const u = `u:${campus.w.user}:`;
    const courses = (read(`${u}courses`) ?? []) as object[];
    return r.pick<() => Step>([
      () => ({ op: 'put', key: `${u}courses`, value: courses.map((c) => ({ ...c, activePin: r.pick([true, false, null]) })) }),
      () => ({ op: 'put', key: `${u}onboarding`, value: { completedAt: now, confirmedInProgress: [401], reviewSuggested: [] } }),
      () => ({ op: 'put', key: 'global:budget', value: { date: clock.localDate(), used: r.pick([79, 80, 100, 128, 146, 149]), calls: r.pick([100, 960, 995]) } }),
      () => ({ op: 'put', key: `${u}snapshots`, value: {} }),
    ])();
  };

  let before = store.dump();
  const steps = [];
  for (let i = 0; i < length; i += 1) {
    const advance = i === 0 ? 0 : r.pick(GAPS);
    now += advance;
    campus.w.now = now;
    if (i > 0) for (let n = Math.floor(r.next() * 4); n > 0; n -= 1) campus.change();
    if (r.chance(0.04)) campus.w.user = r.pick([7, 8, 9].filter((id) => id !== campus.w.user));
    answers = [];
    sent = [];
    const stages: string[] = [];
    const step = next(i);
    let outcome: unknown = null;
    if (step.op === 'sync') outcome = await runSync({ ...deps, trigger: step.trigger!, idleState: step.idle, forceCourseList: step.list, watch: step.watch, onStage: (s, result) => void stages.push(`${s}:${result}`) });
    else if (step.op === 'recap' || step.op === 'detail') outcome = await refreshPresensiForCurrent({ ...deps, timeZone: ZONE }, step.op, step.id ?? null, step.again!);
    else if (step.op === 'task') outcome = await taskGradeForCurrent(deps, step.id!, step.again!);
    else if (step.op === 'course') outcome = await courseGradesForCurrent(deps, step.id!, step.again!);
    else if (step.op === 'sweep') outcome = await gradeSweep(deps, SWEEP_OPEN);
    else if (step.op === 'put') await store.set(step.key!, step.value);
    else {
      const pending = read('global:accountPending') as { userId: number } | undefined;
      if (pending) { await switchUser(store, pending.userId); await store.remove('global:accountPending'); campus.w.user = pending.userId; }
      outcome = Boolean(pending);
    }
    const after = store.dump();
    const changed = Object.fromEntries(Object.entries(after).filter(([k, v]) => JSON.stringify(v) !== JSON.stringify(before[k])));
    const removed = Object.keys(before).filter((k) => !(k in after));
    before = after;
    steps.push({ ...step, advance, answers, out: { outcome, sent, stages, changed, removed } });
  }
  return steps;
}

const build = async () => {
  const stories = [];
  // 153 has two deadlines for one assignment.
  for (const seed of [...Array.from({ length: 24 }, (_, i) => i + 1), 153]) stories.push(await story(seed, 40));
  return stories;
};
const write = (stories: unknown[][]) => `{\n"stories": [\n${stories.map((s) => `[\n${s.map((step) => JSON.stringify(step)).join(',\n')}\n]`).join(',\n')}\n]\n}\n`;

describe('vectors of the Kotlin core: syncs', () => {
  it('hold what TypeScript does', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
