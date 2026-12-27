// Golden vectors for the Kotlin core (native/core), module 8: what the attendance screens show, and which scanned
// codes may be opened (beyond sikola/attendance-link-vectors.json). All data and codes are invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/attendance.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { remarkText } from '@sulo/core/presensi/display';
import { scanConfirm } from '@sulo/core/presensi/scan-result';
import { attendanceSpread, attendanceSummary, averagePercent, courseStatus, lowestBelowAverage } from '@sulo/core/presensi/service';
import type { RecapRow, SessionRow } from '@sulo/core/presensi/types';
import { attendanceScanAllowed } from '@sulo/core/remote/attendance-scan';
import { ATTENDANCE_PAGE, parseAttendanceLink } from '@sulo/core/sikola/attendance-link';
import type { CourseRecord } from '@sulo/core/types';

const FILE = new URL('../../../native/core/vektor/attendance.json', import.meta.url);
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

const H = 3600;
const NOW = 1_794_535_200; // Fri 13 Nov 2026, 10.00 in Makassar

const r = randomFrom(81);
const recaps = times(250, () => times(Math.floor(r.next() * 6), (i): RecapRow => {
  const max = r.pick([0, 1, 3, 14, 14, 16, 32, 7.5]);
  const got = Math.min(max, r.pick([0, 1, 2.5, 7, 13, 14, 31, max, max]));
  const points = r.chance(0.12) ? null : { got, max };
  return { courseId: 401 + i, cmid: 900 + i, taken: max === 0 ? r.pick([0, 0, 2]) : r.pick([0, 5, 8]), points, percent: r.chance(0.2) || max === 0 ? r.pick([null, 80, 66.66]) : Math.round((got / max) * 1000) / 10 };
}));
/** The same to one decimal, so there is no lowest course. */
const NEAR = [66.66, 66.7].map((percent, i): RecapRow => ({ courseId: 401 + i, cmid: 900 + i, taken: 3, points: { got: 2, max: 3 }, percent }));
const courses = [401, 402, 403].map((id) => ({
  id, fullname: `MEKANIKA TANAH ${id}`, shortname: `K${id}`, startdate: 0, enddate: 0, parsed: { name: `MEKANIKA TANAH ${id}`, classLetter: null, program: null, code: null, matched: false },
  inProgress: true, past: false, activeScore: 4, activeReasons: ['inprogress'], activePin: null, alias: id === 402 ? 'Mektan' : null, color: null,
})) as CourseRecord[];

const session = (at: number | null, status: SessionRow['status']): SessionRow => ({ dateText: '', timeText: String(at), at, description: '', status, statusText: '', points: null, remarks: '' });
const scans = times(150, () => ({
  sessions: times(Math.floor(r.next() * 6), () => session(r.pick([null, NOW - 7 * 24 * H, NOW - 11 * H, NOW - 10 * H, NOW - H, NOW + H, NOW - 2 * H, NOW + 14 * H - 1, NOW + 14 * H]), r.pick(['present', 'late', 'excused', 'absent', 'unknown']))),
  zone: r.pick(['Asia/Makassar', 'Asia/Makassar', 'Asia/Jakarta', 'America/New_York']),
}));

const PARTS = ['sessid=7', 'sessid=48213', 'sessid=0', 'sessid=07', 'sessid=', 'sessid', 'sessid=12345678901', 'sessid=7a', 'sessid=٧', 'qrpass=Ab3dEf9hJk2mNp7', 'qrpass=', 'qrpass', 'qrpass=kelas A', 'qrpass=a=b', 'qrpass=é✓', 'qrpass=😀', `qrpass=${'x'.repeat(100)}`, `qrpass=${'x'.repeat(101)}`, `qrpass=${'😀'.repeat(100)}`, `qrpass=${'😀'.repeat(101)}`, 'qrpass=a%26b', 'qrpass="<>`{}|^[]\\', 'qrpass=a\tb', 'qrpass=\u007f', 'qrpass=\ud800', 'qrpass=\udc00x', 'qrpass=\ud800\ud800\udc00', 'status=1', 'x', '', 'sessid=8#a', 'QRPASS=a', 'qrpass=a#b', 'grouping=2'];
const heads = [ATTENDANCE_PAGE, ATTENDANCE_PAGE, ATTENDANCE_PAGE, ATTENDANCE_PAGE.replace('https', 'http'), ATTENDANCE_PAGE.replace('attendance.php', 'take.php'), ATTENDANCE_PAGE.replace('.id', '.id.example.org'), ATTENDANCE_PAGE.replace('sikola-v2', 'x@sikola-v2'.slice(2)).toUpperCase(), `${ATTENDANCE_PAGE}/`];
const links = [
  ...PARTS.flatMap((p) => [`${ATTENDANCE_PAGE}?${p}`, `${ATTENDANCE_PAGE}?${p}&sessid=9`, `${ATTENDANCE_PAGE}?sessid=9&${p}`]),
  ...times(150, () => `${r.pick(['', '', ' ', '\n', '\u00a0', '\ufeff', 'x'])}${r.pick(heads)}${r.pick(['?', '?', '?', '', '#'])}${times(Math.floor(r.next() * 4), () => r.pick(PARTS)).join('&')}${r.pick(['', '', '\r\n', ' '])}`),
  '', 'hadir', `${ATTENDANCE_PAGE}?sessid=7&qrpass=${'%20'.repeat(33)}`, ...[399, 400, 401].map((n) => `${ATTENDANCE_PAGE}?sessid=7`.padEnd(n, '&').slice(0, n)),
];

const switches = [undefined, null, 'on', [], {}, { attendanceScan: true }, { attendanceScan: {} }, { attendanceScan: { enabled: 'true' } }, { attendanceScan: { enabled: 1 } }, { attendanceScan: { enabled: false } }, { attendanceScan: { enabled: true } }];

function compute() {
  return {
    summary: each([...recaps, NEAR], (rows) => ({ average: averagePercent(rows), lowest: lowestBelowAverage(rows), spread: attendanceSpread(rows), summary: attendanceSummary(rows, courses) })),
    status: each([null, 0, 3].flatMap((taken) => [true, false].map((fetched) => ({ taken, fetched }))), (c) => courseStatus(c.taken === null ? undefined : { courseId: 1, cmid: 2, taken: c.taken, points: null, percent: null }, c.fetched)),
    scans: each(scans, (c) => {
      const said = scanConfirm(c.sessions, NOW, c.zone);
      return said.kind === 'recorded' ? { status: said.status, timeText: said.timeText } : null;
    }),
    remarks: each(['Self-recorded', 'self recorded.', 'SELFRECORDED', ' Self-recorded ', 'Self--recorded', 'Self-recorded!', '', 'Catatan'], (raw) => remarkText(raw, 'id') !== raw),
    links: each(links, (scanned) => parseAttendanceLink(scanned)?.url),
    switches: each(switches.flatMap((mobile) => [true, false].map((enabled) => ({ enabled, mobile }))), attendanceScanAllowed),
  };
}

describe('core vectors: attendance', () => {
  it('the reference still gives the stored vectors', () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(compute())) as Record<string, unknown[]>);
    const text = `{\n${groups.map(([name, cases]) => `"${name}": [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8')).toBe(text);
  });
});
