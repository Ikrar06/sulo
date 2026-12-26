import React, { useCallback, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { sikolaUrl } from '@sulo/core/links';
import ReactDOM from 'react-dom/client';
import { browser } from 'wxt/browser';
import { Connect, Reading, type ConnectPhase, type Rest } from '@/components/onboarding/Connect';
import { Courses, ManageCourses } from '@/components/onboarding/Courses';
import { Frame } from '@/components/onboarding/Frame';
import { Intro, WhyWindow } from '@/components/onboarding/Intro';
import { AccountChanged, NothingChanged, OtherAccount, Saved, WhatsNew } from '@/components/onboarding/Others';
import { move } from '@/components/onboarding/move';
import { Look, Name, Remind } from '@/components/onboarding/Questions';
import { Ready } from '@/components/onboarding/Ready';
import { useOptionalAccounts } from '@/components/onboarding/accounts';
import { climbOf } from '@/components/dashboard/submit/climb';
import { ONBOARDING_STAGES_KEY, type OnboardingStages } from '@sulo/core/onboarding/stages';
import { ACCOUNT_PENDING_KEY, readPending } from '@sulo/core/account/pending';
import { accountStatus, decideOnboardingMode, resumeStep, SETUP_PROGRESS_KEY, setupStatus, type OnboardingMode } from '@sulo/core/account/state';
import { createBrowserStore } from '@/src/platform/store';
import { systemClock } from '@sulo/core/clock';
import { I18nProvider, useI18n } from '@sulo/ui/i18n';
import { messagesFor, resolveLocale, type Locale, type Messages } from '@sulo/core/i18n';
import { readPrefs, writePrefs, type Prefs, type Theme } from '@sulo/core/prefs';
import type { Message } from '@/lib/messages';
import { readSession } from '@sulo/core/moodle/session';
import { isBackingOff, readBackoff } from '@sulo/core/moodle/backoff';
import { BUDGET_KEY, restKind } from '@sulo/core/moodle/budget';
import type { BudgetState } from '@sulo/core/types';
import { isValidSesskey } from '@sulo/core/sesskey';
import { CURRENT_USER_KEY, currentUser, NOTICE_KEY, NOTICE_VERSION, readUser, writeUserIfCurrent } from '@sulo/core/storage';
import { hasCourseChanges, mergeDraft, toggleDraft } from '@sulo/core/onboarding/course-draft';
import { nextStep, ONBOARDING_STEPS, visibleSteps, type M2StepId } from '@sulo/core/onboarding/flow';
import { pendingWhatsNew, WHATS_NEW, type WhatsNewEntry } from '@sulo/core/onboarding/whats-new';
import { loadPopupInput } from '@sulo/core/view/load';
import { buildPopupView, type PopupView } from '@sulo/core/view/popup-view';
import { barStands, besideQuestion, failedReason, readyLine, savedQuestion, type Question } from '@sulo/core/view/setup-page';
import { skyMood } from '@sulo/core/dashboard/sky-mood';
import { setupWords, type FailedReason } from '@sulo/core/i18n/ext2-setup';
import type { CourseId, CourseRecord, SyncOutcome } from '@sulo/core/types';
import '@/assets/tailwind.css';
import { installInputModality } from '@/lib/ui/input-modality';
import { MascotScopeContext } from '@sulo/ui/mascot/context';
import { applyLook, applyTheme, mascotScope } from '@/lib/ui/theme';
import { useDark } from '@/lib/ui/use-dark';

// The setup page in a full tab: one flow, four modes (lib/account/state.ts):
// - first-run: resumes at the last step reached (global:setupProgress)
// - manage-courses (#courses): "Mata kuliahmu", no steps, the cached list
//   plus "Segarkan daftar", saved only on "Simpan"
// - switch-account (#switch-account): starts at the connect step
// - whats-new: one short screen after an update
// While another SIKOLA account is detected, it shows the same two choices as
// the popup instead.

// Focus rings for keyboard users only (see assets/tailwind.css).
installInputModality(document, document.documentElement);

const local = createBrowserStore(browser.storage.local);
const session = createBrowserStore(browser.storage.session);
type Screen = M2StepId | Question | 'whats-new' | 'mismatch' | 'saved' | 'no-changes';
/** The first reading takes at least this long, so its page can be read. */
const CONNECTED_PAUSE_MS = 900;
/** "Tersambung" shows this long before "Menyiapkan Sulo". */
const CONNECTED_SHOWN_MS = 600;
/** "Tidak ada perubahan" stays this long before the tab closes. */
const NO_CHANGES_MS = 1100;
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone;

const sendMessage = async <T,>(message: Message): Promise<T | null> => {
  try {
    return ((await browser.runtime.sendMessage(message)) as T) ?? null;
  } catch {
    return null;
  }
};

const outcomeText = (o: SyncOutcome | null, m: Messages): string => {
  if (!o) return m.unexpectedError;
  switch (o.status) {
    case 'session_expired':
    case 'invalid_sesskey':
      return m.result.session_expired;
    case 'offline':
      return m.result.offline;
    case 'server_error':
      return m.result.server_error;
    case 'parser_broken':
      return m.result.parser_broken;
    case 'sikola_action_needed':
      return m.result.sikola_action_needed;
    case 'skipped':
      if (o.reason === 'BUSY') return m.popup.updating;
      return o.reason === 'BUDGET_EXHAUSTED' ? m.result.budget_exhausted : o.reason === 'DISABLED_REMOTELY' ? m.result.disabled_remotely : m.result.no_sesskey;
    default:
      return '';
  }
};

function App({ start, onLocale }: { start: Prefs; onLocale: (locale: Locale) => void }) {
  const { m, locale } = useI18n();
  const [prefs, setPrefs] = useState(start);
  const { theme } = prefs;
  /** Counts at once and is stored. */
  const choose = (patch: Partial<Prefs>) => {
    setPrefs((p) => ({ ...p, ...patch }));
    void writePrefs(local, patch);
  };
  // The hour it was opened: the sky stays as it was found.
  const [now] = useState(() => systemClock.now());
  const mood = skyMood(now, timeZone, useDark(theme));
  const [mode, setMode] = useState<OnboardingMode | null>(null);
  const [screen, setScreen] = useState<Screen | null>(null);
  const [completed, setCompleted] = useState(false);
  const [noticeRead, setNoticeRead] = useState(0);
  const [whatsNew, setWhatsNew] = useState<WhatsNewEntry[]>([]);
  const [connect, setConnect] = useState<ConnectPhase | 'failed'>('checking');
  const [failed, setFailed] = useState<FailedReason>('sikola');
  // After a failure SIKOLA is left alone until then (moodle/backoff.ts); a press before that would send nothing.
  const [until, setUntil] = useState<number | null>(null);
  // The request limits stopped the setup before SIKOLA answered: a pause with its end, or the day's limit.
  const [rest, setRest] = useState<Rest | null>(null);
  // The stored list and the draft the user edits; only "Simpan" writes.
  const [storedCourses, setStoredCourses] = useState<CourseRecord[]>([]);
  const [courses, setCourses] = useState<CourseRecord[]>([]);
  // What the reading found, for "Semua siap".
  const [listed, setListed] = useState<PopupView | null>(null);
  const [saving, setSaving] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [manageNote, setManageNote] = useState<string | null>(null);
  const [doneNote, setDoneNote] = useState<string | null>(null);
  // The account this tab works for, once its courses are loaded. Every write
  // checks it is still the active account (compare-and-set); otherwise the
  // tab stops and asks to reload instead of writing into another account.
  const [ownerId, setOwnerId] = useState<number | null>(null);
  const [accountChanged, setAccountChanged] = useState(false);
  const connecting = useRef(false);
  // "Kenapa aman?", and the first reading's real stages with the counts they found.
  const [whyOpen, setWhyOpen] = useState(false);
  const [stages, setStages] = useState<OnboardingStages['stages']>([]);
  const [counts, setCounts] = useState({ tasks: 0, courses: 0 });

  const steps = visibleSteps(ONBOARDING_STEPS, { completed, mode: mode === 'switch-account' ? 'switch-account' : 'first-run' });
  const switching = mode === 'switch-account';
  const accounts = useOptionalAccounts(sendMessage);

  const loadCourses = useCallback(async () => {
    const userId = await currentUser(local);
    if (userId !== null) {
      const list = await readUser(local, userId, 'courses');
      setOwnerId(userId);
      setStoredCourses(list);
      setCourses(list);
    }
  }, []);

  // Another account became active (logged in on SIKOLA in another tab), or
  // another account was detected while this one is stored.
  useEffect(() => {
    const onChange = (changes: Record<string, { newValue?: unknown }>, area: string) => {
      if (area !== 'local') return;
      const account = changes[CURRENT_USER_KEY];
      if (account && ownerId !== null && account.newValue !== ownerId) setAccountChanged(true);
      if (changes[ACCOUNT_PENDING_KEY]?.newValue) setScreen('mismatch');
    };
    browser.storage.onChanged.addListener(onChange);
    return () => browser.storage.onChanged.removeListener(onChange);
  }, [ownerId]);

  // Which mode, and where it starts.
  useEffect(() => {
    void (async () => {
      const read = (await local.get<{ version: number }>(NOTICE_KEY))?.version ?? 0;
      const userId = await currentUser(local);
      const done = userId !== null && (await readUser(local, userId, 'onboarding')).completedAt !== null;
      const hasCourses = userId !== null && (await readUser(local, userId, 'courses')).length > 0;
      const entries = pendingWhatsNew(WHATS_NEW, read, done);
      const account = accountStatus({ hasUser: userId !== null, session: (await readSession(local)).state, pending: await readPending(local) });
      const next = decideOnboardingMode({
        hash: location.hash,
        account,
        setup: setupStatus({ hasUser: userId !== null, completedAt: done ? 0 : null }),
        hasCourses,
        whatsNew: entries.length > 0 || read < NOTICE_VERSION,
      });
      setNoticeRead(read);
      setCompleted(done);
      setWhatsNew(entries);
      // The questions were still open when the tab was closed: they go on, unless something else was asked for.
      const question = savedQuestion((await local.get<{ step: string }>(SETUP_PROGRESS_KEY))?.step ?? null);
      if (question && next === 'manage-courses' && location.hash === '') {
        await loadCourses();
        setMode('first-run');
        return setScreen(question);
      }
      setMode(next);
      if (next === 'mismatch') return setScreen('mismatch');
      if (next === 'whats-new') return setScreen('whats-new');
      if (next === 'switch-account') return setScreen('connect');
      if (next === 'manage-courses') {
        await loadCourses();
        return setScreen('courses');
      }
      const saved = (await local.get<{ step: M2StepId }>(SETUP_PROGRESS_KEY))?.step ?? null;
      const start = resumeStep({ saved, noticeRead: read >= NOTICE_VERSION, hasUser: userId !== null, hasCourses });
      if (start === 'courses') await loadCourses();
      setScreen(start);
    })();
  }, [loadCourses]);

  // First-run remembers the step it reached, so closing the tab resumes there.
  useEffect(() => {
    if (mode !== 'first-run' || screen === null || (savedQuestion(screen) === null && screen !== 'intro' && screen !== 'connect' && screen !== 'courses')) return;
    void local.set(SETUP_PROGRESS_KEY, { step: screen });
  }, [mode, screen]);

  // Setup is thrifty (docs/ATURAN-REQUEST.md): at most one automatic sync
  // per onboarding session, none after a success, and data younger than 5
  // minutes is reused (runSync answers FRESH without a request). A new
  // sesskey only retries after the session was gone, once per sesskey.
  // "Coba lagi" still syncs, subject to single-flight and the budget.
  const synced = useRef(false);
  const autoTriedFor = useRef<string | null | undefined>(undefined);

  const tryConnect = useCallback(
    async (reason: 'auto' | 'retry') => {
      if (connecting.current || synced.current) return;
      const sesskey = await session.get<string>('sesskey');
      const key = isValidSesskey(sesskey) ? sesskey : null;
      if (reason === 'auto') {
        if (autoTriedFor.current !== undefined && autoTriedFor.current === key) return;
        // Without a sesskey, one automatic try is enough (it may fetch /my/ once per 6 hours).
        if (autoTriedFor.current !== undefined && key === null) return;
        autoTriedFor.current = key;
      }
      connecting.current = true;
      setRest(null);
      setConnect(key ? 'connected' : 'checking');
      const [outcome] = await Promise.all([
        sendMessage<SyncOutcome>({ type: 'sync/request', trigger: 'onboarding' }),
        new Promise((r) => window.setTimeout(r, key ? CONNECTED_PAUSE_MS : 0)),
      ]);
      connecting.current = false;
      const fresh = outcome?.status === 'skipped' && outcome.reason === 'FRESH';
      if (outcome?.status === 'account_mismatch') {
        setScreen('mismatch');
      } else if (outcome?.status === 'ok' || fresh) {
        synced.current = true;
        setConnect('connected');
        await loadCourses();
        setScreen('courses');
      } else if (
        outcome?.status === 'session_expired' ||
        outcome?.status === 'invalid_sesskey' ||
        (outcome?.status === 'skipped' && (outcome.reason === 'NO_SESSKEY' || outcome.reason === 'SESSION_EXPIRED'))
      ) {
        setConnect('need_login');
      } else {
        if (outcome?.status === 'skipped' && outcome.reason === 'BUDGET_EXHAUSTED') {
          // Which limit refused it (moodle/budget.ts): the loop guard's pause ends at a known time, the day's at midnight.
          const budget = await local.get<BudgetState>(BUDGET_KEY);
          const now = Math.floor(Date.now() / 1000);
          setRest(budget && restKind(budget, now) === 'short' && budget.pausedUntil !== undefined ? { kind: 'short', until: budget.pausedUntil } : { kind: 'day' });
        }
        const wait = await readBackoff(local);
        setUntil(isBackingOff(wait, systemClock.now()) ? wait.nextAllowedAt : null);
        setFailed(failedReason(outcome));
        setConnect('failed');
      }
    },
    [loadCourses],
  );

  // The connect step notices a fresh sesskey from the content script without a reload.
  useEffect(() => {
    if (screen !== 'connect') return;
    void tryConnect('auto');
    const onChange = (changes: Record<string, unknown>, area: string) => {
      if (area === 'session' && 'sesskey' in changes) void tryConnect('auto');
    };
    browser.storage.onChanged.addListener(onChange);
    return () => browser.storage.onChanged.removeListener(onChange);
  }, [screen, tryConnect]);

  // "Menyiapkan Sulo": the setup sync's stages as the background stores them, and what they found.
  useEffect(() => {
    if (screen !== 'connect') return;
    const onChange = (changes: Record<string, { newValue?: unknown }>, area: string) => {
      if (area !== 'session' || !(ONBOARDING_STAGES_KEY in changes)) return;
      const next = (changes[ONBOARDING_STAGES_KEY]!.newValue as OnboardingStages | undefined)?.stages ?? [];
      setStages(next);
      void (async () => {
        const userId = await currentUser(local);
        if (userId === null) return;
        const [tasks, list] = await Promise.all([readUser(local, userId, 'tasks'), readUser(local, userId, 'courses')]);
        setCounts({ tasks: tasks.filter((t) => t.missingSince === null).length, courses: list.filter((c) => c.inProgress).length });
      })();
    };
    browser.storage.onChanged.addListener(onChange);
    return () => browser.storage.onChanged.removeListener(onChange);
  }, [screen]);

  // "Tersambung" stays on screen 600 ms before "Menyiapkan Sulo" (the sync goes on meanwhile).
  const [preparing, setPreparing] = useState(false);
  useEffect(() => {
    // A sync that fails while preparing keeps the rows on screen, with the failed one marked and "Coba lagi".
    if (connect === 'failed') return;
    if (connect !== 'connected') return setPreparing(false);
    const t = window.setTimeout(() => setPreparing(true), CONNECTED_SHOWN_MS);
    return () => window.clearTimeout(t);
  }, [connect]);

  const onToggle = (courseId: CourseId, active: boolean) => setCourses((draft) => toggleDraft(draft, courseId, active));

  /** Writes the draft and the confirmation for the owner account only; false when the account changed. */
  const saveChoice = async (): Promise<boolean> => {
    if (ownerId === null) return false;
    if (!(await writeUserIfCurrent(local, ownerId, 'courses', courses))) return false;
    const onboarding = await readUser(local, ownerId, 'onboarding');
    return writeUserIfCurrent(local, ownerId, 'onboarding', {
      ...onboarding,
      completedAt: onboarding.completedAt ?? Math.floor(Date.now() / 1000),
      confirmedInProgress: courses.filter((c) => c.inProgress).map((c) => c.id),
      reviewSuggested: [],
    });
  };

  const onSave = async () => {
    setSaving(true);
    if (!(await saveChoice())) {
      setSaving(false);
      setAccountChanged(true);
      return;
    }
    setSaving(false);
    await goTo('courses', 1);
  };

  /** From the courses through the questions to "Semua siap", and back. */
  const goTo = async (from: Question | 'courses', by: 1 | -1) => {
    const next = besideQuestion(from, by, switching);
    if (next === 'done') {
      await local.remove(SETUP_PROGRESS_KEY);
      setListed(buildPopupView(await loadPopupInput(local, systemClock, timeZone)));
    }
    setScreen(next);
  };
  const beside = (from: Question) => ({ bar: barStands(from, switching), onBack: () => void goTo(from, -1), onNext: () => void goTo(from, 1) });

  /** The whole page goes over into the other look at once, its sky with it. */
  const onTheme = async (next: Theme) => {
    const dark = next === 'system' ? !window.matchMedia('(prefers-color-scheme: light)').matches : next === 'dark';
    const sky = new Image();
    sky.src = climbOf(skyMood(now, timeZone, dark))[0]!;
    await sky.decode().catch(() => undefined);
    move('fade', false, () => {
      applyTheme(document.documentElement, next);
      choose({ theme: next });
    });
  };

  /** "Simpan" in "Mata kuliahmu": nothing changed closes the tab after a short note. */
  const onManageSave = async () => {
    if (!hasCourseChanges(storedCourses, courses)) {
      setScreen('no-changes');
      window.setTimeout(() => window.close(), NO_CHANGES_MS);
      return;
    }
    setSaving(true);
    const ok = await saveChoice();
    setSaving(false);
    if (!ok) return setAccountChanged(true);
    setStoredCourses(courses);
    setScreen('saved');
  };

  /** "Segarkan daftar": one sync that fetches the course list even within 24 hours. */
  const onRefreshList = async () => {
    setRefreshing(true);
    setManageNote(null);
    const outcome = await sendMessage<SyncOutcome>({ type: 'sync/request', trigger: 'onboarding', forceCourseList: true });
    if (outcome?.status === 'ok' && ownerId !== null) {
      const refreshed = await readUser(local, ownerId, 'courses');
      setCourses(mergeDraft(refreshed, courses, storedCourses));
      setStoredCourses(refreshed);
      setManageNote(setupWords(locale).manage.reloaded);
    } else if (outcome?.status === 'account_mismatch') {
      setScreen('mismatch');
    } else {
      setManageNote(outcomeText(outcome, m));
    }
    setRefreshing(false);
  };

  const onNoticeRead = async (then: Screen | null) => {
    await local.set(NOTICE_KEY, { version: NOTICE_VERSION });
    setNoticeRead(NOTICE_VERSION);
    setScreen(then);
  };

  // chrome.action.openPopup() needs a user gesture and is not available in
  // every browser version. If it fails, tell the user where the icon is.
  const onOpenPopup = async (setNote: (note: string) => void) => {
    try {
      await browser.action.openPopup();
      window.close();
    } catch {
      setNote(m.onboarding.done.openFallback);
    }
  };

  if (screen === null) return null;

  const readingShown = connect === 'failed' || (connect === 'connected' && preparing);
  /** What is on the page and the name of it: a new name moves on (Frame.tsx). */
  const shown = (): [step: string, content: ReactNode] => {
    if (accountChanged) return ['account-changed', <AccountChanged onReload={() => location.reload()} />];
    if (screen === 'mismatch') {
      const answer = (type: 'account/useNew' | 'account/defer') => void sendMessage({ type }).then(() => window.close());
      return ['mismatch', <OtherAccount onUse={() => answer('account/useNew')} onLater={() => answer('account/defer')} />];
    }
    if (screen === 'whats-new') return [screen, <WhatsNew entries={whatsNew} privacyChanged={noticeRead < NOTICE_VERSION} onDone={() => void onNoticeRead(null).then(() => window.close())} />];
    if (screen === 'no-changes') return [screen, <NothingChanged />];
    if (screen === 'saved') return [screen, <Saved note={manageNote} onBack={() => void onOpenPopup(setManageNote)} onClose={() => window.close()} />];
    if (mode === 'manage-courses') {
      return ['manage', <ManageCourses courses={courses} onToggle={onToggle} busy={saving} reloading={refreshing} note={manageNote} onSave={() => void onManageSave()} onReload={() => void onRefreshList()} />];
    }
    if (screen === 'intro') return [screen, <Intro mood={mood} now={now} timeZone={timeZone} theme={theme} onStart={() => void onNoticeRead(nextStep(steps, 'intro'))} onWhy={() => setWhyOpen(true)} />];
    if (screen === 'courses') return [screen, <Courses bar={barStands('courses', switching)} courses={courses} onToggle={onToggle} saving={saving} onNext={() => void onSave()} />];
    if (screen === 'name') return [screen, <Name {...beside(screen)} nickname={prefs.nickname} year={prefs.angkatan} now={now} timeZone={timeZone} onSave={choose} />];
    if (screen === 'look') {
      const speak = (next: Locale) => {
        choose({ locale: next });
        move('fade', false, () => onLocale(next));
      };
      return [screen, <Look {...beside(screen)} mood={mood} theme={theme} dueFormat={prefs.dueFormat} onTheme={(t) => void onTheme(t)} onLocale={speak} onDueFormat={(dueFormat) => choose({ dueFormat })} />];
    }
    if (screen === 'remind') {
      const { reminders } = prefs;
      const { bar, onBack, onNext } = beside(screen);
      const answer = (enabled: boolean) => {
        choose({ reminders: { ...reminders, enabled } });
        onNext();
      };
      return [screen, <Remind bar={bar} reminders={reminders} onStages={(stages) => choose({ reminders: { ...reminders, stages } })} onBack={onBack} onNext={answer} />];
    }
    if (screen === 'done') {
      return [
        screen,
        <Ready mood={mood} name={prefs.nickname} line={listed ? readyLine(listed, systemClock.now(), timeZone, m, setupWords(locale).ready) : ''} accounts={accounts.list} onOpen={() => location.assign(browser.runtime.getURL('/dashboard.html#ringkasan'))}>
          {accounts.dialogs}
        </Ready>,
      ];
    }
    if (readingShown) {
      return [
        'reading',
        <Reading
          bar={barStands('connect', switching)}
          stages={stages}
          counts={counts}
          failed={connect === 'failed' && rest === null ? failed : null}
          until={until}
          rest={rest}
          timeZone={timeZone}
          onAgain={() => void tryConnect('retry')}
          onOpen={() => void browser.tabs.create({ url: sikolaUrl('mismatch') })}
        />,
      ];
    }
    return [
      'connect',
      <Connect
        bar={barStands('connect', switching)}
        phase={connect as ConnectPhase}
        switching={switching}
        // Changing accounts begins here; a first use may look at the introduction again.
        onBack={mode === 'first-run' && connect !== 'connected' ? () => setScreen('intro') : undefined}
        onOpen={() => {
          setConnect('waiting');
          // First setup: no account yet, so the login page. Switching accounts: another account is signed in, so SIKOLA's dashboard.
          void browser.tabs.create({ url: sikolaUrl(mode === 'switch-account' ? 'mismatch' : 'none') });
        }}
        onWhy={() => setWhyOpen(true)}
      />,
    ];
  };
  const [step, content] = shown();
  return (
    <Frame mood={mood} step={step}>
      {content}
      {whyOpen && <WhyWindow outdated={noticeRead > 0 && noticeRead < NOTICE_VERSION ? m.onboarding.intro.noticeUpdated : undefined} onClose={() => setWhyOpen(false)} />}
    </Frame>
  );
}

const root = document.getElementById('root');
if (!root) throw new Error('Onboarding root element not found');
function Page({ prefs, first }: { prefs: Prefs; first: Locale }) {
  const [locale, setLocale] = useState(first);
  // Before the page is drawn, so a change of language is one change.
  useLayoutEffect(() => {
    document.documentElement.lang = locale;
    document.title = messagesFor(locale).onboarding.pageTitle;
  }, [locale]);
  return (
    <I18nProvider locale={locale}>
      <MascotScopeContext.Provider value={mascotScope(prefs.animation)}>
        <App start={prefs} onLocale={setLocale} />
      </MascotScopeContext.Provider>
    </I18nProvider>
  );
}

// The language is resolved before the first render: stored choice, else the browser's.
void readPrefs(local).then((prefs) => {
  applyLook(document.documentElement, prefs);
  ReactDOM.createRoot(root).render(
    <React.StrictMode>
      <Page prefs={prefs} first={resolveLocale(prefs.locale, browser.i18n.getUILanguage())} />
    </React.StrictMode>,
  );
});
