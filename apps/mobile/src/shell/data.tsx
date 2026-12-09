// The app's data, the dashboard's way (packages/core/src/view/dashboard-data.ts):
// read from the phone's storage in one go and again whenever it changes.
// Once a minute only the time moves on (relative times), from what is already
// in memory. Opening a screen never contacts SIKOLA.
// Writes go through compare-and-set, so nothing lands in an account that is
// no longer current. Every data change plans the next 7 days of reminders.

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { readPending } from '@sulo/core/account/pending';
import type { Platform } from '@sulo/core/platform';
import { writePrefs, type Prefs } from '@sulo/core/prefs';
import { currentUser, readUser, writeUserIfCurrent, type UserData } from '@sulo/core/storage';
import { localParts } from '@sulo/core/reminders/zoned';
import { loadDashboardData, type DashboardData } from '@sulo/core/view/dashboard-data';
import { buildPopupView } from '@sulo/core/view/popup-view';
import { scheduleReminders, SCHEDULED_KEY } from '../reminders';
import { doneSettled, ownTasksChanged } from '../sikola-write';
import { SHOWN_LOG_KEY } from '@sulo/core/reminders/shown-log';

export const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;

export interface MobileActions {
  updateUser: <K extends keyof UserData>(name: K, change: (value: UserData[K]) => UserData[K]) => Promise<boolean>;
  setPrefs: (patch: Partial<Prefs>) => Promise<void>;
  /** Opens a web address in the phone's browser (SIKOLA, Google Calendar, forms). */
  openExternal: (url: string) => void;
  /** A done mark settled (packages/ui done-undo.ts): SIKOLA's completion may follow (write/completion.ts). */
  doneSettled: (eventId: number, done: boolean) => void;
}

interface Ctx {
  data: DashboardData | null;
  actions: MobileActions;
  platform: Platform;
  reload: () => Promise<void>;
}

const MobileDataContext = createContext<Ctx | null>(null);

/** Keys whose change is not a data change (the reminder plan writes its own list). */
const IGNORED = new Set([SCHEDULED_KEY, SHOWN_LOG_KEY]);

/**
 * Whether a changed key is a change of the data on screen. Not one: the reminder plan's own list, and the
 * reminders' sent keys, which each plan writes (reminders.ts recordPlan); counting those would make every
 * plan start the next one.
 */
export const isDataChange = (key: string): boolean => !IGNORED.has(key) && !/^u:\d+:notified$/.test(key);

/** A burst of writes settles for this long before one reload. */
export const RELOAD_SETTLE_MS = 120;
/** At most one reload in this long: a sync writes for seconds, and each reload redraws the screen under the finger. */
export const RELOAD_MIN_GAP_MS = 600;
/** How long to wait before reloading, given when the last reload started. */
export const reloadDelay = (nowMs: number, lastReloadMs: number): number => Math.max(RELOAD_SETTLE_MS, RELOAD_MIN_GAP_MS - (nowMs - lastReloadMs));

/**
 * The same data a minute later, without reading storage: only what
 * loadDashboardData works out from the clock moves (now, the view built from
 * it), everything else is kept by reference. Null when the time alone cannot
 * say what a fresh read would: a new local day (the request budget starts
 * over, `today` changes) or a sync lock that may have run out meanwhile.
 */
export function tickData(data: DashboardData, now: number, zone: string, online: boolean): DashboardData | null {
  if (now === data.now) return data;
  if (data.input.syncing || localParts(now, zone).dateKey !== data.today) return null;
  const input = { ...data.input, now };
  return { ...data, now, input, view: buildPopupView({ ...input, online }) };
}

export function MobileDataProvider({ platform, children }: { platform: Platform; children: ReactNode }) {
  const [data, setData] = useState<DashboardData | null>(null);
  // What is shown now, for the minute tick (set after each commit).
  const latest = useRef<DashboardData | null>(null);
  useEffect(() => {
    latest.current = data;
  }, [data]);
  const reloading = useRef<number | null>(null);
  const planning = useRef<number | null>(null);

  const lastReload = useRef(0);
  const reload = useCallback(async () => {
    lastReload.current = Date.now();
    setData(await loadDashboardData(platform.store, platform.clock, timeZone, navigator.onLine));
  }, [platform]);

  useEffect(() => {
    void reload();
    const stop = platform.store.watch((changes) => {
      const keys = Object.keys(changes).filter(isDataChange);
      if (keys.length === 0) return;
      // A sync writes several keys: one reload, and one new reminder plan a moment later.
      if (reloading.current !== null) window.clearTimeout(reloading.current);
      reloading.current = window.setTimeout(() => void reload(), reloadDelay(Date.now(), lastReload.current));
      if (planning.current !== null) window.clearTimeout(planning.current);
      planning.current = window.setTimeout(() => void scheduleReminders(platform).catch(() => 0), 1500);
    });
    // Every minute while the app is in front (times move on); nothing in the background. No storage read,
    // unless the time alone is not enough (tickData).
    const tick = window.setInterval(() => {
      const shown = latest.current;
      if (document.visibilityState === 'hidden' || !shown) return;
      const next = tickData(shown, platform.clock.now(), timeZone, navigator.onLine);
      if (next === null) return void reload();
      // Not over a read that landed in between.
      setData((d) => (d === shown ? next : d));
    }, 60_000);
    const onOnline = () => void reload();
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOnline);
    return () => {
      stop();
      window.clearInterval(tick);
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOnline);
    };
  }, [platform, reload]);

  const actions = useMemo<MobileActions>(
    () => ({
      updateUser: async (name, change) => {
        const userId = await currentUser(platform.store);
        if (userId === null || (await readPending(platform.store))) return false;
        const before = await readUser(platform.store, userId, name);
        const after = change(before);
        const written = await writeUserIfCurrent(platform.store, userId, name, after);
        // The user added, edited or deleted a task: SIKOLA's calendar may follow (write/own-calendar.ts).
        if (written && name === 'ownTasks') void ownTasksChanged(platform, before as UserData['ownTasks'], after as UserData['ownTasks']);
        return written;
      },
      setPrefs: async (patch) => {
        await writePrefs(platform.store, patch);
      },
      // Capacitor hands web addresses outside the app to the system browser.
      openExternal: (url) => void window.open(url, '_blank', 'noopener,noreferrer'),
      doneSettled: (eventId, done) => void doneSettled(platform, eventId, done),
    }),
    [platform],
  );

  return <MobileDataContext.Provider value={{ data, actions, platform, reload }}>{children}</MobileDataContext.Provider>;
}

export function useMobileData(): Ctx {
  const ctx = useContext(MobileDataContext);
  if (!ctx) throw new Error('useMobileData outside MobileDataProvider');
  return ctx;
}
