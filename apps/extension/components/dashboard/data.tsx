import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { browser } from 'wxt/browser';
import { readPending } from '@sulo/core/account/pending';
import { createBrowserStore } from '@/src/platform/store';
import { systemClock } from '@sulo/core/clock';
import type { Message } from '@/lib/messages';
import { writePrefs, type Prefs } from '@sulo/core/prefs';
import { ownTaskChanges } from '@sulo/core/write/own-calendar';
import { currentUser, readUser, writeUserIfCurrent, type UserData } from '@sulo/core/storage';
import type { CourseId, SyncOutcome } from '@sulo/core/types';
import { markCourseSeen, readCoursesSeen, type CoursesSeen } from '@sulo/core/view/course-seen';
import { loadDashboardData, type DashboardData as StoredData } from '@sulo/core/view/dashboard-data';
import { localParts } from '@sulo/core/reminders/zoned';
import { applyLook } from '@/lib/ui/theme';
import { noteReturn } from '@sulo/core/view/welcome-back';
import { loadNotices, type Notices } from '@sulo/core/view/notices';
import { themeSky, type ThemeSky } from '@/lib/theme-pictures';
import { bumpUsage } from '@sulo/core/stats/usage';

// The dashboard's data: everything comes from chrome.storage, re-read when
// storage changes. Opening the dashboard sends no request to SIKOLA; only
// "Perbarui" and "Segarkan daftar" ask the service worker to sync.
// Writes go through compare-and-set: if another account became current,
// nothing is written into it.

export const local = createBrowserStore(browser.storage.local);
export const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;

export interface DashboardData extends StoredData {
  /** When each course was last looked at. */
  coursesSeen: CoursesSeen;
  /** Messages from Sulo and new versions. */
  notices: Notices;
  /** Another sky than the ordinary one, from Sulo's public data. */
  sky?: ThemeSky | null;
}

export interface DashboardActions {
  /** Applies `change` to one user key, only while that account is still current. */
  updateUser: <K extends keyof UserData>(name: K, change: (value: UserData[K]) => UserData[K]) => Promise<boolean>;
  setPrefs: (patch: Partial<Prefs>) => Promise<void>;
  send: (message: Message) => Promise<unknown>;
  sync: (forceCourseList?: boolean) => Promise<SyncOutcome | null>;
  openTab: (url: string) => void;
  /** A done mark settled (packages/ui done-undo.ts): SIKOLA's completion may follow (write/completion.ts). */
  doneSettled: (eventId: number, done: boolean) => void;
  /** What is new in it has been looked at. */
  courseSeen: (id: CourseId) => Promise<void>;
}

interface Ctx {
  data: DashboardData | null;
  actions: DashboardActions;
}

const DashboardContext = createContext<Ctx | null>(null);

async function load(): Promise<DashboardData> {
  const [data, userId] = await Promise.all([loadDashboardData(local, systemClock, timeZone, navigator.onLine), currentUser(local)]);
  const config = data.input.remoteConfig;
  const [coursesSeen, notices, sky] = await Promise.all([
    userId === null ? {} : readCoursesSeen(local, userId),
    loadNotices(local, config, browser.runtime.getManifest().version, data.now),
    themeSky(config.themes, data.today, 'lebar'),
  ]);
  return { ...data, coursesSeen, notices, sky };
}

export function DashboardProvider({ children }: { children: ReactNode }) {
  const [stored, setData] = useState<DashboardData | null>(null);
  // One cover over every grade on every page. It is never kept: each dashboard that is opened starts covered.
  const [gradesShown, setGradesShown] = useState(false);
  const data = useMemo(() => stored && { ...stored, prefs: { ...stored.prefs, gradesShown } }, [stored, gradesShown]);
  const reloading = useRef<number | null>(null);

  const reload = useCallback(async () => {
    const next = await load();
    applyLook(document.documentElement, next.prefs);
    setData(next);
  }, []);

  useEffect(() => {
    void reload().then(() => browser.runtime.sendMessage({ type: 'dashboard/opened' } satisfies Message).catch(() => undefined));
    void bumpUsage(local, localParts(systemClock.now(), timeZone).dateKey, 'dashboardOpens');
    // Opening the dashboard counts as opening Sulo (watch/idle.ts: 7 days without it pause the watch).
    void noteReturn(local, systemClock.now());
    // Coalesces bursts of storage writes (a sync writes several keys).
    const onChange = (_c: unknown, area: string) => {
      if (area !== 'local') return;
      if (reloading.current !== null) window.clearTimeout(reloading.current);
      reloading.current = window.setTimeout(() => void reload(), 120);
    };
    browser.storage.onChanged.addListener(onChange);
    // Relative times ("2 jam lagi") move on even without storage changes.
    const tick = window.setInterval(() => void reload(), 60_000);
    return () => {
      browser.storage.onChanged.removeListener(onChange);
      window.clearInterval(tick);
    };
  }, [reload]);

  const actions = useMemo<DashboardActions>(
    () => ({
      updateUser: async (name, change) => {
        const userId = await currentUser(local);
        if (userId === null || (await readPending(local))) return false;
        const before = await readUser(local, userId, name);
        const after = change(before);
        const written = await writeUserIfCurrent(local, userId, name, after);
        // The user added, edited or deleted a task: SIKOLA's calendar may follow (write/own-calendar.ts, in the background).
        if (written && name === 'ownTasks') {
          const changes = ownTaskChanges(before as UserData['ownTasks'], after as UserData['ownTasks']);
          if (changes.length > 0) void browser.runtime.sendMessage({ type: 'own/changed', changes } satisfies Message).catch(() => undefined);
        }
        return written;
      },
      setPrefs: async ({ gradesShown: shown, ...patch }) => {
        if (shown !== undefined) setGradesShown(shown);
        if (Object.keys(patch).length > 0) await writePrefs(local, patch);
      },
      send: async (message) => {
        try {
          return await browser.runtime.sendMessage(message);
        } catch {
          return null;
        }
      },
      sync: async (forceCourseList = false) => {
        try {
          return ((await browser.runtime.sendMessage({ type: 'sync/request', trigger: 'manual', forceCourseList } satisfies Message)) as SyncOutcome) ?? null;
        } catch {
          return null;
        }
      },
      courseSeen: async (id) => {
        const userId = await currentUser(local);
        if (userId !== null && !(await readPending(local))) await markCourseSeen(local, userId, id, systemClock.now());
      },
      openTab: (url) => void browser.tabs.create({ url }),
      doneSettled: (eventId, done) => void browser.runtime.sendMessage({ type: 'task/doneSettled', eventId, done } satisfies Message).catch(() => undefined),
    }),
    [],
  );

  return <DashboardContext.Provider value={{ data, actions }}>{children}</DashboardContext.Provider>;
}

export function useDashboard(): Ctx {
  const ctx = useContext(DashboardContext);
  if (!ctx) throw new Error('useDashboard outside DashboardProvider');
  return ctx;
}
