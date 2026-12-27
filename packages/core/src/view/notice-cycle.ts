// One round of the extension's notifications, 2.0.0: reads what is stored, asks the planner, records the
// keys, shows. The plan, its keys and its ids are those of 1.2.0 (reminders/plan.ts, reminders/run.ts, which
// the phone still runs), so an update neither repeats nor loses one; only the words and buttons are new.
// No request.

import { readPending } from '../account/pending';
import { readCalendar } from '../calendar/remote';
import { activeCourseIds } from '../courses/active-score';
import { courseAlias } from '../courses/display-name';
import { buildTaskItems } from '../dashboard/tasks';
import { messagesFor, resolveLocale } from '../i18n';
import { notifyWords } from '../i18n/ext2-notify';
import { newsWords } from '../i18n/ext2-news';
import { readSession } from '../moodle/session';
import { readModuleState } from '../neosia/module';
import { neosiaNudges } from '../neosia/nudges';
import { readSnapshots } from '../neosia/store';
import { krsWindows } from '../neosia/view';
import { readPrefs } from '../prefs';
import { categoryOf } from '../radar/settings';
import { pendingForMorning } from '../reminders/morning';
import { CHANGE_NOTIFY_MAX_AGE, changeKey, nudgeKey, planReminders, type Notice } from '../reminders/plan';
import { CYCLE_KEY, notificationId, pruneSent } from '../reminders/run';
import { recordShown, shownEntry, type ShownEntry } from '../reminders/shown-log';
import { currentUser, readUser, writeUserIfCurrent } from '../storage';
import { isOwnTask, withOwnTasks } from '../tasks/own';
import { applyPersonalDue } from '../tasks/personal-due';
import type { ChangeLogEntry, CourseId, KeyValueStore, Task, UnixSeconds } from '../types';
import { isCommentOnly, newsRow, taskOf, type NewsTarget } from './news-page';
import { withButtons } from './notice-click';
import { dueView, noticeText, type NoticeFacts, type NoticeView } from './notice-text';

/** The cycle time is written again only after this long when nothing else changed (fewer writes). */
const CYCLE_WRITE_EVERY = 60;

export interface NoticeDeps {
  store: KeyValueStore;
  now: UnixSeconds;
  timeZone: string;
  uiLanguage: string;
  /** Throws when it could not be created. */
  show: (id: string, view: NoticeView) => Promise<void>;
}

async function readFacts({ store, now, timeZone, uiLanguage }: Omit<NoticeDeps, 'show'>, userId: number) {
  const [prefs, sikolaTasks, ownTasks, taskState, courses, changes, taskGrades] = await Promise.all([
    readPrefs(store),
    readUser(store, userId, 'tasks'),
    readUser(store, userId, 'ownTasks'),
    readUser(store, userId, 'taskState'),
    readUser(store, userId, 'courses'),
    readUser(store, userId, 'changes'),
    readUser(store, userId, 'taskGrades'),
  ]);
  const locale = resolveLocale(prefs.locale, uiLanguage);
  const m = messagesFor(locale);
  const tasks = withOwnTasks(sikolaTasks, ownTasks);
  const items = buildTaskItems({ tasks, taskState, courses, changes, taskGrades });
  const names = new Map(courses.map((c) => [c.id, courseAlias(c)]));
  const active = activeCourseIds(courses);
  const facts: NoticeFacts = {
    now,
    timeZone,
    m,
    w: notifyWords(locale),
    courseOfTask: (t) => names.get(t.courseId) ?? (isOwnTask(t) ? m.popup.row.ownTask : ''),
    courseName: (id: CourseId | null) => (id === null ? null : (names.get(id) ?? null)),
    taskOf: (change) => {
      const item = taskOf(change, items);
      return item && { name: item.task.name, gradeRead: item.gradeRead !== null, commentOnly: isCommentOnly(change, item) };
    },
    due: [],
    entries: [],
    pending: [],
  };
  const newsTarget = (entry: ChangeLogEntry): NewsTarget =>
    newsRow(entry, { tasks: items, followed: active, courseNames: Object.fromEntries(names), now, timeZone, m, w: newsWords(locale) }).to;
  // A personal due date gets the same reminders.
  const dated: Task[] = applyPersonalDue(tasks, taskState).tasks;
  return { prefs, facts, tasks: dated, taskState, courses, changes, active, newsTarget };
}

export async function runNotices(deps: NoticeDeps): Promise<{ nextAt: UnixSeconds | null; shown: number; shownKinds: Notice['kind'][] }> {
  const { store, now, timeZone } = deps;
  const nothing = { nextAt: null, shown: 0, shownKinds: [] };
  const userId = await currentUser(store);
  // Another account is signed in: the stored one's reminders stay silent until the student decides.
  if (userId === null || (await readPending(store))) return nothing;
  const [{ prefs, facts, tasks, taskState, changes, active }, session, notified, sync, calendar, neosia] = await Promise.all([
    readFacts(deps, userId),
    readSession(store),
    readUser(store, userId, 'notified'),
    readUser(store, userId, 'sync'),
    readCalendar(store),
    readModuleState(store),
  ]);
  const nudges = neosia.enabled ? neosiaNudges(calendar.kegiatan, prefs.calendar) : [];
  // An account with keys but no cycle time is from before 1.2.0.
  const lastCycleAt = CYCLE_KEY in notified ? notified[CYCLE_KEY]! : Object.keys(notified).length === 0 ? null : undefined;
  const plan = planReminders({
    now,
    lastCycleAt,
    timeZone,
    tasks,
    taskState,
    activeCourseIds: active,
    settings: prefs.reminders,
    sent: notified,
    session: { state: session.state, expiredAt: session.expiredAt ?? null, dataAt: sync?.lastSyncAt ?? null },
    changes,
    updates: prefs.updates,
    calendar: { events: calendar.kegiatan, settings: prefs.calendar, source: calendar.sumber.sk.replace(/^Keputusan Rektor/, 'SK Rektor') },
    krsWindows: neosia.enabled && prefs.calendar.krs ? krsWindows(await readSnapshots(store)) : [],
    morningStyle: 'full',
    nudges,
  });

  // Recorded before anything shows: one that is lost is made up for by the next, one that comes twice is not.
  if (plan.markSent.length > 0 || plan.send.length > 0 || lastCycleAt == null || now - lastCycleAt >= CYCLE_WRITE_EVERY) {
    const recorded = { ...notified, ...Object.fromEntries(plan.markSent.map((k) => [k, now])), [CYCLE_KEY]: now };
    const ended = session.state === 'EXPIRED' && session.expiredAt != null ? `s:${session.expiredAt}` : null;
    const kept = new Set([...changes.map(changeKey), ...nudges.map(nudgeKey), ...(ended ? [ended, `${ended}:24h`] : [])]);
    if (!(await writeUserIfCurrent(store, userId, 'notified', pruneSent(recorded, now, new Set(tasks.map((t) => t.eventId)), (key) => kept.has(key))))) return nothing;
  }

  const marked = new Set(plan.markSent);
  const spoken: NoticeFacts = {
    ...facts,
    // What the summaries stand for; the plan itself only counts.
    due: tasks.filter((t) => t.dueAt !== null && t.dueAt > now && plan.markSent.some((k) => k.startsWith(`t:${t.eventId}:`))),
    entries: changes.filter((e) => {
      const kind = categoryOf(e.change);
      return e.notify && marked.has(changeKey(e)) && kind !== null && prefs.updates[kind] && now - e.at <= CHANGE_NOTIFY_MAX_AGE;
    }),
    pending: pendingForMorning(tasks, taskState, active),
  };
  const shownKinds: Notice['kind'][] = [];
  const log: ShownEntry[] = [];
  let nextAt = plan.nextAt;
  for (const notice of plan.send) {
    if ((await currentUser(store)) !== userId) {
      nextAt = null;
      break;
    }
    const view = noticeText(notice, spoken);
    try {
      await deps.show(withButtons(notificationId(notice), view.buttons), view);
      shownKinds.push(notice.kind);
      log.push(shownEntry(notice, now));
    } catch {
      const stats = await readUser(store, userId, 'stats');
      await writeUserIfCurrent(store, userId, 'stats', { ...stats, notifyFailures: stats.notifyFailures + 1, lastNotifyFailureAt: now });
    }
  }
  await recordShown(store, log).catch(() => undefined);
  return { nextAt, shown: shownKinds.length, shownKinds };
}

/** What a click needs to know, read when it comes. */
export async function noticeContext(deps: Omit<NoticeDeps, 'show'>) {
  const userId = await currentUser(deps.store);
  if (userId === null) return { hasTask: () => false, entry: () => null, newsTarget: () => null, dueAgain: () => null };
  const { tasks, changes, facts, newsTarget } = await readFacts(deps, userId);
  const find = (eventId: number) => tasks.find((t) => t.eventId === eventId) ?? null;
  return {
    hasTask: (eventId: number) => find(eventId) !== null,
    entry: (id: string) => changes.find((e) => e.id === id) ?? null,
    newsTarget,
    /** The reminder as it stands now; null once the deadline has passed. */
    dueAgain: (eventId: number) => {
      const task = find(eventId);
      return task?.dueAt != null && task.dueAt > deps.now ? { task, view: dueView(task, facts) } : null;
    },
  };
}
