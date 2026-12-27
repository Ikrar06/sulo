// Golden vectors for the Kotlin core (native/core), module 11: SIPAKAMASE's pages and the MKPK card.
// Every page is an invented fixture; the stories run against a server that is only a function here.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/sipakamase.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import type { Kegiatan } from '@sulo/core/calendar/schema';
import { MKPK_COURSES, facultyLetter, isK23Code, mkpkCourse } from '@sulo/core/mkpk/codes';
import { estimateLoad } from '@sulo/core/mkpk/load';
import { mkpkNotices } from '@sulo/core/mkpk/notices';
import { mkpkProgress } from '@sulo/core/mkpk/progress';
import { mkpkReminders } from '@sulo/core/mkpk/reminders';
import { summarizeSipakamase } from '@sulo/core/mkpk/sipakamase-summary';
import { summarizeTranscript, type MkpkTranscript } from '@sulo/core/mkpk/transcript';
import type { Snapshots } from '@sulo/core/neosia/store';
import { createScheduler } from '@sulo/core/net/scheduler';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { sourcesFrom } from '@sulo/core/remote/sources';
import { localParts } from '@sulo/core/reminders/zoned';
import { readHtml } from '@sulo/core/sipakamase/client';
import { keeperRuns, readConnection, transition, writeConnection } from '@sulo/core/sipakamase/connection';
import { mkpkCardShown, showSipakamaseInvite } from '@sulo/core/sipakamase/invite';
import { foldWorker, ownReadsToday, readKeeper, writeKeeper, type WorkerKeep } from '@sulo/core/sipakamase/keeper';
import { disableSipakamase, enableSipakamase, readSipakamaseModule, type ModuleDeps } from '@sulo/core/sipakamase/module';
import { idlePause, keep, refresh, type SipakamaseDeps } from '@sulo/core/sipakamase/run';
import { keepPace, noteSession, readSessionLog } from '@sulo/core/sipakamase/session-log';
import { activities, EMPTY_DATA, FRAGMENT_PATH, FRAGMENTS, type FragmentId, type SipakamaseData } from '@sulo/core/sipakamase/store';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/sipakamase.json', import.meta.url);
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
const times = <T,>(n: number, make: (i: number) => T): T[] => Array.from({ length: n }, (_, i) => make(i));
const r = randomFrom(111);
const some = <T,>(max: number, make: () => T): T[] => times(Math.floor(r.next() * (max + 1)), make);

// --- The pages, with one piece of markup changed.
const fixture = (name: string) => readFileSync(new URL(`../fixtures/synthetic/sipakamase/${name}.html`, import.meta.url), 'utf8');
const PAGES: Record<string, string> = {
  running: fixture('kegiatan'), history: fixture('riwayat'), courses: fixture('matakuliah'), claim: fixture('klaim'), conversions: fixture('rekappoin'),
  login: '<html><body><form method="post"><input name="nama"><input type="PASSWORD" name="sandi"></form></body></html>',
  empty: '',
  noClaims: '<div>Matakuliah MKPK/MBKM yang  dilulusi</div><p>Matakuliah yang diprogramkan</p>',
  noConversions: '<ul><li>Matakuliah MKPK yang direkognisi</li></ul>',
  noRows: '<table><tr><th>Lain</th></tr></table><table><tbody><tr><th>Aksi</th><th>#</th><th>Semester</th><th>BASIS</th><th>Kegiatan</th><th>Nama  Kegiatan</th><th>Nilai</th><th>Status</th></tr></tbody></table>',
  noPassed: '<ul><li>Daftar MK yang dilulusi.</li></ul>',
};
interface Edit { at: number; op: 'drop' | 'twice' | 'set'; text?: string }
const piecesOf = (html: string) => html.match(/<[^>]+>|[^<]+/g) ?? [];
function edited(page: string, edits: readonly Edit[]): string {
  const pieces = piecesOf(PAGES[page]!);
  for (const e of edits) pieces[e.at] = e.op === 'drop' ? '' : e.op === 'twice' ? pieces[e.at]! + pieces[e.at]! : e.text!;
  return pieces.join('');
}
const odd = ['', ' ', '-', '–', '2', '2,5', '1.2.3', '0,5 dari 3', 'Selesai', ' terlaksana ', 'Menunggu', 'Magang/Studi Independen', 'Publikasi  Ilmiah', 'Pengembangan Minat dan Bakat', 'SUDAH', 'Belum Dikirim', 'tidak', 'Reguler', 'mkpk/mbkm', 'Riset (20)', 'Riset(3)', 'Riset (100)', 'SKS YANG belum dikonversi 1 dari 2', 'SKS yang belum dikonversi : 1,5 dari 2,5', 'a&amp;b', '<br>', '<input type="password">', '<table>', '</table>', '<th>Baru</th>', '<li>', '</ul>', '<small>Kegiatan</small>', 'x'.repeat(160), 'y'.repeat(161)];
const pages = [
  ...FRAGMENTS.flatMap((fragment) => Object.keys(PAGES).map((page) => ({ fragment, page, edits: [] as Edit[] }))),
  ...FRAGMENTS.flatMap((fragment) => {
    const count = piecesOf(PAGES[fragment]!).length;
    const texts = piecesOf(PAGES[fragment]!).flatMap((p, i) => (!p.startsWith('<') && p.trim() !== '' ? [i] : []));
    return times(100, () => {
      const at = r.chance(0.7) ? r.pick(texts) : Math.floor(r.next() * count);
      const op = r.pick(['drop', 'twice', 'set', 'set', 'set', 'set'] as const);
      return { fragment, page: fragment as string, edits: [op === 'set' ? { at, op, text: r.pick(odd) } : { at, op }] };
    });
  }),
];
const answerOf = (fragment: FragmentId, html: string) => {
  const read = readHtml(fragment, html);
  return read.kind === 'ok' ? { kind: read.kind, data: read.value.data } : { kind: read.kind };
};

// --- Codes, the transcript and the progress of the card.
const codes = [...MKPK_COURSES.map((c) => c.code), '23U02139903', ' 23u02139903 ', '24U02130102', '23U02139900', '23U03130102', '23D12130902', '22D12130902', '89D12130902', '90D12130902', '23D1213090', '123', '', null, 'x23U02130102'];
const code = () => (r.chance(0.6) ? r.pick(MKPK_COURSES).code : r.pick(codes));
const NAMES = ['Manajemen Kegiatan', 'manajemen  kegiatan', 'Empati Sosial', 'Pemecahan Masalah', 'Etika Profesi', 'Zakat', 'Étika', ' ', null];
const row = () => ({ kode_mata_kuliah: code(), nama_mata_kuliah: r.pick(NAMES), nilai_huruf: r.pick(['A', 'a-', 'B+', 'E', 'T', 'k', '', null, 'D']), sks: r.pick([2, 2, 3, '2', '2,5', '-1', null, 0]), is_used: r.pick([true, true, true, 1, false, 0, '0', 'false', null]) });
const transcripts = [null, 3, {}, { transkrip: null }, { transkrip: {} }, { transkrip: [] }, { transkrip: [3, null, []] }, ...times(120, () => ({ transkrip: some(7, row) }))];
const letters = [{}, { D: 2 }, { D: 3 }, { U: 9, D: 2 }, { C: 3 }, { N: 5, D: 4 }, { D: 4, C: 4 }, { O: 9 }, { Q: 3, D: 1 }, { X: 5 }, { D: 3, C: 0 }, { R: 2, U: 5, K: 1 }];

const lineNow = () => ({ mata_kuliah: r.chance(0.05) ? null : { kode: code(), nama_resmi: r.pick(NAMES), nama_singkat: r.pick(['SINGKAT', null]) }, sks: r.pick([2, 3, 0, -1, '4', null, 1.5]), is_batal: r.pick([false, false, false, null, 0, true, 1, '1', 'true']) });
const snapshotOf = (endpoint: string, data: unknown) => ({ endpoint, v: 2, data, changedAt: 5, seenAt: 7, unknownShapeAt: null });
const states = times(150, () => {
  const snapshots: Record<string, unknown> = {};
  if (r.chance(0.85)) snapshots.belanja_krs = snapshotOf('belanja_krs', r.chance(0.08) ? {} : { kartu_rencana_studi: { kelas_kuliahs: some(5, lineNow) } });
  if (r.chance(0.7)) snapshots.kelas_kuliah_tersedia = snapshotOf('kelas_kuliah_tersedia', { semesters: { 4: some(4, lineNow), 5: some(3, lineNow) } });
  return { snapshots, transcript: r.chance(0.8) ? summarizeTranscript({ transkrip: some(6, row) } as never, 9) : null };
});
const progressOf = (s: (typeof states)[number]) => mkpkProgress(s.snapshots as Snapshots, structuredClone(s.transcript) as MkpkTranscript | null);

// --- What the card says of both.
const name = () => r.pick(['Manajemen Kegiatan', 'manajemen  KEGIATAN', 'Empati Sosial', 'Pemecahan Masalah', 'Lomba Esai', 'lomba esai', 'Panitia']);
const activity = () => ({ semester: 'Awal', basis: 'kompetisi', kind: 'Lomba', name: name(), status: r.pick(['planned', 'done', 'finished', 'unknown']), statusText: r.pick(['Terencana', 'Selesai']), hasCompanion: r.pick([true, false, null]), hasScore: false });
const collected = () => ({ name: name(), sks: 2, collected: 1.25 });
const parts = () => ({
  ...(r.chance(0.7) ? { running: some(3, activity) } : {}),
  ...(r.chance(0.6) ? { history: some(2, activity) } : {}),
  ...(r.chance(0.7) ? { courses: { passed: some(3, collected), notPassed: some(1, collected) } } : {}),
  ...(r.chance(0.7) ? { claim: { passed: some(3, () => ({ code: r.pick([r.pick(MKPK_COURSES).code, null]), name: name(), sks: r.pick([2, 3, 0.1]), inNeosia: r.pick([true, false, null]) })), programmed: [] } } : {}),
  ...(r.chance(0.7) ? { conversions: some(4, () => ({ name: name(), sksTotal: 3.2, sksUnconverted: r.pick([0, 0.58, 0.92, 0.1, 0.2]) })) } : {}),
});
const course = () => ({ code: r.pick(MKPK_COURSES).code, name: name(), sks: 2 });
const cards = times(150, () => ({
  data: { v: 1, readAt: r.pick([{}, { claim: 500 }, { claim: 500, running: 900, history: 100 }]), changedAt: {}, parts: parts() } as SipakamaseData,
  enrolled: some(3, course),
  passed: some(2, course),
  state: r.pick(['off', 'live', 'needs_login', 'resting'] as const),
}));

// --- Which of it becomes a notification.
const event = (id: string, kategori: string, mulai: string, selesai: string | null) => ({ id, semester: 'awal', kategori, judul: id, mulai, selesai });
const events = [
  event('awal-batas-akhir-penginputan-nilai-daring', 'nilai', '2026-12-18', null), event('akhir-batas-akhir-penginputan-nilai', 'nilai', '2026-12-01', '2027-06-20'),
  event('batas-akhir-penginputan-nilai-krs', 'krs', '2027-01-03', '2027-02-12'), event('nilai-lain', 'nilai', '2026-11-27', null), event('krs-kedua', 'krs', '2027-02-10', null),
];
const days = ['2026-11-17', '2026-11-18', '2026-11-26', '2026-12-18', '2026-12-19', '2027-01-02', '2027-01-03', '2027-02-10', '2027-02-12', '2027-02-13', '2027-05-21', '2027-06-20', '2027-06-21'];
const reminder = () => r.pick([{ kind: 'a', name: name() }, { kind: 'a', name: name() }, { kind: 'b', name: name() }, { kind: 'c', name: name() }, { kind: 'c', name: name() }, { kind: 'd', sks: 1, activities: 2 }, { kind: 'e', name: name() }] as const);
const plans = days.flatMap((today) => times(8, () => ({
  today,
  reminders: some(5, reminder),
  news: some(r.pick([0, 1, 4]), () => ({ name: name(), from: 'Terencana', to: 'Selesai', at: Math.floor(r.next() * 9) })),
  sent: Object.fromEntries(some(2, () => [r.pick([`a:2026-12-18:${name()}`, `c:2027-01-03:${name()}`, `a:2027-06-20:${name()}`]), '2026-11-01'])),
  events: r.chance(0.9) ? events : [],
})));
const words = { title: '', a: (n: string, d: number) => `a|${n}|${d}`, c: (n: string) => `c|${n}`, news: (n: string, to: string) => `news|${n}|${to}` };

// --- Whole runs: what was read, when, and what is stored after each step.
const NOW = 1_800_000_000;
const ZONE = 'Asia/Makassar';
type Answer = { page: string; edits?: Edit[] } | { status: number } | { broken: true };
type Step =
  | { do: 'connect' | 'disconnect' | 'keep' | 'refresh' | 'idle' }
  | { do: 'wait'; seconds: number }
  | { do: 'server'; answers: Partial<Record<FragmentId, Answer>> }
  | { do: 'config'; config: unknown }
  | { do: 'worker'; worker: WorkerKeep };
const right = () => Object.fromEntries(FRAGMENTS.map((f) => [f, { page: f as string }])) as Record<FragmentId, Answer>;
/** Every activity finished and every passed course in NEOSIA: nothing to wait for. */
const settled = (): Record<FragmentId, Answer> => ({ ...right(), running: { page: 'running', edits: piecesOf(PAGES.running!).flatMap((p, at) => (/^(Terencana|Terlaksana)$/.test(p.trim()) ? [{ at, op: 'set' as const, text: 'Selesai' }] : [])) }, claim: { page: 'claim', edits: piecesOf(PAGES.claim!).flatMap((p, at) => (p === 'Belum' ? [{ at, op: 'set' as const, text: 'Sudah' }] : [])) } });
const answersNow = (): Partial<Record<FragmentId, Answer>> => {
  const kind = r.next();
  if (kind < 0.3) return right();
  if (kind < 0.45) return settled();
  const wrong = r.pick<Answer>([{ page: 'login' }, { page: 'login' }, { status: 302 }, { status: 401 }, { status: 403 }, { status: 404 }, { status: 500 }, { status: 204 }, { broken: true }, { page: 'empty' }]);
  return kind < 0.7 ? Object.fromEntries(FRAGMENTS.map((f) => [f, wrong])) : { ...right(), [r.pick(FRAGMENTS)]: wrong };
};
const config = (sipakamase: unknown, enabled = true) => ({ enabled, minIntervalMinutes: 180, message: '', fetchedAt: 1, sources: { sipakamase } });
const HOUR = 3600;
const step = (now: number): Step => {
  const k = r.next();
  if (k < 0.33) return { do: 'wait', seconds: r.pick([60, 119, 120, 1800, 3 * HOUR - 301, 3 * HOUR - 300, 3 * HOUR, 7 * HOUR, 30 * HOUR]) };
  if (k < 0.6) return { do: 'keep' };
  if (k < 0.72) return { do: 'refresh' };
  if (k < 0.85) return { do: 'server', answers: answersNow() };
  if (k < 0.91) return { do: 'config', config: r.pick([config({}), config({}), config({ keepIntervalMinutes: 400 }), config({ keep: false }), config({ enabled: false }), config({}, false)]) };
  if (k < 0.96) return { do: 'worker', worker: { lastAt: now - r.pick([0, 600, 9000]), date: localParts(now - r.pick([0, 30 * HOUR]), ZONE).dateKey, count: Math.floor(r.next() * 6), loginAt: r.pick([0, 0, now - 500, now - 5000]), okAt: r.pick([0, now - 500, now - 9000]) } };
  return { do: r.pick(['idle', 'connect', 'disconnect'] as const) };
};
function story(length: number): Step[] {
  const steps: Step[] = [{ do: 'connect' }, { do: 'server', answers: right() }, { do: 'refresh' }];
  let now = NOW;
  for (let i = 0; i < length; i += 1) {
    const next = step(now);
    if (next.do === 'wait') now += next.seconds;
    steps.push(next);
  }
  return steps;
}
const busy: Step[] = [{ do: 'connect' }, { do: 'server', answers: right() }, { do: 'refresh' }, ...times(14, (): Step[] => [{ do: 'wait', seconds: 3 * HOUR }, { do: 'keep' }]).flat()];
const slow: Step[] = [{ do: 'connect' }, { do: 'keep' }, { do: 'server', answers: { ...right(), claim: { status: 500 } } }, { do: 'refresh' }, ...times(12, (i): Step[] => [{ do: 'worker', worker: { lastAt: 0, date: localParts(NOW, ZONE).dateKey, count: i, loginAt: 0, okAt: 0 } }, { do: 'wait', seconds: 3 * HOUR }, { do: 'keep' }]).flat()];

/** The worker used up the day; the next local day starts again. */
const full: Step[] = [{ do: 'connect' }, { do: 'server', answers: right() }, { do: 'refresh' }, ...[9, 10, 12].flatMap((count): Step[] => [{ do: 'worker', worker: { lastAt: 0, date: localParts(NOW, ZONE).dateKey, count, loginAt: 0, okAt: 0 } }, { do: 'wait', seconds: 3 * HOUR - 300 }, { do: 'keep' }]), { do: 'wait', seconds: 3 * HOUR }, { do: 'keep' }];

async function play(steps: readonly Step[]) {
  const store = memoryStore();
  let now = NOW;
  let answers: Partial<Record<FragmentId, Answer>> = {};
  let asked: string[] = [];
  const fetch = async (url: string) => {
    const path = new URL(url).pathname;
    asked.push(path);
    const answer = answers[FRAGMENTS.find((f) => FRAGMENT_PATH[f] === path)!] ?? { status: 404 };
    if ('broken' in answer) throw new TypeError('network');
    if ('status' in answer) return new Response(null, { status: answer.status });
    return new Response(edited(answer.page, answer.edits ?? []), { status: 200 });
  };
  const today = () => localParts(now, ZONE).dateKey;
  const clock = { now: () => now, localDate: today, localHour: () => 10 };
  const deps: SipakamaseDeps = { store, scheduler: createScheduler({ fetch, store, clock, random: () => 1 }), now: () => now, today, config: () => readRemoteConfig(store) };
  const module: ModuleDeps = { store, now: () => now, hasPermissions: async () => true, removePermissions: async () => undefined, scripting: () => null };
  const act = async (s: Step): Promise<unknown> => {
    switch (s.do) {
      case 'connect': return void (await enableSipakamase(module, false));
      case 'disconnect': return void (await disableSipakamase(module));
      case 'wait': return void (now += s.seconds);
      case 'server': return void (answers = s.answers);
      case 'config': return store.set('global:remoteConfig', s.config);
      case 'idle': return idlePause(deps);
      case 'keep': { const k = await keep(deps); return k.sent ? { answer: k.read } : { wait: k.reason }; }
      case 'refresh': { const f = await refresh(deps); return f.kind === 'done' ? { kind: f.kind, pages: f.read, stoppedBy: f.stoppedBy } : f; }
      // As the phone does it (apps/mobile/src/sipakamase/service.ts foldWorkerKeep).
      case 'worker': {
        if (!(await readSipakamaseModule(store)).enabled) return undefined;
        await writeKeeper(store, foldWorker(await readKeeper(store), s.worker, today()));
        const seen = [...(s.worker.okAt ? [{ at: s.worker.okAt, e: 'signed_in' as const }] : []), ...(s.worker.loginAt ? [{ at: s.worker.loginAt, e: 'login_page' as const }] : [])].sort((a, b) => a.at - b.at);
        for (const { at, e } of seen) await noteSession(store, e, at);
        const conn = await readConnection(store, true);
        if (s.worker.loginAt > conn.since) await writeConnection(store, transition(conn, { kind: 'login_page' }, s.worker.loginAt));
        return undefined;
      }
    }
  };
  // As the phone plans it (apps/mobile/src/watch-native.ts sipakamaseWatchPart).
  const plan = async () => {
    if (!(await readSipakamaseModule(store)).enabled) return null;
    const source = sourcesFrom(await readRemoteConfig(store)).sipakamase;
    const conn = await readConnection(store, true);
    if (!source.enabled || !source.keep || !keeperRuns(conn.state)) return null;
    const keeper = await readKeeper(store);
    return { intervalMin: keepPace(await readSessionLog(store), source.keepIntervalMinutes).intervalMin, next: keeper.next, usedToday: ownReadsToday(keeper, today()), date: today(), lastAutoAt: keeper.lastAutoAt ?? 0 };
  };
  const out = [];
  for (const s of steps) {
    asked = [];
    const result = (await act(s)) ?? null;
    const { 'sipakamase:data': data, 'global:remoteConfig': _config, ...rest } = store.dump();
    const known = data as SipakamaseData | undefined;
    out.push({ result, asked, plan: await plan(), store: rest, times: known ? { readAt: known.readAt, changedAt: known.changedAt } : null });
  }
  return { steps: out, data: store.dump()['sipakamase:data'] ?? null };
}
const stories: Step[][] = [busy, slow, full, ...times(36, () => story(30))];

const ends = (list: number[]) => list.map((m) => ({ endedAt: 1, sinceLastOkMin: m, sinceStartMin: null }));
const logs = [[], [30], [359], [360], [361], [363], [500, 900], [1439], [1440], [5000]].flatMap((list) => [0, 1, 361, 700, 1441, 9000].map((gap) => ({ ends: ends(list), gap }))).flatMap((l) => [180, 400].map((floor) => ({ ...l, floor })));
const invites = [true, false].flatMap((moduleOn) => [true, false].flatMap((applies) => [20, 'none', null].flatMap((load) => [true, false].flatMap((ready) => [null, NOW, NOW - 30 * 86_400, NOW - 30 * 86_400 + 1].map((dismissedAt) => ({ moduleOn, applies, load: load as 20 | 'none' | null, ready, dismissedAt }))))));

async function compute() {
  return {
    bases: PAGES,
    pages: each(pages, (p) => answerOf(p.fragment, edited(p.page, p.edits))),
    codes: each(codes, (c) => ({ course: mkpkCourse(c, ' Nama '), unnamed: mkpkCourse(c)?.name ?? null, letter: facultyLetter(c), k23: isK23Code(c) })),
    transcripts: each(transcripts, (t) => summarizeTranscript(t as never, 9)),
    letters: each(letters, (l) => estimateLoad(l as Record<string, number>)),
    progress: each(states, progressOf),
    cards: each(cards, (c) => ({ reminders: mkpkReminders(c.data, c), summary: summarizeSipakamase(c.data, { state: c.state, since: 1, cause: null }), lines: activities(c.data) })),
    plans: each(plans, (p) => {
      const result = mkpkNotices({ enabled: true, quiet: false, today: p.today, reminders: p.reminders as never, news: p.news, kegiatan: p.events as unknown as Kegiatan[], sent: p.sent, words });
      return result.show.map((n) => ({ key: n.key, body: n.body }));
    }),
    paces: each(logs, (l) => keepPace({ lastOkAt: null, sessionStartAt: null, longestOkGapMin: l.gap, ends: l.ends }, l.floor)),
    invites: each(invites, (i) => showSipakamaseInvite({ moduleOn: i.moduleOn, mkpkCardShown: mkpkCardShown({ neosiaOn: true, applies: i.applies, load: i.load }), neosiaSetupDone: i.ready, dismissedAt: i.dismissedAt, now: NOW })),
    stories: await Promise.all(stories.map(async (s) => ({ in: s, out: await play(s) }))),
    empty: EMPTY_DATA,
  };
}

describe('core vectors: sipakamase', () => {
  it('the reference still gives the stored vectors', async () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(await compute())) as Record<string, unknown>);
    const written = (value: unknown) => (Array.isArray(value) ? `[\n${value.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(value));
    const text = `{\n${groups.map(([name_, cases]) => `"${name_}": ${written(cases)}`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8')).toBe(text);
  });
});
