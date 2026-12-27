import { describe, expect, it } from 'vitest';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { movedDates } from '@sulo/core/calendar/moved';
import { bundledCalendar, refreshCalendar } from '@sulo/core/calendar/remote';
import type { CalendarFile } from '@sulo/core/calendar/schema';
import { messagesFor } from '@sulo/core/i18n';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import { createScheduler } from '@sulo/core/net/scheduler';
import { CAPTURE_SCHEMA_VERSION } from '@sulo/core/neosia/allowlist';
import { recordNeosiaNews } from '@sulo/core/neosia/grades';
import { scheduleChanges } from '@sulo/core/neosia/schedule-news';
import type { IngestResult } from '@sulo/core/neosia/store';
import { noPoints } from '@sulo/core/presensi/news';
import type { RecapRow } from '@sulo/core/presensi/types';
import { appendChanges } from '@sulo/core/radar/log';
import { dropChanges, recordChanges } from '@sulo/core/radar/record';
import { categoryOf, updateSettingsSchema } from '@sulo/core/radar/settings';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import type { Change, ChangeLogEntry } from '@sulo/core/types';
import { newsRow, type NewsFacts } from '@sulo/core/view/news-page';
import { fakeFetch, fixedClock, jsonResponse, memoryStore } from './helpers';

const NOW = Date.parse('2026-11-18T13:48:00+08:00') / 1000;
const LOG = userKey(5, 'changes');
const facts = (more: Partial<NewsFacts> = {}): NewsFacts => ({ tasks: [], followed: new Set([7]), courseNames: { 7: 'Mekanika Fluida' }, now: NOW, timeZone: 'Asia/Makassar', m: messagesFor('id'), w: newsWords('id'), ...more });
const row = (change: Change, more?: Partial<NewsFacts>) => newsRow({ id: 'x', at: NOW, change, seen: false }, facts(more));

describe('attendance', () => {
  const recap = (taken: number, got: number | null, courseId = 7): RecapRow => ({ courseId, cmid: 70, taken, points: got === null ? null : { got, max: taken * 2 }, percent: null });

  it('tells of a meeting that brought no points', () => {
    expect(noPoints([recap(3, 6)], [recap(4, 6)])).toEqual([{ kind: 'no_points', courseId: 7, taken: 4 }]);
    expect(noPoints([recap(0, null)], [recap(1, 0)])).toHaveLength(1);
  });
  it('says nothing the first time, for points that came, or where no points are given', () => {
    expect(noPoints(null, [recap(4, 0)])).toEqual([]);
    expect(noPoints([recap(3, 6, 8)], [recap(4, 6)])).toEqual([]);
    expect(noPoints([recap(3, 6)], [recap(4, 8)])).toEqual([]);
    expect(noPoints([recap(3, 6)], [recap(3, 4)])).toEqual([]);
    expect(noPoints([recap(3, null)], [recap(4, null)])).toEqual([]);
    expect(noPoints([recap(3, null)], [recap(4, 0)])).toEqual([]);
  });
  it('reads as something to check, and leads to the course', () => {
    expect(row({ kind: 'no_points', courseId: 7, taken: 4 })).toMatchObject({ title: 'Ada presensi tanpa poin', line: 'Mekanika Fluida, cek kalau kamu hadir', picture: 'attendance', to: { hash: '#mata-kuliah/7' } });
  });
});

describe('the academic calendar', () => {
  const cal = bundledCalendar();
  const uas = cal.kegiatan.find((e) => e.kategori === 'uas' && !e.perkiraan && e.audiens !== 'calon_mahasiswa' && e.mulai > '2026-11-18')!;
  const with_ = (more: object): CalendarFile => ({ ...cal, revisi: cal.revisi + 1, kegiatan: cal.kegiatan.map((e) => (e.id === uas.id ? { ...e, ...more } : e)) });

  it('tells of a date that moved, once it matters', () => {
    const moved = with_({ mulai: '2027-01-04', selesai: '2027-01-08' });
    expect(movedDates(cal, moved, '2026-11-18')).toEqual([{ kind: 'calendar_moved', courseId: null, key: uas.id, name: uas.judul, start: '2027-01-04', end: '2027-01-08' }]);
    expect(movedDates(cal, moved, '2027-06-01')).toEqual([]);
    expect(movedDates(cal, with_({ judul: 'Nama lain' }), '2026-11-18')).toEqual([]);
    expect(movedDates({ ...cal, tahun_ajaran: '2025/2026' }, moved, '2026-11-18')).toEqual([]);
  });
  it('is logged when the file arrives', async () => {
    const store = memoryStore({ [CURRENT_USER_KEY]: 5, [LOG]: [] });
    const fetch = fakeFetch(() => jsonResponse(with_({ mulai: '2027-01-04', selesai: '2027-01-08' })));
    const clock = fixedClock('2026-11-18', 10, NOW);
    expect(await refreshCalendar({ scheduler: createScheduler({ fetch, store, clock }), store, clock, url: 'https://ikrar06.github.io/sulo-data/calendar/latest.json' })).toBe('accepted');
    expect(store.dump()[LOG]).toMatchObject([{ notify: true, change: { kind: 'calendar_moved', start: '2027-01-04' } }]);
  });
  it('reads as the new dates, and leads to them', () => {
    const change = { kind: 'calendar_moved', courseId: null, key: 'uas', name: 'Ujian Akhir Semester', start: '2027-01-04', end: '2027-01-08' } as const;
    expect(row(change)).toMatchObject({ title: 'Jadwal Ujian Akhir Semester berubah', picture: 'calendar', to: { hash: '#kalender/2027-01-04' } });
    expect(row(change).line).toMatch(/^Kalender akademik, jadi 4 Jan sampai /);
  });
});

describe('classes in NEOSIA', () => {
  const krs = (room: string, start = '08:00:00', kelas = 'A', kode = '20261') => ({
    kartu_rencana_studi: {
      prodi_semester: { semester: { kode, tahun_ajaran: '2026/2027', jenis: 'awal' } },
      kelas_kuliahs: [{ nama: kelas, mata_kuliah: { kode: '21D01110402', nama_resmi: 'Statistika', nama_singkat: null }, jadwal_kuliahs: [{ day_of_week: 1, start_time: start, end_time: '11:00:00', ruang: { nama: room } }] }],
    },
  });
  const result = (previous: object | null, next: object): IngestResult => ({
    kind: 'stored', endpoint: 'belanja_krs', changed: true, baseline: previous === null,
    previous: previous && { endpoint: 'belanja_krs', v: CAPTURE_SCHEMA_VERSION, data: previous as never, changedAt: 0, seenAt: 0, unknownShapeAt: null },
    next: { endpoint: 'belanja_krs', v: CAPTURE_SCHEMA_VERSION, data: next as never, changedAt: 1, seenAt: 1, unknownShapeAt: null },
  });

  it('tells of another room or hour, and not of another class or semester', () => {
    expect(scheduleChanges(result(krs('A1'), krs('B2')), [], {})).toMatchObject([{ kind: 'schedule_changed', name: 'Statistika', courseId: null }]);
    expect(scheduleChanges(result(krs('A1'), krs('A1', '09:00:00')), [], {})).toHaveLength(1);
    expect(scheduleChanges(result(krs('A1'), krs('A1')), [], {})).toEqual([]);
    expect(scheduleChanges(result(krs('A1'), krs('B2', '08:00:00', 'B')), [], {})).toEqual([]);
    expect(scheduleChanges(result(krs('A1'), krs('B2', '08:00:00', 'A', '20262')), [], {})).toEqual([]);
    expect(scheduleChanges(result(null, krs('B2')), [], {})).toEqual([]);
  });
  it('is logged once, and goes with NEOSIA', async () => {
    const store = memoryStore({ [CURRENT_USER_KEY]: 5, [LOG]: [] });
    expect(await recordNeosiaNews(store, NOW, result(krs('A1'), krs('B2')))).toBe(1);
    await recordNeosiaNews(store, NOW + 60, result(krs('A1'), krs('B2')));
    const log = store.dump()[LOG] as ChangeLogEntry[];
    expect(log).toHaveLength(1);
    expect(newsRow(log[0]!, facts())).toMatchObject({ title: 'Jadwal kelas Statistika berubah', line: 'Dari NEOSIA' });
    await recordChanges(store, NOW, [{ kind: 'activity_status', courseId: null, key: '1:Magang', name: 'Magang', to: 'Selesai' }]);
    await dropChanges(store, ['schedule_changed']);
    expect((store.dump()[LOG] as ChangeLogEntry[]).map((e) => e.change.kind)).toEqual(['activity_status']);
  });
});

describe('an activity in SIPAKAMASE', () => {
  const change: Change = { kind: 'activity_status', courseId: null, key: '1:Magang', name: 'Magang', to: 'Selesai' };
  it('is only listed: its notification is sent by MKPK', () => {
    expect(appendChanges([], [change], NOW)[0]).toMatchObject({ notify: false });
    expect(row(change)).toMatchObject({ title: 'Status Magang berubah', line: 'Dari SIPAKAMASE, jadi Selesai', to: { hash: '#nilai/mkpk' } });
    expect(categoryOf(change)).toBe('campus');
  });
});

describe('a comment without a grade', () => {
  const change = { kind: 'grade_feedback', courseId: 7, notification: { subject: 'x', timecreated: NOW - 600, contexturl: 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=41' } } as unknown as Change;
  const task = (more: object) => ({ tasks: [{ task: { eventId: 9, cmId: 41, name: 'Kuis pekan 4' }, gradeRead: null, ...more } as unknown as TaskItem] });
  it('is told apart once a page read since then shows no grade', () => {
    expect(row(change, task({ noGradeAt: NOW }))).toMatchObject({ title: 'Dosen memberi komentar', line: 'Mekanika Fluida, Kuis pekan 4' });
    expect(row(change, task({ noGradeAt: NOW - 3600 })).title).toBe('Nilai atau komentar baru: kuis pekan 4');
  });
});

describe('the switches', () => {
  it('keep what was chosen before the two new ones existed', () => {
    expect(updateSettingsSchema.parse({ materials: false, deadlines: true, grades: true, forum: false })).toEqual({ materials: false, deadlines: true, grades: true, forum: false, attendance: true, campus: true });
  });
});
