// The popup beside the introduction: the real one, with invented courses and tasks. It stands at the hour
// of the sky behind it, so that both show the same light. Never mixed with the student's own data.

import type { SkyMood } from '../dashboard/sky-mood';
import type { Messages } from '../i18n';
import { DAILY_BUDGET } from '../moodle/limits';
import type { LinkedMeeting } from '../neosia/linked';
import { DEFAULT_REMOTE_CONFIG } from '../remote/remote-config';
import { addDays, localParts, zonedToUnix } from '../reminders/zoned';
import { DEFAULT_SYNC_STATUS, DEFAULTS } from '../storage';
import type { ChangeLogEntry, CourseRecord, Task, UnixSeconds } from '../types';
import { NO_CONTEXT, type PopupContext } from './popup-load';
import { buildPopupView, type PopupView } from './popup-view';

/** Hours of the clock with a class and deadlines ahead of them. */
const HOURS = { morning: 9, noon: 13, afternoon: 16, night: 19 } as const;
const DAY = 86_400;
/** The class began this long ago and goes on for as long again, in minutes. */
const HALF = 50;

const COURSES = ['Mekanika Fluida', 'Etika Profesi', 'Praktikum Lapangan', 'Perencanaan Wilayah', 'Statistika'] as const;
const EXAM = 'Ujian akhir semester';

const clockOf = (minute: number) => `${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;

function course(name: string, i: number, now: UnixSeconds): CourseRecord {
  return {
    id: i + 1,
    fullname: name,
    shortname: name,
    startdate: now - 60 * DAY,
    enddate: now + 60 * DAY,
    parsed: { name, classLetter: null, program: null, code: null, matched: false },
    inProgress: true,
    past: false,
    activeScore: 8,
    activeReasons: ['inprogress'],
    activePin: null,
    alias: null,
    color: null,
  };
}

export interface SamplePopup {
  view: PopupView;
  now: UnixSeconds;
  context: PopupContext;
}

export function samplePopup(at: UnixSeconds, mood: SkyMood, timeZone: string, messages: Messages): SamplePopup {
  const today = localParts(at, timeZone).dateKey;
  const hour = HOURS[mood.replace('-dark', '') as keyof typeof HOURS];
  const minute = hour * 60 + 8;
  const now = zonedToUnix(today, minute, timeZone);
  const day = (days: number, atMinute: number) => zonedToUnix(addDays(today, days), atMinute, timeZone);
  const due: [name: string, course: number, dueAt: UnixSeconds][] = [
    ['Refleksi mingguan', 1, day(-2, 23 * 60 + 59)],
    ['Logbook pekan 3', 2, day(0, (hour + 3) * 60)],
    ['Laporan praktikum aliran dalam pipa', 0, day(0, Math.min((hour + 7) * 60 + 40, 23 * 60 + 59))],
    ['Peta tata guna lahan', 3, day(2, 17 * 60)],
    ['Tugas regresi linear', 4, day(3, 23 * 60 + 59)],
    ['Studi kasus kode etik', 1, day(4, 12 * 60)],
    ['Laporan survei', 2, day(5, 23 * 60 + 59)],
  ];
  const tasks: Task[] = due.map(([name, of, dueAt], i) => ({ eventId: -(i + 1), cmId: null, courseId: of + 1, name, module: 'assign', dueAt, url: '', overdue: dueAt < now, firstSeenAt: now - 7 * DAY, lastSeenAt: now, missingSince: null }));
  const changes: ChangeLogEntry[] = tasks.slice(3, 6).map((t) => ({ id: `sample${t.eventId}`, at: now - 3 * DAY, change: { kind: 'task_added', courseId: t.courseId, eventId: t.eventId, cmId: null, name: t.name, dueAt: t.dueAt, url: '' }, notify: false, seen: false, opens: 9 }));
  const courses = COURSES.map((name, i) => course(name, i, now));
  const meeting: LinkedMeeting = {
    key: 'sample',
    code: null,
    name: COURSES[0],
    shortName: null,
    className: null,
    sks: null,
    weekday: new Date(`${today}T00:00:00Z`).getUTCDay(),
    start: clockOf(minute - HALF),
    end: clockOf(minute + HALF),
    room: '105',
    lecturers: [],
    course: courses[0]!,
    how: null,
    displayName: COURSES[0],
    classLabel: null,
    optedOut: false,
    color: null,
  };
  return {
    now,
    context: { ...NO_CONTEXT, meetings: [meeting], attendance: [{ courseId: 1, cmid: 1 }] },
    view: buildPopupView({
      user: { ...DEFAULTS, courses, tasks, changes, sync: { lastSyncAt: now - 5 * 60, lastCourseListAt: now - 3600 }, onboarding: { completedAt: now - 7 * DAY, confirmedInProgress: courses.map((c) => c.id), reviewSuggested: [] } },
      session: 'OK',
      syncStatus: DEFAULT_SYNC_STATUS,
      remoteConfig: DEFAULT_REMOTE_CONFIG,
      budget: { date: '', used: 0 },
      budgetLimit: DAILY_BUDGET,
      now,
      timeZone,
      messages,
      calendarHighlight: { id: 'sample', judul: EXAM, mulai: addDays(today, 14), selesai: addDays(today, 21) },
    }),
  };
}
