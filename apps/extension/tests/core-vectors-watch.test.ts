// Golden vectors for the Kotlin core (native/core), module 7: the phone's background watching beyond what
// watch/vectors.json holds. Whole stories (the app writes a plan, the worker checks, the app opens and reads the
// answers), how far a deadline moved, where news leads, and the public config's sections. All data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/watch.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ACCOUNT_PENDING_KEY, readPending } from '@sulo/core/account/pending';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { courseAlias } from '@sulo/core/courses/display-name';
import type { Messages } from '@sulo/core/i18n';
import { readPrefs } from '@sulo/core/prefs';
import { changeUrl, dueShift } from '@sulo/core/radar/describe';
import { keepAliveFrom } from '@sulo/core/remote/keep-alive';
import { parseIosRelease, parseRelease, releaseNotice, versionCodeOf } from '@sulo/core/remote/release';
import { readRemoteConfig, REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { sourcesFrom } from '@sulo/core/remote/sources';
import { currentUser, readUser } from '@sulo/core/storage';
import { PARSER_VERSION, type Change, type Clock, type KeyValueStore, type RemoteConfig } from '@sulo/core/types';
import { detect, emptyOverlay, notices, type Detected, type Overlay } from '@sulo/core/watch/check';
import { buildWatchPlan, type WatchPlan, type WatchTemplates } from '@sulo/core/watch/plan';
import { applyWatchAnswers, markChangesHandled, type WatchAnswer } from '@sulo/core/watch/queue';
import { parseConfigResponse } from '@sulo/core/watch/remote';
import { memoryStore } from './helpers';

/**
 * SIKOLA writes the ids of activities as text ("311"), and check.ts takes only numbers, so new material is never told
 * from the background in 1.2.0. The Kotlin core reads both. The reference is asked about the same answer with numbers.
 */
function withNumbers(results: unknown, courses: number): unknown {
  if (!Array.isArray(results) || courses === 0) return results;
  const firstCourse = results.length - courses;
  return results.map((result: { data?: unknown }, i) => {
    if (i < firstCourse || typeof result.data !== 'string' || !result.data.startsWith('{')) return result;
    const state = JSON.parse(result.data) as { cm?: { id: unknown }[] };
    return { ...result, data: JSON.stringify({ ...state, cm: state.cm?.map((cm) => ({ ...cm, id: typeof cm.id === 'string' ? Number(cm.id) : cm.id })) }) };
  });
}

const FILE = new URL('../../../native/core/vektor/watch.json', import.meta.url);
const BASE = 'https://sikola-v2.unhas.ac.id';
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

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
const times = <T,>(n: number, make: (i: number) => T): T[] => Array.from({ length: n }, (_, i) => make(i));

const H = 3600;
const DAY = 86_400;
const NOW = 1_794_535_200; // Fri 13 Nov 2026, 10.00 in Makassar

// ---- How far, and where to -----------------------------------------------

const words = { time: { minutes: (n: number) => `minutes ${n}`, hours: (n: number) => `hours ${n}`, days: (n: number) => `days ${n}`, later: (a: string) => `later ${a}`, earlier: (a: string) => `earlier ${a}`, dueSet: 'set', dueRemoved: 'removed' } } as unknown as Pick<Messages, 'time'>;
const moves = [0, 1, 29, 30, 89, 90, 3569, 3570, 3599, 3600, 5399, 5400, 12 * H - 1, 12 * H, 13 * H, 14 * H, DAY, 36 * H, 3 * DAY + 1, 200 * DAY];
const shifts = [
  ...['Asia/Makassar', 'Asia/Jakarta', 'America/New_York'].flatMap((zone) => moves.flatMap((by) => [NOW, NOW + 13 * H].flatMap((from) => [{ from, to: from + by, zone }, { from, to: from - by, zone }]))),
  { from: null, to: NOW, zone: 'Asia/Makassar' }, { from: NOW, to: null, zone: 'Asia/Makassar' }, { from: null, to: null, zone: 'Asia/Makassar' },
];

const note = (contexturl: string | null) => ({ id: 5, subject: 'Kabar', component: 'mod_forum', eventtype: 'posts', timecreated: NOW, read: false, contexturl });
const page = `${BASE}/mod/assign/view.php?id=5`;
const leads = [page, '', null].flatMap((url) => [
  ...(['added', 'removed', 'hidden', 'shown'] as const).map((kind) => ({ kind, courseId: 1, cmId: 5, module: 'page', name: 'A', url, since: NOW })),
  { kind: 'renamed', courseId: 1, cmId: 5, module: 'page', from: 'A', to: 'B', url, since: NOW },
  { kind: 'task_added', courseId: 1, eventId: 3, cmId: 5, name: 'A', dueAt: NOW, url: url ?? '' },
  { kind: 'due_changed', courseId: 1, eventId: 3, cmId: 5, name: 'A', from: NOW, to: null, url: url ?? '' },
  ...(['grade_feedback', 'forum', 'other_notification'] as const).map((kind) => ({ kind, courseId: null, notification: note(url) })),
  { kind: 'neosia_grade', courseId: null, key: 'X-20261', name: 'A' },
]) as Change[];

// ---- The config -----------------------------------------------------------

const RELEASE = { versionCode: 20100, versionName: '2.1.0', url: 'https://github.com/Ikrar06/sulo/releases/download/v2.1.0/sulo-2.1.0.apk', sha256: 'Ab'.repeat(32), minVersionCode: 20000, requiredFrom: NOW + DAY, notes: { id: ' Perbaikan. ', en: 'A fix.' } };
const IOS = { ...RELEASE, url: RELEASE.url.replace('.apk', '.ipa'), size: 24_000_000, readOnlyAllowed: false };
const KEEP = { enabled: true, dayIntervalMinutes: 30, nightIntervalMinutes: 60, radarEvery: 2, message: { id: 'Dijeda.', en: 'Paused.' } };
const ODD: unknown[] = [null, 0, 1, -1, 1.5, 14, 15, 29, 30, 110, 111, 179, 180, 720, 721, 6, 7, 20000, 20100, 20101, 2_100_000_000, 1e15, '', ' ', 'x', '30', true, false, [], {}, { id: 'a' }, { id: ' ', en: 'b' }, { id: 'a'.repeat(301), en: 'b' }, { id: 'a', en: 'b'.repeat(300) }, 'a'.repeat(64), 'g'.repeat(64), '2.1', '2.1.0\n', '02.1.00'];
const URLS = ['http://github.com/Ikrar06/sulo/releases/download/v1/a.apk', 'https://github.com/Ikrar06/sulo/releases/download/v1/a.apk?x=1', 'https://github.com/Ikrar06/sulo/releases/download/.v1/a.apk', 'https://github.com/Ikrar06/sulo/releases/download/v1/a.apk\n', 'https://github.com/ikrar06/sulo/releases/download/v1/a.apk', 'https://github.com/Ikrar06/sulo/releases/download/v1/a.ipa', 'https://github.com/Ikrar06/s/releases/download/v1/a.b-c_d.apk', 'https://githubxcom/Ikrar06/sulo/releases/download/v1/a.apk'];

/** The whole config with one field at a time missing or odd, and then several at random. */
function configs(): Record<string, unknown>[] {
  const whole = () => structuredClone({
    enabled: true, minIntervalMinutes: 180, message: 'Halo', extension: { backgroundWatch: { enabled: true } },
    mobile: { backgroundKeepAlive: KEEP, release: RELEASE, ios: { release: IOS } }, sources: { sipakamase: { enabled: true, keep: true, keepIntervalMinutes: 240 }, neosia: { scheduledVisit: true } },
  }) as Record<string, unknown>;
  const paths: string[][] = [];
  const walk = (v: unknown, path: string[]) => {
    if (path.length > 0) paths.push(path);
    if (typeof v === 'object' && v !== null) for (const [k, x] of Object.entries(v)) walk(x, [...path, k]);
  };
  walk(whole(), []);
  const change = (config: Record<string, unknown>, path: string[], value: unknown) => {
    let at: unknown = config;
    for (const k of path.slice(0, -1)) at = typeof at === 'object' && at !== null ? (at as Record<string, unknown>)[k] : undefined;
    if (typeof at !== 'object' || at === null || Array.isArray(at)) return;
    if (value === undefined) delete (at as Record<string, unknown>)[path.at(-1)!];
    else (at as Record<string, unknown>)[path.at(-1)!] = value;
  };
  const one = (path: string[], value: unknown) => {
    const c = whole();
    change(c, path, value);
    return c;
  };
  const r = randomFrom(71);
  const urls = paths.filter((p) => p.at(-1) === 'url');
  return [
    whole(),
    ...paths.map((p) => one(p, undefined)),
    ...paths.flatMap((p) => times(9, () => one(p, r.pick(ODD)))),
    ...urls.flatMap((p) => URLS.map((u) => one(p, u))),
    ...times(150, () => {
      const c = whole();
      for (const _ of times(3, (i) => i)) change(c, r.pick(paths), r.chance(0.3) ? undefined : r.pick(ODD));
      return c;
    }),
  ];
}

function readConfig(config: Record<string, unknown>) {
  const read = parseConfigResponse(200, JSON.stringify(config));
  if (read.kind !== 'ok') return null;
  const stored = config as unknown as RemoteConfig;
  const { message, ...keepAlive } = keepAliveFrom(stored);
  const release = parseRelease(stored.mobile);
  return { worker: read.config, keepAlive, message, sources: sourcesFrom(stored), release, ios: parseIosRelease(stored.mobile) };
}

const release = parseRelease({ release: { ...RELEASE, minVersionCode: 20050 } })!;
const noticeCases = [release, { ...release, requiredFrom: null }, { ...release, minVersionCode: 0, requiredFrom: null }, null].flatMap((info) =>
  [19999, 20049, 20050, 20099, 20100, 20101].flatMap((installed) =>
    [null, { versionCode: 20100, at: NOW - 3 * DAY }, { versionCode: 20100, at: NOW - 3 * DAY + 1 }, { versionCode: 20099, at: NOW }].flatMap((dismissed) => [NOW, NOW + DAY - 1, NOW + DAY].map((now) => ({ info, installed, dismissed, now })))));

// ---- Stories ----------------------------------------------------------------

const templates = { otherCourse: '?', taskAdded: { title: '{name}', body: '{course}' }, dueChanged: { title: '{name}', body: '{course}' }, grade: { title: '', body: '{course}' }, forum: { title: '', body: '{course}' }, material: { title: '{name}', body: '{course}' }, mixed: { title: '{n}', body: '{course}' }, summary: { title: '{n}', body: '{courses}' } } as unknown as WatchTemplates;

/** As apps/mobile/src/watch-native.ts puts it together from the store. */
async function planOf(store: KeyValueStore, now: number, userEnabled: boolean, sessionConnected: boolean): Promise<WatchPlan | null> {
  const userId = await currentUser(store);
  if (userId === null || (await readPending(store)) !== null) return null;
  const [config, prefs] = [await readRemoteConfig(store), await readPrefs(store)];
  const courses = await readUser(store, userId, 'courses');
  const radar = await readUser(store, userId, 'radar');
  const active = activeCourseIds(courses);
  return buildWatchPlan({
    now, userId, userEnabled, sessionConnected, templates,
    keepAlive: keepAliveFrom(config), globalEnabled: config.enabled,
    remoteRead: { okAt: config.okAt ?? 0, readAt: config.fetchedAt, url: '' },
    minVersionCode: parseRelease(config.mobile)?.minVersionCode,
    tasks: await readUser(store, userId, 'tasks'),
    calendarBaseline: radar.calendarBaseline,
    notificationLastId: radar.notificationsLastId,
    radarCourseIds: [...active].sort((a, b) => (radar.stateCheckedAt[String(a)] ?? 0) - (radar.stateCheckedAt[String(b)] ?? 0)),
    snapshots: Object.fromEntries(Object.entries(await readUser(store, userId, 'snapshots')).filter(([id]) => active.has(Number(id)))),
    announcedCms: (await readUser(store, userId, 'changes')).filter((e) => e.notify && (e.change.kind === 'added' || e.change.kind === 'shown')).map((e) => ('cmId' in e.change ? e.change.cmId : null)).filter((c): c is number => c !== null),
    updates: prefs.updates, quiet: prefs.reminders.quiet,
    courseNames: Object.fromEntries(courses.map((c) => [String(c.id), courseAlias(c)])),
  });
}

const course = (r: Random, id: number) => ({
  id, fullname: `MEKANIKA TANAH ${id}`, shortname: `K${id}`, startdate: NOW - 90 * DAY, enddate: r.pick([0, NOW + 60 * DAY]),
  parsed: { name: `MEKANIKA TANAH ${id}`, classLetter: null, program: null, code: null, matched: false },
  inProgress: true, past: false, activeScore: 4, activeReasons: ['inprogress'], activePin: r.pick([null, null, null, true, false]), alias: r.pick([null, `Mektan ${id}`]), color: null,
});

/** SIKOLA as it changes between checks. */
function campus(r: Random) {
  let id = 700;
  const w = { now: NOW, courses: [401, 402, 403, 404, 405], cms: {} as Record<number, { id: number; module: string; name: string; visible?: unknown; uservisible: boolean }[]>, events: [] as { id: number; course: number; cm: number | null; name: string; module: string; at: number }[], notes: [] as Record<string, unknown>[] };
  const long = ' tentang analisis kestabilan lereng dengan metode irisan dan perbandingannya';
  const cm = (courseId: number, module = r.pick(['assign', 'quiz', 'resource', 'resource', 'page', 'label'])) => {
    const made = { id: (id += 1), module, name: `${module} ${id}${r.chance(0.2) ? long : ''}`, visible: r.chance(0.9), uservisible: r.chance(0.95) };
    (w.cms[courseId] ??= []).push(made);
    return made;
  };
  for (const c of w.courses) { cm(c); cm(c); }
  const event = () => {
    const c = r.pick(w.courses);
    const own = r.chance(0.5) ? r.pick(w.cms[c]!) : cm(c, 'assign');
    w.events.push({ id: (id += 1), course: c, cm: r.chance(0.9) ? own.id : null, name: r.pick([own.name, ` ${own.name} `]), module: 'assign', at: w.now + r.pick([H, DAY, 3 * DAY, 20 * DAY, 84 * DAY, 85 * DAY, 85 * DAY + 1, 100 * DAY]) });
  };
  const notify = () => {
    const [component, eventtype] = r.pick([['mod_assign', 'assign_notification'], ['mod_assign', 'x'], ['mod_forum', 'posts'], ['mod_forum', 'lain'], ['moodle', 'gradenotifications'], ['moodle', 'newlogin'], ['mod_quiz', 'attempt_grading_complete']] as const);
    w.notes.unshift({ id: (id += 1), component, eventtype, contexturl: null, customdata: r.pick([null, '', 'x', '{}', JSON.stringify({ courseid: r.pick(w.courses) }), JSON.stringify({ courseid: String(r.pick(w.courses)) }), '{"courseid":"0"}']) });
  };
  event(); notify();
  const change = () => r.pick([event, event, notify, notify, () => void cm(r.pick(w.courses)), () => void cm(r.pick(w.courses)), () => { const e = r.pick(w.events); if (e) e.at += r.pick([DAY, -H]); }, () => void w.events.shift(), () => undefined])();
  const answer = (radarIds: number[]) => {
    // SIKOLA writes these ids as text; the worker then says nothing at all, while the app reads them.
    const asText = r.chance(0.2);
    const ok = (data: unknown) => ({ error: false, data });
    const events = w.events.map((e) => {
      const url = e.cm === null ? '' : `${BASE}/mod/${e.module}/view.php?id=${e.cm}`;
      const viaAction = r.chance(0.1);
      return { id: e.id, name: `${e.name} is due`, activityname: r.chance(0.9) ? e.name : r.pick([null, ' ']), modulename: e.module, instance: 1, timesort: e.at, overdue: e.at < w.now, course: { id: e.course }, url: viaAction ? '' : url, eventtype: 'due', action: viaAction ? { url, name: 'x', itemcount: 1, actionable: true, showitemcount: false } : null };
    });
    const list: unknown[] = [
      ok({ userid: r.chance(0.04) ? 9 : 7, timeremaining: 7000 }),
      ok({ events, firstid: null, lastid: null }),
      ok({ notifications: w.notes.slice(0, 20).map((n) => ({ ...n, subject: `Kabar ${String(n.id)}`, timecreated: w.now, read: false })), unreadcount: 1 }),
      ...radarIds.map((c) => ok(JSON.stringify({ course: { id: String(c) }, section: [], cm: w.cms[c]!.map((x) => ({ ...x, id: asText ? String(x.id) : x.id, modname: 'x', sectionid: '1', url: `${BASE}/mod/${x.module}/view.php?id=${x.id}` })) }))),
    ];
    if (r.chance(0.06)) list[1 + Math.floor(r.next() * (list.length - 1))] = ok(r.pick([null, {}, 'rusak', [], { events: [{ id: 1 }] }]));
    if (radarIds.length > 0 && r.chance(0.08)) list.splice(3 + Math.floor(r.next() * radarIds.length), 9, { error: true, exception: { errorcode: 'requireloginerror' } });
    return r.chance(0.02) ? '<html>' : JSON.stringify(list);
  };
  return { w, change, answer };
}

async function story(seed: number) {
  const r = randomFrom(seed);
  const { w, change, answer } = campus(r);
  const flags = () => ({ materials: r.chance(0.85), deadlines: r.chance(0.85), grades: r.chance(0.85), forum: r.chance(0.85) });
  const initial: Record<string, unknown> = {
    'global:currentUser': 7,
    'global:prefs': { updates: flags(), reminders: { enabled: true, stages: [1440, 60], quiet: r.pick([{ enabled: true, startMin: 1320, endMin: 360 }, { enabled: false, startMin: 0, endMin: 600 }]), lastStageDuringQuiet: true, morning: { enabled: true, atMin: 420 }, snoozeMorningMin: 420 } },
    'u:7:courses': w.courses.map((id) => course(r, id)),
    'u:7:snapshots': Object.fromEntries(w.courses.filter(() => r.chance(0.4)).map((id) => [id, { userId: 7, courseId: id, fetchedAt: NOW - DAY, parserVersion: PARSER_VERSION, items: Object.fromEntries(w.cms[id]!.slice(1).map((x) => [x.id, { cmId: x.id, module: x.module, name: x.name, sectionId: 1, visible: true, uservisible: true, url: null, firstSeenAt: NOW - DAY, missCount: 0 }])) }])),
    [REMOTE_CONFIG_KEY]: { enabled: r.chance(0.9), minIntervalMinutes: 180, message: '', fetchedAt: NOW - H, ...(r.chance(0.8) ? { okAt: NOW - H } : {}), mobile: { backgroundKeepAlive: r.pick([KEEP, {}]), ...(r.chance(0.5) ? { release: RELEASE } : {}) } },
  };
  const store = memoryStore(initial);
  const clock: Clock = { now: () => w.now, localDate: () => '2026-11-13', localHour: () => 10 };
  let plan: WatchPlan | null = null;
  let memory: Overlay = emptyOverlay();
  let held: Detected[] = [];
  let queue: WatchAnswer[] = [];
  const steps: unknown[] = [];

  const open = async (op: 'open' | 'answered' | 'other-account') => {
    const before = store.dump();
    if (op === 'other-account') await store.set(ACCOUNT_PENDING_KEY, { userId: 9, detectedAt: w.now, lastCheckAt: w.now });
    if (op === 'answered') await store.remove(ACCOUNT_PENDING_KEY);
    const isReversed = r.chance(0.3);
    const answers = isReversed ? [...queue].reverse() : queue;
    const applied = await applyWatchAnswers({ store, clock }, answers);
    const told = await markChangesHandled(store, w.now);
    const [on, connected] = [r.chance(0.9), r.chance(0.9)];
    plan = await planOf(store, w.now, on, connected);
    memory = emptyOverlay();
    held = [];
    queue = [];
    const after = store.dump();
    const changed = Object.fromEntries(Object.entries(after).filter(([k, v]) => JSON.stringify(v) !== JSON.stringify(before[k])));
    const kept = plan && { writtenAt: plan.writtenAt, userId: plan.userId, enabled: plan.enabled, remote: { config: plan.remote.config, okAt: plan.remote.okAt, readAt: plan.remote.readAt }, radar: { courseIds: plan.radar.courseIds }, baseline: plan.baseline, notify: plan.notify, quiet: plan.quiet, courseNames: plan.courseNames };
    steps.push({ op, now: w.now, on, connected, isReversed, out: { applied: applied.map((a) => ({ ranAt: a.ranAt, outcome: a.outcome.status === 'unreadable' ? null : a.outcome })), told, plan: kept, changed, removed: Object.keys(before).filter((k) => !(k in after)) } });
  };
  const check = () => {
    if (!plan) return;
    const radarIds = r.chance(0.5) ? plan.radar.courseIds.filter(() => r.chance(0.6)) : [];
    const minute = r.pick([600, 600, 1200, 1319, 1320, 359, 360, 0]);
    const body = answer(radarIds);
    const outcome = detect(plan, memory, w.now, body.startsWith('<') ? null : withNumbers(JSON.parse(body), radarIds.length), radarIds);
    const found = outcome.status === 'ok' ? outcome : null;
    if (found) memory = found.overlay;
    const said = found ? notices(plan, found.changes, held, w.now, minute) : null;
    if (said) held = said.hold;
    queue.push({ ranAt: w.now, plannedAt: w.now - 60, radarIds, body });
    steps.push({ op: 'check', now: w.now, minute, radarIds, body, out: { found: found && { news: found.changes, memory }, send: said?.send ?? null, hold: said?.hold ?? null } });
  };

  await open('open');
  for (let i = 0; i < 26; i += 1) {
    w.now += r.pick([20 * 60, 40 * 60, 2 * H, 9 * H]);
    for (let n = Math.floor(r.next() * 4); n > 0; n -= 1) change();
    if (r.chance(0.7)) check();
    else await open(ACCOUNT_PENDING_KEY in store.dump() ? 'answered' : r.chance(0.1) ? 'other-account' : 'open');
  }
  return { initial, steps };
}

async function compute() {
  return {
    shift: each(shifts, (c) => dueShift(c.from, c.to, c.zone, words)),
    leads: each(leads, changeUrl),
    configs: each(configs(), readConfig),
    releases: each(noticeCases, (c) => {
      const n = releaseNotice(c.info, c.installed, c.dismissed, c.now);
      return { kind: n.kind, requiredFrom: 'requiredFrom' in n ? (n.requiredFrom ?? null) : null };
    }),
    versions: each(['2.0.0', '1.2.0', '0.0.1', '1.100.0', '1.2.100', '1.2', '1.2.3.4', '', 'v1.2.3', '1.2.3 ', '10.99.99'], versionCodeOf),
    stories: await Promise.all(times(10, (i) => story(700 + i))),
  };
}

describe('core vectors: watching', () => {
  it('the reference still gives the stored vectors', async () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(await compute())) as Record<string, unknown[]>);
    const text = `{\n${groups.map(([name, cases]) => `"${name}": [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8')).toBe(text);
  });

  it('the stories hold every kind of news, held news, another account and unreadable answers', async () => {
    const text = JSON.stringify(await compute());
    for (const part of ['"kind":"task_added","key"', '"kind":"due_changed","key"', '"kind":"grade_feedback","key"', '"kind":"forum","key"', '"kind":"material","key"', '"kind":"task_activity","key"', 'changes_summary|', '"outcome":null', 'account_mismatch', '"hold":[{', '…']) expect(text).toContain(part);
  });
});
