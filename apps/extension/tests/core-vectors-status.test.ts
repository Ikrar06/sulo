// Golden vectors for the Kotlin core (native/core), module 12: the daily config, the ask for feedback, and which status
// line wins. Everything here is invented. Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/status.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { answerAsk, askFrom, askNow, askVerdict, ASK_STATE_KEY, FIRST_OPENED_KEY, noteStart } from '@sulo/core/feedback/ask';
import { createScheduler } from '@sulo/core/net/scheduler';
import { fetchSlotHour } from '@sulo/core/remote/fetch-public';
import { DEFAULT_REMOTE_CONFIG, REMOTE_CONFIG_FILE_KEY, REMOTE_CONFIG_KEY, refreshRemoteConfig } from '@sulo/core/remote/remote-config';
import { isStale } from '@sulo/core/staleness';
import { bannerFor, type PopupInput } from '@sulo/core/view/popup-view';
import { refreshFeedback } from '@sulo/core/view/refresh-feedback';
import type { RemoteConfig } from '@sulo/core/types';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/status.json', import.meta.url);
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));
const times = <T,>(n: number, make: (i: number) => T): T[] => Array.from({ length: n }, (_, i) => make(i));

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
const r = randomFrom(1212);
const NOW = 1_800_000_000;
const H = 3600;
const DAY = 24 * H;

// --- The config file.
const config = { enabled: true, minIntervalMinutes: 120, message: '', mobile: { backgroundKeepAlive: { enabled: true, dayMinutes: 20 }, attendanceScan: { enabled: true } } };
const file = (more: object) => ({ status: 200, body: JSON.stringify({ ...config, ...more }) });
const answers = [
  { ...file({}), modified: 'Thu, 01 Jul 2027 00:00:00 GMT' }, file({}), file({ enabled: false, message: 'Sulo istirahat dulu.' }), file({ write: { completion: { enabled: true } }, sources: { sipakamase: { enabled: true } } }),
  file({ announcement: { id: 'contoh-1' }, laman: 1 }), file({ enabled: 'ya' }), file({ mobile: { backgroundKeepAlive: { enabled: 1 } } }), { status: 200, body: '<html>' }, { status: 304, body: '' }, { status: 503, body: 'x' }, { status: 0, body: '' },
];
const configStories = times(60, () => ({
  random: r.pick([0, 0.3, 0.999]),
  steps: times(8, () => ({ wait: r.pick([0, H - 1, H, 5 * H, 23 * H, 24 * H, 30 * H, 49 * H]), opened: r.chance(0.5), answer: r.pick(answers.map((_, i) => i)) })),
}));

async function playConfig(story: (typeof configStories)[number]) {
  let now = NOW;
  let answer: { status: number; body: string; modified?: string } = answers[0]!;
  let sent = 0;
  const store = memoryStore({});
  const clock = { now: () => now, localHour: () => Number(new Intl.DateTimeFormat('en-GB', { hour: '2-digit', hourCycle: 'h23', timeZone: 'Asia/Makassar' }).format(now * 1000)), localDate: () => '' } as never;
  const scheduler = createScheduler({
    fetch: (async () => {
      sent += 1;
      if (answer.status === 0) throw new TypeError('offline');
      return new Response(answer.status === 304 ? null : answer.body, { status: answer.status, headers: answer.modified ? { 'Last-Modified': answer.modified } : {} });
    }) as never,
    store, clock, random: () => 1,
  });
  const out = [];
  for (const step of story.steps) {
    now += step.wait;
    answer = answers[step.answer]!;
    const slot = await fetchSlotHour(store, () => story.random);
    const inForce = await refreshRemoteConfig({ scheduler, store, clock, url: 'https://ikrar06.github.io/sulo-data/config.json', fetchSlotHour: slot, minGapHours: step.opened ? 1 : undefined });
    out.push({ sent, inForce, state: (await store.get(REMOTE_CONFIG_FILE_KEY)) ?? null, stored: (await store.get(REMOTE_CONFIG_KEY)) ?? null });
  }
  return out;
}

// --- The ask.
const text = { id: ' Ada waktu? ', en: 'Got a minute?' };
const announcements: unknown[] = [
  null, 'a', [], {}, 3, true, { id: 'a' }, { id: 'contoh-1', text }, { id: 1 }, { id: null }, { id: '' }, { id: '-a' }, { id: 'a-' }, { id: 'A' }, { id: 'a_b' }, { id: 'a\n' }, { id: 'é' }, { id: '9' }, { id: 'x'.repeat(40) }, { id: 'x'.repeat(41) },
  ...[null, 'x', [], {}, { id: 'x' }, { en: 'x' }, { id: 'x', en: 1 }, { id: '', en: 'x' }, { id: ' \u00a0', en: 'x' }, { id: 'x', en: ' ' }, { id: 'x'.repeat(240), en: 'x' }, { id: 'x'.repeat(241), en: 'x' }, { id: 'x', en: `${'x'.repeat(239)}  ` }, { ...text, more: 1 }].map((t) => ({ id: 'b', text: t })),
];
const booleans = [false, true];
const firsts = [null, { at: NOW - 3 * DAY, existing: false }, { at: NOW - 3 * DAY + 1, existing: false }, { at: NOW, existing: true }];
const past = [null, { laterAt: null, laters: 0, done: false }, { laterAt: null, laters: 0, done: true }, { laterAt: NOW - 3 * DAY, laters: 1, done: false }, { laterAt: NOW - 3 * DAY + 1, laters: 1, done: false }, { laterAt: NOW - 9 * DAY, laters: 2, done: true }];
const verdicts = booleans.flatMap((ask) => firsts.flatMap((first) => past.flatMap((answer) => booleans.flatMap((onboarded) => booleans.flatMap((releaseNotice) => booleans.map((problem) => ({ ask, first, answer, onboarded, releaseNotice, problem })))))));

const kept = [
  {}, { [ASK_STATE_KEY]: { a: { laterAt: 'x', laters: 1, done: true }, b: { laterAt: null, laters: 0, done: true }, 'B!': { laterAt: null, laters: 0, done: true }, c: null } }, { [ASK_STATE_KEY]: [] },
  { 'global:currentUser': 5, 'u:5:sync': { lastSyncAt: NOW - 9, lastCourseListAt: null } }, { 'global:currentUser': 5, 'u:5:sync': { lastSyncAt: null, lastCourseListAt: null } }, { [FIRST_OPENED_KEY]: { at: 'x' } }, { [FIRST_OPENED_KEY]: { at: 7, existing: false } },
];
const askStories = times(70, (i) => ({
  kept: i % kept.length,
  steps: times(9, () => ({ wait: r.pick([0, H, DAY, 2 * DAY, 3 * DAY]), id: r.pick(['a', 'a', 'a', 'b', null]), start: r.chance(0.4), problem: r.chance(0.1), reply: r.pick([null, null, 'opened', 'later', 'later', 'never'] as const) })),
}));

async function playAsk(story: (typeof askStories)[number]) {
  let now = NOW;
  const store = memoryStore(kept[story.kept]);
  const out = [];
  for (const step of story.steps) {
    now += step.wait;
    await store.set(REMOTE_CONFIG_KEY, { ...DEFAULT_REMOTE_CONFIG, ...(step.id ? { announcement: { id: step.id } } : {}) });
    if (step.start) await noteStart(store, now);
    const { verdict } = await askNow(store, now, { onboarded: true, releaseNotice: false, problem: step.problem });
    if (step.reply && step.id) await answerAsk(store, step.id, step.reply, now);
    out.push({ verdict, state: (await store.get(ASK_STATE_KEY)) ?? null, first: (await store.get(FIRST_OPENED_KEY)) ?? null });
  }
  return out;
}

// --- The status line: every state on its own over the ones below it, then any mix.
const quiet = { enabled: true, session: 'OK', outcome: 'ok', date: '2027-01-15', used: 0, calls: null as number | null, lastSyncAt: NOW as number | null, online: true, syncing: false, notifications: true };
const turns: Partial<typeof quiet>[] = [
  { enabled: false }, { session: 'EXPIRED' }, { online: false }, { session: 'OFFLINE' }, { outcome: 'offline' }, { syncing: true }, { outcome: 'parser_broken' }, { outcome: 'sikola_action_needed' },
  { used: 150 }, { used: 149 }, { calls: 1000 }, { calls: 999 }, { used: 80 }, { used: 79 }, { lastSyncAt: NOW - 12 * H }, { lastSyncAt: NOW - 12 * H - 1 }, { lastSyncAt: null }, { lastSyncAt: 0 }, { notifications: false }, { date: '2027-01-14' }, { session: 'UNKNOWN' }, { outcome: 'server_error' }, { outcome: 'none' },
];
const states = [quiet, ...turns.map((t) => ({ ...quiet, ...t })), ...turns.flatMap((a, i) => turns.slice(i + 1).map((b) => ({ ...quiet, ...b, ...a }))), ...times(300, () => Object.assign({}, quiet, r.pick(turns), r.pick(turns), r.pick(turns), r.pick(turns)))];

function line(s: typeof quiet) {
  const input = {
    remoteConfig: { ...DEFAULT_REMOTE_CONFIG, enabled: s.enabled } as RemoteConfig, session: s.session, syncStatus: { lastAttemptAt: null, lastOutcome: s.outcome === 'none' ? null : { status: s.outcome } }, budget: { date: s.date, used: s.used, ...(s.calls === null ? {} : { calls: s.calls }) },
    user: { sync: { lastSyncAt: s.lastSyncAt } }, now: NOW, timeZone: 'Asia/Makassar', online: s.online, syncing: s.syncing, notificationsAllowed: s.notifications,
  } as unknown as PopupInput;
  return bannerFor(input, isStale(s.lastSyncAt, NOW))?.kind ?? null;
}

const taps = ['FRESH', 'BUDGET_EXHAUSTED', 'BACKING_OFF', 'SESSION_EXPIRED', 'BUSY', null].flatMap((reason) => [null, NOW, NOW - 12 * H + 1, NOW - 12 * H].map((lastSyncAt) => ({ reason, lastSyncAt })));

async function compute() {
  return {
    answers,
    configs: await Promise.all(configStories.map(async (story) => ({ in: story, out: await playConfig(story) }))),
    asks: each(announcements, (announcement) => {
      const ask = askFrom({ announcement });
      return ask && { id: ask.id, text: ask.text };
    }),
    verdicts: each(verdicts, (v) => askVerdict({ ask: v.ask ? { id: 'a', store: false, text: null } : null, state: v.answer ? { a: v.answer } : {}, first: v.first, now: NOW, onboarded: v.onboarded, releaseNotice: v.releaseNotice, problem: v.problem })),
    kept,
    askStories: await Promise.all(askStories.map(async (story) => ({ in: story, out: await playAsk(story) }))),
    lines: each(states, line),
    taps: each(taps, ({ reason, lastSyncAt }) => refreshFeedback((reason ? { status: 'skipped', reason } : { status: 'ok', at: NOW, tasks: 1, courseListFetched: false }) as never, lastSyncAt, NOW) !== null),
  };
}

describe('core vectors: status', () => {
  it('the reference still gives the stored vectors', async () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(await compute())) as Record<string, unknown>);
    const written = (value: unknown) => (Array.isArray(value) ? `[\n${value.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(value));
    const content = `{\n${groups.map(([name, cases]) => `"${name}": ${written(cases)}`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, content);
    expect(readFileSync(FILE, 'utf8')).toBe(content);
  });
});
