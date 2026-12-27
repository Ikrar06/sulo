// Golden vectors for the Kotlin core (native/core), module 1: time, due dates
// and one task as a calendar event. This file records what TypeScript answers;
// the Kotlin tests read the same native/core/vektor/time.json and must agree.
// Where TypeScript builds a sentence, a stand-in dictionary records the kind
// and the numbers instead, because the 2.0.0 apps have their own words.
// Run with UPDATE_CORE_VECTORS=1 to rewrite the file after a deliberate change.
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { escapeText, foldLine } from '@sulo/core/calendar/ics';
import { countdownLabel, formatCountdown } from '@sulo/core/format/countdown';
import { cleanTaskLink, taskEvent, taskIcs, taskIcsName } from '@sulo/core/format/task-event';
import { calendarDaysBetween, countdownOrLate, formatAgo, formatDue, formatDueClock, formatLeft, formatMinuteRange, formatRemaining, localDateKey, taskDueLines } from '@sulo/core/format/time';
import { id } from '@sulo/core/i18n/id';
import * as limits from '@sulo/core/moodle/limits';
import { addDays, inWindow, localParts, nextLocalTime, windowEnd, zonedToUnix } from '@sulo/core/reminders/zoned';
import { backgroundBlockReason, ensureJitter, isQuietHour, JITTER_KEY } from '@sulo/core/schedule';
import { hoursSince, isStale } from '@sulo/core/staleness';
import { fixedClock, memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/time.json', import.meta.url);

const MIN = 60;
const H = 3600;
const DAY = 86_400;
const MKS = 'Asia/Makassar';
const NOW = Date.UTC(2026, 10, 13, 2, 0) / 1000; // Fri 13 Nov 2026, 10.00 in Makassar

/** The dictionary with every phrase replaced by its kind: "late(hours:2)". Clocks and dates stay as Intl writes them. */
const kinds = {
  intl: 'id-ID',
  time: {
    ...id.time,
    minutes: (n: number) => `minutes:${n}`,
    hours: (n: number) => `hours:${n}`,
    days: (n: number) => `days:${n}`,
    late: (a: string) => `late(${a})`,
    today: (c: string) => `today(${c})`,
    tomorrow: (c: string) => `tomorrow(${c})`,
    left: (a: string) => `left(${a})`,
    ago: (a: string) => `ago(${a})`,
    justNow: 'justNow',
  },
};

const zones = [MKS, 'Asia/Jakarta', 'Asia/Jayapura', 'UTC', 'America/New_York', 'Asia/Kathmandu', 'Pacific/Kiritimati', 'Pacific/Pago_Pago', 'Australia/Lord_Howe'];
const makassarMidnight = Date.UTC(2026, 10, 13, 16, 0) / 1000;
const instants = [
  0, 1, NOW, makassarMidnight - 1, makassarMidnight, makassarMidnight + 1,
  Date.UTC(2026, 10, 13, 17, 0) / 1000,
  Date.UTC(2026, 11, 31, 15, 59, 59) / 1000, Date.UTC(2026, 11, 31, 16, 0) / 1000,
  Date.UTC(2028, 1, 28, 16, 0) / 1000, Date.UTC(2028, 1, 29, 16, 0) / 1000,
  // Daylight saving in New York: the clock jumps on 8 March and repeats an hour on 1 November 2026.
  Date.UTC(2026, 2, 8, 6, 59, 59) / 1000, Date.UTC(2026, 2, 8, 7, 0) / 1000,
  Date.UTC(2026, 10, 1, 5, 30) / 1000, Date.UTC(2026, 10, 1, 6, 30) / 1000,
];

const offsets = [
  -400 * DAY, -8 * DAY, -3 * DAY, -2 * DAY, -DAY - 1, -DAY, -DAY + 1, -11 * H, -10 * H - 1, -10 * H, -3 * H, -H - 1, -H, -H + 1, -15 * MIN, -MIN, -59, -1,
  0, 1, 59, MIN, MIN + 1, 45 * MIN, H - 1, H, H + 1, 6 * H + 30 * MIN, 14 * H - 1, 14 * H, 14 * H + 1, DAY - 1, DAY, DAY + 1, 37 * H + 59 * MIN, 38 * H,
  4 * DAY + 2 * H, 6 * DAY, 6 * DAY + 14 * H - 1, 6 * DAY + 14 * H, 7 * DAY, 19 * DAY, 29 * DAY, 60 * DAY, 400 * DAY,
];
const duePairs = [MKS, 'America/New_York'].flatMap((zone) => offsets.map((o) => ({ dueAt: NOW + o, now: NOW, zone })));

const msLeft = [-600_000, -1, 0, 1, 999, 1000, 37_000, 59_999, 60_000, 2_709_000, 3_599_999, 3_600_000, 3_660_000, 7_200_000, 86_399_000, 86_399_999, 86_400_000, 86_460_000, 90_000_000, 184_542_000, 172_800_000, 100 * 86_400_000];

const due = Date.UTC(2026, 11, 2, 15, 59) / 1000;
const details = (course: string) => `Tugas ${course} di SIKOLA.`;
const link = 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=123';
const eventTasks = [
  { name: 'Laporan praktikum; aliran, pipa', courseName: 'Mekanika Fluida', dueAt: due, url: `${link}&sesskey=abc` },
  { name: 'Laporan', courseName: 'Mekanika Fluida', dueAt: due, url: 'https://elsewhere.test/mod/assign/view.php?id=1' },
  { name: 'Tanpa tautan', courseName: 'Hidrologi', dueAt: 0, url: null },
  { name: 'n'.repeat(200), courseName: 'c'.repeat(120), dueAt: due, url: link },
  { name: 'n'.repeat(201), courseName: 'c'.repeat(121), dueAt: due, url: link },
  { name: `Baris satu\nbaris dua\r\nbaris \\ tiga ${'é'.repeat(80)}`, courseName: 'Bahasa 🔥'.repeat(8), dueAt: due, url: link },
  { name: '', courseName: '', dueAt: due },
];

const links = [
  null, '', 'bukan alamat', link, `${link}&sesskey=abc`, `${link}#x`, 'https://sikola-v2.unhas.ac.id/mod/quiz/view.php?x=1&id=9', 'https://sikola-v2.unhas.ac.id/mod/quiz/view.php?id=9&id=8',
  'https://sikola-v2.unhas.ac.id/mod/forum/view.php?id=9', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=12a',
  'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=1234567890', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=12345678901', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=%31%32', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?%69d=12',
  'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=1+2', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=-1', 'https://sikola-v2.unhas.ac.id/mod/assign/index.php?id=1', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php/x?id=1',
  'http://sikola-v2.unhas.ac.id/mod/assign/view.php?id=1', 'https://sikola-v2.unhas.ac.id.contoh.test/mod/assign/view.php?id=1', 'https://sikola-v2.unhas.ac.id:8443/mod/assign/view.php?id=1', 'https://sikola-v2.unhas.ac.id:443/mod/assign/view.php?id=1',
  'HTTPS://SIKOLA-V2.unhas.ac.id/mod/assign/view.php?id=1', '//sikola-v2.unhas.ac.id/mod/assign/view.php?id=1', '/mod/assign/view.php?id=1', 'javascript:alert(1)', ` ${link} `, 'https://sikola-v2.unhas.ac.id/mod/ASSIGN/view.php?id=1',
];

/** Every character beyond ASCII that still leaves a plain letter or digit in a file name ("é" is "e"). */
function plainLetters(): Record<string, string> {
  const found: Record<string, string> = {};
  for (let cp = 0x80; cp <= 0x10ffff; cp += 1) {
    if (cp >= 0xd800 && cp <= 0xdfff) continue;
    const char = String.fromCodePoint(cp);
    const name = taskIcsName({ name: `x${char}x` }).slice(1, -5);
    if (name !== '-') found[cp.toString(16)] = name;
  }
  return found;
}

const names = ['Laporan Praktikum Aliran (Pekan 3)', '!!!', '', 'Résumé Ünïcode', 'e\u0301', '--a--', 'a'.repeat(61), `${'a'.repeat(59)} b`, 'Tugas 🔥 1', 'İstanbul', 'ﬁle ½ ②', '\u0301', 'Ｆｕｌｌ'];
const texts = ['', 'a', 'a;b,c\\d', 'satu\ndua\r\ntiga\rempat', 'x'.repeat(75), 'x'.repeat(76), 'x'.repeat(149), 'x'.repeat(150), 'é'.repeat(100), `${'x'.repeat(73)}🔥🔥`, '漢'.repeat(60)];
const windows = [{ startMin: 22 * 60, endMin: 6 * 60 }, { startMin: 0, endMin: 360 }, { startMin: 60, endMin: 60 }, { startMin: 600, endMin: 601 }];
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

async function build() {
  const jitterInputs = [undefined, 7, { minutes: 7, range: 20 }, { minutes: 7, range: 10 }, { minutes: 1.5, range: 20 }].flatMap((stored) => [0, 0.5, 0.999, 1].map((random) => ({ stored: stored ?? null, random, range: 20 })));
  const jitter = [];
  for (const input of jitterInputs) {
    const store = memoryStore(input.stored === null ? {} : { [JITTER_KEY]: input.stored });
    jitter.push({ in: input, out: { ...(await ensureJitter(store, () => input.random, input.range)), after: await store.get(JITTER_KEY) } });
  }
  return {
    limits: JSON.parse(JSON.stringify(limits)) as Record<string, unknown>,
    localParts: each(zones.flatMap((zone) => instants.map((at) => ({ at, zone }))), ({ at, zone }) => ({ ...localParts(at, zone), key: localDateKey(at, zone) })),
    zonedToUnix: each(zones.flatMap((zone) => ['2026-03-08', '2026-11-01', '2026-11-13', '2027-01-01', '2028-02-29'].flatMap((day) => [0, 90, 150, 420, 1439, 1440].map((minute) => ({ day, minute, zone })))), (i) => zonedToUnix(i.day, i.minute, i.zone)),
    addDays: each([['2026-11-13', 0], ['2026-11-30', 1], ['2026-12-31', 1], ['2027-01-01', -1], ['2028-02-28', 1], ['2027-02-28', 1], ['2026-11-13', 400], ['2026-02-31', 0]] as [string, number][], ([day, days]) => addDays(day, days)),
    nextLocalTime: each(zones.flatMap((zone) => [NOW, makassarMidnight - 1, makassarMidnight, Date.UTC(2026, 2, 8, 6, 30) / 1000].flatMap((after) => [0, 150, 420, 600].map((minute) => ({ after, minute, zone })))), (i) => nextLocalTime(i.after, i.minute, i.zone)),
    window: each(windows.flatMap((window) => [0, 359, 360, 600, 601, 1319, 1320, 1439].map((m) => ({ at: makassarMidnight + m * 60, window, zone: MKS }))), (i) => ({ inside: inWindow(i.at, i.window, i.zone), end: windowEnd(i.at, i.window, i.zone) })),
    daysBetween: each(duePairs, (i) => calendarDaysBetween(i.now, i.dueAt, i.zone)),
    remaining: each(duePairs, (i) => formatRemaining(i.dueAt, i.now, i.zone, kinds)),
    left: each(duePairs, (i) => formatLeft(i.dueAt, i.now, i.zone, kinds)),
    dueClock: each(duePairs, (i) => formatDueClock(i.dueAt, i.now, i.zone, kinds)),
    countdownOrLate: each(duePairs, (i) => countdownOrLate(i.dueAt, i.now, i.zone, kinds)),
    dueLines: each((['both', 'remaining', 'clock', 'countdown'] as const).flatMap((format) => [-2 * H, 45 * MIN, 19 * DAY].map((o) => ({ dueAt: NOW + o, now: NOW, zone: MKS, format }))), (i) => taskDueLines(i.dueAt, i.now, i.zone, kinds, 'id', i.format)),
    ago: each([-100, 0, 59, 60, 300, 3599, 3600, 7200, 86_399, 86_400, 3 * DAY].map((o) => ({ at: NOW - o, now: NOW })), (i) => formatAgo(i.at, i.now, kinds)),
    due: each(zones.flatMap((zone) => [...instants, Date.UTC(2026, 10, 17, 16, 0) / 1000, Date.UTC(2026, 10, 17, 16, 1) / 1000, Date.UTC(2026, 7, 16, 16, 5) / 1000, Date.UTC(2026, 10, 14, 4, 0) / 1000].map((at) => ({ at, zone }))), (i) => ({ id: formatDue(i.at, 'id', i.zone), en: formatDue(i.at, 'en', i.zone) })),
    minuteRange: each([[620, 720], [0, 1439], [1439, 1440], [60, 780]] as [number, number][], ([a, b]) => ({ id: formatMinuteRange(a, b, 'id'), en: formatMinuteRange(a, b, 'en') })),
    countdown: each(msLeft, (ms) => ({ id: formatCountdown(ms, 'id'), en: formatCountdown(ms, 'en'), spokenId: countdownLabel(ms, 'id'), spokenEn: countdownLabel(ms, 'en') })),
    quietHour: each([undefined, { startHour: 22, endHour: 6 }, { startHour: 5, endHour: 5 }].flatMap((quiet) => Array.from({ length: 24 }, (_, hour) => ({ hour, quiet: quiet ?? null }))), (i) => (i.quiet ? isQuietHour(i.hour, i.quiet) : isQuietHour(i.hour))),
    backgroundBlock: each([0, 5, 6, 10].flatMap((hour) => (['active', 'idle', 'locked'] as const).map((idle) => ({ hour, idle }))), (i) => backgroundBlockReason(fixedClock('2026-11-13', i.hour), i.idle)),
    jitter,
    staleness: each([null, 0, -5, NOW, NOW + 10, NOW - 1, NOW - H + 1, NOW - H, NOW - 7 * H - 5, NOW - 12 * H, NOW - 12 * H - 1].map((last) => ({ last, now: NOW })), (i) => ({ hours: hoursSince(i.last, i.now), stale: isStale(i.last, i.now), staleAfter1: isStale(i.last, i.now, 1) })),
    cleanTaskLink: each(links, cleanTaskLink),
    taskEvent: each(eventTasks, (t) => taskEvent(t, details)),
    taskIcs: each(eventTasks, (t) => taskIcs(taskEvent(t, details), 'tugas-123@sulo', due - DAY)),
    taskIcsName: each(names, (name) => taskIcsName({ name })),
    plainLetters: plainLetters(),
    escapeText: each(texts, escapeText),
    foldLine: each(texts, foldLine),
  };
}

/** One case per line, so a changed answer is one changed line. */
const write = (v: Record<string, unknown>) =>
  `{\n${Object.entries(v).map(([k, g]) => `${JSON.stringify(k)}: ${Array.isArray(g) ? `[\n${g.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(g)}`).join(',\n')}\n}\n`;

describe('golden vectors for the Kotlin core: time', () => {
  it('TypeScript still answers what the file says', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') {
      mkdirSync(new URL('.', FILE), { recursive: true });
      writeFileSync(FILE, text);
    }
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(JSON.parse(text));
  });
});
