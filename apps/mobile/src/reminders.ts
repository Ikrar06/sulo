// Reminders on Android come from the data already on the phone (with
// background watching on, the worker's answers are read into it first). After every sync (and at start), the core
// reminder cycle is played forward over the next days on a copy of the
// data, and what it would show is scheduled as local notifications. The
// planner's rules hold as in the extension (stages, quiet hours, calendar),
// with the session notice estimated locally while watching is off.

import { COVERED_KEY, CYCLE_KEY, runNotifyCycle } from '@sulo/core/reminders/run';
import type { NotificationView } from '@sulo/core/reminders/text';
import { readPending } from '@sulo/core/account/pending';
import type { Platform } from '@sulo/core/platform';
import type { KeyValueStore, UnixSeconds } from '@sulo/core/types';
import { LocalNotifications } from '@capacitor/local-notifications';
import { notificationsAllowed, numericId, scheduleOnChannels } from './platform/notifications';
import { applyNotifyChannels } from './notify-sound';
import { currentUser, readUser, writeUserIfCurrent } from '@sulo/core/storage';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { keepAliveFrom } from '@sulo/core/remote/keep-alive';
import { WATCH_KEY } from './watch';
import { snapshotKey } from '@sulo/core/neosia/store';
import { COURSE_MAP_KEY } from '@sulo/core/neosia/course-map';
import { createNeosiaStore } from './platform/neosia-store';
import { SuloNeosia } from './neosia-native';
import { readSession } from '@sulo/core/moodle/session';
import { readPrefs } from '@sulo/core/prefs';
import { endedSources } from './relogin';
import { Capacitor } from '@capacitor/core';
import { resolveLocale } from '@sulo/core/i18n';
import { mobileWords } from '@sulo/core/i18n/mobile';
import { REFRESH_NOTICE_PREFIX, refreshNoticeAt } from './ios-refresh';
import { SuloSession } from './session';

/**
 * The only NEOSIA records the reminders read (the class schedule for
 * "Kuliah hari ini", the KRS dates, the hand-made course links): taken from
 * the encrypted store into the plan's in-memory copy. Never a grade.
 */
export const REMINDER_NEOSIA_KEYS: readonly string[] = [snapshotKey('belanja_krs'), snapshotKey('checkJadwalBelanjaKRS'), COURSE_MAP_KEY];

/** Those records, from a store that holds NEOSIA's data (missing or unreadable ones are left out). */
export async function remindersNeosia(store: KeyValueStore): Promise<Record<string, unknown>> {
  const out: Record<string, unknown> = {};
  for (const key of REMINDER_NEOSIA_KEYS) {
    const value = await store.get(key).catch(() => undefined);
    if (value !== undefined) out[key] = value;
  }
  return out;
}

export const HORIZON_DAYS = 7;
/** Android keeps a few hundred alarms per app; Sulo stays far below. */
export const MAX_SCHEDULED = 48;
export const SCHEDULED_KEY = 'mobile:scheduledReminders';

export interface PlannedReminder {
  at: UnixSeconds;
  id: string;
  view: NotificationView;
}

/** An in-memory copy of the store, so playing the plan forward changes nothing real. */
export async function copyStore(store: KeyValueStore): Promise<KeyValueStore> {
  const data = new Map<string, unknown>();
  for (const key of await store.keys('')) data.set(key, structuredClone(await store.get(key)));
  return {
    get: async <T,>(k: string) => data.get(k) as T | undefined,
    set: async (k, v) => void data.set(k, structuredClone(v)),
    remove: async (keys) => void (Array.isArray(keys) ? keys : [keys]).forEach((k) => data.delete(k)),
    keys: async (prefix) => [...data.keys()].filter((k) => k.startsWith(prefix)),
  };
}

/**
 * A SIKOLA session ends about this long after the last activity (the phone's
 * own estimate, no request). Measured 20 Nov 2026: timeremaining was about
 * 28,800 seconds right after signing in, so up to 8 hours idle; the old
 * "about two hours" was wrong (docs/RISIKO.md).
 */
export const SESSION_ESTIMATE_SEC = 8 * 3600;

/**
 * The session as the reminders see it. Watching on: always fine here, since
 * the worker itself sends one "Masuk lagi" when a check finds the session
 * ended. Watching off: no background request, so the end is estimated from
 * the last sync (activity + 8 hours); core's rules then send it only once
 * the data is over 24 hours old, at most once per 24 hours, never in quiet
 * hours. No sync yet: nothing to say.
 */
export async function sessionForReminders(store: KeyValueStore, now: UnixSeconds): Promise<{ state: 'OK' | 'EXPIRED'; userId: number | null; checkedAt: UnixSeconds; expiredAt?: UnixSeconds }> {
  const userId = await currentUser(store);
  const watch = (await store.get<{ enabled?: boolean }>(WATCH_KEY)) ?? {};
  const config = await readRemoteConfig(store);
  const watching = watch.enabled === true && config.enabled && keepAliveFrom(config).enabled;
  const last = userId === null ? null : (await readUser(store, userId, 'sync')).lastSyncAt;
  if (last === null) return { state: 'OK', userId, checkedAt: now };
  // Known to have ended (a sync asked twice): offered in the morning summary (mobile rule 7, 26 Nov 2026). While
  // watching with the summary off, the worker's own single notice already said it: nothing more here.
  const known = await readSession(store).catch(() => null);
  const reminders = (await readPrefs(store)).reminders;
  const morningOn = reminders.enabled && reminders.morning.enabled;
  if (known?.state === 'EXPIRED' && (morningOn || !watching)) return { state: 'EXPIRED', userId, checkedAt: now, expiredAt: known.expiredAt ?? now };
  if (watching) return { state: 'OK', userId, checkedAt: now };
  return { state: 'EXPIRED', userId, checkedAt: now, expiredAt: last + SESSION_ESTIMATE_SEC };
}

export async function planReminders(store: KeyValueStore, now: UnixSeconds, timeZone: string, uiLanguage: string, neosia: Record<string, unknown> = {}, relogin: readonly string[] = []): Promise<PlannedReminder[]> {
  const sim = await copyStore(store);
  for (const [key, value] of Object.entries(neosia)) await sim.set(key, structuredClone(value));
  await sim.set('global:session', await sessionForReminders(store, now));
  const out: PlannedReminder[] = [];
  const end = now + HORIZON_DAYS * 86_400;
  // What the last plan handed to the system reaches this far: a reminder whose time has come inside it
  // was already shown, and is not planned "due now" a second time (core reminders/plan.ts).
  const userId = await currentUser(store);
  const covered = userId === null ? null : ((await readUser(store, userId, 'notified'))[COVERED_KEY] ?? null);
  let at: UnixSeconds | null = now;
  for (let guard = 0; at !== null && at <= end && out.length < MAX_SCHEDULED && guard < 500; guard++) {
    const when: UnixSeconds = at;
    // The phone's morning summary is the full one: overdue, today, tomorrow, today's events (reminders/morning.ts).
    const result = await runNotifyCycle({ store: sim, now: when, timeZone, uiLanguage, morningStyle: 'full', morningClasses: true, sessionInMorning: true, relogin, deliveredUntil: guard === 0 ? covered : null, notifier: { show: async (id, view) => void out.push({ at: when, id, view }) } });
    at = result.nextAt !== null && result.nextAt > when ? result.nextAt : null;
  }
  return out.slice(0, MAX_SCHEDULED);
}

/**
 * Replaces the previously scheduled reminders with a fresh plan. Without the
 * notification permission nothing is scheduled and nothing is asked: the
 * question is put once, by the onboarding's reminders step, and a later
 * "yes" in the phone's settings is picked up the next time this runs (app
 * start, after a sync, on coming back to the app).
 */
export async function scheduleReminders(platform: Platform): Promise<number> {
  const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  // Another account is waiting for the user's answer: the previous account's reminders are cancelled, none planned (as the extension does).
  const pending = (await readPending(platform.store)) !== null;
  const neosia = pending ? {} : await remindersNeosia(createNeosiaStore(platform.store, SuloNeosia));
  const planned = pending ? [] : await planReminders(platform.store, platform.clock.now(), timeZone, navigator.language, neosia, await endedSources(platform));
  const previous = (await platform.store.get<number[]>(SCHEDULED_KEY)) ?? [];
  if (previous.length > 0) await LocalNotifications.cancel({ notifications: previous.map((id) => ({ id })) });
  // The channels follow the chosen sound whether or not notifications are allowed yet: making a channel asks nothing.
  await applyNotifyChannels(platform.store);
  if (planned.length > 0 && !(await notificationsAllowed())) {
    if (previous.length > 0) await platform.store.set(SCHEDULED_KEY, []);
    return 0;
  }
  const notifications = planned.map((p) => ({
    id: numericId(p.id),
    title: p.view.title,
    body: p.view.message,
    extra: { suloId: p.id },
    // Due now (missed while the app was closed): a moment from now.
    schedule: { at: new Date(Math.max(p.at * 1000, Date.now() + 5_000)), allowWhileIdle: true },
    isExactNotification: false,
  }));
  // Each on the channel of its kind: reminders and news with the chosen sound, the morning summary and the sign-in notice silent.
  await scheduleOnChannels(platform.store, notifications);
  const refresh = await scheduleRefreshNotice(platform, timeZone);
  await platform.store.set(SCHEDULED_KEY, [...notifications.map((n) => n.id), ...refresh]);
  await recordPlan(platform, planned);
  return notifications.length;
}

/**
 * Remembers this plan among the sent keys: when it was made, and how far its scheduled notifications
 * reach (the whole horizon, or the last one when the plan was cut at MAX_SCHEDULED). The next plan then
 * knows what the system has already shown. Only after the notifications were really scheduled.
 */
async function recordPlan(platform: Platform, planned: readonly PlannedReminder[]): Promise<void> {
  const userId = await currentUser(platform.store);
  if (userId === null) return;
  const now = platform.clock.now();
  const covered = planned.length >= MAX_SCHEDULED ? planned[planned.length - 1]!.at : now + HORIZON_DAYS * 86_400;
  const notified = await readUser(platform.store, userId, 'notified');
  await writeUserIfCurrent(platform.store, userId, 'notified', { ...notified, [CYCLE_KEY]: now, [COVERED_KEY]: covered });
}

/**
 * iPhone: "Sulo perlu disegarkan besok", silent, from the profile's end date in the app's own bundle
 * (ios-refresh.ts). Scheduled with the reminders, so it is replaced with them; returns its id when set.
 */
async function scheduleRefreshNotice(platform: Platform, timeZone: string): Promise<number[]> {
  if (Capacitor.getPlatform() !== 'ios') return [];
  const prefs = await readPrefs(platform.store);
  if (!prefs.refreshReminder) return [];
  const expiry = (await SuloSession.profileExpiry().catch(() => ({ at: null }))).at;
  const at = expiry === null ? null : refreshNoticeAt(expiry, platform.clock.now(), timeZone, prefs.reminders.quiet);
  if (expiry === null || at === null) return [];
  const words = mobileWords(resolveLocale(prefs.locale, navigator.language)).iphone;
  const suloId = `${REFRESH_NOTICE_PREFIX}${expiry}`;
  const id = numericId(suloId);
  // Quiet (platform/notifications.ts gives the refresh kind no sound).
  await scheduleOnChannels(platform.store, [{ id, title: words.refreshTitle, body: words.refreshBody, extra: { suloId }, schedule: { at: new Date(at * 1000), allowWhileIdle: true } }]);
  return [id];
}

/**
 * Coming back to the app: when nothing is scheduled, plan again. This is how
 * reminders start after the user allowed notifications in the phone's own
 * settings, without waiting for the next sync. With a plan in place it does
 * nothing.
 */
export async function scheduleIfNoneScheduled(platform: Platform): Promise<number> {
  const previous = (await platform.store.get<number[]>(SCHEDULED_KEY)) ?? [];
  if (previous.length > 0 || !(await notificationsAllowed())) return 0;
  return scheduleReminders(platform);
}

/** Cancels every reminder Sulo scheduled (sign-out, account switch). */
export async function clearScheduledReminders(platform: Platform): Promise<void> {
  const previous = (await platform.store.get<number[]>(SCHEDULED_KEY)) ?? [];
  if (previous.length > 0) await LocalNotifications.cancel({ notifications: previous.map((id) => ({ id })) });
  await platform.store.remove(SCHEDULED_KEY);
}
