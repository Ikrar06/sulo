// The first use in the extension, 2.0.0: what the page shows of the first reading, which courses are
// offered, the questions after them, and what "Semua siap" says. Pure. Which step comes when up to the
// courses is still onboarding/flow.ts.

import { ACTIVE_THRESHOLD } from '../courses/active-score';
import { courseNameWithClass } from '../courses/display-name';
import type { Messages } from '../i18n';
import type { Ext2SetupWords, FailedReason } from '../i18n/ext2-setup';
import { STAGE_ROWS, stageResults, type OnboardingStages } from '../onboarding/stages';
import type { SyncStage } from '../sync/run-sync';
import type { CourseRecord, SyncOutcome, UnixSeconds } from '../types';
import type { PopupView } from './popup-view';
import { dueInSentence } from './today-parts';

// ---------- The questions (native/shared EntryFlow.kt) ----------

export type Question = 'name' | 'look' | 'remind';
const QUESTIONS: readonly Question[] = ['name', 'look', 'remind'];

/** After changing accounts the look and the reminders of this browser stay as they are. */
export const questionsAfterCourses = (switching: boolean): readonly Question[] => (switching ? ['name'] : QUESTIONS);

/** The question after or before one, from the courses to "Semua siap". */
export function besideQuestion(from: Question | 'courses', by: 1 | -1, switching: boolean): Question | 'courses' | 'done' {
  const all = ['courses', ...questionsAfterCourses(switching), 'done'] as const;
  return all[Math.max(0, all.indexOf(from) + by)] ?? 'done';
}

export interface BarStands {
  at: number;
  of: number;
}

/** Signing in and the first reading are one step of the bar, the first. */
export const barStands = (step: 'connect' | 'courses' | Question, switching: boolean): BarStands => {
  const all = ['connect', 'courses', ...questionsAfterCourses(switching)];
  return { at: all.indexOf(step) + 1, of: all.length };
};

/** The question a closed tab goes on with. The courses are stored by then, so onboarding/flow.ts takes the setup as done. */
export const savedQuestion = (saved: string | null): Question | null => QUESTIONS.find((q) => q === saved) ?? null;

// ---------- The first reading ----------

/** `resting`: Sulo's own request limits stopped it, which is no failure. */
export type ReadingEnd = 'running' | 'failed' | 'resting';
export type PartStands = 'done' | 'now' | 'later' | 'waits' | 'failed';

/** From the stages that really ended; the first one that did not is where it stands. */
export function readingParts(stages: OnboardingStages['stages'], end: ReadingEnd): { part: SyncStage; stands: PartStands }[] {
  const results = stageResults(stages);
  let stopped = false;
  return STAGE_ROWS.map((part) => {
    if (results[part] === 'ok') return { part, stands: 'done' };
    if (end === 'resting') return { part, stands: 'waits' };
    if (stopped) return { part, stands: 'later' };
    stopped = true;
    return { part, stands: end === 'failed' || results[part] === 'failed' ? 'failed' : 'now' };
  });
}

/** Null: the service worker did not answer, which another try may well solve. */
export function failedReason(outcome: SyncOutcome | null): FailedReason {
  if (outcome === null) return 'busy';
  if (outcome.status === 'offline') return 'offline';
  if (outcome.status === 'parser_broken') return 'unreadable';
  if (outcome.status === 'sikola_action_needed') return 'action';
  if (outcome.status === 'skipped') return outcome.reason === 'BUSY' ? 'busy' : outcome.reason === 'DISABLED_REMOTELY' ? 'stopped' : 'sikola';
  return 'sikola';
}

/** More than these are searched, not only looked through. */
const SEARCH_FROM = 9;

export interface CourseChoice {
  now: CourseRecord[];
  older: CourseRecord[];
  /** How many there are of earlier semesters, whatever is searched. */
  olderCount: number;
  searchable: boolean;
}

/** By semester and not by what is ticked, so that a tick never moves a course. */
export function courseChoice(courses: readonly CourseRecord[], query: string): CourseChoice {
  const wanted = query.trim().toLowerCase();
  const found = (c: CourseRecord) => c.fullname.toLowerCase().includes(wanted) || courseNameWithClass(c).toLowerCase().includes(wanted);
  const sorted = [...courses].sort((a, b) => courseNameWithClass(a).localeCompare(courseNameWithClass(b), 'id'));
  const running = (c: CourseRecord) => c.inProgress || c.activeScore >= ACTIVE_THRESHOLD;
  const older = sorted.filter((c) => !running(c));
  return { now: sorted.filter((c) => running(c) && found(c)), older: older.filter(found), olderCount: older.length, searchable: courses.length >= SEARCH_FROM };
}

/** "12 tugas belum selesai, terdekat hari ini 17.00". A deadline that has passed is not the nearest one. */
export function readyLine(view: Pick<PopupView, 'pendingCount' | 'groups'>, now: UnixSeconds, timeZone: string, m: Messages, w: Ext2SetupWords['ready']): string {
  if (view.pendingCount === 0) return w.nothing;
  const ahead = view.groups.flatMap((g) => g.rows).flatMap((r) => (r.dueAt !== null && r.dueAt >= now ? [r.dueAt] : []));
  return ahead.length === 0 ? w.open(view.pendingCount) : w.nearest(view.pendingCount, dueInSentence(Math.min(...ahead), now, timeZone, m));
}
