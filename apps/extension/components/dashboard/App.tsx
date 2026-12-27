import { lazy, Suspense, useEffect, useMemo, useRef, useState, type ComponentType } from 'react';
import { browser } from 'wxt/browser';
import { I18nProvider, useI18n } from '@sulo/ui/i18n';
import { Mascot } from '@/components/mascot/Mascot';
import '@/components/kit/kit.css';
import { NEOSIA_PAGES, parseRoute, routeHash, type Page, type Route } from '@sulo/core/dashboard/routes';
import { PrivacyProvider } from '@sulo/ui/private';
import { NeosiaArrivals } from './NeosiaArrivals';
import { ext2Words, messagesFor, resolveLocale } from '@sulo/core/i18n';
import { dashFor } from '@sulo/core/i18n/dashboard';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { DashboardProvider, local, timeZone, useDashboard } from './data';
import { TroubleLine } from '@/components/kit/TroubleLine';
import { DashboardShell } from './Shell';
import { sikolaUrl } from '@sulo/core/links';
import { useCountdownTicker } from '@/components/countdown-ticker';
import { ToastProvider } from '@sulo/ui/ui/toast';
import { profile } from '@sulo/core/neosia/view';
import { menuEntryOf } from '@sulo/core/dashboard/ext-menu';
import { youOf } from '@sulo/core/view/you';
import { refreshFeedback } from '@sulo/core/view/refresh-feedback';
import { RequiredWindow } from '@/components/Notices';
import { explains } from '@sulo/core/view/notices';
import { WelcomeBack } from '@/components/WelcomeBack';
import { PageLoading } from './PageLoading';
import { MismatchCard } from './MismatchCard';
import type { PageProps } from './types';
import { MascotScopeContext } from '@sulo/ui/mascot/context';
import { mascotScope } from '@/lib/ui/theme';

// Each page is its own chunk, loaded when first opened. Courses and attendance are one page under both
// hashes; so are the calendar and the timetable, and settings, help and about.
const load = {
  hariIni: () => import('./pages/Ringkasan').then((m) => ({ default: m.RingkasanPage })),
  tugas: () => import('./pages/Tugas').then((m) => ({ default: m.TugasPage })),
  kuliah: () => import('./pages/Kuliah').then((m) => ({ default: m.KuliahPage })),
  kabar: () => import('./pages/Kabar').then((m) => ({ default: m.KabarPage })),
  kalender: () => import('./pages/Kalender').then((m) => ({ default: m.KalenderPage })),
  nilai: () => import('./pages/Nilai').then((m) => ({ default: m.NilaiPage })),
  kamu: () => import('./pages/Pengaturan').then((m) => ({ default: m.PengaturanPage })),
};
const Kuliah = lazy(load.kuliah);
const Kalender = lazy(load.kalender);
const Kamu = lazy(load.kamu);
const PAGES: Record<Page, ComponentType<PageProps>> = {
  ringkasan: lazy(load.hariIni),
  tugas: lazy(load.tugas),
  'mata-kuliah': Kuliah,
  presensi: Kuliah,
  kabar: lazy(load.kabar),
  kalender: Kalender,
  jadwal: Kalender,
  nilai: lazy(load.nilai),
  pengaturan: Kamu,
  bantuan: Kamu,
  tentang: Kamu,
};
/** Once the first page stands, the others are fetched from the package too, so no click waits for one. */
const PRELOAD_AFTER_MS = 800;

/**
 * #dev-sesi: the session age log, tester and development builds only. The
 * condition is a build-time constant, so production drops the page.
 */
const DevSession = import.meta.env.MODE === 'production' ? null : lazy(() => import('./DevSession'));
const DEV_SESSION_HASH = '#dev-sesi';

/** Pages whose data changes with a check: only these show "Diperbarui ... / Perbarui". */
const REFRESH_PAGES: ReadonlySet<Page> = new Set(['ringkasan', 'tugas', 'kabar', 'kalender', 'jadwal']);

/** Data pages: they show the status notice (expired session, data that could not be updated). */
const DATA_PAGES: ReadonlySet<Page> = new Set(['ringkasan', 'tugas', 'kabar', 'kalender', 'jadwal', 'mata-kuliah', 'presensi']);

/** Pages that work without a connected account. */
const WITHOUT_ACCOUNT: ReadonlySet<Page> = new Set(['kalender', 'jadwal', 'nilai', 'pengaturan', 'bantuan', 'tentang']);

const uiLanguage = browser.i18n.getUILanguage();

export function DashboardApp() {
  return (
    <DashboardProvider>
      <Router />
    </DashboardProvider>
  );
}

function Router() {
  const { data, actions } = useDashboard();
  const [route, setRoute] = useState<Route>(() => parseRoute(location.hash));
  const [devSession, setDevSession] = useState(() => DevSession !== null && location.hash === DEV_SESSION_HASH);
  const [syncing, setSyncing] = useState(false);
  const [lastDataOnly, setLastDataOnly] = useState(false);
  const refreshMore = useRef<(() => Promise<void>) | null>(null);

  useEffect(() => {
    let page = parseRoute(location.hash).page;
    const onHash = () => {
      const next = parseRoute(location.hash);
      // Picking another task or course changes only the panel beside the list; the list stays where it is.
      const stays = menuEntryOf(next.page) === menuEntryOf(page) && (next.page === 'tugas' || menuEntryOf(next.page) === 'kuliah');
      page = next.page;
      setRoute(next);
      setDevSession(DevSession !== null && location.hash === DEV_SESSION_HASH);
      if (!stays) window.scrollTo({ top: 0 });
    };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  const ready = data !== null;
  useEffect(() => {
    if (!ready) return;
    const timer = window.setTimeout(() => void Promise.allSettled(Object.values(load).map((get) => get())), PRELOAD_AFTER_MS);
    return () => window.clearTimeout(timer);
  }, [ready]);

  const locale = resolveLocale(data?.prefs.locale ?? null, uiLanguage);
  const d = dashFor(locale);
  // "Hitung mundur": one ticker for the whole dashboard (visible rows only, stops while hidden).
  const words = useMemo(() => messagesFor(locale), [locale]);
  const pageRoot = useRef<HTMLElement | null>(typeof document === 'undefined' ? null : document.body);
  useCountdownTicker(pageRoot, data?.prefs.dueFormat === 'countdown', timeZone, words);
  useEffect(() => {
    document.documentElement.lang = locale;
    document.title = `${ext2Words(locale).nav[menuEntryOf(route.page)]} · Sulo`;
  }, [locale, route.page]);

  if (!data) return null;
  // Without the NEOSIA module the timetable's old links land on the calendar, and those of Nilai on the overview.
  const neosiaOn = data.neosia.module.enabled;
  const page = !neosiaOn && NEOSIA_PAGES.has(route.page) ? (route.page === 'jadwal' ? 'kalender' : 'ringkasan') : route.page;
  const Page = PAGES[page];
  const connected = data.user !== null && data.view.onboarded;
  // One eye for every grade, where there are any; it also ends privacy mode, which hides them all.
  const entry = menuEntryOf(page);
  const graded = page === 'ringkasan' || page === 'nilai' ? neosiaOn && data.neosia.snapshots.dashboard !== undefined : entry === 'tugas' || entry === 'kuliah';
  const gradesOpen = data.prefs.gradesShown && !data.prefs.privacyMode;
  const blocked = !connected && !WITHOUT_ACCOUNT.has(page);

  // Kuliah reloads the course list itself, then its attendance; the others sync tasks and updates.
  const reloadsCourses = menuEntryOf(page) === 'kuliah';
  const refresh = async (): Promise<boolean> => {
    setSyncing(true);
    const outcome = await actions.sync(reloadsCourses);
    if (reloadsCourses) await refreshMore.current?.();
    setSyncing(false);
    return refreshFeedback(outcome, data.view.lastSyncAt, Math.floor(Date.now() / 1000)) === 'up-to-date';
  };

  return (
    <I18nProvider locale={locale}>
      <MascotScopeContext.Provider value={mascotScope(data.prefs.animation)}>
      <PrivacyProvider value={data.prefs.privacyMode}>
      <ToastProvider viewportClassName="bottom-6 db-toasts">
      {data.neosia.module.enabled && <NeosiaArrivals snapshots={data.neosia.snapshots} page={page} />}
      <DashboardShell
        page={page}
        d={d}
        unseen={data.view.updatesUnseen}
        lastSyncAt={data.view.lastSyncAt}
        now={data.now}
        syncing={syncing || data.view.syncing}
        // Another SIKOLA account is signed in: no refresh and no "Diperbarui" in the header (the M4 message card explains).
        onRefresh={connected && !data.pending && !data.notices.required && (REFRESH_PAGES.has(page) || reloadsCourses) ? refresh : null}
        showUpdated={!reloadsCourses}
        hiddenPages={neosiaOn ? undefined : NEOSIA_PAGES}
        theme={data.prefs.theme}
        sky={data.sky}
        timeZone={timeZone}
        you={youOf({ nickname: data.prefs.nickname, privacyMode: data.prefs.privacyMode, semester: neosiaOn ? (profile(data.neosia.snapshots)?.semester ?? null) : null, angkatan: data.prefs.angkatan }, ext2Words(locale))}
        grades={graded ? { shown: gradesOpen, toggle: () => void actions.setPrefs(gradesOpen ? { gradesShown: false } : { gradesShown: true, ...(data.prefs.privacyMode ? { privacyMode: false } : {}) }) } : null}
      >
        {DevSession && devSession ? (
          <Suspense fallback={null}>
            <DevSession />
          </Suspense>
        ) : blocked ? (
          data.pending !== null ? (
            <MismatchCard deferred={(data.pending.deferredAt ?? null) !== null} onUseNew={() => void actions.send({ type: 'account/useNew' })} onDefer={() => void actions.send({ type: 'account/defer' })} />
          ) : (
            <NotConnected onSetup={() => actions.openTab(browser.runtime.getURL('/onboarding.html'))} />
          )
        ) : (
          <>
            {/* What keeps Sulo from being up to date (components/kit/TroubleLine.tsx), one line under the header, no box. */}
            {/* A running check is said beside Perbarui already; a line here would push the page down each time. */}
            {DATA_PAGES.has(page) && data.view.banner && !data.notices.required && !(page === 'ringkasan' && explains(data.notices.row, data.view.banner.kind)) && !(data.view.banner.kind === 'syncing' && REFRESH_PAGES.has(page)) && (
              <TroubleLine
                banner={data.view.banner}
                lastSyncAt={data.view.lastSyncAt}
                now={data.now}
                timeZone={timeZone}
                onAct={(act) => {
                  if (act === 'sikola') actions.openTab(sikolaUrl('expired'));
                  else if (act === 'refresh') void refresh();
                  else location.hash = routeHash('pengaturan', act === 'report' ? 'laporan' : 'notifikasi');
                }}
              />
            )}
            <Suspense fallback={<PageLoading entry={menuEntryOf(page)} opened={route.detail !== null} week={neosiaOn && page !== 'kalender'} />}>
              <div key={menuEntryOf(page)}>
                <Page d={d} data={data} actions={actions} route={page === route.page ? route : { page, detail: null }} refreshMore={refreshMore} />
              </div>
            </Suspense>
          </>
        )}
      </DashboardShell>
      {data.notices.required && !lastDataOnly ? (
        <RequiredWindow readOnlyAllowed={data.notices.required.readOnlyAllowed} onReadOnly={() => setLastDataOnly(true)} />
      ) : connected && data.user && !data.pending && (
        <WelcomeBack
          store={local}
          user={data.user}
          view={data.view}
          now={data.now}
          timeZone={timeZone}
          onRefresh={() => actions.sync()}
          onGo={(act) => {
            if (act === 'signIn') actions.openTab(sikolaUrl('expired'));
            else location.hash = routeHash(act === 'news' ? 'kabar' : 'tugas');
          }}
        />
      )}
      </ToastProvider>
      </PrivacyProvider>
      </MascotScopeContext.Provider>
    </I18nProvider>
  );
}

function NotConnected({ onSetup }: { onSetup: () => void }) {
  const w = youWords(useI18n().locale).notConnected;
  return (
    <div className="kit-empty">
      <Mascot mood="neutral" size={112} followCursor />
      <h2>{w.title}</h2>
      <p>{w.text}</p>
      <div>
        <button type="button" className="kit-button" data-kind="main" onClick={onSetup}>
          {w.button}
        </button>
      </div>
    </div>
  );
}
