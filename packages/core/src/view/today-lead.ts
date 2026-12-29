// The top of the extension's "Hari ini" (2.0.0): the one thing that matters now, and the glass
// card beside it. Pure; the page only draws the answer. The phone decides the same way
// (docs/rilis/halaman/hari-ini.md), with less room for what comes next.

import { addDays, daysBetween } from '../calendar/dates';
import type { Kegiatan } from '../calendar/schema';
import { holidayOn } from '../neosia/schedule';
import { classesToday, classNow, nextClass } from '../neosia/today';
import type { ClassMeeting, KrsStatus, KrsWindow } from '../neosia/view';
import type { AttendanceStatus, PresensiData } from '../presensi/types';
import type { Greeting } from '../remote/theme';
import { localParts } from '../reminders/zoned';
import type { CourseId, Task, UnixSeconds } from '../types';

/** From this many minutes before its start, a class is named instead of its hour. */
export const SOON_MIN = 60;
/** A deadline this close comes before attendance that is already recorded. */
const PRESSING_S = 3 * 3600;
/** A "libur" at least this long is a semester break; a day off is not a reason to say so. */
const BREAK_DAYS = 14;

export interface DateSpan {
  start: string;
  end: string;
  /** Whole days from today to `end`. */
  daysLeft: number;
  /** 0 to 1. */
  progress: number;
}

export type TodayLead<M extends ClassMeeting = ClassMeeting> =
  /** Running, or about to (`started` false, up to 10 minutes before). */
  | { kind: 'class'; meeting: M; started: boolean; /** To the end, or to the start while not started. */ minutesLeft: number; progress: number }
  | { kind: 'soon'; meeting: M; minutesLeft: number }
  | { kind: 'later'; meeting: M }
  | { kind: 'krs'; span: DateSpan }
  /** A day off on which there would have been classes to go to. */
  | { kind: 'holiday'; name: string; next: { meeting: M; day: string } | null }
  | { kind: 'due'; task: Task }
  | { kind: 'break'; span: DateSpan }
  | { kind: 'rest'; next: { meeting: M; day: string } | null }
  | { kind: 'next'; meeting: M; day: string }
  | { kind: 'nearest'; task: Task }
  | { kind: 'free' }
  /** Told by the config, in place of a day without classes. */
  | { kind: 'greeting'; day: 'holiday' | 'break' | 'free'; title: string; line: string; next: { meeting: M; day: string } | null };

export interface LeadInput<M extends ClassMeeting> {
  now: UnixSeconds;
  timeZone: string;
  /** Empty while NEOSIA is off: no word about classes then. */
  meetings: readonly M[];
  holidays: readonly { mulai: string; selesai: string; nama: string }[];
  events: readonly Pick<Kegiatan, 'kategori' | 'mulai' | 'selesai' | 'perkiraan'>[];
  /** Null while NEOSIA is off. */
  krs: { window: KrsWindow | null; status: KrsStatus | null } | null;
  /** Tasks still to do. */
  tasks: readonly Task[];
  /** A greeting stands in for the holiday (`greet`), so it is told without a timetable too. */
  greeted?: boolean;
}

const minutes = (hhmm: string) => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));
const share = (part: number, whole: number) => (whole <= 0 ? 0 : Math.min(1, Math.max(0, part / whole)));

function spanOf(start: string, end: string, today: string): DateSpan {
  return { start, end, daysLeft: daysBetween(today, end), progress: share(daysBetween(start, today), daysBetween(start, end)) };
}

/** The semester break running today, if its end is known. */
export function semesterBreak(events: LeadInput<ClassMeeting>['events'], today: string): DateSpan | null {
  const found = events.find((e) => e.kategori === 'libur' && !e.perkiraan && e.selesai !== null && e.mulai <= today && today <= e.selesai && daysBetween(e.mulai, e.selesai) >= BREAK_DAYS);
  return found ? spanOf(found.mulai, found.selesai!, today) : null;
}

/** KRS is open and there is still something to do about it. */
export function krsOpen(krs: LeadInput<ClassMeeting>['krs'], today: string): DateSpan | null {
  if (!krs?.window || krs.status === 'approved' || krs.status === 'locked') return null;
  const { start, end } = krs.window;
  return start <= today && today <= end ? spanOf(start, end, today) : null;
}

/** Tasks with a deadline still ahead, nearest first. */
function ahead(tasks: readonly Task[], now: UnixSeconds): Task[] {
  return tasks.filter((t) => t.dueAt !== null && t.dueAt >= now).sort((a, b) => a.dueAt! - b.dueAt! || a.name.localeCompare(b.name));
}

export function todayLead<M extends ClassMeeting>({ now, timeZone, meetings, holidays, events, krs, tasks, greeted = false }: LeadInput<M>): TodayLead<M> {
  const { dateKey: today, minuteOfDay } = localParts(now, timeZone);

  const current = classNow(meetings, today, minuteOfDay, holidays);
  if (current) {
    const start = minutes(current.start);
    const started = minuteOfDay >= start;
    return { kind: 'class', meeting: current, started, minutesLeft: (started ? minutes(current.end) : start) - minuteOfDay, progress: share(minuteOfDay - start, minutes(current.end) - start) };
  }
  const later = classesToday(meetings, today, minuteOfDay, holidays)[0];
  if (later) {
    const left = minutes(later.start) - minuteOfDay;
    return left <= SOON_MIN ? { kind: 'soon', meeting: later, minutesLeft: left } : { kind: 'later', meeting: later };
  }

  const open = krsOpen(krs, today);
  if (open) return { kind: 'krs', span: open };

  const next = nextClass(meetings, today, minuteOfDay, holidays);
  const pause = semesterBreak(events, today);
  const holiday = holidayOn(holidays, today);
  // Without a timetable there is no word about classes, so no holiday from them either.
  if (holiday !== null && !pause && (meetings.length > 0 || greeted)) return { kind: 'holiday', name: holiday, next };

  const nearest = ahead(tasks, now)[0];
  if (nearest && localParts(nearest.dueAt!, timeZone).dateKey === today) return { kind: 'due', task: nearest };

  if (pause) return { kind: 'break', span: pause };

  const hadClass = holidayOn(holidays, today) === null && classesToday(meetings, today, -1, []).length > 0;
  if (hadClass) return { kind: 'rest', next };
  if (next) return { kind: 'next', ...next };
  return nearest ? { kind: 'nearest', task: nearest } : { kind: 'free' };
}

/** Only where nothing of the student's own is said: a class, a deadline, the KRS and a finished day stay. */
export function greet<M extends ClassMeeting>(lead: TodayLead<M>, greeting: Greeting | null, locale: 'id' | 'en'): TodayLead<M> {
  if (greeting === null) return lead;
  const said = { kind: 'greeting', title: greeting.title[locale], line: greeting.line[locale] } as const;
  switch (lead.kind) {
    case 'holiday':
      return { ...said, day: 'holiday', next: lead.next };
    case 'break':
      return { ...said, day: 'break', next: null };
    case 'next':
      return { ...said, day: 'free', next: { meeting: lead.meeting, day: lead.day } };
    case 'free':
      return { ...said, day: 'free', next: null };
    default:
      return lead;
  }
}

// ---------- The glass card ----------

/** What to do next for the KRS, in the order NEOSIA asks for it. */
export type KrsStep = 'pay' | 'survey' | 'fill' | 'wait' | 'check';

export function krsStep(facts: { paid: boolean | null; surveyFilled: boolean | null; status: KrsStatus | null }): KrsStep {
  if (facts.paid === false) return 'pay';
  if (facts.surveyFilled === false) return 'survey';
  if (facts.status === 'empty') return 'fill';
  return facts.status === 'submitted' ? 'wait' : 'check';
}

export type AttendanceNow = 'recorded' | 'missing' | 'unknown';
type Recorded = Exclude<AttendanceStatus, 'unknown'>;

/**
 * Whether SIKOLA already has today's attendance for a class. Only a list read after the class
 * started can say so; anything older is "unknown", never "missing".
 */
export function attendanceNow(details: PresensiData['details'] | undefined, cmid: number, startsAt: UnixSeconds, timeZone: string): { state: AttendanceNow; status: Recorded | null } {
  const unknown = { state: 'unknown', status: null } as const;
  const read = details?.[String(cmid)];
  if (!read || read.fetchedAt < startsAt) return unknown;
  const today = localParts(startsAt, timeZone).dateKey;
  const session = read.sessions.find((s) => s.at !== null && localParts(s.at, timeZone).dateKey === today);
  if (!session) return { state: 'missing', status: null };
  return session.status === 'unknown' ? unknown : { state: 'recorded', status: session.status };
}

export type TodayCard =
  | { kind: 'attendance'; cmid: number; state: AttendanceNow; /** Set while recorded. */ status: Recorded | null }
  | { kind: 'krs'; step: KrsStep }
  | { kind: 'survey' }
  | { kind: 'material'; courseId: CourseId; name: string }
  /** The next class, which the greeting took the line of. */
  | { kind: 'class' }
  | { kind: 'task'; task: Task };

export interface CardInput {
  now: UnixSeconds;
  timeZone: string;
  tasks: readonly Task[];
  presensi: Pick<PresensiData, 'recap' | 'details'> | null | undefined;
  neosia: { paid: boolean | null; surveyFilled: boolean | null; status: KrsStatus | null } | null;
  /** Its name, when a course has a material that was not looked at yet. */
  newMaterial?: (courseId: CourseId) => string | null;
}

/** The task named by the title or the card: the list below leaves it out. */
export function namedTask(lead: TodayLead, card: TodayCard | null): number | null {
  if (lead.kind === 'due' || lead.kind === 'nearest') return lead.task.eventId;
  return card?.kind === 'task' ? card.task.eventId : null;
}

export function todayCard(lead: TodayLead<ClassMeeting & { course: { id: CourseId } | null }>, { now, timeZone, tasks, presensi, neosia, newMaterial }: CardInput): TodayCard | null {
  // Pressing deadlines first, then what the lecturer just put there for this class.
  const atClass = (courseId: CourseId | undefined): TodayCard | null => {
    const pressing = ahead(tasks, now).find((t) => t.dueAt! - now <= PRESSING_S);
    if (pressing) return { kind: 'task', task: pressing };
    const name = courseId === undefined ? null : (newMaterial?.(courseId) ?? null);
    return name === null ? null : { kind: 'material', courseId: courseId!, name };
  };
  if (lead.kind === 'class' && lead.meeting.course) {
    const courseId = lead.meeting.course.id;
    const cmid = presensi?.recap?.rows.find((r) => r.courseId === courseId)?.cmid;
    if (cmid !== undefined) {
      const startsAt = now - (localParts(now, timeZone).minuteOfDay - minutes(lead.meeting.start)) * 60;
      const found = attendanceNow(presensi?.details, cmid, startsAt, timeZone);
      // Once that is settled, a deadline within hours is what to act on.
      const there = found.status === 'present' || found.status === 'late';
      return (there ? atClass(courseId) : null) ?? { kind: 'attendance', cmid, ...found };
    }
  }
  if (lead.kind === 'soon') {
    const card = atClass(lead.meeting.course?.id);
    if (card) return card;
  }
  if (lead.kind === 'krs' && neosia) return { kind: 'krs', step: krsStep(neosia) };
  if ((lead.kind === 'break' || (lead.kind === 'greeting' && lead.day === 'break')) && neosia?.surveyFilled === false) return { kind: 'survey' };
  // What the title already says is not said again beside it.
  const shown = lead.kind === 'due' || lead.kind === 'nearest' ? lead.task.eventId : null;
  const task = ahead(tasks, now).find((t) => t.eventId !== shown);
  const isDueToday = task && localParts(task.dueAt!, timeZone).dateKey === localParts(now, timeZone).dateKey;
  if (lead.kind === 'greeting' && lead.next && !isDueToday) return { kind: 'class' };
  // A far deadline is no news: the days below show it.
  return task && localParts(task.dueAt!, timeZone).dateKey <= addDays(localParts(now, timeZone).dateKey, 7) ? { kind: 'task', task } : null;
}
