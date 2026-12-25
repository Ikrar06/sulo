// Golden vectors for the Kotlin core (native/core), module 5: course names, the course list, tasks and what the
// student adds to them. All data is invented. Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/tasks.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { isCourseActive, scoreCourse } from '@sulo/core/courses/active-score';
import { buildCourses, newInProgressIds } from '@sulo/core/courses/build';
import { assignCourseColors } from '@sulo/core/courses/colors';
import { courseAlias, courseNameWithClass, toDisplayCase } from '@sulo/core/courses/display-name';
import { setActivePin, setAlias, setColor } from '@sulo/core/courses/edit';
import { parseCourseName } from '@sulo/core/courses/parse-name';
import { partitionCourses, sikolaName } from '@sulo/core/courses/row';
import type { FunctionData } from '@sulo/core/moodle/schemas';
import { undoReducer, type UndoState } from '@sulo/core/tasks/done-undo';
import { keepUntil, mergeTasks, upcomingCourseIds } from '@sulo/core/tasks/from-calendar';
import { badgeCount, groupTasks, pendingTasks, urgencyOf } from '@sulo/core/tasks/group';
import { addStep, pruneTaskState, removeStep, setCustomDue, setDone, setNote, setSnooze, toggleStep, type TaskStateMap } from '@sulo/core/tasks/local-state';
import { addOwnTask, cleanTitle, removeOwnTask, updateOwnTask, withOwnTasks, type OwnTask } from '@sulo/core/tasks/own';
import { applyPersonalDue } from '@sulo/core/tasks/personal-due';
import type { CourseRecord, Task, TaskLocalState } from '@sulo/core/types';

const FILE = new URL('../../../native/core/vektor/tasks.json', import.meta.url);
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

const NOW = 1_794_535_200;
const DAY = 86_400;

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

const NAMES = [
  'MEKANIKA TANAH II C (TEKNIK SIPIL) [23D01234567]', 'STATISTIKA I [23D01234567]', 'KALKULUS A [23D01234567]', 'FISIKA B(TEKNIK) [23D01234567]',
  'FISIKA B (TEKNIK)[23D01234567]', 'ILMU SOSIAL DAN BUDAYA DASAR (ISBD) A (MKU) [ABCDEFGHIJK]', 'A [23D01234567]', 'A B [23D01234567]', '[23D01234567]',
  ' [23D01234567]', 'KIMIA  D   ( SIPIL )   [23D01234567]  ', 'KIMIA D () [23D01234567]', 'KIMIA (A(B)) [23D01234567]', 'KIMIA (A)) [23D01234567]', 'KIMIA (A) (B) [23D01234567]',
  'KIMIA [23d01234567]', 'KIMIA [23D0123456]', 'KIMIA [23D012345678]', 'KIMIA E [23D01234567] X', 'KIMIA X [23D01234567]', 'KIMIA V (S1) [23D01234567]', 'KIMIA [X] C [23D01234567]',
  'Kimia Dasar B [23D01234567]', 'Orientasi Mahasiswa Baru', '', '   ', 'KIMIA\nDASAR A [23D01234567]', 'KIMIA\u00a0A [23D01234567]', '(TEKNIK) [23D01234567]', 'X (TEKNIK) [23D01234567]',
  ' (TEKNIK) [23D01234567]', 'A (TEKNIK) [23D01234567]', 'KIMIA A (TEK\nNIK) [23D01234567]', 'KIMIA A[23D01234567]', 'KIMIA AB [23D01234567]', 'É A [23D01234567]', 'KIMIA A (B) C (D) [23D01234567]',
  'K [23D01234567] A [23D01234568]', 'KIMIA A (\t) [23D01234567]', 'KIMIA\tA [23D01234567]', 'KIMIA A\n[23D01234567]', 'KIMIA\n A [23D01234567]',
];
const DISPLAY = [
  'ANALISA STRUKTUR I', 'STRUKTUR DAN DI KE', 'DAN STRUKTUR', 'K3 DAN BMI', 'IPTEKS UNTUK SIG', 'NON-LINEAR ANALISA', '-A--B-', 'E-LEARNING', 'MATEMATIKA 2', 'MATEMATIKA2', 'Sudah kecil', '', '  A   B ',
  'ÉCOLE DE ÎLE', 'II-A', 'KKN DAN MKU', 'İSTANBUL', 'ILMU\tGIZI\u00a0DASAR', 'TIK/CAD', 'XI KELAS', '(TEKNIK)', 'CONSTRUCTOR', 'TOSTRING X',
];

const record = (r: ReturnType<typeof randomFrom>, id: number): CourseRecord => {
  const fullname = r.pick(NAMES);
  return {
    id, fullname, shortname: `C${id}`, startdate: NOW - 90 * DAY, enddate: r.pick([0, NOW + 30 * DAY, NOW - DAY]), parsed: parseCourseName(fullname), inProgress: r.chance(0.5), past: r.chance(0.3),
    activeScore: r.pick([-4, 0, 2, 3, 4, 8]), activeReasons: [], activePin: r.pick([null, null, true, false]), alias: r.pick([null, null, 'Tanah', 'beton', 'Ärzte', 'zebra']),
    color: r.pick([null, null, null, 'course-1', 'course-8', 'course-9', 'course-12', 'merah', '']),
  };
};
const DUES = [null, NOW - 1, NOW, NOW + 1, NOW - 200 * DAY, NOW - 15 * DAY, NOW - 14 * DAY, NOW - 14 * DAY - 1, NOW + DAY - 1, NOW + DAY, NOW + 3 * DAY, NOW + 3 * DAY - 1, NOW + 5 * DAY, NOW + 7 * DAY, NOW + 40 * DAY];
const task = (r: ReturnType<typeof randomFrom>, eventId: number): Task => ({
  eventId, cmId: r.pick([null, 501, 502, 503, 504]), courseId: r.pick([401, 402, 403, 0]), name: r.pick(['Laporan', 'kuis', 'Bab 2', 'Äpfel', 'Bab 10']), module: r.pick(['assign', 'quiz', 'own', 'forum']),
  dueAt: r.pick(DUES), url: r.pick(['', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=501']), overdue: r.chance(0.2), firstSeenAt: NOW - r.pick([1, 100, 250]) * DAY, lastSeenAt: NOW - DAY,
  missingSince: r.pick([null, null, NOW - DAY, NOW - 190 * DAY]), ...(r.chance(0.15) ? { pastWindow: true } : {}), ...(r.chance(0.2) ? { fromReport: true } : {}),
});
type Event = FunctionData<'core_calendar_get_action_events_by_timesort'>['events'][number];
const URLS = [
  'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=501', 'https://sikola-v2.unhas.ac.id/mod/quiz/view.php?a=1&id=502#x', 'https://sikola-v2.unhas.ac.id/course/view.php?id=9', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php',
  'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=0', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=x', 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=', 'bukan alamat', '',
];
const event = (r: ReturnType<typeof randomFrom>, id: number) =>
  ({
    id, name: 'Laporan is due', activityname: r.pick([undefined, null, '', '  ', ' Laporan ', 'Kuis 1']), modulename: r.pick([null, 'assign', 'quiz', '']), instance: 1, timesort: r.pick([0, NOW + DAY, NOW - DAY, NOW + 9 * DAY]),
    overdue: r.chance(0.3), course: { id: r.pick([401, 402]) }, url: r.pick(URLS), action: r.pick([undefined, null, { url: 5 }, { url: URLS[0] }, { url: URLS[1] }, {}]),
  }) as unknown as Event;

const state = (r: ReturnType<typeof randomFrom>, eventId: number): TaskLocalState => ({
  eventId, doneManually: r.chance(0.4), snoozedUntil: r.pick([null, NOW + 60]), steps: r.chance(0.5) ? [{ id: 'a', text: 'Satu', done: false }, { id: 'b', text: 'Dua', done: true }] : [], note: r.pick(['', 'catatan']),
  ...(r.chance(0.5) ? { customDueAt: r.pick([null, NOW + 2 * DAY]) } : {}),
});
const states = (r: ReturnType<typeof randomFrom>): TaskStateMap => Object.fromEntries([1, 2, 3, 4].filter(() => r.chance(0.6)).map((id) => [String(id), state(r, id)]));
const full: TaskStateMap = { '1': { eventId: 1, doneManually: false, snoozedUntil: null, steps: times(30, (i) => ({ id: `s${i}`, text: 'x', done: false })), note: '' } };
const own = (r: ReturnType<typeof randomFrom>): OwnTask[] => times(Math.floor(r.next() * 3), (i) => ({ id: r.pick([-(NOW * 100) - i, -5 - i]), title: 'Presentasi', courseId: r.pick([null, 401]), dueAt: r.pick([null, NOW + DAY]), createdAt: NOW - DAY }));
const TITLES = ['Presentasi', '  dua   kata\n', '', '   ', 'x'.repeat(130), `${'x'.repeat(119)} y`, '\u00a0a\u2003b'];

function answers() {
  const r = randomFrom(5);
  const lists = times(40, () => times(Math.floor(r.next() * 12), (i) => record(r, 401 + i)));
  const enrolled = (id: number) => ({ id, fullname: r.pick(NAMES), shortname: `N${id}`, startdate: NOW - 100 * DAY, enddate: r.pick([0, NOW - 31 * DAY, NOW - 30 * DAY, NOW - 1, NOW, NOW + 1]) });
  const someIds = () => [401, 402, 403, 404, 405].filter(() => r.chance(0.5));
  const taskLists = times(60, () => times(Math.floor(r.next() * 8), (i) => task(r, i + 1)));
  return {
    names: each([...NAMES, ...DISPLAY], (name) => ({ parsed: parseCourseName(name), display: toDisplayCase(name) })),
    lists: each(lists, (list) => {
      const parts = partitionCourses(list);
      return {
        alias: list.map(courseAlias), withClass: list.map(courseNameWithClass), sikola: list.map(sikolaName), active: list.filter(isCourseActive).map((c) => c.id), colors: [...assignCourseColors(list)].sort((a, b) => a[0] - b[0]),
        followed: parts.followed.map((c) => c.id), others: parts.others.map((c) => c.id),
      };
    }),
    scores: each([true, false].flatMap((inProgress) => [true, false].flatMap((hasUpcomingEvents) => [true, false].flatMap((past) => [0, NOW - 30 * DAY - 1, NOW - 30 * DAY, NOW, NOW + 1].map((enddate) => ({ inProgress, hasUpcomingEvents, past, enddate }))))), (x) => scoreCourse(x, NOW)),
    build: each(times(60, () => ({ all: someIds().map(enrolled), inProgress: someIds(), upcoming: someIds(), previous: someIds().map((id) => record(r, id)), confirmed: someIds() })), (x) => {
      const built = buildCourses({ all: x.all as never, inProgressIds: new Set(x.inProgress), upcomingCourseIds: new Set(x.upcoming), previous: x.previous, now: NOW });
      return { built, fresh: newInProgressIds(built, x.confirmed) };
    }),
    edits: each(
      [
        ...['Nama', '  dua   kata ', '', ' ', 'x'.repeat(70), `${'x'.repeat(59)} y`].map((alias) => ({ list: lists.find((l) => l.length > 3)!, id: 402, alias })),
        ...[null, 0, 1, 8, 9, -1].map((color) => ({ list: lists.find((l) => l.length > 3)!, id: 402, color })),
        ...[null, true, false].map((pin) => ({ list: lists.find((l) => l.length > 3)!, id: 402, pin })),
      ],
      (x) => ('alias' in x ? setAlias(x.list, x.id, x.alias) : 'color' in x ? setColor(x.list, x.id, x.color) : setActivePin(x.list, x.id, x.pin)),
    ),
    merge: each(times(200, () => ({ previous: times(Math.floor(r.next() * 6), (i) => task(r, i + 1)), events: [1, 2, 3, 9].filter(() => r.chance(0.4)).map((id) => event(r, id)), ends: [401, 402].filter(() => r.chance(0.6)).map((id) => [id, r.pick([NOW + 60 * DAY, NOW - 100 * DAY, NOW - 10 * DAY])] as [number, number]) })), (x) => {
      const tasks = mergeTasks(x.previous, x.events, NOW, 14, new Map(x.ends));
      return { tasks, upcoming: [...upcomingCourseIds(tasks, NOW)].sort() };
    }),
    keep: each(times(60, () => ({ task: task(r, 1), end: r.pick([null, NOW - 250 * DAY, NOW, NOW + 100 * DAY, NOW + 300 * DAY]) })), (x) => keepUntil(x.task, x.end)),
    lists2: each(taskLists.map((tasks) => ({ tasks, states: states(r), active: someIds() })), (x) => {
      const mine = applyPersonalDue(x.tasks, x.states);
      const groups = (zone: string) => Object.fromEntries(Object.entries(groupTasks(x.tasks, NOW, zone)).map(([k, list]) => [k, list.map((t) => t.eventId)]));
      return {
        pending: pendingTasks(x.tasks, x.states, new Set(x.active)).map((t) => t.eventId), makassar: groups('Asia/Makassar'), newYork: groups('America/New_York'), urgency: x.tasks.map((t) => urgencyOf(t.dueAt, NOW)), badge: badgeCount(x.tasks, NOW),
        personal: { tasks: mine.tasks, ids: [...mine.personal] }, pruned: Object.keys(pruneTaskState(x.states, new Set(x.tasks.map((t) => t.eventId)))),
      };
    }),
    state: each(
      times(40, () => ({ states: states(r), id: r.pick([1, 2, 7]) })).concat([{ states: full, id: 1 }]),
      ({ states: s, id }) => ({
        done: setDone(s, id, true), undone: setDone(s, id, false), snooze: setSnooze(s, id, NOW), awake: setSnooze(s, id, null), due: setCustomDue(s, id, NOW), noDue: setCustomDue(s, id, null), note: setNote(s, id, ` ${'n'.repeat(2005)}`),
        step: addStep(s, id, `  ${'langkah '.repeat(30)}`, 'baru'), blank: addStep(s, id, ' \n', 'baru'), toggled: toggleStep(s, id, 'b'), removed: removeStep(s, id, 'a'),
      }),
    ),
    own: each(times(60, () => ({ list: own(r), title: r.pick(TITLES), courseId: r.pick([null, 402]), dueAt: r.pick([null, NOW]) })), ({ list, ...input }) => ({
      title: cleanTitle(input.title), added: addOwnTask(list, input, NOW), updated: updateOwnTask(list, list[0]?.id ?? -1, input), removed: removeOwnTask(list, list[0]?.id ?? -1), tasks: withOwnTasks([], list),
    })),
    undo: each(
      times(40, () => times(8, () => r.pick([{ kind: 'mark', eventId: r.pick([1, 2, 3]) }, { kind: 'undo' }, { kind: 'expire', eventId: r.pick([1, 2, 3]) }] as const))),
      (actions) => actions.reduce<UndoState[]>((all, a) => [...all, undoReducer(all.at(-1) ?? { toast: null, lingering: [] }, a)], []),
    ),
  };
}

const write = (groups: Record<string, unknown[]>) => `{\n${Object.entries(groups).map(([name, cases]) => `${JSON.stringify(name)}: [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;

describe('vectors of the Kotlin core: courses and tasks', () => {
  it('hold the answers of TypeScript', () => {
    const text = write(answers());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
