// "Kuliah" in 2.0.0: the list with its rings, and the parts of one course. The same rules as the phone's
// (native/shared CourseNames.kt, CourseParts.kt). Pure; no words of its own.

import { weekday } from '../calendar/dates';
import { courseAlias } from '../courses/display-name';
import { partitionCourses } from '../courses/row';
import type { TaskItem } from '../dashboard/tasks';
import { SIKOLA_ORIGIN } from '../moodle/limits';
import type { LinkedMeeting } from '../neosia/linked';
import type { AttendanceStatus, SessionRow } from '../presensi/types';
import { localParts } from '../reminders/zoned';
import type { CourseId, CourseRecord, CourseSnapshot, SnapshotItem, UnixSeconds } from '../types';
import { fileKindOf, type FileKind } from './file-kind';

const DAY_S = 86_400;
const DAY_MIN = 1440;
const WEEK_MIN = 7 * DAY_MIN;

// ---------- The list ----------

const SMALL_WORDS = new Set(['dan', 'di', 'ke', 'dari', 'untuk', 'atau', 'pada', 'dengan', 'yang', 'dalam', 'terhadap', 'bagi', 'serta']);

/** "Mekanika Fluida" is MF, "Statistika" is ST. */
export function initialsOf(name: string): string {
  const words = name.split(/\s+/).filter((w) => w !== '' && !SMALL_WORDS.has(w.toLowerCase()));
  const letters = words.length === 1 ? [...words[0]!].slice(0, 2) : words.slice(0, 2).map((w) => [...w][0]!);
  return letters.join('').toUpperCase();
}

const minutes = (clock: string): number => Number(clock.slice(0, 2)) * 60 + Number(clock.slice(3, 5));

/** The class that comes next, or the one going on now. */
export function nextMeeting<M extends Pick<LinkedMeeting, 'weekday' | 'start' | 'end'>>(meetings: readonly M[], now: UnixSeconds, timeZone: string): M | null {
  const { dateKey, minuteOfDay } = localParts(now, timeZone);
  const today = weekday(dateKey);
  const left = (m: M) => (((m.weekday - today) * DAY_MIN + minutes(m.end) - minuteOfDay + WEEK_MIN - 1) % WEEK_MIN) + 1;
  return meetings.reduce<M | null>((best, m) => (best === null || left(m) < left(best) ? m : best), null);
}

/** Credits of all followed courses together; null as soon as one of them is unknown. */
export function creditsOf(courses: readonly CourseRecord[], meetings: readonly LinkedMeeting[]): number | null {
  const known = new Map(meetings.flatMap((m) => (m.course && m.sks !== null ? [[m.course.id, m.sks] as const] : [])));
  if (courses.length === 0 || courses.some((c) => !known.has(c.id))) return null;
  return courses.reduce((sum, c) => sum + known.get(c.id)!, 0);
}

/**
 * Followed and not followed. A course switched on in the open list of the others keeps its row there
 * (`staying`) until that list is closed, so that nothing jumps away under the pointer.
 */
export function courseLists(courses: readonly CourseRecord[], staying: ReadonlySet<CourseId>): { followed: CourseRecord[]; others: CourseRecord[]; unfollowed: number } {
  const { followed, others } = partitionCourses(courses);
  const kept = followed.filter((c) => staying.has(c.id));
  return {
    followed: followed.filter((c) => !staying.has(c.id)),
    others: [...others, ...kept].sort((a, b) => courseAlias(a).localeCompare(courseAlias(b), 'id')),
    unfollowed: others.length,
  };
}

// ---------- What the lecturer put in it ----------

export type MaterialKind = FileKind | 'folder' | 'page' | 'link' | 'quiz' | 'activity';

const MATERIALS: Record<string, MaterialKind> = { resource: 'other', folder: 'folder', page: 'page', book: 'page', url: 'link', quiz: 'quiz', imscp: 'activity', lesson: 'activity', scorm: 'activity', h5pactivity: 'activity' };
const FRESH_DAYS = 7;

export interface Material {
  cmId: number;
  /** As the lecturer wrote it; the picture beside it is told from its ending. */
  file: string;
  /** Without an ending Sulo knows: the picture and the line below say it already. */
  name: string;
  kind: MaterialKind;
  url: string;
  /** Put there in the last seven days, seen by a check after the first one. */
  fresh: boolean;
  /** The section it stands in, often its week; empty until the next check. */
  section: string;
  /** One file, which can be downloaded. */
  isFile: boolean;
  /** When Sulo first saw it. */
  since: UnixSeconds;
}

/** Only SIKOLA's own page of the activity, whatever the stored address says. */
const materialUrl = (item: Pick<SnapshotItem, 'module' | 'cmId'>) => `${SIKOLA_ORIGIN}/mod/${item.module}/view.php?id=${item.cmId}`;

/** The newest first. Null when this course's contents were never read, which is not the same as none. */
export function materialsOf(snapshot: CourseSnapshot | undefined, now: UnixSeconds): Material[] | null {
  if (!snapshot) return null;
  const items = Object.values(snapshot.items);
  // The first check sees everything at once: none of that is news.
  const first = Math.min(...items.map((i) => i.firstSeenAt));
  return items
    .filter((i) => i.visible && i.uservisible && i.missCount === 0 && i.module in MATERIALS)
    .sort((a, b) => b.firstSeenAt - a.firstSeenAt || b.cmId - a.cmId)
    .map((i) => {
      const kind = i.module === 'resource' ? fileKindOf(i.name) : MATERIALS[i.module]!;
      const name = i.module === 'resource' && kind !== 'other' ? i.name.replace(/\.[^.]+$/, '') || i.name : i.name;
      return { cmId: i.cmId, file: i.module === 'resource' ? i.name : '', name, kind, url: materialUrl(i), section: i.section ?? '', isFile: i.module === 'resource', fresh: i.firstSeenAt > first && now - i.firstSeenAt < FRESH_DAYS * DAY_S, since: i.firstSeenAt };
    });
}

// ---------- Tasks ----------

export interface CourseTasks {
  open: TaskItem[];
  done: TaskItem[];
}

/** Of one course: open by deadline, finished with the latest first. */
export function courseTasks(items: readonly TaskItem[], courseId: CourseId): CourseTasks {
  const mine = items.filter((i) => i.task.courseId === courseId);
  const due = (i: TaskItem) => i.task.dueAt ?? Number.MAX_SAFE_INTEGER;
  return {
    open: mine.filter((i) => i.status === 'pending').sort((a, b) => due(a) - due(b)),
    done: mine.filter((i) => i.status !== 'pending' && i.status !== 'inactive').sort((a, b) => (b.task.dueAt ?? 0) - (a.task.dueAt ?? 0)),
  };
}

/** Of one course, the ones SIKOLA gave a grade for, the latest deadline first. */
export function courseGrades(items: readonly TaskItem[], courseId: CourseId): (TaskItem & { gradeRead: NonNullable<TaskItem['gradeRead']> })[] {
  return items
    .filter((i): i is TaskItem & { gradeRead: NonNullable<TaskItem['gradeRead']> } => i.task.courseId === courseId && i.gradeRead !== null)
    .sort((a, b) => (b.task.dueAt ?? 0) - (a.task.dueAt ?? 0) || a.task.name.localeCompare(b.task.name));
}

// ---------- Attendance ----------

const LEGEND: readonly AttendanceStatus[] = ['present', 'late', 'excused', 'absent', 'unknown'];

export interface AttendancePieces {
  /** What is recorded, the oldest meeting first. */
  pieces: AttendanceStatus[];
  legend: { status: AttendanceStatus; n: number }[];
  /** The newest first, each with its place in the semester. */
  meetings: (SessionRow & { number: number; notYet: boolean })[];
}

/** SIKOLA writes "?" where nothing is recorded yet, whatever its language; words it has for a status of its own stay. */
const notYet = (s: SessionRow) => s.status === 'unknown' && !/\p{L}/u.test(s.statusText);

export function attendancePieces(sessions: readonly SessionRow[]): AttendancePieces {
  // SIKOLA lists them in order; dates it wrote in a way Sulo cannot read keep their place.
  const known = sessions.every((s) => s.at !== null);
  const inOrder = known ? [...sessions].sort((a, b) => a.at! - b.at!) : [...sessions];
  const pieces = inOrder.filter((s) => !notYet(s)).map((s) => s.status);
  return {
    pieces,
    legend: LEGEND.map((status) => ({ status, n: pieces.filter((p) => p === status).length })).filter((l) => l.n > 0),
    meetings: inOrder.map((s, i) => ({ ...s, number: i + 1, notYet: notYet(s) })).reverse(),
  };
}

/** The course the panel shows: the one in the address, else the first of the list. */
export function pickedCourse(courses: readonly CourseRecord[], followed: readonly CourseRecord[], detail: string | null): CourseRecord | null {
  return courses.find((c) => String(c.id) === detail) ?? followed[0] ?? null;
}
