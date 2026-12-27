import { sendStepForCurrent } from '@sulo/core/write/submit-current';
import { browser } from 'wxt/browser';
import { sikolaUrl } from '@sulo/core/links';
import { defineBackground } from 'wxt/utils/define-background';
import { BADGE_COLORS } from '@/lib/brand';
import { createBrowserStore } from '@/src/platform/store';
import { systemClock } from '@sulo/core/clock';
import {
  messageSchema,
  type Message,
  type StatusResponse,
} from '@/lib/messages';
import { readBudget } from '@sulo/core/moodle/budget';
import { materialFileForCurrent } from '@sulo/core/materials/file';
import { createMoodleClient } from '@sulo/core/moodle/client';
import { markNotificationReadOnSikola } from '@sulo/core/write/notification-read';
import { completionToSikola } from '@sulo/core/write/completion';
import { ownTaskToSikolaCalendar, type OwnCalendarResult } from '@sulo/core/write/own-calendar';
import { readCalendar, refreshCalendar } from '@sulo/core/calendar/remote';
import { CALENDAR_HIGHLIGHT_KEY, calendarHighlight, type CalendarHighlight } from '@sulo/core/calendar/highlight';
import { inWindow, localParts } from '@sulo/core/reminders/zoned';
import { dashboardPath } from '@sulo/core/dashboard/routes';
import { CALENDAR_URL, CATCHUP_DELAY_MAX_MIN, DAILY_BUDGET, IDLE_THRESHOLD_SEC, REMOTE_CONFIG_URL, SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import { createRequestLogger } from '@sulo/core/net/request-log';
import { createSessionAgeLogger } from '@sulo/core/net/session-age';
import { createScheduler } from '@sulo/core/net/scheduler';
import { fetchSlotHour } from '@sulo/core/remote/fetch-public';
import { onSesskeyReceived, readSession, writeSession } from '@sulo/core/moodle/session';
import { trySesskeyFallbackFromPopup as trySesskeyFallback } from '@sulo/core/moodle/sesskey-fallback';
import { pendingWhatsNew, WHATS_NEW } from '@sulo/core/onboarding/whats-new';
import { extensionUpdate } from '@sulo/core/remote/extension-release';
import { refreshThemePictures } from '@sulo/core/remote/theme-files';
import { UPDATE_READY_KEY } from '@sulo/core/view/notices';
import { clearThemePictures, themePictures } from '@/lib/theme-pictures';
import { effectiveIntervalMinutes, readRemoteConfig, refreshRemoteConfig } from '@sulo/core/remote/remote-config';
import { BADGE_ALARM, BADGE_REFRESH_MIN, ensureJitter, SYNC_ALARM, type IdleState } from '@sulo/core/schedule';
import { isContentScriptOn, isExtensionPageSender } from '@/lib/sender';
import { isValidSesskey } from '@sulo/core/sesskey';
import { CURRENT_USER_KEY, currentUser, NOTICE_KEY, NOTICE_VERSION, pruneOrphanUserKeys, readUser, writeUser } from '@sulo/core/storage';
import { readPrefs } from '@sulo/core/prefs';
import { countPopupOpen } from '@sulo/core/radar/log';
import { noteStart } from '@sulo/core/feedback/ask';
import { recordShown } from '@sulo/core/reminders/shown-log';
import { buttonOf, clickTarget, withButtons } from '@sulo/core/view/notice-click';
import { noticeContext, runNotices } from '@sulo/core/view/notice-cycle';
import type { MascotMood } from '@sulo/core/dashboard/mascot-mood';
import { mkpkText, SNOOZE_SECONDS, type NoticeView } from '@sulo/core/view/notice-text';
import { noticePictures } from '@/lib/notice-picture';
import { notifyWords } from '@sulo/core/i18n/ext2-notify';
import { createSingleFlight, isSyncRunning } from '@sulo/core/sync/lock';
import { bumpUsage } from '@sulo/core/stats/usage';
import { ACCOUNT_PENDING_KEY, readPending, type AccountPending } from '@sulo/core/account/pending';
import { useNewAccount, wipeAllData } from '@sulo/core/account/actions';
import { runSync, type SyncStage } from '@sulo/core/sync/run-sync';
import { runMkpkNotices } from '@sulo/core/mkpk/notices-run';
import { ONBOARDING_STAGES_KEY, type OnboardingStages } from '@sulo/core/onboarding/stages';
import { recordSeenCmid, refreshPresensiForCurrent, type PresensiOutcome } from '@sulo/core/presensi/service';
import { courseGradesForCurrent, taskGradeForCurrent } from '@sulo/core/tasks/grade-service';
import { taskDetailsForCurrent } from '@sulo/core/tasks/details-service';
import { gradeSweep, SWEEP_OPEN } from '@sulo/core/tasks/grade-sweep';
import { announceRelogin, isSignedInSikolaPage, reloginStep, type ReloginEvent, type ReloginMarker } from '@sulo/core/sync/relogin';
import { setDone, setSnooze } from '@sulo/core/tasks/local-state';
import { messagesFor, resolveLocale } from '@sulo/core/i18n';
import type { SyncOutcome, SyncTrigger } from '@sulo/core/types';
import { loadPopupInput } from '@sulo/core/view/load';
import { browserModuleDeps } from '@/src/platform/neosia';
import { createSipakamaseService, SIPAKAMASE_ALARM } from '@/src/sipakamase';
import { SIPAKAMASE_ORIGIN } from '@sulo/core/sipakamase/allowlist';
import { SIPAKAMASE_NEWS_KEY, type SipakamaseNews } from '@sulo/core/sipakamase/store';
import { disableModule, enableModule, reconcileModule } from '@sulo/core/neosia/module';
import { NEOSIA_APP_ORIGIN } from '@sulo/core/neosia/allowlist';
import { ingestCapture, pruneUnlistedSnapshots, readSnapshots } from '@sulo/core/neosia/store';
import { leavePage, PAGE_WAIT_MS, pageDone, REFRESH_SETTLE_MS, startRefresh, type RefreshPages } from '@sulo/core/neosia/refresh-tab';
import { recordNeosiaNews } from '@sulo/core/neosia/grades';
import { buildPopupView } from '@sulo/core/view/popup-view';
import { EXTENSION_WATCH_KEY, readExtensionWatch, setExtensionWatch, watchInForce } from '@sulo/core/watch/extension';
import { IDLE_PAUSE_KEY, pauseIfIdle, readIdlePause } from '@sulo/core/watch/idle';
import { noteReturn } from '@sulo/core/view/welcome-back';

const SESSKEY_KEY = 'sesskey';

/** Chrome ends the worker after 30 quiet seconds, also while it waits for an answer; an upload can take minutes. */
async function awake<T>(work: Promise<T>): Promise<T> {
  const beat = setInterval(() => void browser.runtime.getPlatformInfo(), 20_000);
  try {
    return await work;
  } finally {
    clearInterval(beat);
  }
}
/** The one rolling alarm for every notification (docs/ARCHITECTURE.md section 9). */
const NOTIFY_ALARM = 'notify';
/** Storage changes that can move the next reminder. Not notified or stats (written by the cycle itself). */
const REMINDER_INPUTS = /^(u:\d+:(tasks|ownTasks|taskState|courses|changes)|global:(prefs|session|currentUser|accountPending|calendar|neosia)|neosia:snap:checkJadwalBelanjaKRS)$/;
/** "Pemantauan dijeda" waits here until quiet hours end. */
/** Sulo restarted because the user asked: the dashboard opens again. */
const REOPEN_KEY = 'global:reopenAfterUpdate';
const PAUSED_NOTICE_KEY = 'global:pausedNotice';
const ONBOARDING_PAGE = '/onboarding.html';
/** "Pantau tugas baru" (1.1.0): the periodic light check, only while it is on. */
const WATCH_ALARM = 'watch';
/** Catch-up syncs after the browser starts or the user returns: "catchup:startup", "catchup:idle". */
const CATCHUP_ALARM_PREFIX = 'catchup:';
const CATCHUP_TRIGGERS = new Set<SyncTrigger>(['startup', 'idle']);

// No state in module variables except the client, whose queue only orders
// requests. All data lives in chrome.storage (project convention).
export default defineBackground(() => {
  const local = createBrowserStore(browser.storage.local);
  const session = createBrowserStore(browser.storage.session);
  const clock = systemClock;
  const timeZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone;

  const getSesskey = async () => {
    const value = await session.get<string>(SESSKEY_KEY);
    return isValidSesskey(value) ? value : null;
  };

  // The only place that calls fetch: per-domain gates, queues and backoff
  // (lib/net/scheduler.ts). The request log exists in dev and tester builds
  // only; production passes nothing, so it never records anything.
  /** Requests on their way: a restart waits for them (it only orders work, nothing is kept). */
  let underway = 0;
  const scheduler = createScheduler({
    fetch: async (input, init) => {
      underway++;
      try {
        return await fetch(input, init);
      } finally {
        underway--;
      }
    },
    store: local,
    clock,
    random: Math.random,
    onRequest: import.meta.env.MODE === 'production' ? undefined : createRequestLogger(local),
  });

  // Session age log (dev and tester builds): outcomes only, no request of its own.
  const sessionAge = import.meta.env.MODE === 'production' ? undefined : createSessionAgeLogger(local);

  const client = createMoodleClient({
    fetch: (input, init) => fetch(input, init),
    scheduler,
    store: local,
    clock,
    baseUrl: SIKOLA_ORIGIN,
    getSesskey,
    sessionAge,
    updateRequired: async () => extensionUpdate(await readRemoteConfig(local), browser.runtime.getManifest().version, clock.now()).kind === 'required',
  });

  // Public data (kill switch, academic calendar): each file at most once a
  // day, from the installation's fetch hour, ridden on a sync cycle.
  const refreshConfig = async () => {
    const slot = await fetchSlotHour(local);
    await refreshRemoteConfig({ scheduler, store: local, clock, url: REMOTE_CONFIG_URL, fetchSlotHour: slot });
    await refreshCalendar({ scheduler, store: local, clock, url: CALENDAR_URL, fetchSlotHour: slot }).catch(() => 'failed');
  };

  /** The dashboard was opened (owner, 25 Dec 2026): the config at most hourly, then the pictures of a sky it names. */
  const DASHBOARD_CONFIG_HOURS = 1;
  const onDashboardOpened = async () => {
    const config = await refreshRemoteConfig({ scheduler, store: local, clock, url: REMOTE_CONFIG_URL, minGapHours: DASHBOARD_CONFIG_HOURS });
    await refreshThemePictures({ scheduler, store: local, clock, pictures: themePictures, surfaces: ['lebar', 'popup'] }, config.themes, localParts(clock.now(), timeZone()).dateKey);
    return { ok: true };
  };

  // ---------- New versions (view/notices.ts) ----------

  /** Asked for by the user: restart as soon as the browser has the new version. */
  const UPDATE_WANTED_KEY = 'update:wanted';
  /** Long after the click a restart would come out of nowhere; the row offers it then. */
  const WANTED_FOR_SEC = 120;
  const RESTART_WAIT = { tries: 60, ms: 1000 };
  const restart = async () => {
    // SIKOLA ends the session when a request is cut off, so a check that runs is waited for.
    for (let i = 0; i < RESTART_WAIT.tries && (underway > 0 || (await isSyncRunning(local, clock.now()))); i++) await new Promise((done) => setTimeout(done, RESTART_WAIT.ms));
    await local.set(REOPEN_KEY, true);
    browser.runtime.reload();
  };
  const applyUpdate = async (): Promise<{ coming: boolean }> => {
    const ready = await local.get<string>(UPDATE_READY_KEY);
    if (ready && ready !== browser.runtime.getManifest().version) {
      void restart();
      return { coming: true };
    }
    await session.set(UPDATE_WANTED_KEY, clock.now());
    const answer = await browser.runtime.requestUpdateCheck().catch(() => null);
    const coming = answer?.status === 'update_available';
    if (!coming) await session.remove(UPDATE_WANTED_KEY);
    return { coming };
  };
  browser.runtime.onUpdateAvailable.addListener(({ version }) => {
    void local.set(UPDATE_READY_KEY, version).then(async () => {
      const wanted = await session.get<number>(UPDATE_WANTED_KEY);
      if (wanted && clock.now() - wanted < WANTED_FOR_SEC) await restart();
    });
  });

  // ---------- NEOSIA module (optional, off by default) ----------

  const neosia = browserModuleDeps(local, () => clock.now());

  // ---------- Sipakamase module (optional, off by default, 1.1.0) ----------

  const sipakamase = createSipakamaseService({ store: local, scheduler, now: () => clock.now(), today: () => localParts(clock.now(), timeZone()).dateKey });
  // One reconcile at a time (startup and a permission change can coincide).
  let neosiaQueue: Promise<unknown> = Promise.resolve();
  const reconcileNeosia = () => {
    neosiaQueue = neosiaQueue.then(() => reconcileModule(neosia)).catch(() => undefined);
  };
  /** One projected NEOSIA response from the bridge: validated again, stored, compared. */
  const inNeosiaQueue = (work: () => Promise<unknown>) => {
    neosiaQueue = neosiaQueue.then(work).catch(() => undefined);
    return neosiaQueue;
  };
  const wait = (ms: number) => new Promise<void>((done) => setTimeout(done, ms));

  /** The tab from the user's click goes on to its next page, or closes after the last (core neosia/refresh-tab.ts). */
  const leaveNeosiaPage = (tabId: number, at: number, after: number): Promise<unknown> =>
    awake(wait(after)).then(() =>
      inNeosiaQueue(async () => {
        const next = await leavePage(session, tabId, at, clock.now());
        if (next === null) return;
        if (next.url === null) return browser.tabs.remove(next.tabId);
        void leaveNeosiaPage(tabId, next.at, PAGE_WAIT_MS);
        await browser.tabs.update(next.tabId, { url: next.url });
      }),
    );
  const onNeosiaCapture = (raw: unknown, tabId: number | undefined) =>
    void inNeosiaQueue(async () => {
      const result = await ingestCapture(local, clock.now(), raw);
      await recordNeosiaNews(local, clock.now(), result);
      const done = await pageDone(session, tabId, await readSnapshots(local), clock.now());
      if (done !== null && tabId !== undefined) void leaveNeosiaPage(tabId, done, REFRESH_SETTLE_MS);
    });
  /** Beside the page the click was on, which comes back when the tab closes. */
  const openNeosia = (which: RefreshPages) =>
    startRefresh(
      session,
      which,
      async (url) => {
        const [here] = await browser.tabs.query({ active: true, lastFocusedWindow: true });
        return (await browser.tabs.create({ url, active: true, ...(here?.id === undefined ? {} : { openerTabId: here.id, index: here.index + 1 }) })).id;
      },
      clock.now(),
    );

  // ---------- Badge ----------

  const today = () => localParts(clock.now(), timeZone()).dateKey;

  /** Local usage counters (lib/stats/usage.ts): counts only, never sent anywhere. */
  const countShown = async (kinds: readonly string[]) => {
    const calendar = kinds.filter((k) => k === 'calendar').length;
    const updates = kinds.filter((k) => k === 'changes' || k === 'changes_summary').length;
    const reminders = kinds.filter((k) => k === 'task' || k === 'summary' || k === 'morning').length;
    await bumpUsage(local, today(), 'calendarRemindersShown', calendar);
    await bumpUsage(local, today(), 'updatesShown', updates);
    await bumpUsage(local, today(), 'remindersShown', reminders);
  };

  /** Keeps the popup's "Tanggal penting" line current (written only when it changes). */
  const refreshHighlight = async () => {
    const next = calendarHighlight(await readCalendar(local), localParts(clock.now(), timeZone()).dateKey);
    const stored = (await local.get<CalendarHighlight | null>(CALENDAR_HIGHLIGHT_KEY)) ?? null;
    if (JSON.stringify(stored) !== JSON.stringify(next)) await local.set(CALENDAR_HIGHLIGHT_KEY, next);
  };

  const updateBadge = async () => {
    await refreshHighlight().catch(() => undefined);
    const view = buildPopupView(await loadPopupInput(local, clock, timeZone()));
    await browser.action.setBadgeText({ text: view.onboarded ? view.badge.text : '' });
    await browser.action.setBadgeBackgroundColor({ color: BADGE_COLORS[view.badge.tone] });
  };

  // ---------- Alarms ----------

  const ensureAlarms = async () => {
    const config = await readRemoteConfig(local);
    const period = effectiveIntervalMinutes(config);
    const existing = await browser.alarms.get(SYNC_ALARM);
    // A re-drawn jitter (new range) moves the alarm to its new minute.
    const jitter = await ensureJitter(local);
    if (!existing || existing.periodInMinutes !== period || jitter.changed) {
      await browser.alarms.create(SYNC_ALARM, { delayInMinutes: 1 + jitter.minutes, periodInMinutes: period });
    }
    if (!(await browser.alarms.get(BADGE_ALARM))) {
      await browser.alarms.create(BADGE_ALARM, { periodInMinutes: BADGE_REFRESH_MIN });
    }
    // "Pantau tugas baru": one alarm at the active interval while it is in force; idle and
    // locked are decided when it fires (sync/run-sync.ts). Off or stopped remotely: no alarm.
    const watch = watchInForce(await readExtensionWatch(local), config);
    const watchAlarm = await browser.alarms.get(WATCH_ALARM);
    // Not opened for 7 days: the watch rests until Sulo is opened again (watch/idle.ts).
    if (!watch.on || (await readIdlePause(local)) !== null) {
      if (watchAlarm) await browser.alarms.clear(WATCH_ALARM);
    } else if (!watchAlarm || watchAlarm.periodInMinutes !== watch.config.activeIntervalMinutes) {
      await browser.alarms.create(WATCH_ALARM, { delayInMinutes: watch.config.activeIntervalMinutes, periodInMinutes: watch.config.activeIntervalMinutes });
    }
  };

  /** The intervals in force for the watch trigger. */
  const watchIntervals = async () => {
    const { config } = watchInForce(await readExtensionWatch(local), await readRemoteConfig(local));
    return { activeMinutes: config.activeIntervalMinutes, idleMinutes: config.idleIntervalMinutes };
  };

  /**
   * Seven days without Sulo opened (popup or dashboard): SIKOLA's watch and
   * Sipakamase's keeper stop, with one notification. Opening Sulo starts the
   * watch again; Sipakamase asks to connect again.
   */
  const checkIdle = async () => {
    if (await pauseIfIdle(local, clock.now())) {
      await ensureAlarms();
      await sipakamase.idle();
      await local.set(PAUSED_NOTICE_KEY, true);
    }
    if (!(await local.get<boolean>(PAUSED_NOTICE_KEY))) return;
    const back = (await readIdlePause(local)) === null;
    if (!back && (await inQuietHours())) return;
    await local.remove(PAUSED_NOTICE_KEY);
    // Opened in the meantime: nothing is paused any more.
    if (!back) await showNotice('idle', plain((await noticeWords()).paused, 'sleepy')).catch(() => undefined);
  };

  /** "Pantau tugas baru" switched: stored, the alarm follows, and turning it on checks once at once. */
  const setWatch = async (enabled: boolean) => {
    await setExtensionWatch(local, enabled, clock.now());
    await ensureAlarms();
    if (enabled && watchInForce(await readExtensionWatch(local), await readRemoteConfig(local)).on) void sync('popup');
    return { ok: true };
  };

  // ---------- Reminders: one rolling alarm ----------

  const showNotice = async (id: string, view: NoticeView, quiet = false) => {
    const words = {
      title: view.title,
      message: view.message,
      buttons: view.buttons.map(({ label }) => ({ title: label })),
      priority: quiet ? 0 : 1,
      ...(quiet ? { silent: true } : {}),
    };
    const key = withButtons(id, view.buttons);
    const wide = (await browser.runtime.getPlatformInfo()).os !== 'mac';
    const pictures = await noticePictures(view.look, clock.now(), timeZone(), wide).catch(() => null);
    // The words matter more than the picture: whatever goes wrong with it, they still come.
    const simple = () => browser.notifications.create(key, { ...words, type: 'basic', iconUrl: browser.runtime.getURL('/icon/icon-128.png') });
    if (pictures === null) await simple();
    else await browser.notifications.create(key, { ...words, iconUrl: pictures.icon, ...(pictures.card ? { type: 'image', imageUrl: pictures.card } : { type: 'basic' }) }).catch(simple);
  };
  const plain = ({ title, body }: { title: string; body: string }, mood: MascotMood): NoticeView => ({ title, message: body, buttons: [], look: { mood, card: null } });
  const noticeWords = async () => notifyWords(resolveLocale((await readPrefs(local)).locale, browser.i18n.getUILanguage()));
  const inQuietHours = async () => {
    const { quiet } = (await readPrefs(local)).reminders;
    return quiet.enabled && inWindow(clock.now(), quiet, timeZone());
  };

  // Orders overlapping cycles (an alarm and a storage change at once). It only
  // sequences work; all data stays in storage.
  let reminderQueue: Promise<unknown> = Promise.resolve();
  const runRemindersAt = (now: number) => {
    const run = reminderQueue.then(async () => {
      const result = await runNotices({ store: local, now, timeZone: timeZone(), uiLanguage: browser.i18n.getUILanguage(), show: showNotice });
      await countShown(result.shownKinds);
      // MKPK: courses near the grade deadline or in the KRS window, and news from SIPAKAMASE. Its rules are the phone's; the words are not.
      const [prefs, w, news] = await Promise.all([readPrefs(local), noticeWords(), local.get<SipakamaseNews[]>(SIPAKAMASE_NEWS_KEY)]);
      const today = localParts(now, timeZone()).dateKey;
      await runMkpkNotices({
        store: local,
        now,
        timeZone: timeZone(),
        locale: resolveLocale(prefs.locale, browser.i18n.getUILanguage()),
        show: (id, title, body) => showNotice(id, mkpkText(id.slice('mkpk|'.length), { today, news: news ?? [], w }) ?? plain({ title, body }, 'keen')),
      }).catch(() => 0);
      if (result.nextAt === null) await browser.alarms.clear(NOTIFY_ALARM);
      else await browser.alarms.create(NOTIFY_ALARM, { when: result.nextAt * 1000 });
      return result;
    });
    reminderQueue = run.catch(() => undefined);
    return run;
  };
  const runReminders = () => void runRemindersAt(clock.now()).catch(() => undefined);

  const contextNow = () => noticeContext({ store: local, now: clock.now(), timeZone: timeZone(), uiLanguage: browser.i18n.getUILanguage() });

  const onNotificationClick = async (id: string) => {
    await browser.notifications.clear(id);
    const target = clickTarget(id, await contextNow());
    await browser.tabs.create({ url: 'path' in target ? browser.runtime.getURL(target.path) : 'url' in target ? target.url : sikolaUrl('expired') });
  };

  const onNotificationButton = async (id: string, index: number) => {
    await browser.notifications.clear(id);
    const pressed = buttonOf(id, index);
    const userId = await currentUser(local);
    if (!pressed || userId === null) return;
    const { act, eventId } = pressed;
    // Pressed long after it came: a deadline that is too close now is told again instead of put off past itself.
    const again = act === 'snooze' ? (await contextNow()).dueAgain(eventId) : null;
    if (act === 'snooze' && again === null) return;
    if (again && !again.view.buttons.some((b) => b.act === 'snooze')) return showNotice(id, again.view);
    const state = await readUser(local, userId, 'taskState');
    // Only in Sulo: nothing is written to SIKOLA.
    await writeUser(local, userId, 'taskState', act === 'snooze' ? setSnooze(state, eventId, clock.now() + SNOOZE_SECONDS) : setDone(state, eventId, true));
  };

  /** The "baru" marker on task rows fades after 3 popup opens. */
  const countOpen = async () => {
    const userId = await currentUser(local);
    if (userId === null) return;
    const log = await readUser(local, userId, 'changes');
    const next = countPopupOpen(log, clock.now());
    if (next.some((e, i) => e !== log[i])) await writeUser(local, userId, 'changes', next);
  };

  const sendTestNotification = async () => {
    await showNotice(`test|${clock.now()}`, plain((await noticeWords()).test, 'wink'));
    await recordShown(local, [{ at: clock.now(), kind: 'test' }]).catch(() => undefined);
    return { ok: true };
  };

  // ---------- Sync ----------

  /**
   * No sesskey yet: only a click on "Perbarui" or the setup's connect step
   * may fetch /my/ to find one (at most once per 6 hours, counted in the
   * budget). Never in the background and never when the popup opens.
   */
  const recoverSesskeyIfAllowed = async (trigger: SyncTrigger) => {
    if (trigger !== 'manual' && trigger !== 'onboarding') return;
    if ((await getSesskey()) !== null || (await readSession(local)).state === 'EXPIRED') return;
    const fallback = await trySesskeyFallback({ client, store: local, clock });
    if (fallback.kind === 'recovered') await session.set(SESSKEY_KEY, fallback.sesskey);
    if (fallback.kind === 'not_found') await writeSession(local, clock, 'EXPIRED');
  };

  /** forceCourseList: "Segarkan daftar" (rides with this request only; no module state). */
  interface SyncRequest {
    trigger: SyncTrigger;
    forceCourseList?: boolean;
  }

  const syncOnceGuarded = async ({ trigger, forceCourseList = false }: SyncRequest): Promise<SyncOutcome> => {
    await refreshConfig();
    const unattended = trigger === 'background' || trigger === 'watch' || CATCHUP_TRIGGERS.has(trigger);
    const idleState: IdleState | undefined = unattended ? ((await browser.idle.queryState(IDLE_THRESHOLD_SEC)) as IdleState) : undefined;
    await recoverSesskeyIfAllowed(trigger);
    // The onboarding's "Menyiapkan Sulo" follows the real stages as they finish (Tahap 2): each
    // one is put in session storage for the setup page to read. Nothing else, no request of its own.
    const seen: OnboardingStages['stages'] = [];
    const onStage =
      trigger === 'onboarding'
        ? (stage: SyncStage, result: 'ok' | 'failed') => {
            seen.push({ stage, result });
            void session.set<OnboardingStages>(ONBOARDING_STAGES_KEY, { at: Date.now(), stages: [...seen] });
          }
        : undefined;
    if (onStage) await session.set(ONBOARDING_STAGES_KEY, { at: Date.now(), stages: [] });
    const watch = trigger === 'watch' ? await watchIntervals() : undefined;
    const outcome = await runSync({ client, store: local, clock, trigger, idleState, forceCourseList, onStage, watch });
    if (outcome.status === 'invalid_sesskey') await session.remove(SESSKEY_KEY);
    await updateBadge();
    return outcome;
  };

  // One sync at a time: a second trigger (popup, button, alarm, setup) waits
  // for the running one instead of sending its own request (lib/sync/lock.ts).
  const syncFlight = createSingleFlight<SyncRequest>({
    store: local,
    now: () => clock.now(),
    newId: () => crypto.randomUUID(),
    run: syncOnceGuarded,
    setInterval: (fn, ms) => setInterval(fn, ms),
    clearInterval: (handle) => clearInterval(handle as ReturnType<typeof setInterval>),
  });
  const sync = (trigger: SyncTrigger, forceCourseList = false) => syncFlight({ trigger, forceCourseList });

  // ---------- Signing in to SIKOLA again (M7.2) ----------
  // Sulo never keeps the session alive. When it had expired and the user
  // signs in again (a signed-in SIKOLA page loads and its sesskey arrives,
  // in either order), one ordinary sync runs: cooldown, lock and budget
  // apply (lib/sync/relogin.ts). The marker lives in session storage.
  const RELOGIN_KEY = 'relogin:marker';
  let reloginQueue: Promise<unknown> = Promise.resolve();
  const onRelogin = (event: ReloginEvent) => {
    const run = reloginQueue.then(async () => {
      const marker = (await session.get<ReloginMarker>(RELOGIN_KEY)) ?? null;
      const state = (await readSession(local)).state;
      const step = reloginStep({ event, session: state, marker, now: clock.now() });
      if (step.marker) await session.set(RELOGIN_KEY, step.marker);
      else if (marker) await session.remove(RELOGIN_KEY);
      if (!step.sync) return;
      const outcome = await sync('relogin');
      if (!announceRelogin({ status: outcome.status, inQuietHours: await inQuietHours() })) return;
      // No sound, low priority.
      await showNotice(`relogin|${clock.now()}`, plain((await noticeWords()).signedIn, 'happy'), true);
    });
    reloginQueue = run.catch(() => undefined);
  };

  // ---------- Status, popup, tools ----------

  const status = async (): Promise<StatusResponse> => {
    const [budget, config, sesskey] = await Promise.all([readBudget(local, clock), readRemoteConfig(local), getSesskey()]);
    return {
      hasSesskey: sesskey !== null,
      budgetUsed: budget.used,
      budgetLimit: DAILY_BUDGET,
      disabledMessage: config.enabled ? null : config.message,
    };
  };

  /**
   * A catch-up sync a random 0 to 5 minutes later (not every browser at the
   * same second). runSync skips it when data is younger than 60 minutes.
   * An alarm already waiting is kept.
   */
  const scheduleCatchup = async (trigger: 'startup' | 'idle') => {
    const name = `${CATCHUP_ALARM_PREFIX}${trigger}`;
    if (await browser.alarms.get(name)) return;
    // Chrome alarms fire no sooner than 30 seconds.
    await browser.alarms.create(name, { delayInMinutes: Math.max(0.5, Math.random() * CATCHUP_DELAY_MAX_MIN) });
  };

  const clearAllNotifications = async () => {
    const shown = await browser.notifications.getAll();
    await Promise.all(Object.keys(shown).map((id) => browser.notifications.clear(id)));
  };

  const openSetup = async (hash: string) => {
    await browser.tabs.create({ url: browser.runtime.getURL(`${ONBOARDING_PAGE}${hash}`) });
  };

  const useNew = async () => {
    const ok = await useNewAccount({ store: local, clearNotifications: clearAllNotifications, openSetup });
    // The new account's owner has not agreed to the NEOSIA or Sipakamase module.
    if (ok) {
      await disableModule(neosia);
      await sipakamase.disable();
    }
    await updateBadge();
    return { ok };
  };

  const deferAccount = async () => {
    const pending = await readPending(local);
    if (pending) await local.set<AccountPending>(ACCOUNT_PENDING_KEY, { ...pending, deferredAt: clock.now() });
    return { ok: true };
  };

  const wipeAll = async () => {
    await wipeAllData({
      syncRunning: () => isSyncRunning(local, clock.now()),
      sleep: (ms) => new Promise((r) => setTimeout(r, ms)),
      clearAlarms: async () => void (await browser.alarms.clearAll()),
      // NEOSIA scripts off and permissions removed before the data goes.
      beforeClear: async () => {
        await disableModule(neosia);
        await sipakamase.disable();
      },
      clearNotifications: clearAllNotifications,
      clearLocal: async () => {
        await browser.storage.local.clear();
        await clearThemePictures();
      },
      clearSession: () => browser.storage.session.clear(),
      ensureAlarms,
      openSetup,
    });
    await updateBadge();
    return { ok: true };
  };

  /** The user opened a logged-out SIKOLA page: stop at once, without a request. */
  const onLoggedOutPage = async () => {
    await session.remove(SESSKEY_KEY);
    if ((await readSession(local)).state !== 'EXPIRED') await writeSession(local, clock, 'EXPIRED');
    await updateBadge();
  };

  /**
   * Attendance (M7.3): only from the Presensi page, through the same client
   * (budget, queue, backoff). Never part of a sync.
   */
  const refreshPresensi = (target: 'recap' | 'detail', courseId: number | null, force: boolean): Promise<PresensiOutcome> => refreshPresensiForCurrent({ client, store: local, clock, timeZone: timeZone() }, target, courseId, force);


  const handle = (message: Message): Promise<unknown> | null => {
    switch (message.type) {
      case 'status/get':
        return status();
      // Local only: counts the open for the "baru" markers. No request.
      // With "Pantau tugas baru" on, opening the popup also checks once (runSync skips it
      // when the last check is younger than 2 minutes); the popup shows stored data at once.
      case 'dashboard/opened':
        return onDashboardOpened().catch(() => ({ ok: false }));
      case 'update/apply':
        return applyUpdate();
      case 'popup/opened':
        return noteReturn(local, clock.now())
          .then(countOpen)
          .then(() => bumpUsage(local, today(), 'popupOpens'))
          .then(async () => {
            if (watchInForce(await readExtensionWatch(local), await readRemoteConfig(local)).on) void sync('popup');
          })
          .then(status);
      case 'watch/set':
        return setWatch(message.enabled);
      case 'sync/request':
        // A request that arrives while a cycle runs shares that cycle's result.
        return sync(message.trigger, message.forceCourseList ?? false);
      case 'account/useNew':
        return useNew();
      case 'account/defer':
        return deferAccount();
      case 'data/wipeAll':
        return wipeAll();
      case 'notify/test':
        return sendTestNotification();
      case 'presensi/refresh':
        return refreshPresensi(message.target, message.courseId ?? null, message.force);
      // Writes to SIKOLA, each from the user's own tap (owner decision 9 Dec 2026).
      case 'task/doneSettled':
        return completionToSikola({ writer: client, store: local, clock }, message.eventId, message.done);
      case 'note/opened':
        return markNotificationReadOnSikola({ writer: client, store: local, clock }, message.entryId);
      case 'own/changed':
        // One task at a time, in order: never two writes at once.
        return message.changes.reduce<Promise<OwnCalendarResult[]>>(
          (done, [was, now]) => done.then(async (results) => [...results, await ownTaskToSikolaCalendar({ writer: client, store: local, clock }, was, now)]),
          Promise.resolve([]),
        );
      case 'task/handInStep':
        return awake(sendStepForCurrent({ writer: client, store: local, clock }, message.cmid, message.step));
      // "Lihat nilai": one GET of the assignment page, only on the user's tap, through the same client.
      case 'task/grade':
        return taskGradeForCurrent({ client, store: local, clock }, message.cmid, message.again);
      case 'task/details':
        return taskDetailsForCurrent({ client, store: local, clock }, message.cmid);
      case 'material/file':
        return materialFileForCurrent({ client, store: local }, message.cmid);
      case 'course/grades':
        return courseGradesForCurrent({ client, store: local, clock }, message.courseId, message.again);
      case 'grades/sweep':
        return gradeSweep({ client, store: local, clock }, SWEEP_OPEN);
      case 'neosia/enable':
        return enableModule(neosia);
      case 'neosia/disable':
        return disableModule(neosia).then(() => ({ ok: true }));
      case 'sipakamase/enable':
        return sipakamase.enable();
      case 'sipakamase/disable':
        return sipakamase.disable();
      case 'sipakamase/refresh':
        return sipakamase.refresh();
      case 'neosia/refresh':
        // From a click only: the pages in one new tab, watched for their data.
        return openNeosia(message.page).then((ok) => ({ ok }));
      default:
        return null;
    }
  };

  // ---------- Listeners (registered synchronously) ----------

  browser.runtime.onInstalled.addListener((details) => {
    void ensureAlarms();
    runReminders();
    if (details.reason === 'install') void browser.tabs.create({ url: browser.runtime.getURL(ONBOARDING_PAGE) });
    if (details.reason === 'update') {
      void openWhatsNewIfNeeded().then(async (shown) => {
        await local.remove(UPDATE_READY_KEY);
        // "Muat ulang" closed the dashboard with everything else of the old version.
        if ((await local.get<boolean>(REOPEN_KEY)) && !shown) await browser.tabs.create({ url: browser.runtime.getURL('/dashboard.html') });
        await local.remove(REOPEN_KEY);
      });
    }
  });

  /**
   * After an update, someone who finished onboarding never repeats it. Only
   * when there is something new (or the privacy notice changed) do they see
   * one short "Yang baru di Sulo" screen.
   */
  async function openWhatsNewIfNeeded(): Promise<boolean> {
    const userId = await currentUser(local);
    if (userId === null) return false;
    const completed = (await readUser(local, userId, 'onboarding')).completedAt !== null;
    const read = (await local.get<{ version: number }>(NOTICE_KEY))?.version ?? 0;
    if (!completed) return false;
    if (pendingWhatsNew(WHATS_NEW, read, completed).length > 0 || read < NOTICE_VERSION) {
      await browser.tabs.create({ url: browser.runtime.getURL(`${ONBOARDING_PAGE}#whats-new`) });
      return true;
    }
    return false;
  }

  browser.runtime.onStartup.addListener(() => {
    void ensureAlarms();
    void updateBadge();
    runReminders();
    void scheduleCatchup('startup');
  });

  browser.idle.setDetectionInterval(IDLE_THRESHOLD_SEC);
  browser.idle.onStateChanged.addListener((state) => {
    if (state === 'active') void scheduleCatchup('idle');
  });

  browser.alarms.onAlarm.addListener((alarm) => {
    if (alarm.name === SYNC_ALARM) void sync('background');
    if (alarm.name === WATCH_ALARM) void sync('watch');
    if (alarm.name === SIPAKAMASE_ALARM) void sipakamase.keep();
    if (alarm.name.startsWith(CATCHUP_ALARM_PREFIX)) {
      const trigger = alarm.name.slice(CATCHUP_ALARM_PREFIX.length) as SyncTrigger;
      if (CATCHUP_TRIGGERS.has(trigger)) void sync(trigger);
    }
    if (alarm.name === BADGE_ALARM) {
      void updateBadge();
      void checkIdle();
    }
    if (alarm.name === NOTIFY_ALARM) runReminders();
  });

  browser.storage.onChanged.addListener((changes, area) => {
    if (area !== 'local') return;
    const keys = Object.keys(changes);
    if (keys.some((k) => k.endsWith(':taskState') || k.endsWith(':courses') || k === 'global:session' || k === ACCOUNT_PENDING_KEY)) void updateBadge();
    // Another account appeared (or a third one): the stored account's
    // notifications leave the screen; reminders pause (runNotifyCycle).
    const pendingChange = changes[ACCOUNT_PENDING_KEY];
    if (pendingChange?.newValue && (pendingChange.newValue as AccountPending).userId !== (pendingChange.oldValue as AccountPending | undefined)?.userId) {
      void clearAllNotifications();
    }
    if ('global:remoteConfig' in changes || EXTENSION_WATCH_KEY in changes || IDLE_PAUSE_KEY in changes) void ensureAlarms();
    if ('global:remoteConfig' in changes) void sipakamase.ensureAlarm();
    if (keys.some((k) => REMINDER_INPUTS.test(k) || k === SIPAKAMASE_NEWS_KEY)) runReminders();
    const account = changes[CURRENT_USER_KEY];
    if (account && account.oldValue !== undefined && account.oldValue !== account.newValue) void onAccountChanged();
  });

  /**
   * The account changed: every notification on screen belongs to the previous
   * account (the new one has shown none yet), so all are cleared. Keys left
   * behind by a late write are removed too.
   */
  const onAccountChanged = async () => {
    await sessionAge?.newSession();
    await clearAllNotifications();
    await pruneOrphanUserKeys(local);
  };

  // A NEOSIA permission removed in Chrome's settings turns the module off and deletes its data.
  browser.permissions.onRemoved.addListener(reconcileNeosia);
  // The same for Sipakamase.
  browser.permissions.onRemoved.addListener(() => void sipakamase.reconcile());

  browser.notifications.onClicked.addListener((id) => void onNotificationClick(id));

  // A SIKOLA tab finished loading. The host permission alone gives the URL of
  // SIKOLA tabs (no "tabs" permission); other tabs come without a URL and
  // are ignored here, before any storage read.
  browser.tabs.onUpdated.addListener((_tabId, change, tab) => {
    if (change.status !== 'complete' || !isSignedInSikolaPage(tab.url)) return;
    onRelogin({ kind: 'page', url: tab.url });
  });
  browser.notifications.onButtonClicked.addListener((id, index) => void onNotificationButton(id, index));

  // Every time the worker wakes up, recompute: an alarm may have been missed
  // while the browser was closed or the computer slept. Orphaned keys from an
  // earlier account are removed first.
  void pruneOrphanUserKeys(local).then(runReminders);
  // The first run of this version here: whether Sulo was already in use decides when feedback is asked for (feedback/ask.ts).
  void noteStart(local, clock.now()).catch(() => undefined);
  reconcileNeosia();
  void sipakamase.reconcile();
  // Endpoints dropped from the allowlist leave no data behind.
  void pruneUnlistedSnapshots(local).catch(() => undefined);

  browser.runtime.onMessage.addListener((raw, sender, sendResponse) => {
    const extensionId = browser.runtime.id;
    const extensionOrigin = browser.runtime.getURL('/').replace(/\/+$/, '');
    if (sender.id !== extensionId) return false;
    const parsed = messageSchema.safeParse(raw);
    if (!parsed.success) return false;
    const message = parsed.data;

    if (message.type === 'sesskey/found') {
      if (!isContentScriptOn(sender, extensionId, SIKOLA_ORIGIN)) return false;
      // While another account is detected, a new sesskey may run one
      // session-only check (at most every 10 minutes, lib/account/pending.ts).
      // Whether the session had expired, read before the sesskey clears that.
      let wasExpired = false;
      void readSession(local)
        .then((s) => void (wasExpired = s.state === 'EXPIRED'))
        .then(getSesskey)
        .then((previous) => (previous !== null && previous !== message.sesskey ? sessionAge?.newSession() : undefined))
        .then(() => session.set(SESSKEY_KEY, message.sesskey))
        .then(() => onSesskeyReceived(local, clock))
        .then(updateBadge)
        .then(async () => {
          if (await readPending(local)) await sync('sesskey');
          else onRelogin({ kind: 'sesskey', wasExpired });
        });
      return false;
    }
    if (message.type === 'neosia/capture') {
      // Only the bridge on a NEOSIA page; anything else is dropped unread.
      if (!isContentScriptOn(sender, extensionId, NEOSIA_APP_ORIGIN)) return false;
      onNeosiaCapture(message.capture, sender.tab?.id);
      return false;
    }
    if (message.type === 'sipakamase/passive') {
      // Only the reader on a Sipakamase page; validated again before anything is stored.
      if (!isContentScriptOn(sender, extensionId, SIPAKAMASE_ORIGIN)) return false;
      void sipakamase.passive(message.message);
      return false;
    }
    if (message.type === 'presensi/seenCmid') {
      if (!isContentScriptOn(sender, extensionId, SIKOLA_ORIGIN)) return false;
      // Only for the current account, and never while another one is detected.
      void (async () => {
        const userId = await currentUser(local);
        if (userId !== null && !(await readPending(local))) await recordSeenCmid(local, userId, message.cmid);
      })().catch(() => undefined);
      return false;
    }
    if (message.type === 'session/loggedOut') {
      if (!isContentScriptOn(sender, extensionId, SIKOLA_ORIGIN)) return false;
      void onLoggedOutPage();
      return false;
    }

    // Extension pages may be the popup (no tab) or a page opened in a tab
    // (the recorder, onboarding), so the origin decides, not the tab.
    if (!isExtensionPageSender(sender, extensionId, extensionOrigin)) return false;
    const work = handle(message);
    if (!work) return false;
    work.then(sendResponse, () => sendResponse(null));
    return true; // keep the channel open for the async response
  });

  // Development builds only. The condition is a build-time constant, so other
  // builds drop this branch and the whole lib/dev module with it
  // (checked by scripts/check-no-dev-code.mjs after every build).
  if (import.meta.env.MODE === 'development') {
    void import('@/lib/dev/background-dev').then(({ installDevTools }) =>
      installDevTools({
        client,
        clock,
        store: local,
        origin: SIKOLA_ORIGIN,
        runRemindersAt,
        isExtensionPage: (sender) => isExtensionPageSender(sender, browser.runtime.id, browser.runtime.getURL('/').replace(/\/+$/, '')),
        isNeosiaPage: (sender) => isContentScriptOn(sender, browser.runtime.id, NEOSIA_APP_ORIGIN),
      }),
    );
  }
});
