// Golden vectors for the Kotlin core (native/core), module 9: which calendar file counts, and what each day shows.
// The calendar that ships with Sulo is public; "small" and everything else is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/calendar.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { countdownOf } from '@sulo/core/calendar/countdown';
import { currentWeek } from '@sulo/core/calendar/current-week';
import { addDays } from '@sulo/core/calendar/dates';
import { FEED_IDS, feedUrl } from '@sulo/core/calendar/feeds';
import { CALENDAR_GROUPS, calendarEvents, eventsOnDay, GROUP_OF_KATEGORI, holidayDays, upcomingEvents, type CalEvent, type GroupFilter } from '@sulo/core/calendar/groups';
import { mentionsAngkatan, monthGrid, shiftMonth } from '@sulo/core/calendar/month';
import { bundledCalendar, CALENDAR_FILE_KEY, CALENDAR_KEY, readCalendar, refreshCalendar } from '@sulo/core/calendar/remote';
import { buildRecurringEvent, planRecurrence } from '@sulo/core/calendar/rrule';
import { calendarFileSchema, KATEGORI, type CalendarFile } from '@sulo/core/calendar/schema';
import { calendarStatus } from '@sulo/core/calendar/status';
import { SHORT_LABEL_KATEGORI, upcomingList } from '@sulo/core/calendar/upcoming';
import { layoutWeek, periodAt } from '@sulo/core/calendar/week-layout';
import { createScheduler } from '@sulo/core/net/scheduler';
import { fetchSlotHour } from '@sulo/core/remote/fetch-public';
import { memoryStore } from './helpers';

const FILE = new URL('../../../native/core/vektor/calendar.json', import.meta.url);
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
const r = randomFrom(91);

const event = (id: string, kategori: string, mulai: string, selesai: string | null, more: object = {}) =>
  ({ id, semester: 'awal', kategori, judul: `Judul ${id}`, mulai, selesai, ujung_terbuka: selesai === null, audiens: 'mahasiswa', jenjang: ['semua'], status_verifikasi: 'cocok_pdf', asal: 'pdf', ...more });
const holiday = (id: string, mulai: string, selesai: string) => ({ id, nama: `Libur ${id}`, mulai, selesai, jenis: 'libur_nasional', status_verifikasi: 'cocok_pdf' });
const weeks = (mondays: string[], more: object = {}) => ({ pekan: mondays.map((mulai, i) => ({ nomor: i + 1, mulai })), uts_pekan: null, uas_pekan: null, ...more });

/** Both semesters with a skipped week, and one of everything a day can hold. */
const small = {
  skema: 1, tahun_ajaran: '2027/2028', revisi: 2, diperbarui: '2027-07-01', diverifikasi_pada: '2027-07-01', berlaku_mulai: '2027-07-01', berlaku_sampai: '2028-01-31', zona_waktu: 'Asia/Makassar',
  sumber: { judul: 'Kalender contoh', sk: '1/CONTOH/2027', pdf_url: 'https://example.org/a.pdf', pdf_sha256: '0a'.repeat(32), halaman_url: 'https://example.org/', ics_diunduh_pada: '2027-07-01' },
  kegiatan: [
    event('krs', 'krs', '2027-08-02', '2027-08-13'),
    event('uts', 'uts', '2027-09-06', '2027-09-10', { nilai_lain: [{ mulai: '2027-09-07', selesai: null, sumber: 'ICS' }] }),
    event('uas', 'uas', '2027-10-04', '2027-10-08'),
    event('jeda', 'libur', '2027-10-09', null, { semester: null }),
    event('kkn', 'kkn', '2027-08-01', '2027-09-30', { perkiraan: true }),
    event('wisuda-a', 'wisuda', '2027-08-31', '2027-09-02'),
    event('evaluasi', 'evaluasi', '2027-08-16', '2027-08-16', { rincian: ['Angkatan 2023: 100 SKS', 'angkatan  2021'], jenjang: ['S1', 'D4'] }),
    event('a-magister', 'nilai', '2027-08-16', '2027-08-20', { jenjang: ['S2'] }),
    event('daftar', 'penerimaan', '2027-08-09', '2027-09-12', { audiens: 'calon_mahasiswa' }),
    event('lain', 'lainnya', '2027-08-16', '2027-08-17', { audiens: 'umum' }),
  ],
  libur_nasional: [holiday('hut', '2027-08-17', '2027-08-17'), holiday('cuti', '2027-09-09', '2027-09-13')],
  pekan: {
    awal: weeks(['2027-08-16', '2027-08-23', '2027-08-30', '2027-09-06', '2027-09-20', '2027-09-27', '2027-10-04'], { dikecualikan: [{ mulai: '2027-09-13', alasan: 'Cuti bersama' }], uts_pekan: 4, uas_pekan: 7 }),
    akhir: weeks(['2028-01-17', '2028-01-24', '2028-01-31']),
  },
};

// --- Which file counts: the small file with one thing changed. null for the value means "take the field away".
type Path = (string | number)[];
const at: Record<string, Path> = { first: ['kegiatan', 0], open: ['kegiatan', 3], other: ['kegiatan', 1, 'nilai_lain', 0], day: ['libur_nasional', 0], src: ['sumber'], week: ['pekan', 'awal'] };
const wrong: { path: Path; set?: unknown }[] = [
  ...['skema', 'tahun_ajaran', 'revisi', 'diperbarui', 'diverifikasi_pada', 'berlaku_mulai', 'berlaku_sampai', 'zona_waktu', 'sumber', 'kegiatan', 'libur_nasional', 'pekan'].flatMap((k) => [{ path: [k] }, { path: [k], set: null }, { path: [k], set: '1' }]),
  ...['id', 'semester', 'kategori', 'judul', 'mulai', 'selesai', 'ujung_terbuka', 'perkiraan', 'audiens', 'jenjang', 'status_verifikasi', 'asal', 'nilai_lain', 'rincian', 'catatan'].flatMap((k) => [{ path: [...at.first!, k] }, { path: [...at.first!, k], set: null }, { path: [...at.first!, k], set: '' }, { path: [...at.first!, k], set: 'akhir' }, { path: [...at.first!, k], set: [] }]),
  ...['id', 'nama', 'mulai', 'selesai', 'jenis', 'status_verifikasi', 'catatan'].flatMap((k) => [{ path: [...at.day!, k] }, { path: [...at.day!, k], set: null }, { path: [...at.day!, k], set: '' }]),
  ...['mulai', 'selesai', 'sumber', 'catatan'].flatMap((k) => [{ path: [...at.other!, k] }, { path: [...at.other!, k], set: null }, { path: [...at.other!, k], set: '' }]),
  ...['judul', 'sk', 'pdf_url', 'pdf_sha256', 'halaman_url', 'ics_diunduh_pada'].flatMap((k) => [{ path: [...at.src!, k] }, { path: [...at.src!, k], set: '' }, { path: [...at.src!, k], set: 'contoh' }]),
  ...['pekan', 'dikecualikan', 'uts_pekan', 'uas_pekan', 'catatan'].flatMap((k) => [{ path: [...at.week!, k] }, { path: [...at.week!, k], set: null }, { path: [...at.week!, k], set: [] }, { path: [...at.week!, k], set: 0 }, { path: [...at.week!, k], set: 2 }, { path: [...at.week!, k], set: 1.5 }]),
  { path: ['skema'], set: 2 }, { path: ['revisi'], set: 0 }, { path: ['revisi'], set: 1.5 }, { path: ['revisi'], set: 3 }, { path: ['zona_waktu'], set: 'Asia/Jakarta' },
  { path: ['tahun_ajaran'], set: '2027-2028' }, { path: ['tahun_ajaran'], set: '2027/20281' }, { path: ['berlaku_sampai'], set: '2027-06-30' }, { path: ['berlaku_sampai'], set: '2027-07-01' }, { path: ['diperbarui'], set: '1 Jul 2027' }, { path: ['tambahan'], set: { apa: 'saja' } },
  { path: [...at.first!, 'id'], set: 'uts' }, { path: [...at.first!, 'id'], set: 'hut' }, { path: [...at.first!, 'id'], set: 'KRS' }, { path: [...at.first!, 'id'], set: 'a--b' }, { path: [...at.first!, 'id'], set: '-a' }, { path: [...at.first!, 'id'], set: '2027-a-1' },
  { path: [...at.first!, 'selesai'], set: '2027-08-01' }, { path: [...at.first!, 'selesai'], set: '2027-08-02' }, { path: [...at.first!, 'ujung_terbuka'], set: true }, { path: [...at.first!, 'perkiraan'], set: true }, { path: [...at.open!, 'ujung_terbuka'], set: false }, { path: [...at.open!, 'ujung_terbuka'] },
  { path: [...at.first!, 'jenjang'], set: ['S1', 'S4'] }, { path: [...at.first!, 'jenjang'], set: ['S3', 'spesialis', 'profesi'] }, { path: [...at.first!, 'kategori'], set: 'pesta' }, { path: [...at.first!, 'rincian'], set: ['a', 1] }, { path: [...at.first!, 'asal'], set: 'ics' },
  { path: [...at.day!, 'selesai'], set: '2027-08-16' }, { path: [...at.day!, 'jenis'], set: 'cuti_bersama' },
  { path: [...at.week!, 'pekan', 1, 'nomor'], set: 3 }, { path: [...at.week!, 'pekan', 1, 'mulai'], set: '2027-08-24' }, { path: [...at.week!, 'pekan', 1, 'mulai'], set: '2027-08-30' }, { path: ['pekan', 'awal'], set: null }, { path: ['pekan', 'akhir'], set: null }, { path: ['pekan', 'akhir'] }, { path: [...at.week!, 'dikecualikan', 0, 'alasan'], set: '' },
];

function changed(patch: { path: Path; set?: unknown }): unknown {
  const copy = structuredClone(small) as unknown as Record<string | number, unknown>;
  const last = patch.path.at(-1)!;
  const target = patch.path.slice(0, -1).reduce((o, k) => o[k] as Record<string | number, unknown>, copy);
  if ('set' in patch) target[last] = patch.set;
  else delete target[last];
  return copy;
}

const lean = (file: CalendarFile) => ({
  year: file.tahun_ajaran, revision: file.revisi, until: file.berlaku_sampai, decree: file.sumber.sk, pdf: file.sumber.pdf_url, page: file.sumber.halaman_url,
  events: file.kegiatan.map((k) => [k.id, k.semester, k.kategori, k.judul, k.mulai, k.selesai, k.perkiraan, k.audiens, k.rincian, k.jenjang]),
  holidays: file.libur_nasional.map((l) => [l.id, l.nama, l.mulai, l.selesai]),
  weeks: [file.pekan.awal, file.pekan.akhir].map((p) => p && [p.pekan.map((w) => [w.nomor, w.mulai]), p.dikecualikan.map((w) => [w.mulai, w.alasan]), p.uts_pekan, p.uas_pekan]),
});

// --- What each day shows.
const calendars: Record<string, CalendarFile> = { small: calendarFileSchema.parse(small), bundled: bundledCalendar() };
const ranges = { small: ['2027-07-25', 200], bundled: ['2026-05-25', 420] } as const;
const days = Object.entries(ranges).flatMap(([calendar, [from, n]]) => times(n, (i) => ({ calendar, day: addDays(from, i) })).filter((_, i) => calendar === 'small' || i % 3 === 0));

const week = (file: CalendarFile, day: string) => {
  const { semester, info } = currentWeek(file, day);
  return { semester, ...info };
};
const filters = times(24, (i): GroupFilter => Object.fromEntries(CALENDAR_GROUPS.map((g) => [g, i === 0 || r.chance(0.7)])) as GroupFilter);
const grids = filters.map((filter, i) => {
  const calendar = r.pick(['small', 'small', 'bundled']);
  const monday = calendar === 'small' ? addDays('2027-07-26', 7 * Math.floor(r.next() * 12)) : addDays('2026-07-27', 7 * Math.floor(r.next() * 45));
  const day = () => addDays(monday, Math.floor(r.next() * 9) - 1);
  return {
    calendar, filter, monday, estimates: r.chance(0.4), lanes: r.pick([3, 3, 2, 1]),
    tasks: times(Math.floor(r.next() * 6), (n) => ({ eventId: 100 * i + n, name: `Tugas ${n}`, courseName: 'Mekanika Tanah', courseColor: n, dueAt: 1_800_000_000 - n * 60 * r.pick([0, 1, 7]), dateKey: day() })),
    classes: times(Math.floor(r.next() * 5), (n) => ({ id: `kuliah-${n}`, dateKey: day(), name: `Kelas ${n}`, courseColor: null, start: r.pick(['07:30', '13:00', '10:10']), end: '15:00', room: r.pick([null, 'CR 50']), holiday: null })),
  };
});
const bar = (e: { event: CalEvent; startCol: number; span: number }) => [e.event.id, e.startCol, e.span];

// --- Weekly classes as a calendar file.
const classes = times(40, () => {
  const start = r.pick(['07:30', '08:00', '13:00', '15:40']);
  return {
    cls: { uidBase: `jadwal-${r.pick(['a', 'b'])}`, summary: r.pick(['Mekanika Tanah A', 'Statistika; dasar, lanjut', 'Kapita Selekta Rekayasa Lingkungan dan Pengelolaan Sumber Daya Air é'.repeat(2)]), location: r.pick([undefined, '', 'CR 50, Lt. 2']), firstDate: addDays('2027-08-16', Math.floor(r.next() * 7)), start, end: r.pick(['10:00', '09:10', '17:20', '07:30']) },
    holidays: r.pick([[], [{ mulai: '2027-08-17', selesai: '2027-08-17' }, { mulai: '2027-09-09', selesai: '2027-09-13' }]]),
    uasStart: r.pick(['2027-10-04', '2027-08-16', '2027-09-22']),
  };
});

// --- The daily read of the published file.
const NOW = 1_800_000_000;
const H = 3600;
const answers = [
  { status: 200, body: JSON.stringify(small), modified: 'Thu, 01 Jul 2027 00:00:00 GMT' }, { status: 200, body: JSON.stringify(small) }, { status: 200, body: JSON.stringify({ ...small, revisi: 1 }) }, { status: 200, body: JSON.stringify({ ...small, revisi: 3 }) },
  { status: 200, body: JSON.stringify({ ...small, tahun_ajaran: '2025/2026', revisi: 9 }) }, { status: 200, body: JSON.stringify({ ...small, skema: 2 }) }, { status: 200, body: '<html>' }, { status: 200, body: '' }, { status: 304, body: '' }, { status: 404, body: 'x' }, { status: 503, body: 'x' }, { status: 0, body: '' },
];
const stories = times(40, () => ({
  random: r.pick([0, 0.3, 0.999, 1]),
  steps: times(8, () => ({ wait: r.pick([0, H, 5 * H, 6 * H, 12 * H, 23 * H, 24 * H, 30 * H, 49 * H]), opened: r.chance(0.5), answer: r.pick(answers.map((_, i) => i)) })),
}));

async function play(story: (typeof stories)[number]) {
  let now = NOW;
  let answer = answers[0]!;
  const store = memoryStore({});
  const clock = { now: () => now, localHour: () => Number(new Intl.DateTimeFormat('en-GB', { hour: '2-digit', hourCycle: 'h23', timeZone: 'Asia/Makassar' }).format(now * 1000)), localDate: () => '' } as never;
  let sent = 0;
  const scheduler = createScheduler({
    fetch: (async () => {
      sent += 1;
      if (answer.status === 0) throw new TypeError('offline');
      return new Response(answer.status === 304 ? null : answer.body, { status: answer.status, headers: 'modified' in answer && answer.modified ? { 'Last-Modified': answer.modified } : {} });
    }) as never,
    store, clock, random: () => 1,
  });
  const out = [];
  for (const step of story.steps) {
    now += step.wait;
    answer = answers[step.answer]!;
    const slot = await fetchSlotHour(store, () => story.random);
    const result = await refreshCalendar({ scheduler, store, clock, url: 'https://ikrar06.github.io/sulo-data/calendar/latest.json', fetchSlotHour: slot, minGapHours: step.opened ? 6 : undefined });
    const inForce = await readCalendar(store);
    out.push({ result, sent, slot, state: (await store.get(CALENDAR_FILE_KEY)) ?? null, stored: (await store.get(CALENDAR_KEY)) !== undefined, year: inForce.tahun_ajaran, revision: inForce.revisi });
  }
  return out;
}

async function compute() {
  return {
    small,
    answers,
    files: each(wrong, (patch) => {
      const parsed = calendarFileSchema.safeParse(changed(patch));
      return parsed.success ? lean(parsed.data) : null;
    }),
    whole: each(Object.keys(calendars), (name) => lean(calendars[name]!)),
    days: each(days, ({ calendar, day }) => {
      const file = calendars[calendar]!;
      return { week: week(file, day), old: calendarStatus(file, day).kind === 'expired', next: upcomingList(file, day).slice(0, 4).map((i) => [i.kegiatan.id, i.status === 'berlangsung', i.hariLagi, countdownOf(i.kegiatan, day)]) };
    }),
    levels: each(['S1', 'S2', 'D4', 'semua'] as const, (jenjang) => upcomingList(calendars.small!, '2027-08-10', { jenjang }).map((i) => i.kegiatan.id)),
    grids: each(grids, (g) => {
      const events = calendarEvents(calendars[g.calendar]!, g.tasks, g.filter, { estimates: g.estimates, classes: g.classes });
      const layout = layoutWeek(events, g.monday, g.lanes);
      return {
        entries: events.map((e) => [e.id, e.group, e.title, e.start, e.end, e.period]), next: upcomingEvents(events, g.monday).map((e) => e.id), days: times(7, (i) => eventsOnDay(events, addDays(g.monday, i)).map((e) => e.id)),
        bars: layout.bars.map((b) => [...bar(b), b.lane, b.continuesBefore, b.continuesAfter]), hidden: layout.hidden, periods: layout.periods.map(bar), tints: times(7, (i) => periodAt(layout, i)?.event.id ?? null),
      };
    }),
    categories: each(KATEGORI, (k) => ({ group: GROUP_OF_KATEGORI[k], short: SHORT_LABEL_KATEGORI.has(k) })),
    red: each(Object.keys(calendars), (name) => [...holidayDays(calendars[name]!)]),
    months: each(['2026-02', '2026-11', '2027-02', '2027-08', '2028-02', '2026-01', '2026-12'], (month) => ({ grid: monthGrid(month), shifted: [-13, -1, 0, 1, 12].map((n) => shiftMonth(month, n)) })),
    intakes: each([2023, 2021, 2022, 202, 20231], (year) => calendars.small!.kegiatan.filter((k) => mentionsAngkatan(k, year)).map((k) => k.id)),
    classes: each(classes, ({ cls, holidays, uasStart }) => {
      const options = { pekan: calendars.small!.pekan.awal!, uasStart, holidays };
      try {
        return { ...planRecurrence(cls, options), lines: buildRecurringEvent(cls, options, '20270701T000000Z') };
      } catch {
        return null;
      }
    }),
    feeds: each(FEED_IDS, feedUrl),
    reads: await Promise.all(stories.map(async (story) => ({ in: story, out: await play(story) }))),
  };
}

describe('core vectors: calendar', () => {
  it('the reference still gives the stored vectors', async () => {
    const groups = Object.entries(JSON.parse(JSON.stringify(await compute())) as Record<string, unknown>);
    const written = (value: unknown) => (Array.isArray(value) ? `[\n${value.map((c) => JSON.stringify(c)).join(',\n')}\n]` : JSON.stringify(value));
    const text = `{\n${groups.map(([name, cases]) => `"${name}": ${written(cases)}`).join(',\n')}\n}\n`;
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8')).toBe(text);
  });
});
