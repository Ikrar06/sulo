import { describe, expect, it } from 'vitest';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import type { SessionRow } from '@sulo/core/presensi/types';
import type { CourseRecord, CourseSnapshot, KeyValueStore, SnapshotItem } from '@sulo/core/types';
import { markCourseSeen, readCoursesSeen, unseenMaterial } from '@sulo/core/view/course-seen';
import { attendancePieces, courseLists, courseTasks, courseGrades, creditsOf, initialsOf, materialsOf, nextMeeting, pickedCourse } from '@sulo/core/view/course-page';

const TZ = 'Asia/Makassar';
// Monday 16 November 2026.
const at = (day: number, clock: string) => Date.parse(`2026-11-${day}T${clock}:00+08:00`) / 1000;
const course = (id: number, name: string, active = true) =>
  ({ id, fullname: name, alias: null, color: null, activePin: active, activeScore: 0, parsed: { name, classLetter: null, program: null, code: null, matched: true } }) as unknown as CourseRecord;
const meeting = (weekday: number, start: string, end: string, more: object = {}) => ({ weekday, start, end, sks: 3, course: null, ...more }) as unknown as LinkedMeeting;

describe('the list', () => {
  it('takes the initials the phone takes', () => {
    expect(initialsOf('Mekanika Fluida')).toBe('MF');
    expect(initialsOf('Etika dan Profesi')).toBe('EP');
    expect(initialsOf('Statistika')).toBe('ST');
    expect(initialsOf('')).toBe('');
  });
  it('names the class going on, then the next one, across the end of the week', () => {
    const monday = meeting(1, '07:30', '10:00');
    const thursday = meeting(4, '13:00', '14:40');
    expect(nextMeeting([thursday, monday], at(16, '08:00'), TZ)).toBe(monday);
    expect(nextMeeting([thursday, monday], at(16, '10:00'), TZ)).toBe(thursday);
    expect(nextMeeting([thursday, monday], at(19, '15:00'), TZ)).toBe(monday);
    expect(nextMeeting([monday], at(16, '10:00'), TZ)).toBe(monday);
    expect(nextMeeting([], at(16, '08:00'), TZ)).toBeNull();
  });
  it('adds the credits only when every course has them, each course once', () => {
    const [a, b] = [course(1, 'A'), course(2, 'B')];
    const of = (c: CourseRecord, sks: number | null) => meeting(1, '07:30', '10:00', { course: c, sks });
    expect(creditsOf([a, b], [of(a, 3), of(a, 3), of(b, 2)])).toBe(5);
    expect(creditsOf([a, b], [of(a, 3)])).toBeNull();
    expect(creditsOf([a, b], [of(a, 3), of(b, null)])).toBeNull();
    expect(creditsOf([], [])).toBeNull();
  });
  it('keeps a course switched on in the open list in its place there', () => {
    const list = [course(1, 'B'), course(2, 'A'), course(3, 'C', false)];
    expect(courseLists(list, new Set())).toMatchObject({ followed: [{ id: 2 }, { id: 1 }], others: [{ id: 3 }], unfollowed: 1 });
    expect(courseLists(list, new Set([1]))).toMatchObject({ followed: [{ id: 2 }], others: [{ id: 1 }, { id: 3 }], unfollowed: 1 });
  });
  it('shows the course of the address, else the first', () => {
    const list = [course(1, 'B'), course(3, 'C', false)];
    expect(pickedCourse(list, [list[0]!], '3')?.id).toBe(3);
    expect(pickedCourse(list, [list[0]!], '99')?.id).toBe(1);
    expect(pickedCourse([], [], null)).toBeNull();
  });
});

describe('materials', () => {
  const now = at(16, '12:00');
  const item = (cmId: number, module: string, daysAgo: number, more: Partial<SnapshotItem> = {}): SnapshotItem => ({ cmId, module, name: `m${cmId}`, sectionId: 1, visible: true, uservisible: true, url: 'https://example.com/x', firstSeenAt: now - daysAgo * 86_400, missCount: 0, ...more });
  const snapshot = (...items: SnapshotItem[]) => ({ items: Object.fromEntries(items.map((i) => [i.cmId, i])) }) as unknown as CourseSnapshot;

  it('tells "never read" from "none"', () => {
    expect(materialsOf(undefined, now)).toBeNull();
    expect(materialsOf(snapshot(item(1, 'assign', 9)), now)).toEqual([]);
  });
  it('leaves out tasks, labels, attendance and what the student cannot open', () => {
    const list = materialsOf(snapshot(item(1, 'resource', 9), item(2, 'label', 9), item(3, 'attendance', 9), item(4, 'resource', 9, { uservisible: false }), item(5, 'resource', 9, { missCount: 1 }), item(6, 'quiz', 9)), now)!;
    expect(list.map((x) => [x.cmId, x.kind])).toEqual([[6, 'quiz'], [1, 'other']]);
  });
  it('calls only what a later check found new, and only for a week', () => {
    const fresh = (...items: SnapshotItem[]) => materialsOf(snapshot(...items), now)!.filter((x) => x.fresh).map((x) => x.cmId);
    expect(fresh(item(1, 'resource', 1), item(2, 'resource', 1))).toEqual([]);
    expect(fresh(item(1, 'resource', 30), item(2, 'resource', 8), item(3, 'resource', 2))).toEqual([3]);
  });
  it('calls a course new only until it was looked at', async () => {
    const it2 = snapshot(item(1, 'resource', 30), item(2, 'resource', 3), item(3, 'resource', 1));
    expect(unseenMaterial(it2, undefined, now)?.cmId).toBe(3);
    expect(unseenMaterial(it2, now - 2 * 86_400, now)?.cmId).toBe(3);
    expect(unseenMaterial(it2, now, now)).toBeNull();
    expect(unseenMaterial(undefined, undefined, now)).toBeNull();
    const kept = new Map<string, unknown>();
    const store = { get: async (k: string) => kept.get(k), set: async (k: string, v: unknown) => void kept.set(k, v) } as unknown as KeyValueStore;
    await markCourseSeen(store, 1, 401, now);
    await markCourseSeen(store, 1, 402, now + 5);
    expect(await readCoursesSeen(store, 1)).toEqual({ 401: now, 402: now + 5 });
    expect(await readCoursesSeen(store, 2)).toEqual({});
  });
  it('leaves out only an ending it knows, and never the whole name', () => {
    const named = (name: string, module = 'resource') => materialsOf(snapshot(item(1, module, 9, { name })), now)![0]!;
    expect(named('Modul 6.pdf')).toMatchObject({ name: 'Modul 6', kind: 'pdf', file: 'Modul 6.pdf' });
    expect(named('Bab 1.2')).toMatchObject({ name: 'Bab 1.2', kind: 'other' });
    expect(named('.pdf').name).toBe('.pdf');
    expect(named('Catatan.pdf', 'url')).toMatchObject({ name: 'Catatan.pdf', kind: 'link', file: '' });
  });
  it('opens SIKOLA, whatever address was stored', () => {
    expect(materialsOf(snapshot(item(7, 'url', 1)), now)![0]!.url).toBe('https://sikola-v2.unhas.ac.id/mod/url/view.php?id=7');
  });
});

it('sorts the tasks of one course: open by deadline, finished with the latest first', () => {
  const task = (id: number, courseId: number, status: string, dueAt: number | null) => ({ status, task: { eventId: id, courseId, dueAt } }) as unknown as TaskItem;
  const { open, done } = courseTasks([task(1, 1, 'pending', null), task(2, 1, 'pending', 50), task(3, 2, 'pending', 10), task(4, 1, 'done', 10), task(5, 1, 'submitted', 20), task(6, 1, 'inactive', 20)], 1);
  expect(open.map((i) => i.task.eventId)).toEqual([2, 1]);
  expect(done.map((i) => i.task.eventId)).toEqual([5, 4]);
});

it('lists the grades of one course, the latest deadline first', () => {
  const graded = (id: number, courseId: number, dueAt: number | null, got: number | null) => ({ task: { eventId: id, courseId, dueAt, name: `T${id}` }, gradeRead: got === null ? null : { kind: 'graded', got } }) as unknown as TaskItem;
  expect(courseGrades([graded(1, 1, 10, 80), graded(2, 1, 20, 90), graded(3, 1, 30, null), graded(4, 2, 40, 70), graded(5, 1, null, 60)], 1).map((i) => i.task.eventId)).toEqual([2, 1, 5]);
});

it('counts attendance from the oldest meeting, and lists the newest first', () => {
  const session = (status: SessionRow['status'], when: number | null) => ({ status, at: when }) as SessionRow;
  const { pieces, legend, meetings } = attendancePieces([session('late', 300), session('present', 100), session('present', 200)]);
  expect(pieces).toEqual(['present', 'present', 'late']);
  expect(legend).toEqual([{ status: 'present', n: 2 }, { status: 'late', n: 1 }]);
  expect(meetings.map((x) => [x.number, x.at])).toEqual([[3, 300], [2, 200], [1, 100]]);
  expect(attendancePieces([session('late', null), session('present', 100)]).pieces).toEqual(['late', 'present']);
});

it('does not count a meeting nothing is recorded for yet, but does count a status of SIKOLA it has no word for', () => {
  const session = (statusText: string, at: number) => ({ status: statusText === 'Present' ? 'present' : 'unknown', statusText, at }) as SessionRow;
  const { pieces, legend, meetings } = attendancePieces([session('Present', 100), session('Tugas luar', 200), session('?', 300), session('', 400)]);
  expect(pieces).toEqual(['present', 'unknown']);
  expect(legend).toEqual([{ status: 'present', n: 1 }, { status: 'unknown', n: 1 }]);
  expect(meetings.map((x) => x.notYet)).toEqual([true, true, false, false]);
});
