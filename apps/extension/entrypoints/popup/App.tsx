import { useCallback, useEffect, useRef, useState } from 'react';
import { sikolaUrl } from '@sulo/core/links';
import { browser } from 'wxt/browser';
import { I18nProvider } from '@sulo/ui/i18n';
import { Opening } from '@/components/popup/Opening';
import { PopupView } from '@/components/popup/PopupView';
import { createBrowserStore } from '@/src/platform/store';
import { systemClock } from '@sulo/core/clock';
import { formatCopyList, type CopyScope } from '@sulo/core/format/copy-list';
import { taskCalendarUrl } from '@sulo/core/format/gcal';
import { messagesFor, resolveLocale } from '@sulo/core/i18n';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import type { Message } from '@/lib/messages';
import { DAILY_BUDGET, DAILY_CALL_BUDGET } from '@sulo/core/moodle/limits';
import { refreshFeedback } from '@sulo/core/view/refresh-feedback';
import { undoDone } from '@sulo/core/tasks/done-undo';
import type { SyncOutcome } from '@sulo/core/types';
import { readRequestLog } from '@sulo/core/net/request-log';
import type { RequestLogEntry } from '@sulo/core/net/scheduler';
import { DEFAULT_PREFS, readPrefs, type Prefs, type Theme } from '@sulo/core/prefs';
import { currentUser, readUser, writeUser, type UserData } from '@sulo/core/storage';
import { setDone, setSnooze } from '@sulo/core/tasks/local-state';
import { loadPopupInput } from '@sulo/core/view/load';
import { withSeen } from '@sulo/core/view/news-page';
import { loadPopupContext, NO_CONTEXT, type PopupContext } from '@sulo/core/view/popup-load';
import { buildPopupView, type PopupView as View, type TaskRow } from '@sulo/core/view/popup-view';
import { MascotScopeContext } from '@sulo/ui/mascot/context';
import { WelcomeBack } from '@/components/WelcomeBack';
import { applyLook, mascotScope, rememberTheme } from '@/lib/ui/theme';
import { routeHash } from '@sulo/core/dashboard/routes';
import { loadNotices, type Notices } from '@sulo/core/view/notices';
import { themeSky, type ThemeSky } from '@/lib/theme-pictures';
import { bumpUsage } from '@sulo/core/stats/usage';
import { localParts } from '@sulo/core/reminders/zoned';

// Popup container: renders from stored data only. Opening the popup never
// sends a request to SIKOLA or anywhere else; only "Perbarui" asks the
// service worker to sync (docs/ATURAN-REQUEST.md).

const local = createBrowserStore(browser.storage.local);
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;
// Technical info (request counts, the request log) is for development builds only, never testers (M5a.4).
const isDev = import.meta.env.MODE === 'development';
const uiLanguage = browser.i18n.getUILanguage();

const send = async (message: Message): Promise<unknown> => {
  try {
    return await browser.runtime.sendMessage(message);
  } catch {
    return null;
  }
};

/**
 * Development builds only: one core_session_time_remaining call, to check
 * that Sulo's batches do not extend the SIKOLA session (nosessionupdate).
 * The condition is a build-time constant, so other builds drop the message.
 */
const probeSession = (m: ReturnType<typeof messagesFor>): (() => Promise<string>) | undefined =>
  import.meta.env.MODE === 'development'
    ? async () => {
        const result = (await browser.runtime.sendMessage({ type: 'dev/session/probe' }).catch(() => null)) as
          | { kind: 'ok'; timeremaining: number }
          | { kind: 'failed'; reason: string }
          | null;
        // Dev wording is imported here only, inside the development branch.
        const w = (await import('@/lib/i18n/dev')).DEV_WORDS[m.intl.startsWith('id') ? 'id' : 'en'].dev;
        if (result?.kind === 'ok') return w.probeResult(Math.floor(result.timeremaining / 60));
        return w.probeFailed(result?.kind === 'failed' ? result.reason : 'no answer');
      }
    : undefined;

export default function App({ startedAt, theme }: { startedAt: number; /** The one chosen last time, until the settings are read. */ theme: Theme }) {
  const [view, setView] = useState<View | null>(null);
  const [context, setContext] = useState<PopupContext>(NO_CONTEXT);
  const [failed, setFailed] = useState(false);
  const [never, setNever] = useState(false);
  const [user, setUser] = useState<UserData | null>(null);
  const [prefs, setPrefs] = useState<Prefs>(DEFAULT_PREFS);
  const [now, setNow] = useState(systemClock.now());
  const [celebrate, setCelebrate] = useState(0);
  const [notices, setNotices] = useState<Notices | undefined>();
  const [sky, setSky] = useState<ThemeSky | null>(null);
  const [note, setNote] = useState<string | null>(null);
  const [openMs, setOpenMs] = useState<number | null>(null);
  const [requestLog, setRequestLog] = useState<RequestLogEntry[]>([]);
  const measured = useRef(false);
  const noteTimer = useRef(0);

  const locale = resolveLocale(prefs.locale, uiLanguage);
  const m = messagesFor(locale);

  const reload = useCallback(async () => {
    const [input, stored, permission] = await Promise.all([
      loadPopupInput(local, systemClock, timeZone),
      readPrefs(local),
      browser.notifications.getPermissionLevel().catch(() => 'granted' as const),
    ]);
    // Nothing of an account that is set aside is read.
    const around = await loadPopupContext(local, input.accountPending ? null : input.user, stored.privacyMode, input.now, timeZone);
    const version = browser.runtime.getManifest().version;
    const [told, other] = await Promise.all([loadNotices(local, input.remoteConfig, version, input.now), themeSky(input.remoteConfig.themes, localParts(input.now, timeZone).dateKey, 'popup')]);
    setNotices(told);
    setSky(other);
    setPrefs(stored);
    applyLook(document.documentElement, stored);
    rememberTheme(stored.theme);
    setNow(input.now);
    setContext(around);
    setUser(input.accountPending ? null : input.user);
    setNever(input.user?.tasks.length === 0);
    if (isDev) setRequestLog(await readRequestLog(local));
    setView(
      buildPopupView({
        ...input,
        online: navigator.onLine,
        messages: messagesFor(resolveLocale(stored.locale, uiLanguage)),
        notificationsAllowed: permission !== 'denied',
      }),
    );
  }, []);

  useEffect(() => {
    // Only local work: the "baru" markers count popup opens. No sync.
    const read = () =>
      reload().then(
        () => setFailed(false),
        (error: unknown) => {
          console.error('Sulo: the popup could not read its data', error);
          setFailed(true);
        },
      );
    void read().then(() => send({ type: 'popup/opened' }));
    const onChange = (_changes: unknown, area: string) => {
      if (area === 'local') void read();
    };
    const onNetwork = () => void read();
    browser.storage.onChanged.addListener(onChange);
    window.addEventListener('online', onNetwork);
    window.addEventListener('offline', onNetwork);
    return () => {
      browser.storage.onChanged.removeListener(onChange);
      window.removeEventListener('online', onNetwork);
      window.removeEventListener('offline', onNetwork);
    };
  }, [reload]);

  useEffect(() => {
    if (view && !measured.current) {
      measured.current = true;
      setOpenMs(Math.round(performance.now() - startedAt));
    }
  }, [view, startedAt]);

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  if (!view) {
    const dashboard = () => void browser.tabs.create({ url: browser.runtime.getURL('/dashboard.html') });
    return <Opening now={now} timeZone={timeZone} theme={theme} locale={locale} failed={failed} onOpenDashboard={dashboard} />;
  }

  const flash = (text: string) => {
    setNote(text);
    // A second message gets its full time too.
    window.clearTimeout(noteTimer.current);
    noteTimer.current = window.setTimeout(() => setNote(null), 2500);
  };

  const onDone = async (eventId: number) => {
    const userId = await currentUser(local);
    if (userId === null) return;
    const state = await readUser(local, userId, 'taskState');
    await writeUser(local, userId, 'taskState', setDone(state, eventId, true));
    await bumpUsage(local, localParts(systemClock.now(), timeZone).dateKey, 'tasksMarkedDone');
    if (view.pendingCount === 1) setCelebrate((n) => n + 1);
  };

  const onUndo = async (eventId: number) => {
    const userId = await currentUser(local);
    if (userId === null) return;
    const state = await readUser(local, userId, 'taskState');
    await writeUser(local, userId, 'taskState', undoDone(state, eventId));
  };

  const onCopy = async (scope: CopyScope) => {
    await navigator.clipboard.writeText(formatCopyList(view.copyItems, scope, now, timeZone, m));
    flash(popupWords(locale).copied[scope]);
  };

  const onSeen = async (ids: string[], seen: boolean) => {
    const userId = await currentUser(local);
    if (userId === null) return;
    await writeUser(local, userId, 'changes', withSeen(await readUser(local, userId, 'changes'), new Set(ids), seen));
  };

  const onSnooze = async (eventId: number, until: number | null) => {
    const userId = await currentUser(local);
    if (userId === null) return;
    const state = await readUser(local, userId, 'taskState');
    await writeUser(local, userId, 'taskState', setSnooze(state, eventId, until));
  };

  // A link opened by the user's click. Sulo sends nothing to Google.
  const onAddToCalendar = (row: TaskRow) => {
    if (row.dueAt === null) return;
    const url = taskCalendarUrl({ name: row.name, courseName: row.courseName, dueAt: row.dueAt, url: row.url }, m.popup.row.calendarDetails);
    void browser.tabs.create({ url });
  };

  const onReport = async () => {
    // Diagnostic text without personal data, for the tester to send to the maintainer.
    const outcome = (await local.get<{ lastOutcome?: { status: string; where?: string; code?: string } }>('global:syncStatus'))?.lastOutcome;
    const info = `Sulo ${browser.runtime.getManifest().version}: ${outcome?.status ?? '-'} ${outcome?.where ?? outcome?.code ?? ''} (${new Date().toISOString().slice(0, 16)})`;
    await navigator.clipboard.writeText(info.trim());
    flash(m.banner.reportCopied);
  };

  return (
    <I18nProvider locale={locale}>
      <MascotScopeContext.Provider value={mascotScope(prefs.animation)}>
      <PopupView
        view={view}
        now={now}
        timeZone={timeZone}
        dueFormat={prefs.dueFormat}
        reminders={prefs.reminders}
        theme={prefs.theme}
        context={context}
        notices={notices}
        sky={sky}
        never={never}
        celebrate={celebrate}
        note={note}
        dev={isDev ? { openMs, budgetLimit: DAILY_BUDGET, callLimit: DAILY_CALL_BUDGET, requestLog, onProbeSession: probeSession(m) } : null}
        onDone={(e) => void onDone(e)}
        onUndo={(e) => void onUndo(e)}
        onNewsOpened={(entryId) => void send({ type: 'note/opened', entryId })}
        onOpenUrl={(url) => void browser.tabs.create({ url })}
        onAddToCalendar={onAddToCalendar}
        onRefresh={async () => {
          const outcome = (await send({ type: 'sync/request', trigger: 'manual' })) as SyncOutcome | null;
          return refreshFeedback(outcome, view.lastSyncAt, Math.floor(Date.now() / 1000)) === 'up-to-date';
        }}
        onCopy={(s) => void onCopy(s)}
        onOpenOnboarding={(hash = '') => void browser.tabs.create({ url: browser.runtime.getURL(`/onboarding.html${hash}`) })}
        // Shown only on the expired-session line: the login page.
        onOpenSikola={() => void browser.tabs.create({ url: sikolaUrl('expired') })}
        onReport={() => void onReport()}
        onOpenPrivacy={() => void browser.tabs.create({ url: browser.runtime.getURL('/privacy.html') })}
        onSnooze={(eventId, until) => void onSnooze(eventId, until)}
        onSeen={(ids, seen) => void onSeen(ids, seen)}
        onUseNewAccount={() => void send({ type: 'account/useNew' }).then(() => window.close())}
        onDeferAccount={() => void send({ type: 'account/defer' })}
        onOpenDashboard={(hash) => void browser.tabs.create({ url: browser.runtime.getURL(`/dashboard.html${hash}`) })}
        store={local}
      />
      {user && view.onboarded && !notices?.required && (
        <WelcomeBack
          store={local}
          user={user}
          view={view}
          now={now}
          timeZone={timeZone}
          onRefresh={() => send({ type: 'sync/request', trigger: 'manual' })}
          onGo={(act) => void browser.tabs.create({ url: act === 'signIn' ? sikolaUrl('expired') : browser.runtime.getURL(`/dashboard.html${routeHash(act === 'news' ? 'kabar' : 'tugas')}`) })}
        />
      )}
      </MascotScopeContext.Provider>
    </I18nProvider>
  );
}
