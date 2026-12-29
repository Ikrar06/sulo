// The popup, 2.0.0: what matters now on the sky, and the tasks on a sheet below it. Where there is
// nothing to list, one message takes the whole sky. Which of these shows is decided in core
// (view/popup-view.ts, view/popup-page.ts); opening the popup requests nothing.

import { lazy, Suspense, useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react';
import { useCountdownTicker } from '@/components/countdown-ticker';
import { FeedbackAskDialog } from '@/components/FeedbackAskDialog';
import { Bone } from '@/components/kit/Bone';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { BellIcon, CalendarIcon, ChevronLeftIcon, CloseIcon, ExternalIcon, MoreIcon, RefreshIcon } from '@/components/kit/icons';
import { AppIcon, Logo } from '@/components/kit/Logo';
import { MiddleText } from '@/components/kit/MiddleText';
import { useArrived } from '@/components/kit/motion';
import { TROUBLE_ICON } from '@/components/kit/TroubleLine';
import { useNotice, useUpdate, type NoticeProps } from '@/components/Notices';
import type { ThemeSky } from '@/lib/theme-pictures';
import { noticeWords } from '@sulo/core/i18n/ext2-notices';
import { explains, type Notices } from '@sulo/core/view/notices';
import { useQuietRefresh } from '@/components/quiet-refresh';
import { useFlip } from '@/lib/ui/flip';
import { useDark } from '@/lib/ui/use-dark';
import { formatDateKey, type Countdown } from '@sulo/core/calendar/countdown';
import { isDarkSky, skyMood } from '@sulo/core/dashboard/sky-mood';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { CopyScope } from '@sulo/core/format/copy-list';
import { formatAgo } from '@sulo/core/format/time';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { todayWords } from '@sulo/core/i18n/ext2-today';
import { troubleOf, type TroubleAct } from '@sulo/core/i18n/ext2-trouble';
import { SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import type { RequestLogEntry } from '@sulo/core/net/scheduler';
import type { DueFormat, Theme } from '@sulo/core/prefs';
import { ATTENDANCE_PATH } from '@sulo/core/presensi/urls';
import type { UpdateSettings } from '@sulo/core/radar/settings';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import { COLLAPSE_MS, UNDO_MS } from '@sulo/core/tasks/done-undo';
import type { KeyValueStore, UnixSeconds } from '@sulo/core/types';
import { NO_CONTEXT, type PopupContext } from '@sulo/core/view/popup-load';
import { attendanceOf, nextClassCard, popupGroups, popupHero, popupShape, type PopupHero } from '@sulo/core/view/popup-page';
import type { PopupView as View, TaskRow } from '@sulo/core/view/popup-view';
import { greet, todayLead } from '@sulo/core/view/today-lead';
import { goodMomentToAsk } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import type { MascotMood } from '@sulo/core/dashboard/mascot-mood';
import { Mascot } from '@/components/mascot/Mascot';
import { HeadMenu } from './Menus';
import { MarkRead, PopupNews } from './News';
import { POPUP_SKY } from './sky';
import { TaskList } from './Tasks';
import '@/components/kit/kit.css';
import './popup.css';

export interface PopupActions {
  onDone: (eventId: number) => void;
  /** Urungkan on a row just marked done. */
  onUndo: (eventId: number) => void;
  /** A page of SIKOLA, in a new tab. */
  onOpenUrl: (url: string) => void;
  onAddToCalendar: (row: TaskRow) => void;
  /** Resolves true when the click sent nothing and the data is recent ("Sudah terbaru"). */
  onRefresh: () => Promise<boolean>;
  onCopy: (scope: CopyScope) => void;
  onOpenOnboarding: (hash?: string) => void;
  onOpenSikola: () => void;
  onReport: () => void;
  onOpenPrivacy: () => void;
  onSnooze: (eventId: number, until: UnixSeconds | null) => void;
  /** News marked read, or unread again. */
  onSeen: (ids: string[], seen: boolean) => void;
  /** A piece of news was opened (its SIKOLA notification is then marked read there). */
  onNewsOpened: (entryId: string) => void;
  /** Another account: "Pakai akun ini" and "Nanti". */
  onUseNewAccount: () => void;
  onDeferAccount: () => void;
  /** Opens the dashboard at a page's hash, e.g. "#kalender" ('' = Hari ini). */
  onOpenDashboard: (hash: string) => void;
}

/** Inert actions, for a popup that is only a picture (the landing page, the dev preview). */
export const NO_ACTIONS: PopupActions = {
  onDone: () => {},
  onUndo: () => {},
  onOpenUrl: () => {},
  onAddToCalendar: () => {},
  onRefresh: async () => false,
  onCopy: () => {},
  onOpenOnboarding: () => {},
  onOpenSikola: () => {},
  onReport: () => {},
  onOpenPrivacy: () => {},
  onSnooze: () => {},
  onSeen: () => {},
  onNewsOpened: () => {},
  onUseNewAccount: () => {},
  onDeferAccount: () => {},
  onOpenDashboard: () => {},
};

export interface PopupViewProps extends PopupActions {
  view: View;
  now: UnixSeconds;
  timeZone: string;
  dueFormat: DueFormat;
  reminders: ReminderSettings;
  /** The setting; only the sky needs it, everything else follows the page. */
  theme?: Theme;
  /** Classes and the academic calendar; left out, the sky shows the nearest deadline. */
  context?: PopupContext;
  /** Messages from Sulo and new versions; shown together with `store`. */
  notices?: Notices;
  /** Another sky than the ordinary one. */
  sky?: ThemeSky | null;
  /** Not one task this semester. */
  never?: boolean;
  initialPanel?: 'news';
  /** Increment to play the celebrate sequence (last task marked done). */
  celebrate?: number;
  /** A short answer to what was just done ("Semua tugas disalin"). */
  note?: string | null;
  /** Static mascot (also automatic under prefers-reduced-motion). */
  mascotStill?: boolean;
  /** Development builds: request counters and the request log. */
  dev?: {
    openMs: number | null;
    budgetLimit: number;
    callLimit: number;
    requestLog: readonly RequestLogEntry[];
    /** One session-time call, to verify nosessionupdate. */
    onProbeSession?: () => Promise<string>;
  } | null;
  /** For the ask for feedback (feedback/ask.ts); left out, the ask is not shown. */
  store?: KeyValueStore;
  /** Unused since 2.0.0 (the settings are on the dashboard); the landing page still passes it. */
  updatesSettings?: UpdateSettings;
}

/** Development builds only (lazy, so production and tester bundles never contain it). */
const DevPanel = import.meta.env.MODE === 'development' ? lazy(() => import('./DevPanel')) : null;

export function PopupView(props: PopupViewProps) {
  const { view, now, timeZone, context = NO_CONTEXT, never = false, celebrate = 0 } = props;
  const { m, locale } = useI18n();
  const p = popupWords(locale);
  const listRef = useRef<HTMLDivElement>(null);
  const [panel, setPanel] = useState<'tasks' | 'news'>(props.initialPanel ?? 'tasks');
  const { lingering, rows, markDone, undo } = useLingering(view, props);

  const mood = skyMood(now, timeZone, useDark(props.theme ?? 'system'));
  const tasks = view.copyItems.map((item) => item.task);
  const lead = greet(todayLead({ now, timeZone, meetings: context.meetings, holidays: context.holidays, events: context.events, krs: context.krs, tasks, greeted: context.greeting !== null }), context.greeting, locale);
  const words = { now, timeZone, m, w: todayWords(locale), p };
  const shape = popupShape(view, lead.kind, { never, lingering: lingering.size > 0 });
  const [lastDataOnly, setLastDataOnly] = useState(false);
  const required = view.onboarded && !lastDataOnly ? (props.notices?.required ?? null) : null;
  const news = panel === 'news' && view.onboarded;
  const sheet = required === null && (news || shape === 'list' || shape === 'loading');
  const arrived = useArrived(shape === 'loading');

  useCountdownTicker(listRef, props.dueFormat === 'countdown', timeZone, m);
  useFlip(listRef);
  useScrollFade(listRef, sheet);

  const act = (what: TroubleAct) => {
    if (what === 'sikola') props.onOpenSikola();
    else if (what === 'refresh') void props.onRefresh();
    else if (what === 'report') props.onReport();
    else props.onOpenDashboard(routeHash('pengaturan', 'pengingat'));
  };
  // How old the data is stands in the head already.
  const trouble = view.banner && troubleOf(view.banner, null, now, timeZone, locale, m);
  const still = props.mascotStill === true;

  const dashboard = (
    <button type="button" className="kit-button" onClick={() => props.onOpenDashboard('')}>
      {p.dashboard}
    </button>
  );
  const newsButton = (
    <button type="button" className="kit-button" onClick={() => setPanel('news')}>
      <BellIcon width={18} height={18} />
      {p.news(view.updatesUnseen)}
    </button>
  );

  let body: ReactNode;
  let buttons: ReactNode = null;
  if (required) {
    body = <Required still={still} />;
    buttons = required.readOnlyAllowed ? (
      <button type="button" className="kit-button" onClick={() => setLastDataOnly(true)}>
        {noticeWords(locale).lastData}
      </button>
    ) : null;
  } else if (news) {
    body = (
      <PopupNews
        entries={view.updates}
        facts={{ tasks: context.tasks, followed: context.followed, courseNames: view.courseNames, now, timeZone }}
        now={now}
        onOpen={(row) => {
          if (row.unread) props.onSeen([row.id], true);
          props.onNewsOpened(row.id);
          if (row.to && 'hash' in row.to) props.onOpenDashboard(row.to.hash);
          else if (row.to && 'url' in row.to) props.onOpenUrl(row.to.url);
        }}
      />
    );
    buttons = (
      <>
        <MarkRead entries={view.updates} onSeen={props.onSeen} />
        <button type="button" className="kit-button" onClick={() => props.onOpenDashboard(routeHash('kabar'))}>
          {p.allNews}
        </button>
      </>
    );
  } else if (shape === 'loading') {
    body = <LoadingRows />;
    buttons = dashboard;
  } else if (shape === 'list') {
    const groups = popupGroups(rows, now, timeZone);
    const Icon = view.banner && view.banner.kind !== 'syncing' ? TROUBLE_ICON[view.banner.kind] : null;
    body = (
      <>
        {props.notices && props.store && <NoticeLine notices={props.notices} now={now} timeZone={timeZone} store={props.store} />}
        {trouble && Icon && !props.notices?.required && !explains(props.notices?.row ?? null, view.banner?.kind) && (
          <div role="status" className="popup-trouble">
            <Icon className="size-5 shrink-0" />
            <p>
              <span className="font-semibold">{trouble.title}</span>
              {trouble.line && <span className="block text-muted-foreground">{trouble.line}</span>}
            </p>
            {trouble.button && (
              <button type="button" className="kit-button" data-size="small" onClick={() => act(trouble.button!.act)}>
                {trouble.button.label}
              </button>
            )}
          </div>
        )}
        {view.important && (
          <DateLine what={view.important.judul} countdown={view.important.countdown} onOpen={() => props.onOpenDashboard(routeHash('kalender'))} />
        )}
        {view.reviewSuggestedCount > 0 && (
          <div className="kit-card popup-courses">
            <GlassIcon name="material" size={34} />
            <span className="min-w-0 flex-1">
              <span className="kit-card-title">{p.newCourses(view.reviewSuggestedCount)}</span>
              <span className="kit-card-hint">{p.newCoursesLine}</span>
            </span>
            <button type="button" className="kit-button" data-kind="card" data-size="small" onClick={() => props.onOpenOnboarding('#courses')}>
              {p.choose}
            </button>
          </div>
        )}
        {groups.length === 0 ? (
          <div className="popup-empty">
            <GlassIcon name="task" size={56} />
            <h2>{never ? p.never.title : p.clear.title}</h2>
            <p>{never ? p.never.text : p.clear.text}</p>
          </div>
        ) : (
          <TaskList
            groups={groups}
            lingering={lingering}
            now={now}
            timeZone={timeZone}
            dueFormat={props.dueFormat}
            reminders={props.reminders}
            onDone={markDone}
            onUndo={undo}
            onOpen={(row) => props.onOpenDashboard(routeHash('tugas', row.eventId))}
            onOpenSikola={(row) => props.onOpenUrl(row.url)}
            onAddToCalendar={props.onAddToCalendar}
            onSnooze={props.onSnooze}
          />
        )}
        {(view.probablySubmittedCount > 0 || view.inactiveCourseTaskCount > 0) && (
          <div className="popup-notes">
            {view.probablySubmittedCount > 0 && <p>{p.gone(view.probablySubmittedCount)}</p>}
            {view.inactiveCourseTaskCount > 0 && (
              <button type="button" onClick={() => props.onOpenOnboarding('#courses')}>
                {p.unfollowed(view.inactiveCourseTaskCount)}
              </button>
            )}
          </div>
        )}
        {props.dev && DevPanel && (
          <Suspense fallback={null}>
            <DevPanel view={view} dev={props.dev} />
          </Suspense>
        )}
      </>
    );
    buttons = (
      <>
        {newsButton}
        {dashboard}
      </>
    );
  } else if (shape === 'account') {
    const a = p.account;
    body = (
      <Message mood="neutral" still={still} title={view.mismatchDeferred ? a.laterTitle : a.title} text={view.mismatchDeferred ? a.laterText : a.text}>
        <button type="button" className="kit-button" data-kind="main" onClick={props.onUseNewAccount}>
          {a.use}
        </button>
        <p className="popup-message-note">{a.note}</p>
        {!view.mismatchDeferred && (
          <button type="button" className="kit-button" onClick={props.onDeferAccount}>
            {a.later}
          </button>
        )}
      </Message>
    );
  } else if (shape === 'setup') {
    body = (
      <Message mood="neutral" still={still} title={p.setup.title} text={p.setup.text}>
        <button type="button" className="kit-button" data-kind="main" onClick={() => props.onOpenOnboarding()}>
          {p.setup.button}
        </button>
      </Message>
    );
  } else if (shape === 'blocked' && trouble) {
    body = (
      <Message mood={view.banner?.kind === 'session_expired' ? 'sleepy' : 'stale'} still={still} title={trouble.title} text={trouble.line}>
        {trouble.button && (
          <button type="button" className="kit-button" data-kind="main" onClick={() => act(trouble.button!.act)}>
            {view.banner?.kind === 'session_expired' ? p.signIn : trouble.button.label}
          </button>
        )}
      </Message>
    );
    buttons = dashboard;
  } else {
    const card = nextClassCard(lead, words);
    const said = lead.kind === 'greeting' ? { title: lead.title, text: lead.line } : p.clear;
    body = (
      <Message mood="happy" still={still} title={said.title} text={said.text} celebrate={celebrate}>
        {card && (
          <div className="popup-next popup-glass">
            <GlassIcon name="time" size={46} />
            <span className="min-w-0 flex-1">
              <span className="block truncate text-[16px] leading-5 font-semibold tracking-[-0.3px]">{card.title}</span>
              <span className="popup-next-line" title={card.line}>
                {card.line}
              </span>
            </span>
          </div>
        )}
      </Message>
    );
    buttons = (
      <>
        {view.updatesUnseen > 0 && newsButton}
        {dashboard}
      </>
    );
  }

  const skyTheme = isDarkSky(mood) ? 'dark' : 'light';
  const cmid = attendanceOf(lead, context.attendance);
  const footer = (
    <footer className="popup-foot">
      <span>{m.disclaimerShort}</span>
      <button type="button" onClick={props.onOpenPrivacy}>
        {m.privacyLink}
      </button>
    </footer>
  );
  return (
    <div className="popup">
      {/* What lies on the sky has the sky's theme: at night it is dark in light mode too, while the sheet stays white. */}
      <div className="popup-top" data-theme={skyTheme} data-full={!sheet || undefined}>
        <div className="popup-sky" aria-hidden="true" data-dim={mood.endsWith('-dark') || undefined} style={{ backgroundImage: `url("${props.sky?.urls[mood] ?? POPUP_SKY[sheet ? 'short' : 'full'][mood]}")` }} />
        <Head {...props} title={news ? p.newsTitle : null} onBack={() => setPanel('tasks')} />
        {sheet ? !news && (shape === 'loading' ? <LoadingHero /> : <Hero hero={popupHero(lead, words)} attendance={cmid} className={arrived} />) : body}
        {!sheet && buttons && <div className="popup-buttons">{buttons}</div>}
        {!sheet && footer}
      </div>
      {sheet && (
        <main className="popup-sheet">
          <div key={news ? 'news' : 'tasks'} ref={listRef} className={`popup-list ${arrived ?? ''}`} aria-busy={shape === 'loading' || undefined}>
            {body}
          </div>
          <div className="popup-buttons">{buttons}</div>
          {footer}
        </main>
      )}
      <p role="status" className="popup-note" data-shown={props.note ? '' : undefined}>
        {props.note}
      </p>
      {props.store && view.onboarded && (
        <FeedbackAskDialog store={props.store} now={now} onboarded problem={(props.notices !== undefined && (props.notices.row !== null || props.notices.required !== null)) || (view.banner !== null && view.banner.kind !== 'syncing') || !goodMomentToAsk(lead.kind, tasks.map((t) => t.dueAt), now)} />
      )}
    </div>
  );
}

/** Rows just marked done stay in place for five seconds, then leave. */
function useLingering(view: View, { onDone, onUndo }: Pick<PopupActions, 'onDone' | 'onUndo'>) {
  const [kept, setKept] = useState<{ row: TaskRow; leaving: boolean; token: number }[]>([]);
  const token = useRef(0);
  const timers = useRef<number[]>([]);
  useEffect(() => () => timers.current.forEach((t) => window.clearTimeout(t)), []);
  const markDone = (row: TaskRow) => {
    const mine = ++token.current;
    setKept((list) => [...list.filter((k) => k.row.eventId !== row.eventId), { row, leaving: false, token: mine }]);
    onDone(row.eventId);
    timers.current.push(
      window.setTimeout(() => setKept((list) => list.map((k) => (k.token === mine ? { ...k, leaving: true } : k))), UNDO_MS),
      window.setTimeout(() => setKept((list) => list.filter((k) => k.token !== mine)), UNDO_MS + COLLAPSE_MS),
    );
  };
  const undo = (eventId: number) => {
    setKept((list) => list.filter((k) => k.row.eventId !== eventId));
    onUndo(eventId);
  };
  const lingering = new Map(kept.map((k) => [k.row.eventId, k.leaving]));
  const rows = [...view.groups.flatMap((g) => g.rows).filter((r) => !lingering.has(r.eventId)), ...kept.map((k) => k.row)];
  return { lingering, rows, markDone, undo };
}

/** The list's edges fade only where more of it is hidden. Written straight to the element: scrolling renders nothing. */
function useScrollFade(ref: React.RefObject<HTMLElement | null>, active: boolean) {
  // Every render: the list may have been replaced by another page's.
  useEffect(() => {
    const el = ref.current;
    if (!active || !el) return;
    const update = () => {
      const top = el.scrollTop > 0;
      const bottom = el.scrollTop + el.clientHeight < el.scrollHeight - 1;
      const fade = top && bottom ? 'both' : top ? 'top' : bottom ? 'bottom' : 'none';
      if (el.dataset.fade !== fade) el.dataset.fade = fade;
    };
    update();
    el.addEventListener('scroll', update, { passive: true });
    // A group folded or unfolded is no render of this component.
    const seen = new MutationObserver(update);
    seen.observe(el, { childList: true, subtree: true });
    return () => {
      el.removeEventListener('scroll', update);
      seen.disconnect();
    };
  });
}

function Head({ view, now, title, onBack, onRefresh, onCopy, onOpenOnboarding, onOpenDashboard }: PopupViewProps & { /** A page of its own instead of the logo. */ title: string | null; onBack: () => void }) {
  const { m, locale } = useI18n();
  const p = popupWords(locale);
  const quiet = useQuietRefresh(onRefresh);
  const back = useRef<HTMLButtonElement>(null);
  // The button that opened the page is gone with it, so the keyboard goes on from here.
  useEffect(() => {
    if (title !== null) back.current?.focus();
  }, [title]);
  const mismatch = view.screen === 'mismatch';
  const updated = view.syncing ? p.updating : quiet.upToDate ? m.popup.upToDate : view.lastSyncAt ? m.popup.updatedAgo(formatAgo(view.lastSyncAt, now, m)) : m.popup.neverUpdated;
  return (
    <header className="popup-head">
      {title === null ? (
        // Nothing was read yet before the setup, and another account's time says nothing: the logo alone.
        <h1 className="min-w-0 flex-1">
          <Logo height={34} line={view.onboarded ? <span className="truncate text-[13px] leading-4 font-medium tracking-normal">{updated}</span> : null} />
        </h1>
      ) : (
        <>
          <button ref={back} type="button" className="popup-round popup-glass" aria-label={p.back} onClick={onBack}>
            <ChevronLeftIcon width={17} height={17} />
          </button>
          <h1 className="min-w-0 flex-1 truncate text-[27px] leading-8 tracking-[-1px]">{title}</h1>
        </>
      )}
      {(view.onboarded || mismatch) && (
        <>
          <button type="button" className="popup-round popup-glass" aria-label={p.refresh} title={p.refresh} onClick={quiet.click} disabled={view.syncing}>
            <RefreshIcon width={17} height={17} className={view.syncing ? 'motion-safe:animate-spin' : quiet.spinning ? 'motion-safe:animate-[spin_300ms_ease-out_1]' : ''} />
          </button>
          <HeadMenu
            settingsOnly={mismatch}
            onCopy={onCopy}
            onReminders={() => onOpenDashboard(routeHash('pengaturan', 'pengingat'))}
            onCourses={() => onOpenOnboarding('#courses')}
            onSettings={() => onOpenDashboard(routeHash('pengaturan'))}
            trigger={
              <button type="button" className="popup-round popup-glass" aria-label={p.more} title={p.more}>
                <MoreIcon width={17} height={17} />
              </button>
            }
          />
        </>
      )}
    </header>
  );
}

function Hero({ hero, attendance, className = '' }: { hero: PopupHero; attendance: number | null; className?: string }) {
  const p = popupWords(useI18n().locale);
  return (
    <section className={`popup-hero ${className}`}>
      {hero.pill && (
        <div className="popup-pills">
          <span className="popup-pill popup-glass">
            {hero.live && <span aria-hidden="true" className="popup-live" />}
            {hero.pill}
          </span>
          {attendance !== null && (
            <a href={`${SIKOLA_ORIGIN}${ATTENDANCE_PATH}?id=${attendance}`} target="_blank" rel="noopener noreferrer" className="popup-pill popup-glass" data-link="">
              <ExternalIcon width={15} height={15} />
              {p.attendance}
            </a>
          )}
        </div>
      )}
      <div className="popup-title" style={{ '--letters': Array.from(hero.title).length } as CSSProperties}>
        <MiddleText>{hero.title}</MiddleText>
      </div>
      {(hero.line || hero.side) && (
        <div className="popup-line">
          <span className="min-w-0 flex-1">{hero.line && <MiddleText>{hero.line}</MiddleText>}</span>
          {hero.side && <span className="shrink-0">{hero.side}</span>}
        </div>
      )}
      {hero.progress !== null && (
        <div aria-hidden="true" className="popup-bar">
          <div style={{ width: `${Math.round(hero.progress * 1000) / 10}%` }} />
        </div>
      )}
    </section>
  );
}

/** One line above the tasks: what Sulo has to say. The window tells the rest. */
function NoticeLine(props: NoticeProps) {
  const { told, window, w } = useNotice(props);
  return (
    <>
      {told && (
        <section aria-label={w.from} className="popup-notice">
          <AppIcon size={22} />
          <p role="status">
            <MiddleText>{told.title}</MiddleText>
          </p>
          <button type="button" aria-disabled={told.button.busy || undefined} onClick={told.button.onClick}>
            {told.button.label}
          </button>
          {told.onClose && (
            <button type="button" data-close="" aria-label={`${w.close}: ${told.title}`} title={w.close} onClick={told.onClose}>
              <CloseIcon width={16} height={16} />
            </button>
          )}
        </section>
      )}
      {window}
    </>
  );
}

function Required({ still }: { still: boolean }) {
  const w = noticeWords(useI18n().locale);
  const { state, start } = useUpdate();
  return (
    <Message mood="sleepy" still={still} title={w.required} text={state === 'notYet' ? w.notYet : w.requiredText}>
      <button type="button" className="kit-button" data-kind="main" aria-disabled={state === 'busy' || undefined} onClick={() => void start()}>
        {state === 'busy' ? w.updating : w.update}
      </button>
    </Message>
  );
}

function Message({ mood, still, title, text, celebrate = 0, children }: { mood: MascotMood; still: boolean; title: string; text: string | null; celebrate?: number; children?: ReactNode }) {
  return (
    <main className="popup-message">
      <Mascot mood={mood} size={124} motionless={still} cheer={celebrate > 0 ? celebrate : null} />
      <h2 style={{ '--letters': Array.from(title).length } as CSSProperties}>{title}</h2>
      {text && <p>{text}</p>}
      {children && <div className="popup-message-more">{children}</div>}
    </main>
  );
}

function countdownText(c: Countdown, { popup, intl }: ReturnType<typeof useI18n>['m']): string {
  const k = popup.important;
  switch (c.kind) {
    case 'today':
      return k.today;
    case 'tomorrow':
      return k.tomorrow;
    case 'days':
      return k.days(c.n);
    case 'ongoing':
      return k.ongoing(formatDateKey(c.until, intl, { day: 'numeric', month: 'short' }));
    case 'ongoingOpen':
      return k.ongoingOpen;
  }
}

/** The nearest date of the academic calendar. */
function DateLine({ what, countdown, onOpen }: { what: string; countdown: Countdown; onOpen: () => void }) {
  const { m, locale } = useI18n();
  const when = countdownText(countdown, m);
  return (
    <button type="button" className="popup-date" aria-label={popupWords(locale).dates(`${what}, ${when}`)} onClick={onOpen}>
      <CalendarIcon width={17} height={17} />
      <span className="shrink-0 font-semibold tabular-nums">{when}</span>
      <MiddleText className="text-muted-foreground">{what}</MiddleText>
    </button>
  );
}

function LoadingHero() {
  return (
    <div className="popup-hero" aria-hidden="true">
      <Bone sky w={176} h={28} radius={14} />
      <Bone sky w={214} h={24} radius={12} mt={16} />
      <Bone sky w={96} h={12} mt={14} />
    </div>
  );
}

function LoadingRows() {
  return (
    <div aria-hidden="true">
      <Bone w={190} h={12} mt={6} />
      {[1, 3].map((rows) => (
        <div key={rows}>
          <Bone w={72} h={11} mt={22} />
          {Array.from({ length: rows }, (_, i) => (
            <div key={i} className="mt-4 flex items-center gap-3.5">
              <Bone w={26} h={26} radius={13} />
              <span className="grid flex-1 gap-2">
                <Bone w={138 - i * 12} h={13} />
                <Bone w={82 + i * 14} h={11} />
              </span>
              <span className="grid justify-items-end gap-2">
                <Bone w={44} h={12} />
                <Bone w={56} h={10} />
              </span>
            </div>
          ))}
        </div>
      ))}
    </div>
  );
}
