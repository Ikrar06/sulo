// One notification cycle: load stored data, plan, record keys, show.
// Dependencies (store, time, notifier) are injected so this runs in Vitest;
// the background supplies chrome.notifications and sets the rolling alarm
// to the returned nextAt.
//
// Keys are recorded BEFORE a notification is shown. Losing one reminder
// stage (if showing fails or the worker dies in between) is acceptable,
// because a later stage still comes; a double notification is not. A failed
// show is counted in local stats so it is visible during testing.

import { activeCourseIds } from '../courses/active-score';
import { courseAlias } from '../courses/display-name';
import { messagesFor, resolveLocale } from '../i18n';
import { readSession } from '../moodle/session';
import { readPrefs } from '../prefs';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import { readPending } from '../account/pending';
import { applyPersonalDue } from '../tasks/personal-due';
import { readCalendar } from '../calendar/remote';
import type { KeyValueStore, Task, UnixSeconds } from '../types';
import { changeKey, nudgeKey, planReminders, type Notice } from './plan';
import { readModuleState } from '../neosia/module';
import { readSnapshots } from '../neosia/store';
import { classMeetings, krsWindows } from '../neosia/view';
import { linkedMeetings } from '../neosia/linked';
import { readCourseMap } from '../neosia/course-map';
import { holidayRanges } from '../neosia/schedule';
import { neosiaNudges } from '../neosia/nudges';
import { noticeView, type NotificationView } from './text';
import { recordShown, shownEntry, type ShownEntry } from './shown-log';
import { isOwnTask, withOwnTasks } from '../tasks/own';

/** Recorded keys are kept this long, then pruned, unless what they belong to is still there. */
const KEEP_SENT = 30 * 86_400;
/** Among the sent keys: when the last cycle ran (plan.ts, PlanInput.lastCycleAt). */
export const CYCLE_KEY = 'meta:cycle';
/** The cycle time is written again only after this long when nothing else changed (fewer writes). */
const CYCLE_WRITE_EVERY = 60;
/** Among the sent keys, on the phone: until when the last plan's scheduled notifications reach (apps/mobile/src/reminders.ts). */
export const COVERED_KEY = 'meta:covered';

export interface Notifier {
  /** Shows a notification; throws when it could not be created. */
  show(id: string, view: NotificationView): Promise<void>;
}

export interface CycleDeps {
  store: KeyValueStore;
  now: UnixSeconds;
  timeZone: string;
  uiLanguage: string;
  notifier: Notifier;
  /** The phone passes "full" (reminders/morning.ts); the extension keeps its own summary. */
  /** The phone, on the first cycle of a plan: what the system already holds as scheduled notifications (plan.ts). */
  deliveredUntil?: UnixSeconds | null;
  morningStyle?: 'classic' | 'full';
  /** The phone only: the full summary also lists today's classes from NEOSIA's schedule (names and times). */
  morningClasses?: boolean;
  /** The phone only: "Masuk lagi" in the morning summary instead of a notice of its own (plan.ts). */
  sessionInMorning?: boolean;
  relogin?: readonly string[];
}

/** Notification ids carry what a click needs: "task|eventId|key", "summary|…", "morning|…", "session|…". */
export function notificationId(notice: Notice): string {
  if (notice.kind === 'task') return `task|${notice.task.eventId}|${notice.key}`;
  // A morning summary that offers "Masuk lagi": a tap opens the sign-in, like the session notice.
  if (notice.kind === 'morning' && notice.relogin && notice.relogin.length > 0) return `session|${notice.key}`;
  // A single update carries its log entry id, so a click can open its page.
  if (notice.kind === 'changes' && notice.entries.length === 1) return `changes|${notice.entries[0]!.id}`;
  // Several updates for one course: a click opens "Kabar terbaru" filtered to that course.
  if (notice.kind === 'changes' && notice.courseId !== null) return `changes|course:${notice.courseId}|${notice.key}`;
  return `${notice.kind}|${notice.key}`;
}

export function parseNotificationId(id: string): { kind: string; eventId: number | null; entryId: string | null; courseId: number | null } {
  const [kind = '', second] = id.split('|');
  const courseId = kind === 'changes' && second?.startsWith('course:') ? Number(second.slice(7)) : null;
  return { kind, eventId: kind === 'task' && second ? Number(second) : null, entryId: kind === 'changes' && second && courseId === null ? second : null, courseId };
}

/**
 * Drops old keys and keys of tasks that no longer exist. A key in `live` stays whatever its age: what it
 * belongs to is still there (news still in the log, the session that is still ended, a period still
 * running), so dropping it would announce the same thing again.
 */
export function pruneSent(sent: Record<string, UnixSeconds>, now: UnixSeconds, taskIds: ReadonlySet<number>, live: (key: string) => boolean = () => false): Record<string, UnixSeconds> {
  return Object.fromEntries(
    Object.entries(sent).filter(([key, at]) => {
      if (live(key)) return true;
      if (now - at > KEEP_SENT) return false;
      const task = /^t:(\d+):/.exec(key);
      return !task || taskIds.has(Number(task[1]));
    }),
  );
}

export async function runNotifyCycle(deps: CycleDeps): Promise<{ nextAt: UnixSeconds | null; shown: number; shownKinds?: Notice['kind'][] }> {
  const { store, now, timeZone } = deps;
  const userId = await currentUser(store);
  if (userId === null) return { nextAt: null, shown: 0 };
  // Another account is signed in: the stored account's reminders stay silent
  // until the user decides (lib/account/pending.ts).
  if (await readPending(store)) return { nextAt: null, shown: 0 };
  const [prefs, session, sikolaTasks, ownTasks, taskState, courses, notified, changes, calendar, neosia] = await Promise.all([
    readPrefs(store),
    readSession(store),
    readUser(store, userId, 'tasks'),
    readUser(store, userId, 'ownTasks'),
    readUser(store, userId, 'taskState'),
    readUser(store, userId, 'courses'),
    readUser(store, userId, 'notified'),
    readUser(store, userId, 'changes'),
    readCalendar(store),
    readModuleState(store),
  ]);
  // The tasks the student added get the same reminders (tasks/own.ts).
  const tasks = withOwnTasks(sikolaTasks, ownTasks);
  // NEOSIA's KRS windows (module on, KRS reminders on): closing reminders H-3 and H-1 for each.
  const snapshots = neosia.enabled ? await readSnapshots(store) : {};
  const windows = neosia.enabled && prefs.calendar.krs ? krsWindows(snapshots) : [];
  // The phone's full summary: today's classes from NEOSIA's schedule, by the names Sulo shows (names and times only).
  const meetings = neosia.enabled && deps.morningStyle === 'full' && deps.morningClasses === true ? linkedMeetings(classMeetings(snapshots), courses, await readCourseMap(store)) : [];
  const classes = meetings.length > 0 ? { meetings: meetings.map((m) => ({ name: m.displayName, weekday: m.weekday, start: m.start, end: m.end })), holidays: holidayRanges(calendar) } : undefined;

  // An account with sent keys but no cycle time is from before 1.2.0: no rule for this one cycle.
  const lastCycleAt = CYCLE_KEY in notified ? notified[CYCLE_KEY]! : Object.keys(notified).length === 0 ? null : undefined;
  const nudges = neosia.enabled ? neosiaNudges(calendar.kegiatan, prefs.calendar) : [];
  const plan = planReminders({
    now,
    lastCycleAt,
    deliveredUntil: deps.deliveredUntil ?? null,
    timeZone,
    // A personal due date (dashboard) gets the same reminders.
    tasks: applyPersonalDue(tasks, taskState).tasks,
    taskState,
    activeCourseIds: activeCourseIds(courses),
    settings: prefs.reminders,
    sent: notified,
    session: { state: session.state, expiredAt: session.expiredAt ?? null, dataAt: (await readUser(store, userId, 'sync'))?.lastSyncAt ?? null },
    changes,
    updates: prefs.updates,
    calendar: { events: calendar.kegiatan, holidays: calendar.libur_nasional, settings: prefs.calendar, source: calendar.sumber.sk.replace(/^Keputusan Rektor/, 'SK Rektor') },
    krsWindows: windows,
    morningStyle: deps.morningStyle,
    sessionInMorning: deps.sessionInMorning,
    relogin: deps.relogin,
    classes,
    nudges,
  });

  // The account captured at the start must still be active before every
  // write and every notification; after a switch the cycle stops silently.
  const cycleDue = lastCycleAt === undefined || lastCycleAt === null || now - lastCycleAt >= CYCLE_WRITE_EVERY;
  if (plan.markSent.length > 0 || plan.send.length > 0 || cycleDue) {
    const recorded = { ...notified, ...Object.fromEntries(plan.markSent.map((k) => [k, now])), [CYCLE_KEY]: now };
    const logIds = new Set(changes.map((e) => changeKey(e)));
    const sessionKey = session.state === 'EXPIRED' && session.expiredAt != null ? `s:${session.expiredAt}` : null;
    const nudgeKeys = new Set(nudges.map(nudgeKey));
    const live = (key: string) => logIds.has(key) || nudgeKeys.has(key) || (sessionKey !== null && (key === sessionKey || key === `${sessionKey}:24h`));
    if (!(await writeUserIfCurrent(store, userId, 'notified', pruneSent(recorded, now, new Set(tasks.map((t) => t.eventId)), live)))) {
      return { nextAt: null, shown: 0 };
    }
  }

  const m = messagesFor(resolveLocale(prefs.locale, deps.uiLanguage));
  const byId = new Map(courses.map((c) => [c.id, c]));
  const courseName = (t: Task) => {
    const c = byId.get(t.courseId);
    return c ? courseAlias(c) : isOwnTask(t) ? m.popup.row.ownTask : '';
  };

  const courseNameById = (id: number | null) => {
    const c = id === null ? undefined : byId.get(id);
    return c ? courseAlias(c) : null;
  };

  let shown = 0;
  const shownKinds: Notice['kind'][] = [];
  const shownLog: ShownEntry[] = [];
  for (const notice of plan.send) {
    if ((await currentUser(store)) !== userId) {
      await recordShown(store, shownLog).catch(() => undefined);
      return { nextAt: null, shown, shownKinds };
    }
    try {
      await deps.notifier.show(notificationId(notice), noticeView(notice, { now, timeZone, m, courseName, courseNameById }));
      shown += 1;
      shownKinds.push(notice.kind);
      shownLog.push(shownEntry(notice, now));
    } catch {
      const stats = await readUser(store, userId, 'stats');
      await writeUserIfCurrent(store, userId, 'stats', { ...stats, notifyFailures: stats.notifyFailures + 1, lastNotifyFailureAt: now });
    }
  }
  // For the bug report: kinds and times only (shown-log.ts).
  await recordShown(store, shownLog).catch(() => undefined);
  return { nextAt: plan.nextAt, shown, shownKinds };
}
