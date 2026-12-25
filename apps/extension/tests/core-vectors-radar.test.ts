// Golden vectors for the Kotlin core (native/core), module 5: what changed in a course, the log of news, SIKOLA's
// notifications and the turns in which courses are looked at. All data is invented.
// Run with UPDATE_CORE_VECTORS=1 to rewrite native/core/vektor/radar.json.
import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { MAX_STATE_CALLS_PER_BATCH } from '@sulo/core/moodle/limits';
import { diffCourse } from '@sulo/core/radar/diff';
import { appendChanges, countPopupOpen, markAllSeen, taskMarkers } from '@sulo/core/radar/log';
import { courseIdFromCustomdata, filterContextUrl, scanNotifications } from '@sulo/core/radar/notifications';
import { coursesDueSoon, pickCoursesToCheck } from '@sulo/core/radar/schedule';
import type { FreshItem } from '@sulo/core/radar/snapshot';
import { isNewTaskActivity } from '@sulo/core/radar/task-modules';
import { diffTasks } from '@sulo/core/radar/tasks-diff';
import type { Change, ChangeLogEntry, CourseSnapshot, Task } from '@sulo/core/types';

const FILE = new URL('../../../native/core/vektor/radar.json', import.meta.url);
const each = <I, O>(inputs: readonly I[], answer: (input: I) => O) => inputs.map((input) => ({ in: input, out: answer(input) ?? null }));

const NOW = 1_794_535_200;
const DAY = 86_400;
const ORIGIN = 'https://sikola-v2.unhas.ac.id';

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

const MODULES = ['assign', 'quiz', 'label', 'resource', 'forum', 'lesson', 'workshop', 'scorm', 'h5pactivity', 'Assign', ''];
const item = (r: Random, cmId: number): FreshItem => ({
  cmId, module: r.pick(MODULES), name: r.pick(['Bab 1', 'Bab 2']), sectionId: 7, visible: r.chance(0.7), uservisible: r.chance(0.8), url: r.pick([null, `${ORIGIN}/mod/page/view.php?id=${cmId}`]),
});
const CMS = [9, 10, 101, 102];
const snapshot = (r: Random): CourseSnapshot => ({
  userId: 5, courseId: 401, fetchedAt: NOW - 7 * 3600, parserVersion: r.pick([1, 1, 1, 1, 0, 2]),
  items: Object.fromEntries(CMS.filter(() => r.chance(0.7)).map((id) => [String(id), { ...item(r, id), firstSeenAt: NOW - 9 * DAY, missCount: r.pick([0, 1]) }])),
});

const task = (r: Random, eventId: number): Task => ({
  eventId, cmId: r.pick([null, 101, 102]), courseId: r.pick([401, 402, 403, 404]), name: 'Laporan', module: 'assign', dueAt: r.pick([null, NOW - 1, NOW, NOW + DAY, NOW + 7 * DAY, NOW + 7 * DAY + 1]), url: '', overdue: false,
  firstSeenAt: NOW, lastSeenAt: NOW, missingSince: r.pick([null, null, null, NOW]),
});

const kept = (id: number) => ({ id, subject: 'Halo', component: 'mod_forum', eventtype: 'posts', timecreated: NOW, read: false, contexturl: null });
const change = (r: Random): Change => {
  const cmId = r.pick([101, 102, 103]);
  const at = { courseId: 401, cmId, module: r.pick(MODULES), name: 'Bab', since: NOW - r.pick([1, 2]) * 7 * 3600 };
  return r.pick<() => Change>([
    () => ({ kind: 'added', ...at, url: null }), () => ({ kind: 'shown', ...at, url: null }), () => ({ kind: 'hidden', ...at }), () => ({ kind: 'removed', ...at }),
    () => ({ kind: 'renamed', courseId: 401, cmId, module: 'page', from: 'A', to: r.pick(['B', 'C']), url: null, since: at.since }),
    () => ({ kind: 'task_added', courseId: 401, eventId: r.pick([1, 2, 3]), cmId: r.pick([null, cmId]), name: 'Tugas', dueAt: r.pick([null, NOW + 85 * DAY, NOW + 85 * DAY + 1]), url: '' }),
    () => ({ kind: 'due_changed', courseId: 401, eventId: r.pick([1, 2]), cmId, name: 'Tugas', from: null, to: r.pick([null, NOW]), url: '' }),
    () => ({ kind: r.pick(['grade_feedback', 'forum', 'other_notification'] as const), courseId: r.pick([null, 401]), notification: kept(r.pick([1, 2, 3])) }),
    () => ({ kind: 'neosia_grade', key: r.pick(['A:20251', 'B:20251']), name: 'Kimia' }) as unknown as Change,
  ])();
};
const aged = (r: Random, log: readonly ChangeLogEntry[]) => log.map((e) => ({ ...e, opens: r.pick([0, 1, 2, 3]), seen: r.chance(0.5), at: r.pick([e.at, NOW - DAY, NOW - DAY + 1, NOW - DAY - 1]) }));
const long = (n: number): ChangeLogEntry[] => times(n, (i) => ({ id: `lama:${i}`, at: NOW - 9 * DAY, change: { kind: 'forum', courseId: null, notification: kept(i) }, notify: true, seen: false, opens: 0 }));

const URLS = [
  ...['/mod/assign/view.php?id=5&action=grading', '/mod/forum/discuss.php?d=9&parent=3#p12', '/mod/forum/discuss.php?d=9#p', '/mod/forum/discuss.php?d=9#x1', '/mod/forum/discuss.php?d=9#p1x', '/grade/report/user/index.php?id=4&userid=9', '/course/view.php?id=4',
    '/course/view.php', '/course/view.php?id=a', '/course/view.php?id=', '/course/view.php?p=1&f=2&d=3&id=4', '/mod/Assign/view.php?id=1', '/mod//view.php?id=1', '/mod/a1/view.php?id=1', '/mod/a/b/view.php?id=1', '/mod/quiz/attempt.php?id=1', '/user/view.php?id=1', '/',
    '/mod/assign/view.php/?id=1', '/mod/assign/view.php?id=1&id=2', '/mod/assign/view.php?id=00012', '/mod/assign/view.php?%69d=7', '/mod/assign/view.php?id=%31', '/mod/assign/view.php?id=1234567890123456789', '/mod/assign/view.php?id=+1', '/grade/report/index.php?id=1'].map((p) => ORIGIN + p),
  'http://sikola-v2.unhas.ac.id/course/view.php?id=4', 'https://sikola-v2.unhas.ac.id.contoh.id/course/view.php?id=4', 'https://sikola-v2.unhas.ac.id:443/course/view.php?id=4', 'https://sikola-v2.unhas.ac.id:8443/course/view.php?id=4', 'HTTPS://SIKOLA-V2.UNHAS.AC.ID/course/view.php?id=4',
  '/course/view.php?id=4', '', null, 'javascript:alert(1)', ` ${ORIGIN}/course/view.php?id=4 `,
];
const CUSTOM = [null, '', '{"courseid":401}', '{"courseid":"402"}', '{"courseid":"x"}', '{"courseid":0}', '{"courseid":-3}', '{"courseid":1.5}', '{"courseid":null}', '{"courseid":true}', '{}', '[]', '[401]', '5', 'null', 'rusak', '{"courseid":{"id":4}}', '{"COURSEID":4}', '{"courseid":""}'];
const PAIRS = [['mod_assign', 'assign_notification'], ['mod_assign', 'lain'], ['gradingform', 'gradingform_notification'], ['mod_quiz', 'attempt_grading_complete'], ['mod_quiz', 'submission'], ['moodle', 'gradenotifications'], ['moodle', 'instantmessage'], ['mod_forum', 'posts'], ['mod_forum', 'digests'], ['mod_forum', ''], ['', '']] as const;

function answers() {
  const r = randomFrom(11);
  const logs = times(120, () => {
    const log = r.chance(0.7) ? aged(r, appendChanges([], times(4, () => change(r)), NOW - r.pick([3600, DAY, 2 * DAY]))) : [];
    return { log, changes: times(1 + Math.floor(r.next() * 6), () => change(r)) };
  });
  const ids = [401, 402, 403, 404, 405, 406, 407];
  const some = <T,>(p: number, make: (id: number) => T) => Object.fromEntries(ids.filter(() => r.chance(p)).map((id) => [String(id), make(id)]));
  return {
    diff: each(times(150, () => ({ previous: r.chance(0.1) ? null : snapshot(r), fresh: CMS.filter(() => r.chance(0.7)).map((id) => item(r, id)) })), (x) => {
      const { next, changes } = diffCourse(x.previous, x.fresh, { userId: 5, courseId: 401, now: NOW });
      return { next, changes };
    }),
    tasks: each(times(80, () => ({ previous: [1, 2, 3].filter(() => r.chance(0.6)).map((id) => task(r, id)), next: [1, 2, 3, 4].filter(() => r.chance(0.7)).map((id) => task(r, id)), baseline: r.chance(0.15) })), (x) => diffTasks(x.previous, x.next, x.baseline)),
    log: each([...logs, { log: long(199), changes: logs[0]!.changes }, { log: long(200), changes: logs[1]!.changes }], (x) => {
      const log = appendChanges(x.log, x.changes, NOW);
      const markers = taskMarkers(x.log, NOW);
      return { log, seen: markAllSeen(x.log).every((e) => e.seen), opened: countPopupOpen(x.log, NOW).map((e) => e.opens), markers: Object.fromEntries(markers), tasks: x.changes.map(isNewTaskActivity) };
    }),
    urls: each(URLS, (url) => filterContextUrl(url, ORIGIN)),
    custom: each(CUSTOM, courseIdFromCustomdata),
    scan: each(
      times(60, () => ({
        lastId: r.pick([null, 0, 3, 5]),
        found: times(Math.floor(r.next() * 5), () => {
          const [component, eventtype] = r.pick(PAIRS);
          return { id: r.pick([1, 2, 3, 4, 5, 6, 7, 8]), subject: 'Pesan', component, eventtype, timecreated: NOW, read: r.chance(0.5), contexturl: r.pick(URLS), customdata: r.pick(CUSTOM) };
        }),
      })),
      (x) => {
        const { changes, lastId } = scanNotifications(x.found as never, x.lastId, ORIGIN);
        return { changes, lastId };
      },
    ),
    turns: each(
      times(120, () => ({
        active: ids.filter(() => r.chance(0.8)),
        checkedAt: some(0.6, () => NOW - r.pick([1, 6 * 3600 - 1, 6 * 3600, 9 * 3600, 30 * 3600])),
        access: some(0.4, () => ({ failures: r.pick([1, 2, 3, 4]), lastFailedAt: NOW - r.pick([1, 24 * 3600 - 1, 24 * 3600, 7 * DAY - 1, 7 * DAY]), lastErrorcode: 'notenrolled', flagged: false })),
        tasks: times(3, (i) => task(r, i + 1)),
        all: r.chance(0.4),
      })),
      (x) => {
        const soon = coursesDueSoon(x.tasks, NOW);
        const by = <T,>(read: (a: { failures: number; lastFailedAt: number }) => T) => Object.fromEntries(Object.entries(x.access).map(([id, a]) => [id, read(a)]));
        const picked = pickCoursesToCheck(x.active, x.checkedAt, NOW, { accessFailedAt: by((a) => a.lastFailedAt), accessFailures: by((a) => a.failures), soon, ...(x.all ? { all: true, maxPerBatch: MAX_STATE_CALLS_PER_BATCH } : {}) });
        return { soon: [...soon].sort(), picked };
      },
    ),
  };
}

const write = (groups: Record<string, unknown[]>) => `{\n${Object.entries(groups).map(([name, cases]) => `${JSON.stringify(name)}: [\n${cases.map((c) => JSON.stringify(c)).join(',\n')}\n]`).join(',\n')}\n}\n`;

describe('vectors of the Kotlin core: the radar', () => {
  it('hold the answers of TypeScript', () => {
    const text = write(answers());
    if (process.env.UPDATE_CORE_VECTORS === '1') writeFileSync(FILE, text);
    expect(readFileSync(FILE, 'utf8').replace(/\r\n/g, '\n')).toBe(text);
  });
});
