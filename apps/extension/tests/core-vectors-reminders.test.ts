// Golden vectors for the Kotlin core (native/core), module 6: what is reminded, when, and what stays silent. The
// phone's way only: the full morning summary, with "Masuk lagi" inside it. All data is invented, but for the
// academic calendar that ships with Sulo. Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/reminders.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { calendarReminders, holidayReminders, type CalendarEventLite } from '@sulo/core/calendar/notify';
import { bundledCalendar } from '@sulo/core/calendar/remote';
import { DEFAULT_CALENDAR_NOTIFY } from '@sulo/core/calendar/notify-settings';
import { messagesFor } from '@sulo/core/i18n';
import { classesToday } from '@sulo/core/neosia/today';
import { DEFAULT_PREFS } from '@sulo/core/prefs';
import { categoryOf } from '@sulo/core/radar/settings';
import { isMovedEarlier } from '@sulo/core/radar/describe';
import { planReminders, type Notice, type PlanInput } from '@sulo/core/reminders/plan';
import { notificationId, parseNotificationId, pruneSent, runNotifyCycle } from '@sulo/core/reminders/run';
import { DEFAULT_REMINDERS, STAGE_OPTIONS, type ReminderSettings } from '@sulo/core/reminders/settings';
import { noticeView, shorten } from '@sulo/core/reminders/text';
import { gradeBadge, gradeLine } from '@sulo/core/tasks/grade-view';
import type { Change, ChangeLogEntry, Task, TaskLocalState } from '@sulo/core/types';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/reminders.json', import.meta.url);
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
const MIDNIGHT = NOW - 10 * H;
const m = messagesFor('id');
const EVENTS = bundledCalendar().kegiatan;

const settings = (r: Random): ReminderSettings => ({
  enabled: r.chance(0.9),
  stages: r.pick([DEFAULT_REMINDERS.stages, [60], [4320, 1440, 360, 180, 60], [360, 60], STAGE_OPTIONS.filter(() => r.chance(0.7)).concat(60).filter((x, i, all) => all.indexOf(x) === i)]) as ReminderSettings['stages'],
  quiet: r.pick([DEFAULT_REMINDERS.quiet, DEFAULT_REMINDERS.quiet, { enabled: false, startMin: 1320, endMin: 360 }, { enabled: true, startMin: 0, endMin: 480 }, { enabled: true, startMin: 540, endMin: 660 }, { enabled: true, startMin: 300, endMin: 300 }]),
  lastStageDuringQuiet: r.chance(0.6),
  morning: { enabled: r.chance(0.6), atMin: r.pick([420, 420, 360, 600, 1380]) },
  snoozeMorningMin: r.pick([420, 420, 600, 1380]),
});
const updates = (r: Random) => ({ materials: r.chance(0.8), deadlines: r.chance(0.8), grades: r.chance(0.8), forum: r.chance(0.8), attendance: true, campus: true });
const calendarSettings = (r: Random) => Object.fromEntries(Object.keys(DEFAULT_CALENDAR_NOTIFY).map((k) => [k, r.chance(0.85)])) as typeof DEFAULT_CALENDAR_NOTIFY;

/** Days off around NOW: alone, touching, over a weekend, and long past. */
const daysOff = (r: Random) => {
  const day = (n: number) => new Date(Date.UTC(2026, 10, 13 + n)).toISOString().slice(0, 10);
  return times(3, (i) => {
    const from = r.pick([-9, -1, 0, 0, 1, 1, 1, 2, 3, 4, 8]);
    return { nama: `Libur ${i}`, mulai: day(from), selesai: day(from + r.pick([0, 0, 0, 1, 3])) };
  });
};

/** Moments where something changes: stage borders, the day's borders, quiet hours, the morning and its end. */
const moment = (r: Random) => r.pick([NOW, NOW, NOW - 1, MIDNIGHT, MIDNIGHT - 1, MIDNIGHT + 6 * H - 1, MIDNIGHT + 6 * H, MIDNIGHT + 7 * H, MIDNIGHT + 7 * H - 1, MIDNIGHT + 10 * H, MIDNIGHT + 10 * H + 1, MIDNIGHT + 22 * H, MIDNIGHT + 23 * H, MIDNIGHT + Math.floor(r.next() * DAY)]);

const task = (r: Random, eventId: number, now: number): Task => ({
  eventId, cmId: 100 + eventId, courseId: r.pick([401, 401, 402, 499]), name: `Tugas ${eventId}`, module: eventId < 0 ? 'own' : 'assign',
  dueAt: r.pick([null, now, now + 1, now - 1, now + r.pick(STAGE_OPTIONS) * 60, now + r.pick(STAGE_OPTIONS) * 60 - 1, now + r.pick(STAGE_OPTIONS) * 60 + 1, now + Math.floor(r.next() * 5 * DAY), now + Math.floor(r.next() * DAY), now - Math.floor(r.next() * DAY)]),
  url: '', overdue: false, firstSeenAt: now - r.pick([0, H, 3 * DAY, 9 * DAY]), lastSeenAt: now, missingSince: r.pick([null, null, null, null, now]),
});
const local = (r: Random, eventId: number, now: number): TaskLocalState => ({
  eventId, doneManually: r.chance(0.15), snoozedUntil: r.pick([null, null, null, now, now - H, now + H, now + DAY]), steps: [], note: '',
});

const kept = (id: number) => ({ id, subject: `Pesan ${id}`, component: 'mod_forum', eventtype: 'posts', timecreated: NOW, read: false, contexturl: null });
const change = (r: Random, id: number): Change => {
  const at = { courseId: r.pick([401, 401, 402, 403, 404]), cmId: id, module: r.pick(['assign', 'page', 'resource', 'quiz']), name: r.pick(['Bab 1', 'Modul praktikum hidrolika saluran terbuka dan tertutup']), since: 5 };
  return r.pick<() => Change>([
    () => ({ kind: 'added', ...at, url: null }), () => ({ kind: 'shown', ...at, url: null }), () => ({ kind: 'removed', ...at }),
    () => ({ kind: 'task_added', courseId: at.courseId, eventId: id, cmId: null, name: 'Tugas', dueAt: r.pick([null, NOW]), url: '' }),
    () => ({ kind: 'due_changed', courseId: at.courseId, eventId: id, cmId: null, name: 'Tugas', from: r.pick([null, NOW]), to: r.pick([null, NOW - 5, NOW + 5]), url: '' }),
    () => ({ kind: r.pick(['grade_feedback', 'forum', 'other_notification'] as const), courseId: r.pick([null, 401]), notification: kept(id) }),
    () => ({ kind: 'neosia_grade', courseId: r.pick([null, 401]), key: `X${id}`, name: 'Hidrologi' }) as Change,
  ])();
};
const news = (r: Random, now: number): ChangeLogEntry[] => times(Math.floor(r.next() * 5), (i) => ({
  id: `n${i}`, at: now - r.pick([0, 60, H, 5 * H, 12 * H, 7 * DAY, 7 * DAY + 1]), change: change(r, i), notify: r.chance(0.85), seen: false, opens: 0,
}));

const date = (r: Random) => new Date(Date.UTC(2026, 10, 13 + r.pick([-3, -1, 0, 0, 1, 1, 2, 3, 4, 7, 8]))).toISOString().slice(0, 10);
const range = (r: Random) => { const [a, b] = [date(r), date(r)].sort(); return { a: a!, b: b! }; };
const event = (r: Random, i: number): CalendarEventLite => {
  const { a, b } = range(r);
  return {
    id: `e${i}`, kategori: r.pick(['krs', 'uts', 'uas', 'sanggah', 'administrasi', 'libur']), mulai: a, selesai: r.pick([a, b, b, null]), perkiraan: r.chance(0.1), audiens: r.pick(['mahasiswa', 'umum', 'mahasiswa', 'calon_mahasiswa']),
    judul: r.pick(['Pembayaran UKT', 'Batas pembatalan mata kuliah', 'Penggantian Mata Kuliah', 'PENGUNDURAN DIRI', 'Pengisian KRS']),
  };
};

type Input = Omit<PlanInput, 'activeCourseIds' | 'morningStyle' | 'sessionInMorning'>;
function input(r: Random): Input {
  const now = moment(r);
  const tasks = [1, 2, 3, 4, -5].filter(() => r.chance(0.45)).map((id) => task(r, id, now));
  const windows = r.chance(0.3) ? times(r.pick([1, 2]), (i) => { const { a, b } = range(r); return { start: a, end: b, caption: i ? null : 'KRS' }; }) : [];
  const nudges = r.chance(0.3) ? times(r.pick([1, 2]), (i) => { const { a, b } = range(r); return { id: `p${i}`, nudge: r.pick(['grades', 'krs'] as const), mulai: a, selesai: b }; }) : [];
  const start = r.pick(['07:30', '10:00', '13:00']);
  const classes = r.chance(0.3) ? {
    meetings: times(3, (i) => ({ name: `MK ${i}`, weekday: r.pick([4, 5, 5, 6]), start: i ? start : '09:00', end: '15:00' })),
    holidays: r.chance(0.3) ? [{ mulai: '2026-11-13', selesai: r.pick(['2026-11-13', '2026-11-14']), nama: 'Libur' }] : [],
  } : undefined;
  const plain: Input = {
    now, timeZone: r.pick(['Asia/Makassar', 'Asia/Makassar', 'Asia/Makassar', 'Asia/Jakarta', 'America/New_York']), tasks,
    taskState: Object.fromEntries(tasks.filter(() => r.chance(0.4)).map((t) => [String(t.eventId), local(r, t.eventId, now)])),
    settings: settings(r), sent: {}, changes: news(r, now), updates: updates(r), krsWindows: windows, nudges, classes,
    session: { state: r.pick(['OK', 'UNKNOWN', 'EXPIRED', 'EXPIRED']), expiredAt: r.pick([null, now, now + 1, now - H, now - 3 * DAY]), dataAt: r.pick([null, now, now - DAY, now - DAY + 1, now - 4 * DAY]) },
    relogin: r.pick([[], [], [], ['Sipakamase'], ['Sipakamase', 'NEOSIA']]),
    calendar: { events: r.chance(0.5) ? times(3, (i) => event(r, i)) : [], holidays: r.chance(0.4) ? daysOff(r) : [], settings: calendarSettings(r), source: 'SK' },
    ...r.pick([{}, { lastCycleAt: null }, { lastCycleAt: now - r.pick([0, 60, H, 5 * H, DAY, 4 * DAY]) }, { lastCycleAt: now - r.pick([0, 60, H, 5 * H, DAY]), deliveredUntil: now + r.pick([0, -1, -H, -DAY, 5 * DAY]) }]),
  };
  // Some of what would be told was told already.
  const all = plan(plain).markSent;
  const sent = Object.fromEntries(all.filter(() => r.chance(0.3)).map((k) => [k, now - DAY]));
  if (r.chance(0.2)) sent['s:123'] = now - r.pick([1, DAY - 1, DAY, 2 * DAY]);
  return { ...plain, sent };
}
const plan = (x: Input) => planReminders({ ...x, activeCourseIds: new Set([401, 402]), morningStyle: 'full', sessionInMorning: true });

/** A notice in the fields both sides have. */
function told(n: Notice, now: number) {
  const words = noticeView(n, { now, timeZone: 'Asia/Makassar', m, courseName: () => 'X', courseNameById: () => 'X' });
  const more = (): object => {
    switch (n.kind) {
      case 'task': return { task: n.task.eventId, snoozed: n.snoozed };
      case 'summary': return { task: n.nearest.eventId, count: n.count };
      case 'morning': return { morning: n.full ? { ...n.full, classes: n.full.classes ?? [] } : null, relogin: n.relogin ?? [] };
      case 'changes': return { courseId: n.courseId, news: n.entries.map((e) => e.id) };
      case 'changes_summary': return { count: n.count, courses: n.courses };
      case 'calendar': return { event: n.event.id, stage: n.stage };
      case 'krs': return { stage: n.stage, end: n.end, caption: n.caption };
      case 'nudge': return { nudge: n.nudge };
      case 'session': return {};
    }
  };
  return { id: notificationId(n), kind: n.kind, key: n.key, mood: words.icon, ...more() };
}

/** Days of one account: the app plans, the student and SIKOLA change things in between. */
async function story(seed: number) {
  const r = randomFrom(seed);
  const store = memoryStore({ 'global:currentUser': 7 });
  const course = (id: number, active: boolean) => ({ id, fullname: `MK ${id}`, shortname: '', startdate: 0, enddate: 0, parsed: { name: `MK ${id}`, classLetter: null, program: null, code: null, matched: true }, inProgress: true, past: false, activeScore: 8, activeReasons: ['inprogress'], activePin: active, alias: null, color: null });
  let now = moment(r);
  let next: number | null = null;
  const steps = [];
  for (let i = 0; i < 40; i++) {
    const advance = i === 0 ? 0 : next !== null && r.chance(0.5) ? next - now : r.pick([1, 59, 60, H, 5 * H, DAY, 8 * DAY, i % 20 === 19 ? 31 * DAY : H]);
    now += advance;
    const puts: Record<string, unknown> = {};
    const put = (p: number, key: string, value: () => unknown) => { if (i === 0 || r.chance(p)) puts[key] = value(); };
    put(0.2, 'u:7:tasks', () => [1, 2, 3].filter(() => r.chance(0.7)).map((id) => task(r, id, now)));
    put(0.1, 'u:7:ownTasks', () => (r.chance(0.5) ? [{ id: -9, title: 'Belajar', courseId: null, dueAt: now + r.pick([H, DAY, 2 * DAY]), createdAt: now }] : []));
    put(0.1, 'u:7:taskState', () => Object.fromEntries([1, 2].filter(() => r.chance(0.5)).map((id) => [String(id), { ...local(r, id, now), ...(r.chance(0.3) ? { customDueAt: now + 5 * H } : {}) }])));
    put(0.05, 'u:7:courses', () => [course(401, r.chance(0.9)), course(402, r.chance(0.5))]);
    put(0.2, 'u:7:changes', () => news(r, now));
    put(0.1, 'global:prefs', () => ({ ...DEFAULT_PREFS, reminders: settings(r), updates: updates(r), calendar: calendarSettings(r) }));
    put(0.1, 'global:session', () => ({ state: r.pick(['OK', 'EXPIRED']), userId: 7, checkedAt: now, expiredAt: now }));
    put(0.1, 'u:7:sync', () => ({ lastSyncAt: now - r.pick([0, DAY, 2 * DAY]), lastCourseListAt: null }));
    if (r.chance(0.04)) puts['global:accountPending'] = r.pick([null, { userId: 8, detectedAt: now, lastCheckAt: now, deferredAt: null }]);
    if (r.chance(0.03)) puts['u:7:notified'] = r.pick([{}, { 'm:2026-11-01': now }]);
    for (const [key, value] of Object.entries(puts)) if (value === null) await store.remove(key); else await store.set(key, value);
    const before = store.dump();
    const covered = r.chance(0.3) ? now - r.pick([0, H]) : null;
    const relogin = r.pick([[], [], ['NEOSIA']]);
    const failing = r.chance(0.1);
    const shown: string[] = [];
    const show = async (id: string) => { if (failing) throw new Error('no'); shown.push(id); };
    const result = await runNotifyCycle({ store, now, timeZone: 'Asia/Makassar', uiLanguage: 'id', morningStyle: 'full', sessionInMorning: true, relogin, deliveredUntil: covered, notifier: { show } });
    next = result.nextAt;
    const after = store.dump();
    const changed = Object.fromEntries(Object.entries(after).filter(([k, v]) => JSON.stringify(v) !== JSON.stringify(before[k])));
    steps.push({ now, puts, covered, relogin, failing, out: { nextAt: next, shown, changed } });
  }
  return steps;
}

const NAMES = ['', 'Bab 1', 'a'.repeat(40), 'a'.repeat(41), `${'a'.repeat(39)} b`, `${'a'.repeat(38)} bb`, `${'kata '.repeat(9)}`, `Laporan praktikum, minggu ke-3: hidrolika - saluran`, `Laporan praktikum minggu ke tiga, - ; hidrolika`, `  ${'b'.repeat(50)} c`, `x ${'b'.repeat(50)}`, `Bab\u00a0satu ${'c'.repeat(33)}\u00a0dua`];
const IDS = ['task|5|t:5:60:9', 'task|-900|t', 'task|', 'task', 'changes|n1', 'changes|course:401|chg:401:5', 'changes|chg:x:5', 'changes', 'session|s:1', 'morning|m:2026-11-13', 'krs|krs:a:b:h1', ''];

async function answers() {
  const r = randomFrom(6);
  const keys = ['t:1:60:9', 't:2:60:9', 't:-3:60:9', 't:1:snooze:9', 'c:n1', 'm:2026-11-13', 'meta:cycle', 'k:e:h1:2026-11-13', 't:x:1'];
  return {
    calendar: EVENTS.map((e) => ({ ...e })),
    daysOff: bundledCalendar().libur_nasional.map(({ nama, mulai, selesai }) => ({ nama, mulai, selesai })),
    plans: each(times(900, () => input(r)), (x) => { const p = plan(x); return { send: p.send.map((n) => told(n, x.now)), done: [...p.markSent].sort(), nextAt: p.nextAt }; }),
    stories: await Promise.all(times(12, (i) => story(i + 1))),
    holidayReminders: each(times(40, () => ({ holidays: daysOff(r), today: '2026-11-13' })), (x) => holidayReminders(x.holidays, DEFAULT_CALENDAR_NOTIFY, x.today).map((c) => ({ key: c.key, name: c.event.judul, end: c.event.selesai, stage: c.stage, day: c.day }))),
    calendarReminders: each([DEFAULT_CALENDAR_NOTIFY, { ...DEFAULT_CALENDAR_NOTIFY, krs: false, uas: false }], (s) => calendarReminders(EVENTS, s).map((c) => ({ key: c.key, kind: c.kind, stage: c.stage, day: c.day }))),
    prune: each(times(60, () => ({ sent: Object.fromEntries(keys.filter(() => r.chance(0.6)).map((k) => [k, NOW - r.pick([0, 30 * DAY, 30 * DAY + 1])])), tasks: [1, 2].filter(() => r.chance(0.5)), live: keys.filter(() => r.chance(0.2)) })), (x) => pruneSent(x.sent, NOW, new Set(x.tasks), (k) => x.live.includes(k))),
    names: each(NAMES.flatMap((name) => [40, 64, 5].map((max) => ({ name, max }))), (x) => shorten(x.name, x.max)),
    ids: each(IDS, parseNotificationId),
    kinds: each(times(80, (i) => change(r, i)), (c) => ({ category: categoryOf(c), earlier: isMovedEarlier(c) })),
    classes: each(['2026-11-12', '2026-11-13', '2026-11-14', '2024-02-29'].flatMap((day) => [0, 599, 600, 900, 901].map((minute) => ({ day, minute, meetings: [4, 5, 5, 6].map((weekday, i) => ({ name: `${i}`, weekday, start: ['13:00', '10:00', '08:20', '07:30'][i]!, end: ['15:00', '15:01', '10:00', '09:00'][i]! })), holidays: [{ mulai: '2026-11-14', selesai: '2026-11-15', nama: 'Libur' }] }))), (x) => classesToday(x.meetings, x.day, x.minute, x.holidays).map((c) => c.name)),
    badges: each([null, 'graded'].flatMap((g) => [true, false].flatMap((gradesShown) => [true, false].map((privacyMode) => ({ graded: g !== null, gradesShown, privacyMode })))), (x) => gradeBadge(x.graded ? { kind: 'graded', text: '90', got: 90, max: 100, letter: null } : null, x, 'id')?.kind),
    lines: each([...(['graded', 'not_graded', 'not_shown', 'unknown'] as const).map((kind) => ({ status: 'ok', grade: { kind, text: '90', got: 90, max: 100, letter: null }, fetchedAt: 5 })), { status: 'cooldown', retryAt: 5 }, { status: 'failed', reason: 'SESSION_EXPIRED' }, { status: 'failed', reason: 'login_required' }, { status: 'failed', reason: 'BUDGET_EXHAUSTED' }, { status: 'account_mismatch' }, { status: 'user_unverified' }], (x) => gradeLine(x as never, 'id').kind),
  };
}

const write = (groups: Record<string, unknown[]>) => `{\n${Object.entries(groups).map(([name, cases]) => `${JSON.stringify(name)}: [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;

describe('vectors of the Kotlin core: the reminders', () => {
  it('hold the answers of TypeScript', async () => {
    const text = write(await answers());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
