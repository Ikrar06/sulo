// Golden vectors for the Kotlin core (native/core), module 10: what may be kept of NEOSIA's answers, and what it shows.
// Every answer is invented (neosia-synthetic.ts); names, codes and numbers belong to nobody.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/neosia.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { addDays } from '@sulo/core/calendar/dates';
import { bundledCalendar } from '@sulo/core/calendar/remote';
import { calendarFileSchema, type CalendarFile } from '@sulo/core/calendar/schema';
import { yAxisRange } from '@sulo/core/grades/axis';
import { GRADE_LETTERS } from '@sulo/core/grades/scale';
import { bySemester, computeIpk, improvable, passedSks, readSemesters, readTranscript, semesterLabeler, simulateIpk } from '@sulo/core/grades/transcript';
import { CAPTURE_SCHEMA_VERSION, CAPTURE_TYPE, ENDPOINTS, type EndpointId } from '@sulo/core/neosia/allowlist';
import { admitCapture, sha256Hex } from '@sulo/core/neosia/bridge';
import { nextStep, sourcesDoneIn, type OpenResult } from '@sulo/core/neosia/checklist';
import { classSuffix } from '@sulo/core/neosia/class-name';
import { COURSE_MAP_KEY, neosiaKey } from '@sulo/core/neosia/course-map';
import { recordNeosiaNews } from '@sulo/core/neosia/grades';
import { NEOSIA_INVITE_KEY, readInvite, showInvite } from '@sulo/core/neosia/invite';
import { distinctCourses, linkedMeetings } from '@sulo/core/neosia/linked';
import { matchUrl } from '@sulo/core/neosia/match';
import { neosiaNudges } from '@sulo/core/neosia/nudges';
import { projectResponse, type Projected } from '@sulo/core/neosia/project';
import { holidayRanges, occurrences, scheduleIcs, semesterRange } from '@sulo/core/neosia/schedule';
import { parseCapture } from '@sulo/core/neosia/schema';
import { neosiaSessionHours, type NeosiaSessionEntry } from '@sulo/core/neosia/session-log';
import { SOURCES, sourceStatuses } from '@sulo/core/neosia/sources';
import { ingestCapture, snapshotKey, type NeosiaSnapshot, type Snapshots } from '@sulo/core/neosia/store';
import { classNow, nextClass } from '@sulo/core/neosia/today';
import { classMeetings, krsSemester, krsWindow, krsWindows, neosiaStatus, profile, readiness, showKrsCard } from '@sulo/core/neosia/view';
import { visitDue } from '@sulo/core/neosia/visit';
import type { CourseRecord } from '@sulo/core/types';
import { memoryStore } from './helpers';
import { SYNTHETIC } from './neosia-synthetic';

const FILE = new URL('../../../native/core/vektor/neosia.json', import.meta.url);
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
const r = randomFrom(101);
const TODAY = '2027-08-30';
const NOW = 1_800_000_000;

type Path = (string | number)[];
/** A copy with one place set, or taken away when the patch has no "set". */
function changed(value: unknown, patch: { path: Path; set?: unknown }): unknown {
  if (patch.path.length === 0) return patch.set;
  const copy = structuredClone(value) as Record<string | number, unknown>;
  const target = patch.path.slice(0, -1).reduce((o, k) => o[k] as Record<string | number, unknown>, copy);
  if ('set' in patch) target[patch.path.at(-1)!] = patch.set;
  else if (Array.isArray(target)) target.splice(Number(patch.path.at(-1)), 1);
  else delete target[patch.path.at(-1)!];
  return copy;
}
/** Every place in a value. */
function places(value: unknown, at: Path = []): Path[] {
  if (value === null || typeof value !== 'object') return [at];
  return [at, ...Object.entries(value).flatMap(([k, v]) => places(v, [...at, Array.isArray(value) ? Number(k) : k]))].filter((p) => p.length > 0);
}

// --- Which address gives which answer.
const API = 'https://api.neosia.unhas.ac.id/api/mahasiswa/';
const addresses = [
  ...ENDPOINTS.flatMap((e) => ['', '/', '?a=1', '/12', '/12/20251', '/1/2/3', '/0f8fad5b-d9cb-469f-a165-70867728950e', '/ganjil', '/1234567890123', '/ABCDEF12', 'x'].map((tail) => `https://api.neosia.unhas.ac.id/${e.path}${tail}`)),
  `${API}mahasiswa/mahasiswa`, `${API}mahasiswa/mahasiswa/12`, `${API}pengunduran-diri-semester`, `${API}belanja_krs/pengunduran-diri-semester`, `${API}getStatusPembayaran`, `${API}belanja_krs/lain`, 'https://api.neosia.unhas.ac.id/v2/api/mahasiswa/dashboard',
  'https://api.neosia.unhas.ac.id/mahasiswa/mahasiswa/api/mahasiswa/dashboard', 'https://api.neosia.unhas.ac.id//api//mahasiswa/dashboard', 'http://api.neosia.unhas.ac.id/api/mahasiswa/dashboard', 'https://neosia.unhas.ac.id/api/mahasiswa/dashboard', 'https://api.neosia.unhas.ac.id.example.org/api/mahasiswa/dashboard',
  'https://jsonplaceholder.typicode.com/api/mahasiswa/dashboard', 'https://API.neosia.unhas.ac.id/api/mahasiswa/dashboard', 'https://api.neosia.unhas.ac.id/API/mahasiswa/dashboard', 'https://api.neosia.unhas.ac.id/', 'bukan alamat', '',
];

// --- What stays of an answer: the synthetic one, with one place changed.
const odd = [
  null, true, 3, 3.25, 0, -2, 1e12, 999_999_999_999, '3', '2,5', ' 4 ', '1234', '', 'Teks biasa', 'H07123000', '123456789012345', 'no 12345678901234', 'a@b.co', 'a @b.co', 'a@b', '+621234567', '+62123456', '081234567', 'x081234567', '0812345', '08123456', 'Rp 5.000', 'rp.5', 'Rp  5', 'sRp5', 'corp 12', 'Rp',
  'é'.repeat(200), 'a'.repeat(201), [], [1, 'dua', null, [3]], {}, { nama: 'Isi', nim: 'x' }, times(401, (i) => i % 7),
];
const answers = ENDPOINTS.flatMap((e) => {
  const raw = SYNTHETIC[e.id];
  const spots = places(raw).filter((p) => !p.includes('mahasiswa') && !p.includes('prodi'));
  return [
    { endpoint: e.id, wrap: [] as string[] }, { endpoint: e.id, wrap: ['data'] }, { endpoint: e.id, wrap: ['result', 'data'] }, { endpoint: e.id, wrap: ['data', 'result', 'results'] }, { endpoint: e.id, wrap: ['isi'] },
    ...times(45, () => ({ endpoint: e.id, wrap: r.pick([[], [], ['data']]), patch: r.chance(0.12) ? { path: r.pick(spots) } : { path: r.pick(spots), set: r.pick(odd) } })),
  ];
});
const specOf = (id: EndpointId) => ENDPOINTS.find((e) => e.id === id)!.spec;
const project = (id: EndpointId, raw: unknown): Projected | null => {
  const result = projectResponse(specOf(id), raw);
  return result.status === 'ok' ? result.data : null;
};
const wrapped = (raw: unknown, wrap: readonly string[]) => [...wrap].reverse().reduce<unknown>((inner, key) => ({ [key]: inner }), raw);

// --- Which messages pass.
const good = (id: EndpointId) => ({ type: CAPTURE_TYPE, v: CAPTURE_SCHEMA_VERSION, endpoint: id, status: 'ok', at: 1, data: project(id, SYNTHETIC[id]) });
const messages = [
  ...ENDPOINTS.map((e) => ({ endpoint: e.id })),
  ...[
    { path: ['type'], set: 'lain' }, { path: ['type'] }, { path: ['v'], set: 1 }, { path: ['v'], set: '2' }, { path: ['endpoint'], set: 'getStatusPembayaran' }, { path: ['at'], set: 0 }, { path: ['at'], set: 1.5 }, { path: ['at'] }, { path: ['tambahan'], set: 1 }, { path: ['status'], set: 'unknown_shape' }, { path: ['status'], set: 'baik' }, { path: ['status'] },
    { path: ['data'] }, { path: ['data'], set: null }, { path: ['data'], set: [] }, { path: ['data'], set: {} }, { path: ['data', 'nim'], set: 'x' }, { path: ['data', 'indeks_prestasi', 'nim'], set: 'x' }, { path: ['data', 'indeks_prestasi'], set: 3 }, { path: ['data', 'pembayaran', 'sudah_bayar'], set: 1e13 }, { path: ['data', 'pembayaran', 'sudah_bayar'], set: 'a@b.co' },
  ].map((patch) => ({ endpoint: 'dashboard' as EndpointId, patch })),
  ...ENDPOINTS.flatMap((e) => {
    const spots = places(good(e.id).data).map((p) => ['data', ...p]);
    return times(8, () => ({ endpoint: e.id, patch: r.chance(0.15) ? { path: r.pick(spots) } : { path: r.pick(spots), set: r.pick(odd) } }));
  }),
];

// --- Data as NEOSIA might send it, with the same field once as a number and once as a text.
const yes = () => r.pick([true, false, 1, 0, '1', '0', 'true', 'false', null, 'ya']);
const maybe = <T,>(value: T, p = 0.88) => (r.chance(p) ? { value } : {});
const put = (fields: Record<string, { value?: unknown }>) => Object.fromEntries(Object.entries(fields).filter(([, f]) => 'value' in f).map(([k, f]) => [k, f.value]));
const code = () => r.pick(['23D12100001', '23D12100002', '23D12100003', '23U02130102', null, ' 23D12100002 ']);
const day = () => r.pick(['', ' 08:00:00', 'T08:00:00Z']);
const clock = () => r.pick(['07:30:00', '7.30', '08:00', '10:10', '13:00:00', '15:40', '24:00', '9', null]);
const TERMS = [20251, '20251', 20252, 20261, '20262', null];
const classRow = () => put({
  nama: maybe(r.pick(['A', 'b', 'STATISTIKA B', 'Mekanika Fluida - Kls. Informatika', '', null, 3])), is_batal: maybe(r.pick([false, false, false, true, 1, '0', null])), sks: maybe(r.pick([2, 3, 2.5])),
  mata_kuliah: maybe(put({ kode: maybe(code()), nama_resmi: maybe(r.pick(['MEKANIKA FLUIDA', 'STATISTIKA', 'HIDROLOGI TERAPAN', '', null]), 0.95), nama_singkat: maybe(r.pick(['MEKFLU', 'Stat', null])) }), 0.96),
  jadwal_kuliahs: maybe(times(r.pick([1, 1, 2, 3, 0]), () => put({ day_of_week: maybe(r.pick([0, 1, 2, 3, 4, 5, 6, 7, '3', 8, 2.5, null]), 0.96), start_time: maybe(clock(), 0.96), end_time: maybe(r.pick(['16:20:00', '17:00', '09:10', clock()])), ruang: maybe(r.pick([{ kode: 'R1', nama: 'Ruang 1' }, { kode: 'R2', nama: ' ' }, {}])) }))),
  dosens: maybe([{ nama: 'Dr. Contoh Satu' }, {}, { nama: r.pick(['Dosen Dua', null]) }].slice(0, r.pick([0, 1, 3]))),
});
const semester = () => put({ kode: maybe(r.pick(['20262', 20261])), jenis: maybe(r.pick(['Genap', 'Ganjil', null])), tahun_ajaran: maybe('2026/2027') });
const gpa = () => put({ indeks_prestasi_semester: maybe(r.pick([3.6, '3,45', null])), indeks_prestasi_kumulatif: maybe(r.pick([3.51, '3.2', null])), jumlah_sks: maybe(r.pick([64, '70', 'x'])) });
const transcriptRow = () => put({
  kode_mata_kuliah: maybe(code()), nama_mata_kuliah: maybe(r.pick(['KALKULUS I', 'FISIKA DASAR', 'STATISTIKA', '', null])), sks: maybe(r.pick([3, '3', '2,5', ' 2 ', 0, -1, 'tiga', 20])), nilai_huruf: maybe(r.pick([...GRADE_LETTERS, 'a -', ' b', 'T', 'K', '', null])),
  id_semester: maybe(r.pick(TERMS)), is_used: maybe(yes()), is_alih_kredit: maybe(yes()), is_manual: maybe(yes()),
});
const make: Partial<Record<EndpointId, () => unknown>> = {
  belanja_krs: () => ({ kartu_rencana_studi: put({ is_approved: maybe(yes()), is_locked: maybe(r.pick([false, false, 0, true])), is_current: maybe(yes()), prodi_semester: maybe({ semester: semester() }), kelas_kuliahs: maybe(times(r.pick([0, 1, 2, 4, 6]), classRow), 0.95) }) }),
  checkJadwalBelanjaKRS: () => ({ prodiSemesterJadwalKrses: times(r.pick([0, 1, 2, 3]), () => {
    const start = addDays(TODAY, Math.floor(r.next() * 80) - 40);
    return put({ tanggal_mulai: maybe(`${start}${day()}`, 0.95), tanggal_berakhir: maybe(r.pick([`${addDays(start, r.pick([0, 5, 20, -1]))}${day()}`, 'besok'])), semester_tipe_jadwal: maybe(put({ name: maybe('perubahan_krs'), caption: maybe(r.pick(['Perubahan KRS', '', null])) })) });
  }) }),
  max_sks: () => put({ max_sks: maybe(r.pick([24, '24', null])), limits: maybe({ total: r.pick([22, null]) }), current_sks: maybe({ available: r.pick([19, '4', null]) }), context: maybe(put({ current_semester: maybe(r.pick([4, '5', 0, 31, null])) })) }),
  dashboard: () => put({ indeks_prestasi: maybe(put({ ipk: maybe(r.pick([3.51, '3,2', null])), jumlah_sks_dilulusi: maybe(r.pick([64, '70', null])) })), masa_studi: maybe(put({ maksimal: maybe(r.pick([14, '14', null])), sisa: maybe(r.pick([10, '9', null])) })), pembayaran: maybe({ sudah_bayar: yes() }) }),
  getTranskripMahasiswa: () => put({ transkrip: maybe(times(r.pick([0, 3, 8, 14]), transcriptRow), 0.95), current_indeks_prestasi: maybe(gpa()) }),
  'indeks_prestasi/current': () => put({ currentIndeksPrestasi: maybe(gpa()) }),
  'mahasiswa/semester': () => ({ semesters: [20251, 20252, 20261, '20262'].filter(() => r.chance(0.8)).map((id) => put({ id: maybe(id, 0.95), kode: maybe(String(id)), jenis: maybe(r.pick(['Ganjil', 'Genap'])), tahun_ajaran: maybe(`${String(id).slice(0, 4)}/${Number(String(id).slice(0, 4)) + 1}`) })) }),
  check_survey_status: () => ({ is_filled: yes() }),
  getCurrentPenasihatAkademik: () => ({ currentPenasihatAkademik: r.pick([{ dosen: { nama: ' Dr. Contoh Satu ' } }, { dosen: { nama: '' } }, {}]) }),
  'prodi_semester/active': () => ({ activeProdiSemester: { semester: semester() } }),
  kelas_kuliah_tersedia: () => ({ semesters: {} }),
};
const snapshots = (p: number): Snapshots => Object.fromEntries(ENDPOINTS.filter((e) => make[e.id] && r.chance(p)).map((e) => [e.id, { endpoint: e.id, v: CAPTURE_SCHEMA_VERSION, data: r.chance(0.96) ? make[e.id]!() : null, changedAt: 100, seenAt: 100 + Math.floor(r.next() * 50), unknownShapeAt: r.chance(0.1) ? 120 : null } as NeosiaSnapshot]));

const course = (id: number, name: string, cls: string | null, kode: string | null, more: Partial<CourseRecord> = {}): CourseRecord =>
  ({ id, fullname: name, shortname: 'x', startdate: 0, enddate: 0, parsed: { name, classLetter: cls, program: null, code: kode, matched: kode !== null }, inProgress: true, past: false, activeScore: 3, activeReasons: [], activePin: null, alias: null, color: null, ...more });
const courses = [
  course(11, 'MEKANIKA FLUIDA', 'B', '23D12100001', { inProgress: false, activeScore: -3 }), course(12, 'MEKANIKA FLUIDA', 'A', '23D12100001'), course(13, 'STATISTIKA', 'C', '23D12100002', { inProgress: false }), course(14, 'STATISTIKA', 'D', '23D12100002', { alias: 'Statistik kita', color: 'course-7' }), course(15, 'HIDROLOGI', null, null),
];
const calendars: Record<string, CalendarFile> = { small: calendarFileSchema.parse(JSON.parse(readFileSync(new URL('../../../native/core/vektor/calendar.json', import.meta.url), 'utf8')).small), bundled: bundledCalendar() };

const states = times(110, () => ({
  snapshots: snapshots(0.85), links: r.pick<Record<string, number | null>>([{}, {}, { '23D12100001': 15 }, { '23D12100002': null, 'name:STATISTIKA': 14 }, { '23D12100003': 99, 'name:HIDROLOGI TERAPAN': 15 }]),
  calendar: r.pick(['small', 'small', 'bundled']), today: '', minute: r.pick([0, 439, 440, 450, 469, 470, 480, 549, 550, 600, 609, 610, 770, 780, 930, 940, 979, 980, 1019, 1020]), signedIn: r.chance(0.5), last: r.pick([null, 'signed_in', 'needs_login', 'closed'] as OpenResult[]), withC: r.chance(0.5), krs: r.chance(0.7), sanggah: r.chance(0.7),
})).map((s) => ({ ...s, today: s.calendar === 'small' ? addDays('2027-07-25', Math.floor(r.next() * 200)) : addDays('2026-07-20', Math.floor(r.next() * 380)) }));

const windowOf = (w: ReturnType<typeof krsWindow>) => w && [w.start, w.end, w.caption, w.source === 'calendar'];
function view(s: (typeof states)[number]) {
  const file = calendars[s.calendar]!;
  const calendarKrs = file.kegiatan.filter((k) => k.kategori === 'krs').map((k) => ({ mulai: k.mulai, selesai: k.selesai ?? null }));
  const window = krsWindow(s.snapshots, s.today, calendarKrs);
  const holidays = holidayRanges(file);
  const meetings = linkedMeetings(classMeetings(s.snapshots), courses, s.links);
  const label = (m: (typeof meetings)[number] | null) => m && [m.code, m.name, m.weekday, m.start];
  const next = nextClass(meetings, s.today, s.minute, holidays);
  const done = sourcesDoneIn(s.snapshots);
  const nonEmpty = Object.keys(s.snapshots).length > 0;
  const profiled = profile(s.snapshots);
  return {
    windows: krsWindows(s.snapshots).map(windowOf), window: windowOf(window), card: showKrsCard(window, s.today),
    readiness: readiness(s.snapshots, window, s.today).map((i) => Object.values({ ...i, window: undefined }).filter((v) => v !== undefined)),
    meetings: meetings.map((m) => [m.code, m.name, m.shortName, m.className, m.sks, m.weekday, m.start, m.end, m.room, m.lecturers, m.key, m.course?.id ?? null, m.how === 'manual', m.displayName, m.classLabel, m.optedOut, m.color]),
    distinct: distinctCourses(meetings).map(label), next: next && [label(next.meeting), next.day], now: label(classNow(meetings, s.today, s.minute, holidays)),
    week: occurrences(meetings, s.today, addDays(s.today, 8), holidays).map((o) => [label(o.meeting as never), o.day, o.holiday]),
    profile: profiled && [profiled.semester, profiled.sksPassed, profiled.ipk, profiled.ips, profiled.masaStudi?.maksimal ?? null, profiled.masaStudi?.sisa ?? null],
    pages: sourceStatuses(s.snapshots, SOURCES).map((p) => [p.source.url, p.seenAt]), step: nextStep({ signedIn: s.signedIn || nonEmpty, lastResult: s.last, done }),
    status: neosiaStatus(s.snapshots), ics: scheduleIcs(classMeetings(s.snapshots), file, semesterRange(file, s.today), krsSemester(s.snapshots), '20270701T000000Z'),
    nudges: neosiaNudges(file.kegiatan, { krs: s.krs, sanggah: s.sanggah } as never).map((n) => [n.id, n.nudge, n.mulai, n.selesai]),
  };
}
function grades(s: (typeof states)[number]) {
  const data = s.snapshots.getTranskripMahasiswa?.data;
  const rows = readTranscript(data);
  const label = semesterLabeler(rows, readSemesters(s.snapshots['mahasiswa/semester']?.data));
  const ids = [...new Set(rows.map((x) => x.semester).filter((x): x is string => x !== null))];
  const some = Object.fromEntries(rows.filter((_, i) => i % 3 === 0).map((x) => [x.key, s.withC ? 'A' : 'C+']));
  return {
    rows: rows.map((x) => [x.key, x.code, x.name, x.sks, x.letter, x.semester, x.used, x.transfer, x.manual]), gpa: computeIpk(rows), passed: passedSks(rows), improvable: improvable(rows, s.withC).map((x) => x.key),
    semesters: bySemester(rows).map((g) => [g.semester === '-' ? null : g.semester, g.rows.length, g.ips, g.sks]), names: ids.map((id) => [id, ...Object.values(label(id))]), simulated: simulateIpk(rows, some),
  };
}

// --- A session of pages: what each batch of messages leaves behind.
const stories = times(40, () => ({
  on: r.chance(0.93), config: r.chance(0.93), account: r.chance(0.9),
  steps: times(7, () => ({ wait: r.pick([0, 0, 3, 5, 60, 90_000]), messages: times(r.pick([1, 2, 3]), () => {
    const endpoint = r.pick<EndpointId>(['getTranskripMahasiswa', 'getTranskripMahasiswa', 'getTranskripMahasiswa', 'dashboard', 'belanja_krs']);
    if (r.chance(0.15)) return { type: CAPTURE_TYPE, v: 2, endpoint, status: 'unknown_shape', at: 1 };
    const rows = ['23D12100001', '23D12100002', '23D12100003'].slice(0, r.pick([1, 2, 3, 3])).map((kode) => ({ kode_mata_kuliah: kode, nama_mata_kuliah: 'NAMA DI NEOSIA', id_semester: 20261, nilai_huruf: r.pick([null, 'A', 'B', 'A']) }));
    return { type: CAPTURE_TYPE, v: r.chance(0.95) ? 2 : 1, endpoint, status: 'ok', at: 1, data: endpoint === 'getTranskripMahasiswa' ? { transkrip: rows } : endpoint === 'dashboard' ? { masa_studi: { maksimal: 14, sisa: r.pick([9, 10]) } } : { kartu_rencana_studi: { is_locked: r.chance(0.5) } } };
  }) })),
}));

async function play(story: (typeof stories)[number]) {
  let now = NOW;
  let recent = new Map<string, number>();
  const store = memoryStore({ 'global:neosia': { enabled: story.on, changedAt: 1 }, 'global:remoteConfig': { enabled: story.config, minIntervalMinutes: 180, message: '', fetchedAt: 0 }, ...(story.account ? { 'global:currentUser': 5, 'u:5:courses': courses } : {}), [COURSE_MAP_KEY]: { '23D12100003': 15 } });
  const out = [];
  for (const step of story.steps) {
    now += step.wait;
    const results = [];
    let news = 0;
    for (const message of step.messages) {
      const verdict = await admitCapture(message, recent, now * 1000, sha256Hex);
      recent = verdict.recent;
      if (!verdict.capture) continue;
      const result = await ingestCapture(store, now, verdict.capture);
      if (result.kind !== 'stored') continue;
      results.push([result.endpoint, result.changed, result.baseline]);
      // Moved classes come to the Kotlin core with the 2.0.0 kinds of news; until then these hold the grades alone.
      if (result.endpoint === 'getTranskripMahasiswa') news += await recordNeosiaNews(store, now, result);
    }
    const kept = Object.fromEntries(await Promise.all(['getTranskripMahasiswa', 'dashboard', 'belanja_krs'].map(async (id) => [id, (await store.get(snapshotKey(id as EndpointId))) ?? null])));
    out.push({ results, news, kept, log: (await store.get('u:5:changes')) ?? null });
  }
  return out;
}

// --- Visits, the invite, the session log.
const kegiatan = (kategori: string, mulai: string, selesai: string | null) => ({ kategori, mulai, selesai });
const visits = times(120, () => ({ on: r.chance(0.9), last: r.pick([null, 0, 3600, 21 * 3600, 22 * 3600, 23 * 3600, 6 * 86_400, 7 * 86_400 - 7200, 7 * 86_400 - 7201, 8 * 86_400]), events: [kegiatan(r.pick(['krs', 'nilai', 'uas']), r.pick(['2027-08-30', '2027-08-01', '2027-08-31']), r.pick([null, '2027-08-30', '2027-09-04', '2027-08-29']))] }));
const invites = times(160, () => ({ dismissal: r.pick([null, { dismissedAt: null, dismissedDay: null }, { dismissedAt: NOW - r.pick([0, 10, 20, 30, 31]) * 86_400 + r.pick([0, 1]), dismissedDay: r.pick([null, '2027-08-15', '2027-08-16', '2027-08-17', '2027-08-29']) }]), events: times(r.pick([0, 1, 2]), () => kegiatan(r.pick(['krs', 'krs', 'uas']), r.pick(['2027-08-30', '2027-08-31', '2027-09-13', '2027-09-14', '2027-08-20']), r.pick([null, '2027-09-20', '2027-08-29']))) }));
const logs = times(30, () => {
  let at = NOW;
  return times(8, (): NeosiaSessionEntry => ({ at: (at += Math.floor(r.next() * 200_000)), event: r.pick(['signed_in', 'signed_in', 'needs_login'] as const), via: r.pick(['tap', 'visit'] as const) }));
});
const classNames = [null, '', ' ', 'A', 'STATISTIKA B', 'statistika  b', 'Statistika', 'STATISTIKA - Kls. Informatika', 'STATISTIKA LANJUT (B)', '(B)', '.B.', 'B.', 'Stat — C', 'MEKANIKA'];

async function compute() {
  return {
    synthetic: SYNTHETIC,
    courses,
    letters: GRADE_LETTERS,
    addresses: each(addresses, (url) => {
      const match = matchUrl(url);
      return match?.kind === 'endpoint' ? match.endpoint.id : null;
    }),
    answers: each(answers, (a) => project(a.endpoint, wrapped('patch' in a ? changed(SYNTHETIC[a.endpoint], a.patch!) : SYNTHETIC[a.endpoint], a.wrap))),
    messages: each(messages, (m) => parseCapture('patch' in m ? changed(good(m.endpoint), m.patch as never) : good(m.endpoint)) !== null),
    states: each(states, (s) => ({ ...view(s), grades: grades(s) })),
    stories: await Promise.all(stories.map(async (story) => ({ in: story, out: await play(story) }))),
    visits: each(visits, (v) => visitDue({ consented: true, configAllows: true, moduleOn: v.on, lastVisitAt: v.last === null ? null : NOW - v.last, now: NOW, today: TODAY, kegiatan: v.events as never })),
    invites: await Promise.all(invites.map(async (i) => {
      const kept = await readInvite(memoryStore(i.dismissal ? { [NEOSIA_INVITE_KEY]: i.dismissal } : {}));
      return { in: i, out: showInvite({ moduleOn: false, ...kept, now: NOW, today: TODAY, krsWindows: i.events.filter((k) => k.kategori === 'krs') }) };
    })),
    logs: each(logs, neosiaSessionHours),
    labels: each(classNames, (name) => classSuffix(name, ['STATISTIKA', 'Stat', null, 'STATISTIKA LANJUT'])),
    keys: each([{ code: '23D12100001', name: 'X' }, { code: null, name: 'X Y' }], neosiaKey),
    axes: each([[], [4], [3.99, 3.2], [3.74], [3.76], [2.1, 3], [1.99], [0], [0.2, 3], [2.25], [2.24], [3.5], [3.51], [2.5, 4]], yAxisRange),
  };
}

describe('core vectors: neosia', () => {
  it('the reference still gives the stored vectors', async () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(await compute())) as Record<string, unknown>);
    const written = (value: unknown) => (Array.isArray(value) ? `[\n${value.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(value));
    const text = `{\n${groups.map(([name, cases]) => `"${name}": ${written(cases)}`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8')).toBe(text);
  });
});
