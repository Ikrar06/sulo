// Golden vectors for the Kotlin core (native/core), module 2: the one gate
// every SIKOLA request passes. Besides single functions this records whole
// runs through the real client: every combination of the things that can stop
// a request (so the order of the checks is part of the answer), odd answers
// with and without the second ask, and long made-up days with a moving clock.
// No network: every answer is written here. All data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/gate.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { localDateKey } from '@sulo/core/format/time';
import { afterFailure, afterNetworkFailure, BACKOFF_KEY, backoffDelaySeconds, isBackingOff, parseRetryAfter } from '@sulo/core/moodle/backoff';
import { BUDGET_KEY, remainingQuota, reserveRequest, restKind } from '@sulo/core/moodle/budget';
import { calls, isAllowedPage, type MoodleCall } from '@sulo/core/moodle/calls';
import { batchPath, callBatchOnceMore, createMoodleClient, FRESH_CONNECTION_HEADER } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { extractSesskeyFromHtml, FALLBACK_KEY, trySesskeyFallbackFromPopup } from '@sulo/core/moodle/sesskey-fallback';
import { DOMAINS, domainOf } from '@sulo/core/net/domains';
import { createScheduler, isAllowedReadOnly, type RequestLogEntry } from '@sulo/core/net/scheduler';
import { createSessionAgeLogger, EMPTY_SESSION_AGE, medianSessionHours, onExpired, onNewSession, onSuccess, sessionAgeStats, type SessionAgeEntry, type SessionAgeState } from '@sulo/core/net/session-age';
import { statusOf } from '@sulo/core/net/tech-log';
import { isReadOnlyAttendanceUrl } from '@sulo/core/presensi/urls';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { isValidSesskey } from '@sulo/core/sesskey';
import { KNOWN_MUTATING_PATHS, READ_PATHS, SIPAKAMASE_ORIGIN } from '@sulo/core/sipakamase/allowlist';
import { isReadOnlyCourseReportUrl } from '@sulo/core/tasks/course-grades';
import { isReadOnlyAssignUrl } from '@sulo/core/tasks/grade';
import type { BackoffState, BudgetState, Clock, RequestSource } from '@sulo/core/types';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/gate.json', import.meta.url);
const BASE = 'https://sikola-v2.unhas.ac.id';
const ZONE = 'Asia/Makassar';
const NOW = Date.UTC(2026, 10, 13, 2, 0) / 1000; // Fri 13 Nov 2026, 10.00 in Makassar
const TODAY = '2026-11-13';
const MIN = 60;
const H = 3600;

/** A made-up answer of the network, small enough to write down. */
type Answer = { status: number; type: string | null; body: string; retryAfter?: string } | { fail: 'network' | 'timeout' };

function respond(a: Answer): Response {
  if ('fail' in a) throw a.fail === 'timeout' ? new DOMException('timed out', 'TimeoutError') : new TypeError('Failed to fetch');
  const bare = a.status === 204 || a.status === 304 || (a.status >= 300 && a.status < 400);
  const response = new Response(bare ? null : a.body, { status: a.status, headers: { ...(a.type === null ? {} : { 'content-type': a.type }), ...(a.retryAfter === undefined ? {} : { 'retry-after': a.retryAfter }) } });
  if (a.type === null) response.headers.delete('content-type');
  return response;
}

const JSON_TYPE = 'application/json; charset=utf-8';
const json = (body: unknown): Answer => ({ status: 200, type: JSON_TYPE, body: typeof body === 'string' ? body : JSON.stringify(body) });
const html = (body = '<html>ok</html>'): Answer => ({ status: 200, type: 'text/html; charset=utf-8', body });
const status = (code: number, retryAfter?: string): Answer => ({ status: code, type: 'text/html', body: 'x', ...(retryAfter === undefined ? {} : { retryAfter }) });
const ok = (data: unknown) => ({ error: false, data });
const err = (errorcode: string) => ({ error: true, exception: { errorcode, message: 'x' } });
const session = ok({ userid: 7, timeremaining: 100 });
const one = json([session]);
const login = json([err('servicerequireslogin')]);

interface Op {
  op: 'batch' | 'page' | 'onceMore' | 'fallback';
  calls?: MoodleCall[];
  path?: string;
  source?: RequestSource;
  withCourseList?: boolean;
  keepSession?: boolean;
}

interface Setup {
  store?: Record<string, unknown>;
  sesskey?: string | null;
  updateRequired?: boolean;
  confirm?: boolean;
  sessionAge?: boolean;
  noSessionUpdate?: boolean;
  dailyBudget?: number;
  dailyCallBudget?: number;
  random?: number;
}

/** One client over a store and a clock that the steps move. */
function world(setup: Setup) {
  const store = memoryStore(setup.store ?? {});
  let now = NOW;
  let answers: Answer[] = [];
  let sent: unknown[] = [];
  let waits = 0;
  let ended: string[] = [];
  const clock: Clock = { now: () => now, localDate: () => localDateKey(now, ZONE), localHour: () => 0 };
  const fetch = async (url: string, init?: RequestInit) => {
    const headers = new Headers(init?.headers);
    sent.push({ url, method: init?.method ?? 'GET', cookies: init?.credentials === 'include', follow: init?.redirect !== 'manual', fresh: headers.get(FRESH_CONNECTION_HEADER) === '1', type: headers.get('content-type'), body: typeof init?.body === 'string' ? (JSON.parse(init.body) as unknown) : null });
    const answer = answers.shift();
    if (!answer) throw new Error('the scenario has no answer left');
    return respond(answer);
  };
  const scheduler = createScheduler({ fetch, store, clock, random: () => setup.random ?? 1 });
  const client = createMoodleClient({
    fetch, store, clock, scheduler, baseUrl: BASE,
    getSesskey: async () => (setup.sesskey === undefined ? 'SESSKEY001' : setup.sesskey),
    dailyBudget: setup.dailyBudget, dailyCallBudget: setup.dailyCallBudget, noSessionUpdate: setup.noSessionUpdate,
    ...(setup.updateRequired === undefined ? {} : { updateRequired: async () => setup.updateRequired! }),
    ...(setup.confirm ? { confirmLogin: { wait: async () => void (waits += 1) } } : {}),
    ...(setup.sessionAge ? { sessionAge: createSessionAgeLogger(store) } : {}),
    onSessionEnded: async (why) => void ended.push(why),
  });
  return {
    store,
    async run(op: Op, given: Answer[], advance = 0) {
      now += advance;
      answers = [...given];
      sent = [];
      waits = 0;
      ended = [];
      const options = { source: op.source, withCourseList: op.withCourseList, keepSession: op.keepSession };
      const outcome =
        op.op === 'batch' ? await client.callBatch(op.calls!, options)
        : op.op === 'onceMore' ? await callBatchOnceMore(client, op.calls!, options)
        : op.op === 'page' ? await client.fetchPage(op.path!, options)
        : await trySesskeyFallbackFromPopup({ client, store, clock });
      return { outcome, sent, waits, ended };
    },
  };
}

const s = calls.sessionTimeRemaining();
const three = [s, calls.calendarActionEvents(NOW), calls.courseformatState(401)];
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

/** Every combination of what can stop a request. The first true reason in the order of the checks is the answer. */
async function refusals() {
  const cases = [];
  const budgets: Record<string, BudgetState | undefined> = {
    free: undefined,
    full: { date: TODAY, used: 150 },
    calls: { date: TODAY, used: 5, calls: 1000 },
    paused: { date: TODAY, used: 5, pausedUntil: NOW + 10 },
  };
  const ops: Op[] = [
    { op: 'batch', calls: [s] },
    { op: 'batch', calls: [s, { methodname: 'core_session_touch', args: {} }] },
    { op: 'page', path: '/my/' },
    { op: 'page', path: '/login/logout.php' },
  ];
  for (const disabled of [false, true])
    for (const expired of [false, true])
      for (const waiting of [false, true])
        for (const sesskey of ['SESSKEY001', null])
          for (const updateRequired of [false, true])
            for (const [name, budget] of Object.entries(budgets))
              for (const op of ops) {
                const store = {
                  ...(disabled ? { [REMOTE_CONFIG_KEY]: { enabled: false, minIntervalMinutes: 180, message: 'x', fetchedAt: NOW } } : {}),
                  ...(expired ? { [SESSION_KEY]: { state: 'EXPIRED', userId: 7, checkedAt: NOW - 5 } } : {}),
                  ...(waiting ? { [BACKOFF_KEY]: { failures: 1, nextAllowedAt: NOW + 10 } } : {}),
                  ...(budget ? { [BUDGET_KEY]: budget } : {}),
                };
                const setup = { store, sesskey, updateRequired };
                const w = world(setup);
                const answer = op.op === 'page' ? html() : one;
                const result = await w.run(op, [answer]);
                cases.push({ in: { setup, op, answers: [answer], budget: name }, out: { ...result, store: w.store.dump() } });
              }
  return cases;
}

const oddBatches: Answer[] = [
  json([session, ok({ events: [] }), ok('{}')]),
  json([session, ok({ events: [] }), err('requireloginerror')]),
  json([session, ok({ events: [] }), err('invalidsesskey')]),
  json([session, err('servicenotavailable')]),
  json([session, err('requireloginerror')]),
  json([session]),
  json([err('servicerequireslogin')]),
  json([err('requireloginerror'), ok({ events: [] }), ok('{}')]),
  json([err('invalidsesskey')]),
  json([err('sitepolicynotagreed')]),
  json([err('a'), err('b'), err('c')]),
  json([session, session, session, session]),
  json([]), json({}), json('null'), json('"x"'), json('12'), json(''), json('{oops'), json('[1,]'), json('[tru]'), json('[01]'), json(' [ ] '),
  json('[{"error":false,"data":1e999},{"error":false},{"error":false,"data":null}]'),
  json('[{"error":false,"data":"a\nb"}]'),
  json([{ error: false }, { error: false }, { error: false }]),
  json([{ error: 'false', data: 1 }]), json([{ error: true }]), json([{ error: true, exception: {} }]), json([{ error: true, exception: { errorcode: 5 } }]), json([{ error: true, exception: { errorcode: 'x', message: 5 } }]), json([null]), json([[]]),
  json({ error: 'x', errorcode: 'servicerequireslogin' }), json({ error: true, errorcode: 'requireloginerror' }), json({ error: 'x', errorcode: 'invalidsesskey' }), json({ error: 'x', errorcode: 'sitepolicynotagreed' }), json({ error: false, errorcode: 'invalidsesskey' }), json({ error: 'x' }), json({ error: 'x', errorcode: 5 }), json({ errorcode: 'invalidsesskey' }),
  html(), { status: 200, type: 'TEXT/HTML', body: 'x' }, { status: 200, type: null, body: '[]' }, { status: 200, type: 'text/plain', body: '[]' }, { status: 200, type: 'text/json', body: JSON.stringify([session]) },
  { status: 201, type: JSON_TYPE, body: JSON.stringify([session, session, session]) },
  status(300), status(303), status(304), status(400), status(403), status(404), status(409), status(429), status(429, '60'), status(429, String(5 * H)), status(429, String(99 * H)), status(429, 'soon'), status(429, new Date((NOW + 4 * H) * 1000).toUTCString()), status(500), status(503, '0'), status(599),
  { fail: 'network' }, { fail: 'timeout' },
];

async function answers() {
  const cases: unknown[] = [];
  const record = async (setup: Setup, op: Op, given: Answer[]) => {
    const w = world(setup);
    const result = await w.run(op, given);
    cases.push({ in: { setup, op, answers: given }, out: { ...result, store: w.store.dump() } });
  };
  for (const answer of oddBatches) {
    await record({ sessionAge: true, random: 0.5 }, { op: 'batch', calls: three, source: 'background', withCourseList: true }, [answer]);
    await record({}, { op: 'page', path: '/my/', source: 'sesskey-fallback' }, [answer]);
    // The second ask answers "log in" again, or answers fine, or does not answer.
    for (const second of [login, one, { fail: 'network' } as Answer, status(303), html(), status(503), json([err('invalidsesskey')])]) await record({ confirm: true, sessionAge: true }, { op: 'batch', calls: three, keepSession: true }, [answer, second]);
  }
  for (const second of [login, one]) await record({ confirm: true }, { op: 'page', path: '/mod/attendance/view.php?id=5&mode=1', source: 'attendance' }, [status(303), second]);
  // No call for the session itself, and one that is not first.
  for (const answer of [login, json([err('invalidsesskey')]), json([err('x')])]) await record({}, { op: 'batch', calls: [calls.courseformatState(1)] }, [answer]);
  await record({}, { op: 'batch', calls: [calls.courseformatState(1), s] }, [json([ok('{}'), err('requireloginerror')])]);
  // The second ask is budgeted too: the first one took the last request.
  await record({ confirm: true, dailyBudget: 1 }, { op: 'batch', calls: [s] }, [login, login]);
  await record({ noSessionUpdate: false }, { op: 'batch', calls: [s] }, [one]);
  await record({ dailyCallBudget: 2 }, { op: 'batch', calls: three }, []);
  await record({}, { op: 'batch', calls: [] }, []);
  await record({ store: { [BACKOFF_KEY]: { failures: 2, nextAllowedAt: NOW } } }, { op: 'batch', calls: [s] }, [one]);
  await record({ store: { [BACKOFF_KEY]: { failures: 0, nextAllowedAt: NOW - 1, network: 1 } } }, { op: 'batch', calls: [s] }, [status(404)]);
  // Moodle stopped the batch at an error: the rest once more, in one extra request at most.
  const stopped = json([session, err('servicenotavailable')]);
  const five = [...three, calls.popupNotifications(7), calls.enrolledCourses()];
  for (const given of [[json(five.map(() => session))], [stopped, json([session, ok('a'), ok('b'), ok('c')])], [stopped, json([session, err('x')])], [stopped, { fail: 'network' } as Answer], [stopped, json([session, ok('a'), ok('b')])], [login], [json([err('x')]), json(five.map(() => session))]]) await record({}, { op: 'onceMore', calls: five, source: 'manual', keepSession: true }, given);
  const my = html('<script>M.cfg = {"wwwroot":"x","sesskey":"SESSKEY001","themerev":"1"};</script>');
  for (const given of [[my], [html('<form></form>')], [html('"sesskey":"<x>"')], [status(303)], [status(503)], [{ fail: 'timeout' } as Answer]]) await record({ sesskey: null }, { op: 'fallback' }, given);
  for (const [age, given] of [[6 * H, [my]], [6 * H - 1, []]] as [number, Answer[]][]) await record({ store: { [FALLBACK_KEY]: { lastPopupAttemptAt: NOW - age } } }, { op: 'fallback' }, given);
  await record({ store: { [SESSION_KEY]: { state: 'EXPIRED', userId: 7, checkedAt: 1 } } }, { op: 'fallback' }, []);
  return cases;
}

/** The same small generator in every run: the days below never change by themselves. */
function seeded(seed: number): () => number {
  let a = seed;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4_294_967_296;
  };
}

/** Long made-up days: bursts, quiet hours, failures, and midnight in between. */
async function days() {
  const runs = [];
  for (const [seed, failing] of [[1, 0.02], [2, 0.15], [3, 0], [4, 0.4]] as [number, number][]) {
    const next = seeded(seed);
    const setup: Setup = { confirm: seed % 2 === 0, sessionAge: true, random: next() };
    const w = world(setup);
    const steps = [];
    for (let i = 0; i < 400; i += 1) {
      const pause = next();
      const advance = Math.floor(pause < 0.75 ? next() * 60 : pause < 0.97 ? next() * 900 : next() * 8 * H);
      const page = next() < 0.25;
      const op: Op = page
        ? { op: 'page', path: next() < 0.5 ? '/grade/report/user/index.php?id=5' : '/mod/attendance/view.php?id=5&mode=1', source: next() < 0.6 ? 'assign' : 'attendance' }
        : { op: 'batch', calls: Array.from({ length: 1 + Math.floor(next() * 9) }, (_, k) => (k === 0 ? s : calls.courseformatState(k))), source: next() < 0.5 ? 'manual' : 'background', withCourseList: next() < 0.2 };
      const good: Answer = page ? html() : json([...op.calls!].map(() => session));
      const bad = [status(503), status(429, String(Math.floor(next() * 5 * H))), { fail: 'network' }, { fail: 'timeout' }, status(404)] as Answer[];
      const given = [next() < failing ? bad[Math.floor(next() * bad.length)]! : good, one];
      const result = await w.run(op, given, advance);
      const dump = w.store.dump();
      steps.push({ advance, op, answers: given, out: { kind: result.outcome.kind, reason: (result.outcome as { reason?: string }).reason ?? null, sent: result.sent.length, budget: dump[BUDGET_KEY] ?? null, backoff: dump[BACKOFF_KEY] ?? null } });
    }
    runs.push({ setup, steps });
  }
  return runs;
}

async function reservations() {
  const states: (BudgetState | null)[] = [
    null,
    { date: '2026-11-12', used: 150, calls: 1000, pausedUntil: NOW + 100, recent: [NOW - 1] },
    { date: TODAY, used: 149 }, { date: TODAY, used: 150 }, { date: TODAY, used: 151 },
    { date: TODAY, used: 5, calls: 996 }, { date: TODAY, used: 5, calls: 997 }, { date: TODAY, used: 5, calls: 998 }, { date: TODAY, used: 5, calls: 0 },
    { date: TODAY, used: 5, pausedUntil: NOW }, { date: TODAY, used: 5, pausedUntil: NOW + 1 },
    { date: TODAY, used: 20, recent: Array.from({ length: 9 }, (_, i) => NOW - i) },
    { date: TODAY, used: 20, recent: Array.from({ length: 10 }, (_, i) => NOW - i) },
    { date: TODAY, used: 20, recent: [NOW - 299, NOW - 300, NOW - 301, ...Array.from({ length: 9 }, () => NOW)] },
    { date: TODAY, used: 20, recent: [NOW - 300, NOW - 301, ...Array.from({ length: 9 }, () => NOW)] },
    { date: TODAY, used: 20, bySource: { manual: 4, watch: 7 }, withCourseList: 1, calls: 40, recent: [NOW - 400, NOW - 100], pausedUntil: NOW - 5 },
  ];
  const cases = [];
  for (const state of states)
    for (const source of ['manual', 'assign', 'sesskey-fallback'] as RequestSource[])
      for (const count of [0, 3]) {
        const store = memoryStore(state ? { [BUDGET_KEY]: state } : {});
        const clock: Clock = { now: () => NOW, localDate: () => localDateKey(NOW, ZONE), localHour: () => 10 };
        const allowed = await reserveRequest(store, clock, undefined, source, count === 3, count);
        cases.push({ in: { state, source, calls: count, withCourseList: count === 3 }, out: { ok: allowed, state: (await store.get(BUDGET_KEY)) ?? null } });
      }
  return cases;
}

const urls = [
  `${BASE}/lib/ajax/service.php?sesskey=SESSKEY999`, `${BASE}`, 'https://ikrar06.github.io/sulo-data/config.json', 'https://api.neosia.unhas.ac.id/x', 'https://neosia.unhas.ac.id/', 'https://sipakamase.unhas.ac.id/cklaim/content',
  'https://sipakamase.unhas.ac.id.contoh.test/', 'https://sikola-v2.unhas.ac.id.contoh.test/', 'http://sikola-v2.unhas.ac.id/', 'https://x.sikola-v2.unhas.ac.id/', 'https://sikola-v2.unhas.ac.id:8443/', 'not a url', '', '//sikola-v2.unhas.ac.id/', 'ftp://sikola-v2.unhas.ac.id/', 'HTTPS://SIKOLA-V2.UNHAS.AC.ID/my/',
];

const pages = [
  '/my/', '/my/?x=1', '/my', '/my/index.php', '/MY/', '//contoh.test/my/', 'https://contoh.test/my/', '/login/logout.php', '/mod/quiz/view.php?id=1', '/mod/quiz/attempt.php?attempt=1', '/grade/report/overview/index.php', '/grade/report/grader/index.php?id=401',
  ...['', '?id=5', '?id=5&mode=1', '?id=5&view=5', '?mode=1', '?id=x', '?id=', '?id=5&id=6', '?id=5&take=1', '?id=5&sesskey=abc', '?id=5&x=1', '?id=5&mode=-1', '?id=5&%6dode=1', '?id=5&status=1', '?id=123456789012', '?id=5&view=5#a', '?ID=5', '?&id=5&&', '?id=5&view=self'].map((q) => `/mod/attendance/view.php${q}`),
  '/mod/attendance/take.php?id=5', '/mod/attendance/sessions.php?id=5', '/mod/attendance/attendance.php?sessid=1',
  ...['', '?id=5', '?id=0', '?id=00', '?id=007', '?id=x', '?id=5&action=editsubmission', '?id=5&sesskey=abc', '?action=grading', '?id=1234567890', '?id=12345678901', '?id=5&id=5', '?id=%35', '?id=5+', '?userid=9'].flatMap((q) => [`/mod/assign/view.php${q}`, `/grade/report/user/index.php${q}`]),
  '/grade/report/user/index.php?id=401&userid=9',
];

const readOnly = [
  ...READ_PATHS.map((p) => ({ url: `${SIPAKAMASE_ORIGIN}${p}`, method: 'GET', body: null as string | null })),
  ...KNOWN_MUTATING_PATHS.map((p) => ({ url: `${SIPAKAMASE_ORIGIN}${p}`, method: 'GET', body: null })),
  ...['?x=1', '#a', '/', '/x.y'].map((tail) => ({ url: `${SIPAKAMASE_ORIGIN}${READ_PATHS[0]}${tail}`, method: 'GET', body: null })),
  { url: `${SIPAKAMASE_ORIGIN}${READ_PATHS[0].toUpperCase()}`, method: 'GET', body: null },
  { url: `${SIPAKAMASE_ORIGIN}${READ_PATHS[0]}`, method: 'POST', body: null },
  { url: `${SIPAKAMASE_ORIGIN}${READ_PATHS[0]}`, method: 'GET', body: 'a=1' },
];

/** The scheduler alone: the fixed options of every domain, and what the development log may hold. */
async function domainRuns() {
  const cases = [];
  for (const [domain, url] of [['sikola', urls[0]!], ['sulo-data', urls[2]!], ['sipakamase', urls[5]!], ['neosia', urls[3]!], ['sikola', urls[2]!], ['sipakamase', `${SIPAKAMASE_ORIGIN}/logout`]] as [keyof typeof DOMAINS, string][])
    for (const answer of [json({ a: 1 }), status(503), status(303), { fail: 'network' } as Answer]) {
      const store = memoryStore();
      const log: RequestLogEntry[] = [];
      const sent: unknown[] = [];
      const clock: Clock = { now: () => NOW, localDate: () => TODAY, localHour: () => 10 };
      const scheduler = createScheduler({ store, clock, onRequest: (e) => void log.push(e), fetch: async (input, init) => { sent.push({ url: input, cookies: init?.credentials === 'include', follow: init?.redirect !== 'manual', cache: init?.cache ?? null }); return respond(answer); } });
      const result = await scheduler.request(domain, url, { method: 'GET' }, { trigger: 'uji', calls: 2 });
      cases.push({ in: { domain, url, answer }, out: { kind: result.kind, reason: result.kind === 'refused' ? result.reason : null, status: result.kind === 'http_error' ? result.status : result.kind === 'response' ? result.response.status : null, sent, log, store: store.dump() } });
    }
  return cases;
}

const age = (over: Partial<SessionAgeState>): SessionAgeState => ({ ...EMPTY_SESSION_AGE, ...over });
const entry = (last: number, start: number | null): SessionAgeEntry => ({ expiredDetectedAt: NOW - last, sejakSuksesTerakhirMenit: last, sejakMulaiSesiMenit: start });
const ages = [
  age({}), age({ lastSuccessAt: NOW - 90, sessionStartAt: NOW - 6000, newSession: false }), age({ lastSuccessAt: NOW - 89, sessionStartAt: null, newSession: false }), age({ lastSuccessAt: NOW + 50, sessionStartAt: NOW - 150, newSession: false }),
  age({ lastSuccessAt: NOW - 90, sessionStartAt: NOW - 6000, newSession: false, expiryLogged: true }), age({ lastSuccessAt: NOW - 90, sessionStartAt: NOW - 90, newSession: false, entries: Array.from({ length: 30 }, (_, i) => entry(i, null)) }),
];
const entryLists = [[], [entry(30, null)], [entry(30, 120), entry(10, null), entry(50, 480), entry(5, 300)], [entry(30, 100), entry(10, 200)], [entry(30, 100), entry(10, 200), entry(50, 7)]];

async function build() {
  const randoms = [0, 0.25, 0.5, 1, 7, -1];
  const backoffs: BackoffState[] = [{ failures: 0, nextAllowedAt: 0 }, { failures: 1, nextAllowedAt: NOW }, { failures: 2, nextAllowedAt: NOW }, { failures: 3, nextAllowedAt: NOW }, { failures: 9, nextAllowedAt: NOW + 1 }, { failures: 0, nextAllowedAt: NOW + 1, network: 1 }, { failures: 0, nextAllowedAt: NOW, network: 2 }, { failures: 1, nextAllowedAt: 0, network: 3 }, { failures: 0, nextAllowedAt: NOW + 5 }];
  return {
    backoffDelay: each([-1, 0, 1, 2, 3, 4, 5, 9], backoffDelaySeconds),
    retryAfter: each([null, '', '120', ' 120 ', '0', 'soon', '99999999', new Date((NOW + 600) * 1000).toUTCString(), new Date((NOW - 600) * 1000).toUTCString()], (h) => parseRetryAfter(h, NOW)),
    afterFailure: each(backoffs.flatMap((state) => randoms.flatMap((random) => [null, 0, 60, 10 * H, 99 * H].map((retryAfter) => ({ state, random, retryAfter })))), (i) => afterFailure(i.state, NOW, i.retryAfter, () => i.random)),
    afterNetworkFailure: each(backoffs.flatMap((state) => randoms.map((random) => ({ state, random }))), (i) => afterNetworkFailure(i.state, NOW, () => i.random)),
    backingOff: each([...backoffs, { failures: 1, nextAllowedAt: NOW + 24 * H }, { failures: 1, nextAllowedAt: NOW + 96 * H }], (state) => isBackingOff(state, NOW)),
    reservations: await reservations(),
    quota: each([{ date: TODAY, used: 0 }, { date: TODAY, used: 149, calls: 999 }, { date: TODAY, used: 200, calls: 2000 }, { date: TODAY, used: 20, pausedUntil: NOW + 1 }, { date: TODAY, used: 20, pausedUntil: NOW }] as BudgetState[], (state) => ({ ...remainingQuota(state), rest: restKind(state, NOW) })),
    calls: [three, [calls.popupNotifications(7), calls.popupNotifications(7, 10), calls.enrolledCourses(), calls.enrolledCourses('inprogress')]].flat(),
    batchPath: each(['SESSKEY001', 'a b&c=d/é+'], (key) => [batchPath(key), batchPath(key, false)]),
    domainOf: each(urls, domainOf),
    pages: each(pages, (path) => {
      const pathname = new URL(path, BASE).pathname;
      if (new URL(path, BASE).origin !== BASE || !isAllowedPage(pathname)) return false;
      return pathname === '/mod/attendance/view.php' ? isReadOnlyAttendanceUrl(path) : pathname === '/mod/assign/view.php' ? isReadOnlyAssignUrl(path) : pathname === '/grade/report/user/index.php' ? isReadOnlyCourseReportUrl(path) : true;
    }),
    readOnly: each(readOnly, (r) => isAllowedReadOnly(r.url, { method: r.method, ...(r.body === null ? {} : { body: r.body }) }, READ_PATHS)),
    domainRuns: await domainRuns(),
    sesskey: each(['SESSKEY001', 'abc12345', 'abc1234', 'a'.repeat(32), 'a'.repeat(33), 'abc 12345', 'abcdéfgh1', 'SESSKEY001\n', ''], isValidSesskey),
    sesskeyInHtml: each(['"sesskey":"SESSKEY001"', '"sesskey":"<x>","sesskey":"SESSKEY001"', '"sesskey": "SESSKEY001"', '"sesskey":""', '"sesskey":"SESSKEY001', ''], extractSesskeyFromHtml),
    statusOf: each([{ kind: 'ok' }, { kind: 'refused', reason: 'BACKING_OFF' }, { kind: 'http_error', status: 403 }, { kind: 'http_error', status: 99 }, { kind: 'http_error', status: 600 }, { kind: 'timeout' }], statusOf),
    sessionAge: each(ages, (state) => ({ success: onSuccess(state, NOW), expired: onExpired(state, NOW), fresh: onNewSession(state) })),
    sessionAgeStats: each(entryLists, (list) => ({ ...sessionAgeStats(list), hours: medianSessionHours(list) })),
    refusals: await refusals(),
    answers: await answers(),
    days: await days(),
  };
}

/** One case per line, so a changed answer is one changed line. */
const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('golden vectors for the Kotlin core: the gate', () => {
  it('TypeScript still answers what the file says', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(JSON.parse(text));
  });
});
