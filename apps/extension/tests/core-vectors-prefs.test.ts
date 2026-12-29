// Golden vectors for the Kotlin core (native/core), module 5: the device's settings and the account states. One
// setting that cannot be read never takes the others with it. All data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/prefs.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { accountStatus, decidePopupScreen, setupStatus } from '@sulo/core/account/state';
import { DEFAULT_PREFS, normalizeNickname, PREFS_KEY, readPrefs, type Prefs } from '@sulo/core/prefs';
import type { SessionState } from '@sulo/core/types';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/prefs.json', import.meta.url);

type Json = null | boolean | number | string | Json[] | { [key: string]: Json };
const read = async (value: Json) => readPrefs(memoryStore(value === null ? {} : { [PREFS_KEY]: value }));

const base = DEFAULT_PREFS as unknown as Record<string, Json>;
const reminders = base.reminders as Record<string, Json>;
const ODD: Json[] = [null, '', 'x', 'en', 'dark', 'lite', 'clock', 'none', 0, 1, 10, 20, 99, 100, 144, 200, 201, 1439, 1440, 1989, 1990, 2024, 2100, 2101, 2024.5, -1, true, false, [], {}];

function settings(): Json[] {
  const one = Object.keys(base).flatMap((key) => ODD.map((value): Json => ({ [key]: value })));
  const inReminders = Object.keys(reminders).flatMap((key) => ODD.map((value): Json => ({ reminders: { ...reminders, [key]: value } })));
  const stages: Json[] = [[180], [60, 4320], [60, 60, 1440], [360, 180, 60, 4320, 1440], [61], [180, 'x'], [180, null], ['180'], [180.5]];
  const parts: Json[] = [
    ...stages.map((s) => ({ reminders: { ...reminders, stages: s } })),
    ...ODD.flatMap((v): Json[] => [{ reminders: { quiet: { enabled: true, startMin: v, endMin: 5 } } }, { reminders: { quiet: { enabled: false, startMin: 5, endMin: v } } }, { reminders: { quiet: { enabled: v, startMin: 5, endMin: 6 } } }, { reminders: { morning: { enabled: true, atMin: v } } }, { reminders: { morning: { enabled: v, atMin: 3 } } }]),
    ...ODD.flatMap((v): Json[] => [{ updates: { materials: v, deadlines: false, grades: true, forum: false } }, { updates: { materials: false, deadlines: true, grades: v, forum: false } }, { calendar: { krs: v, uas: false } }, { calendarFilter: { kuliah: v, tugas: false } }]),
    { calendar: { krs: false, ukt: false, uts: false, uas: false, pembatalan: false, pengunduran: false, sanggah: false, libur: false } }, { updates: { materials: false } }, { nickname: `  ${'😀'.repeat(30)} ` }, { nickname: `${'a'.repeat(23)} b` },
    { locale: 'id', theme: 'light', dueFormat: 'countdown', nickname: 'Ikrar', angkatan: 2023, privacyMode: true, sksTarget: 146, mkpkLoad: 'none', gradesShown: true, animation: 'full', doneToSikola: true, lain: 5 },
  ];
  return [null, [], 5, 'rusak', {}, ...one, ...inReminders, ...parts];
}

const NAMES = ['', ' Ikrar ', 'a'.repeat(30), '😀'.repeat(24), '😀'.repeat(25), `${'a'.repeat(23)}😀b`, `${'a'.repeat(23)} b`, '\u00a0x\u2003', '\ud83d'.repeat(30)];
const STATES: SessionState[] = ['UNKNOWN', 'OK', 'EXPIRED', 'OFFLINE'];

async function build() {
  const seen = new Set<string>();
  const cases = [];
  for (const value of settings()) {
    const prefs: Prefs = await read(value);
    // Only what is not standard, so a case says what it is about.
    const out = Object.fromEntries(Object.entries(prefs).filter(([k, v]) => JSON.stringify(v) !== JSON.stringify(base[k])));
    const line = JSON.stringify({ in: value, out });
    if (!seen.has(line)) cases.push({ in: value, out });
    seen.add(line);
  }
  const accounts = [true, false].flatMap((hasUser) => STATES.flatMap((session) => [true, false].flatMap((pending) => [null, 5].map((completedAt) => ({ hasUser, session, pending, completedAt })))));
  return {
    standard: [{ in: null, out: DEFAULT_PREFS }],
    prefs: cases,
    nicknames: NAMES.map((n) => ({ in: n, out: normalizeNickname(n) })),
    accounts: accounts.map((x) => {
      const account = accountStatus({ hasUser: x.hasUser, session: x.session, pending: x.pending ? { userId: 9, detectedAt: 1, lastCheckAt: 1, deferredAt: null } : null });
      const setup = setupStatus(x);
      return { in: x, out: { account, setup, screen: decidePopupScreen(account, setup) } };
    }),
  };
}

const write = (groups: Record<string, unknown[]>) => `{\n${Object.entries(groups).map(([name, cases]) => `${JSON.stringify(name)}: [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;

describe('vectors of the Kotlin core: settings and accounts', () => {
  it('hold the answers of TypeScript', async () => {
    const text = write(await build());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
