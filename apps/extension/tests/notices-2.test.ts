import { describe, expect, it } from 'vitest';
import { notifyWords } from '@sulo/core/i18n/ext2-notify';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { DEFAULT_PREFS, PREFS_KEY } from '@sulo/core/prefs';
import { CYCLE_KEY, runNotifyCycle } from '@sulo/core/reminders/run';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import { setSnooze } from '@sulo/core/tasks/local-state';
import type { Change, ChangeLogEntry, CourseRecord, Task } from '@sulo/core/types';
import { buttonOf, clickTarget, withButtons, type ClickFacts } from '@sulo/core/view/notice-click';
import { noticeContext, runNotices } from '@sulo/core/view/notice-cycle';
import { leftLabel, mkpkText, noticeText, type NoticeFacts, type NoticeView } from '@sulo/core/view/notice-text';
import { messagesFor, type Locale } from '@sulo/core/i18n';
import { memoryStore } from './helpers';

const TZ = 'Asia/Makassar';
const MIN = 60;
const H = 3600;
const DAY = 86_400;
/** WITA, November 2026. The 19th is a Thursday. */
const at = (hour: number, minute = 0, day = 19) => Date.UTC(2026, 10, day, hour - 8, minute) / 1000;
const NOW = at(12);

const NAMES = ['Mekanika Fluida', 'Statistika', 'Etika Profesi', 'Perencanaan Wilayah'];
const course = (id: number): CourseRecord => ({
  id, fullname: NAMES[id - 1]!, shortname: `C${id}`, startdate: NOW - 90 * DAY, enddate: NOW + 90 * DAY,
  parsed: { name: NAMES[id - 1]!, classLetter: null, program: null, code: null, matched: true },
  inProgress: true, past: false, activeScore: 8, activeReasons: ['inprogress'], activePin: null, alias: null, color: null,
});
const task = (eventId: number, dueAt: number, name = `Tugas ${eventId}`, courseId = 1): Task => ({
  eventId, cmId: eventId * 10, courseId, name, module: 'assign', dueAt, url: `https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=${eventId * 10}`,
  overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null,
});
const entry = (id: string, change: Change, when = NOW - MIN): ChangeLogEntry => ({ id, at: when, change, notify: true, seen: false, opens: 0 });
const material = (id: string, courseId = 1, when?: number) => entry(id, { kind: 'added', courseId, cmId: 900 + courseId, module: 'resource', name: `Modul ${id}`, url: 'https://sikola-v2.unhas.ac.id/mod/resource/view.php?id=901', since: 0 } as Change, when);
const gradeOf = (id: string, cmId: number, courseId: number | null = 1) =>
  entry(id, { kind: 'grade_feedback', courseId, notification: { id: 1, subject: 'Nilai 87,5: kerja bagus', component: 'mod_assign', eventtype: 'assign_notification', timecreated: NOW, read: false, contexturl: `https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=${cmId}` } });

interface World { tasks?: Task[]; own?: unknown[]; changes?: ChangeLogEntry[]; state?: object; grades?: object; prefs?: object; notified?: Record<string, number>; session?: object; last?: number }
function world({ tasks = [], own = [], changes = [], state = {}, grades = {}, prefs = {}, notified, session, last = NOW - MIN }: World) {
  return memoryStore({
    [CURRENT_USER_KEY]: 5,
    [PREFS_KEY]: { ...DEFAULT_PREFS, ...prefs },
    [userKey(5, 'tasks')]: tasks,
    [userKey(5, 'ownTasks')]: own,
    [userKey(5, 'courses')]: [1, 2, 3, 4].map(course),
    [userKey(5, 'changes')]: changes,
    [userKey(5, 'taskState')]: state,
    [userKey(5, 'taskGrades')]: grades,
    [SESSION_KEY]: { state: 'OK', userId: 5, checkedAt: NOW, ...session },
    [userKey(5, 'notified')]: notified ?? { [CYCLE_KEY]: last },
  });
}
type Shown = NoticeView & { id: string };
async function run(store: ReturnType<typeof world>, now = NOW, uiLanguage = 'id') {
  const shown: Shown[] = [];
  const result = await runNotices({ store, now, timeZone: TZ, uiLanguage, show: async (id, view) => void shown.push({ id, ...view }) });
  expect(result.shown).toBe(shown.length);
  return { shown, nextAt: result.nextAt };
}
const reminders = (r: object) => ({ reminders: { ...DEFAULT_PREFS.reminders, ...r } });

describe('one deadline', () => {
  it('has the time in the title, the task and course under it, and two buttons', async () => {
    const { shown } = await run(world({ tasks: [task(7, NOW + 3 * H, 'Laporan aliran pipa')] }));
    expect(shown).toEqual([
      { id: `task|7|t:7:180:${NOW + 3 * H}`, title: 'Tenggat 15.00, 3 jam lagi', message: 'Laporan aliran pipa\nMekanika Fluida', buttons: [{ act: 'snooze', label: 'Tunda 1 jam' }, { act: 'done', label: 'Tandai selesai' }], look: { mood: 'keen', card: { at: NOW + 3 * H, clock: '15.00', day: 'Hari ini' } } },
    ]);
  });

  it('counts what is left when it shows, not when it was due to show', async () => {
    // The computer slept through the "3 jam" mark for 80 minutes.
    const due = NOW + 100 * MIN;
    expect((await run(world({ tasks: [task(7, due)], last: due - 4 * H }))).shown[0]).toMatchObject({ title: 'Tenggat 13.40, 1 jam 40 menit lagi' });
    expect((await run(world({ tasks: [task(7, NOW + 30 * MIN)], last: NOW - 4 * H }))).shown[0]).toMatchObject({ title: 'Tenggat 12.30, 30 menit lagi' });
  });

  it('names the day when that is not today, over midnight too', async () => {
    const night = at(22, 30);
    const late = reminders({ stages: [180], quiet: { ...DEFAULT_PREFS.reminders.quiet, enabled: false } });
    expect((await run(world({ tasks: [task(7, at(1, 0, 20))], prefs: late, last: at(21) }), night)).shown[0]).toMatchObject({ title: 'Tenggat besok 01.00, 2 jam 30 menit lagi' });
    // The same task half past midnight: it is today's now.
    expect((await run(world({ tasks: [task(7, at(1, 0, 20))], prefs: late, last: at(21) }), at(0, 10, 20))).shown[0]).toMatchObject({ title: 'Tenggat 01.00, 50 menit lagi' });
    expect((await run(world({ tasks: [task(7, NOW + 3 * DAY)] }))).shown[0]).toMatchObject({ title: 'Tenggat Minggu 12.00, 3 hari lagi' });
  });

  it('offers no "Tunda" with less than an hour left', async () => {
    const buttons = async (left: number) => (await run(world({ tasks: [task(7, NOW + left)], last: NOW - 4 * H }))).shown[0]!;
    expect((await buttons(H)).buttons.map((b) => b.act)).toEqual(['snooze', 'done']);
    const short = await buttons(H - 1);
    expect(short.buttons.map((b) => b.act)).toEqual(['done']);
    expect(short.id.endsWith('|done')).toBe(true);
  });

  it('says the same words for a task the student added', async () => {
    const own = { id: -3, title: 'Presentasi', courseId: null, dueAt: NOW + 3 * H, createdAt: NOW - 9 * DAY };
    const { shown } = await run(world({ own: [own] }));
    expect(shown[0]).toMatchObject({ id: expect.stringMatching(/^task\|-3\|/), message: expect.stringMatching(/^Presentasi\n/) });
  });

  it('keeps a long name to two lines and its end readable', async () => {
    const { shown } = await run(world({ tasks: [task(7, NOW + 3 * H, `Laporan ${'panjang sekali '.repeat(12)}kelompok 3`)] }));
    const first = shown[0]!.message.split('\n')[0]!;
    expect([...first].length).toBeLessThanOrEqual(90);
    expect(first.endsWith('kelompok 3') || first.endsWith('3')).toBe(true);
    expect(first).toContain('…');
  });
});

describe('several at once', () => {
  it('are one notification without buttons', async () => {
    const { shown } = await run(world({ tasks: [task(1, NOW + 3 * H), task(2, NOW + 2 * H, 'Kuis bab 4'), task(3, NOW + 170 * MIN)], last: NOW - 4 * H }));
    expect(shown).toHaveLength(1);
    expect(shown[0]).toMatchObject({ title: '3 tenggat hari ini', message: 'Terdekat: Kuis bab 4, pukul 14.00', buttons: [] });
  });

  it('only say "hari ini" when all of them are', async () => {
    const { shown } = await run(world({ tasks: [task(1, NOW + 3 * H, 'Kuis'), task(2, NOW + DAY)] }));
    expect(shown[0]).toMatchObject({ title: '2 tenggat mendekat', message: 'Terdekat: Kuis, pukul 15.00' });
    const next = await run(world({ tasks: [task(1, NOW + DAY, 'Kuis'), task(2, NOW + DAY)] }));
    expect(next.shown[0]).toMatchObject({ title: '2 tenggat besok', message: 'Terdekat: Kuis, pukul 12.00' });
  });

  it('updates: one per course, and one in all from the fourth course on', async () => {
    const three = await run(world({ changes: [material('a', 1), material('b', 1), material('c', 2), material('d', 3)] }));
    expect(three.shown.map((s) => [s.title, s.message])).toEqual([
      ['2 materi baru', 'Modul a dan Modul b\nMekanika Fluida'],
      ['Materi baru', 'Modul c\nStatistika'],
      ['Materi baru', 'Modul d\nEtika Profesi'],
    ]);
    const four = await run(world({ changes: [material('a', 1), material('b', 2), material('c', 3), gradeOf('d', 1, 4)] }));
    expect(four.shown.map((s) => [s.title, s.message])).toEqual([['4 kabar baru dari 4 mata kuliah', '3 materi dan 1 nilai atau komentar']]);
  });
});

describe('snoozed', () => {
  it('comes back an hour later with the time that is left then', async () => {
    const due = NOW + 3 * H;
    const store = world({ tasks: [task(7, due)], state: setSnooze({}, 7, NOW + H), notified: { [CYCLE_KEY]: NOW, [`t:7:180:${due}`]: NOW } });
    expect((await run(store, NOW + 30 * MIN)).shown).toEqual([]);
    expect((await run(store, NOW + H)).shown).toMatchObject([{ id: `task|7|t:7:snooze:${NOW + H}`, title: 'Tenggat 15.00, 2 jam lagi' }]);
    expect((await run(store, NOW + H + MIN)).shown).toEqual([]);
  });

  it('is told again instead when the button is pressed too late', async () => {
    const context = (left: number) => noticeContext({ store: world({ tasks: [task(7, NOW + left)] }), now: NOW, timeZone: TZ, uiLanguage: 'id' });
    expect((await context(20 * MIN)).dueAgain(7)?.view).toMatchObject({ title: 'Tenggat 12.20, 20 menit lagi', buttons: [{ act: 'done' }] });
    expect((await context(-MIN)).dueAgain(7)).toBeNull();
    expect((await context(2 * H)).dueAgain(7)?.view.buttons).toHaveLength(2);
  });
});

describe('quiet hours', () => {
  const night = at(23);
  it('hold updates and tell them together in the morning', async () => {
    const store = world({ changes: [material('a', 1, night), material('b', 1, night)], last: night });
    const held = await run(store, night);
    expect(held.shown).toEqual([]);
    expect(held.nextAt).toBe(at(6, 0, 20));
    const { shown } = await run(store, at(6, 0, 20));
    // One course only, so it can say which.
    expect(shown).toMatchObject([{ id: expect.stringMatching(/^changes_summary\|/), title: '2 materi baru', message: 'Modul a dan Modul b\nMekanika Fluida' }]);
  });

  it('hold a reminder until the morning, and then it names the new day', async () => {
    const due = at(23, 59, 20);
    const prefs = reminders({ stages: [1440, 180] });
    const store = world({ tasks: [task(7, due)], prefs, last: at(23, 50) });
    expect((await run(store, at(23, 59))).shown).toEqual([]);
    expect((await run(store, at(6, 0, 20))).shown).toMatchObject([{ title: 'Tenggat 23.59, 18 jam lagi' }]);
  });

  it('let the last reminder through when the student wants that', async () => {
    const due = at(23, 59);
    const quiet = { enabled: true, startMin: 20 * 60, endMin: 6 * 60 };
    expect((await run(world({ tasks: [task(7, due)], prefs: reminders({ quiet }), last: at(20, 58) }), at(20, 59))).shown).toHaveLength(1);
    expect((await run(world({ tasks: [task(7, due)], prefs: reminders({ quiet, lastStageDuringQuiet: false }), last: at(20, 58) }), at(20, 59))).shown).toEqual([]);
  });
});

describe('updates', () => {
  const read = { '70': { grade: { kind: 'graded', value: 87.5, max: 100 }, at: NOW } };
  it('a grade: only that it is out, never the number or the message from SIKOLA', async () => {
    const tasks = [task(7, NOW - 9 * DAY, 'Kuis pekan 4')];
    const sure = await run(world({ tasks, changes: [gradeOf('g', 70)], grades: read }));
    expect(sure.shown).toMatchObject([{ title: 'Nilai baru keluar', message: 'Kuis pekan 4\nMekanika Fluida', buttons: [] }]);
    const unsure = await run(world({ tasks, changes: [gradeOf('g', 70)] }));
    expect(unsure.shown).toMatchObject([{ title: 'Nilai atau komentar baru', message: 'Kuis pekan 4\nMekanika Fluida' }]);
    const unknown = await run(world({ changes: [gradeOf('g', 70, null)] }));
    expect(unknown.shown).toMatchObject([{ title: 'Nilai atau komentar baru', message: 'SIKOLA' }]);
    expect(JSON.stringify([sure, unsure, unknown])).not.toMatch(/87|bagus/);
  });

  it('a new task and a moved deadline say the time first', async () => {
    const added = (dueAt: number | null) => entry('t', { kind: 'task_added', courseId: 2, eventId: 9, cmId: 90, name: 'Regresi linear', dueAt, url: '' });
    const moved = (from: number | null, to: number | null) => entry('d', { kind: 'due_changed', courseId: 4, eventId: 9, cmId: 90, name: 'Peta tata guna lahan', from, to, url: '' });
    const one = async (e: ChangeLogEntry) => (await run(world({ changes: [e] }))).shown.map((s) => [s.title, s.message])[0];
    expect(await one(added(at(23, 59, 20)))).toEqual(['Tugas baru, tenggat besok 23.59', 'Regresi linear\nStatistika']);
    expect(await one(added(null))).toEqual(['Tugas baru', 'Regresi linear\nStatistika']);
    expect(await one(moved(NOW, at(23, 59, 23)))).toEqual(['Tenggat diundur ke Senin 23.59', 'Peta tata guna lahan\nPerencanaan Wilayah']);
    expect((await one(moved(at(23, 59, 23), at(17))))![0]).toBe('Tenggat dimajukan ke 17.00');
    expect((await one(moved(null, at(17))))![0]).toBe('Tenggat ditetapkan 17.00');
    expect((await one(moved(at(17), null)))![0]).toBe('Tenggat dihapus dosen');
  });

  it('follow the switches in "Notifikasi kabar", and count none that is off', async () => {
    const changes = [material('a', 1), material('b', 2), material('c', 3), material('d', 4), gradeOf('g', 70)];
    const prefs = { updates: { materials: true, deadlines: true, grades: false, forum: true } };
    expect((await run(world({ changes, prefs }))).shown).toMatchObject([{ title: '4 kabar baru dari 4 mata kuliah', message: '4 materi' }]);
    expect((await run(world({ changes: [gradeOf('g', 70)], prefs }))).shown).toEqual([]);
  });

  it('go on from what 1.2.0 already showed', async () => {
    const store = world({ tasks: [task(7, NOW + 3 * H)], changes: [material('a')] });
    await runNotifyCycle({ store, now: NOW, timeZone: TZ, uiLanguage: 'id', morningStyle: 'full', notifier: { show: async () => undefined } });
    expect((await run(store, NOW + 5 * MIN)).shown).toEqual([]);
  });
});

describe('the morning', () => {
  const morning = reminders({ stages: [60], morning: { enabled: true, atMin: 7 * 60 } });
  const seven = at(7);
  const one = async (tasks: Task[]) => (await run(world({ tasks, prefs: morning, last: seven - MIN }), seven)).shown.filter((s) => s.id.startsWith('morning')).map((s) => [s.title, s.message])[0];
  it('starts with the day itself', async () => {
    expect(await one([task(1, at(20, 40), 'Kuis bab 4'), task(2, at(23, 59)), task(3, at(9, 0, 18)), task(4, at(9, 0, 20))])).toEqual(['Hari ini 2 tenggat', 'Terdekat: Kuis bab 4, pukul 20.40\n1 terlambat, 1 tenggat besok']);
    expect(await one([task(4, at(9, 0, 20), 'Peta')])).toEqual(['Besok 1 tenggat', 'Terdekat: Peta, besok pukul 09.00']);
    expect(await one([task(3, at(9, 0, 18), 'Refleksi')])).toEqual(['1 tugas terlambat', 'Refleksi']);
    expect(await one([task(3, at(9, 0, 28))])).toBeUndefined();
  });
});

describe('its picture', () => {
  const look = async (tasks: Task[], now = NOW, last = NOW - 4 * H) => (await run(world({ tasks, last }), now)).shown[0]!.look;
  const day = async (due: number) => ((await look([task(7, due)])).card as { day: string }).day;
  it('has the time and day of one deadline, the same as its title', async () => {
    expect(await look([task(7, NOW + 30 * MIN)])).toEqual({ mood: 'worried', card: { at: NOW + 30 * MIN, clock: '12.30', day: 'Hari ini' } });
    expect(await day(NOW + DAY)).toBe('Besok');
    expect(await day(NOW + 3 * DAY)).toBe('Minggu');
    const evening = await look([task(7, at(23, 59))], at(20, 59), at(20));
    expect(evening.card).toEqual({ at: at(23, 59), clock: '23.59', day: 'Malam ini' });
  });

  it('is only a small one for several deadlines and for other news', async () => {
    expect(await look([task(1, NOW + 3 * H), task(2, NOW + 2 * H)])).toEqual({ mood: 'keen', card: null });
    expect((await run(world({ changes: [material('a', 1)] }))).shown[0]!.look).toEqual({ mood: 'neutral', card: null });
  });

  it('is a glad Sulo for a grade, with nothing about the grade in it', async () => {
    expect((await run(world({ changes: [gradeOf('g', 70)] }))).shown[0]!.look).toEqual({ mood: 'happy', card: 'glad' });
  });
});

describe('words', () => {
  const facts = (locale: Locale): NoticeFacts => ({ now: NOW, timeZone: TZ, m: messagesFor(locale), w: notifyWords(locale), courseOfTask: () => 'Statistika', courseName: () => 'Statistika', taskOf: () => null, due: [], entries: [], pending: [] });

  it('what is left, rounded so that a late alarm still says "3 jam"', () => {
    const w = notifyWords('id');
    expect([3 * H - 20, 3 * H, 161 * MIN, 59 * MIN, 20, 25 * H, 3 * DAY - 30].map((s) => leftLabel(s, w))).toEqual(['3 jam', '3 jam', '2 jam 40 menit', '59 menit', '1 menit', '1 hari', '3 hari']);
  });

  it('the calendar and KRS', () => {
    const event = { id: 'x', judul: 'Pengisian KRS', mulai: '2026-11-20', selesai: '2026-11-27', kategori: 'krs', perkiraan: false, audiens: 'semua' } as never;
    expect(noticeText({ kind: 'calendar', key: 'k', stage: 'h1', event, source: 'SK Rektor No. 1' }, facts('id'))).toMatchObject({ title: 'Mulai besok, Jumat, 20 November', message: 'Pengisian KRS\nKalender akademik Unhas, SK Rektor No. 1' });
    expect(noticeText({ kind: 'calendar', key: 'k', stage: 'h1-akhir', event, source: 'SK' }, facts('id')).title).toBe('Berakhir besok, Jumat, 27 November');
    expect(noticeText({ kind: 'krs', key: 'k', stage: 'h3', end: '2026-11-27', caption: null }, facts('id'))).toMatchObject({ title: 'KRS ditutup 3 hari lagi', message: 'Pengisian KRS\nSampai Jumat, 27 November' });
  });

  it('MKPK', () => {
    const w = notifyWords('id');
    const facts = { today: '2026-11-19', w, news: [{ name: 'Lomba: esai', from: '', to: 'Diterima', at: 5 }] };
    expect(mkpkText('a:2026-11-20:Literasi', facts)).toMatchObject({ title: 'Batas nilai MKPK besok', message: 'Literasi\nBelum lulus di SIPAKAMASE' });
    expect(mkpkText('c:2026-11-10:Literasi', facts)).toMatchObject({ message: 'Literasi\nSudah lulus di SIPAKAMASE' });
    expect(mkpkText('news:5:Lomba: esai', facts)).toMatchObject({ title: 'Status kegiatanmu berubah', message: 'Lomba: esai\nDi SIPAKAMASE: Diterima' });
    expect(mkpkText('news:6:Lain', facts)).toBeNull();
  });

  it('both languages, with a title that fits on one line', () => {
    for (const locale of ['id', 'en'] as const) {
      const f = facts(locale);
      const all = [
        noticeText({ kind: 'task', key: 'k', task: task(1, at(23, 59, 25)), snoozed: false }, f),
        noticeText({ kind: 'summary', key: 'k', count: 12, nearest: task(1, NOW + H) }, f),
        noticeText({ kind: 'session', key: 'k', repeat: false }, f),
        noticeText({ kind: 'session', key: 'k', repeat: true }, f),
        noticeText({ kind: 'nudge', key: 'k', nudge: 'grades' }, f),
        noticeText({ kind: 'nudge', key: 'k', nudge: 'krs' }, f),
        noticeText({ kind: 'changes_summary', key: 'k', count: 23, courses: 11 }, { ...f, entries: [material('a', 1), material('b', 2)] }),
      ];
      for (const v of all) {
        expect([...v.title].length, v.title).toBeLessThanOrEqual(46);
        expect(v.message, v.title).not.toBe('');
        expect(`${v.title} ${v.message}`).not.toMatch(/undefined|null|NaN|Sikola|Neosia|Sipakamase/);
      }
    }
    expect(noticeText({ kind: 'task', key: 'k', task: task(1, NOW + 3 * H), snoozed: false }, facts('en'))).toMatchObject({ title: 'Due 15:00, 3 hours left', buttons: [{ label: 'Snooze 1 hour' }, { label: 'Mark as done' }] });
  });
});

describe('clicks', () => {
  const entries: Record<string, ChangeLogEntry> = { n1: material('n1'), f1: material('f1') };
  const facts: ClickFacts = { hasTask: (id) => id === 7 || id === -3, entry: (id) => entries[id] ?? null, newsTarget: (e) => (e.id === 'f1' ? { url: 'https://sikola-v2.unhas.ac.id/mod/forum/view.php?id=1' } : { hash: '#mata-kuliah/1' }) };
  it.each([
    // The first ones are ids as 1.2.0 made them.
    ['task|7|t:7:180:1795060800', { path: '/dashboard.html#tugas/7' }],
    ['task|8|t:8:180:1795060800', { path: '/dashboard.html#tugas' }],
    ['summary|sum:1795060800', { path: '/dashboard.html#tugas' }],
    ['morning|m:2026-11-19', { path: '/dashboard.html#ringkasan' }],
    ['changes|n1', { path: '/dashboard.html#mata-kuliah/1' }],
    ['changes|f1', { url: 'https://sikola-v2.unhas.ac.id/mod/forum/view.php?id=1' }],
    ['changes|gone', { path: '/dashboard.html#kabar' }],
    ['changes|course:42|chg:42:1795060800', { path: '/dashboard.html#kabar/42' }],
    ['changes|chg:x:1795060800', { path: '/dashboard.html#kabar' }],
    ['changes_summary|chs:1795060800', { path: '/dashboard.html#kabar' }],
    ['calendar|k:x:h1:2026-11-19', { path: '/dashboard.html#kalender' }],
    ['krs|krs:2026-11-10:2026-11-20:h1', { path: '/dashboard.html#ringkasan' }],
    ['mkpk|a:2026-11-20:Literasi', { path: '/dashboard.html#ringkasan' }],
    ['idle', { path: '/dashboard.html#ringkasan' }],
    ['relogin|1795060800', { path: '/dashboard.html#ringkasan' }],
    ['session|s:1795060800', { signIn: true }],
    ['test|1795060800', { path: '/dashboard.html#pengaturan/pengingat' }],
    ['task|-3|t:-3:180:1795060800|done', { path: '/dashboard.html#tugas/-3' }],
  ])('%s', (id, target) => expect(clickTarget(id, facts)).toEqual(target));

  it('open NEOSIA only for its own two', () => {
    expect(clickTarget('nudge|nudge:grades:x', facts)).toMatchObject({ url: expect.stringMatching(/^https:\/\/neosia/) });
    expect(clickTarget('nudge|nudge:krs:x', facts)).toMatchObject({ url: expect.stringMatching(/^https:\/\/neosia/) });
  });

  it('buttons: 1.2.0 always had both, 2.0.0 may only have the second', () => {
    const old = 'task|7|t:7:180:1795060800';
    expect([buttonOf(old, 0), buttonOf(old, 1)]).toEqual([{ act: 'snooze', eventId: 7 }, { act: 'done', eventId: 7 }]);
    const short = withButtons(old, [{ act: 'done', label: '' }]);
    expect(withButtons(short, [{ act: 'done', label: '' }])).toBe(short);
    expect(buttonOf(short, 0)).toEqual({ act: 'done', eventId: 7 });
    expect(buttonOf('summary|sum:1', 0)).toBeNull();
  });
});

describe('attendance and campus', () => {
  const absent = entry('p', { kind: 'no_points', courseId: 1, taken: 4 });
  const moved = entry('k', { kind: 'calendar_moved', courseId: null, key: 'uas', name: 'Ujian Akhir Semester', start: '2027-01-04', end: '2027-01-08' });
  it('say what to look at', async () => {
    const { shown } = await run(world({ changes: [absent, moved] }));
    expect(shown.map(({ title, message }) => ({ title, message }))).toEqual([
      { title: 'Ada presensi tanpa poin', message: 'Mekanika Fluida\nCek kalau kamu hadir.' },
      { title: 'Tanggal penting bergeser', message: 'Ujian Akhir Semester\nJadi 4 Jan sampai 8 Jan 2027' },
    ]);
  });
  it('stay silent when turned off', async () => {
    const updates = { ...DEFAULT_PREFS.updates, attendance: false, campus: false };
    expect((await run(world({ changes: [absent, moved], prefs: { updates } }))).shown).toEqual([]);
  });
});
