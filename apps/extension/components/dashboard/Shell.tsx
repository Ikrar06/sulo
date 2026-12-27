import { useLayoutEffect, useMemo, useRef, useState, type ComponentType, type ReactNode } from 'react';
import { useI18n } from '@sulo/ui/i18n';
import { useQuietRefresh } from '@/components/quiet-refresh';
import {
  BellIcon,
  BellSolidIcon,
  CalendarIcon,
  CalendarSolidIcon,
  CoursesIcon,
  CoursesSolidIcon,
  EyeIcon,
  EyeOffIcon,
  GradesIcon,
  GradesSolidIcon,
  PersonIcon,
  RefreshIcon,
  TasksIcon,
  TasksSolidIcon,
  TodayIcon,
  TodaySolidIcon,
  type IconProps,
} from '@/components/kit/icons';
import { Logo } from '@/components/kit/Logo';
import { HeaderSlotsContext, type HeaderSlots } from './header-tools';
import { useDark } from '@/lib/ui/use-dark';
import { Sky } from './Sky';
import type { ThemeSky } from '@/lib/theme-pictures';
import { firstPageOf, menuEntryOf, visibleMenu, type MenuEntry } from '@sulo/core/dashboard/ext-menu';
import { routeHash, type Page } from '@sulo/core/dashboard/routes';
import { isDarkSky, skyMood } from '@sulo/core/dashboard/sky-mood';
import { formatAgo } from '@sulo/core/format/time';
import { ext2Words } from '@sulo/core/i18n';
import type { DashMessages } from '@sulo/core/i18n/dashboard';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { gradeWords } from '@sulo/core/i18n/ext2-grades';
import type { Theme } from '@sulo/core/prefs';
import type { You } from '@sulo/core/view/you';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@sulo/ui/ui/tooltip';
import './dashboard.css';
import './shell.css';

// The dashboard's frame (2.0.0): the sky, the glass sidebar with six entries and the profile, and
// the page on its sheet. Measures and colors: shell.css and assets/theme.css.

type IconType = ComponentType<IconProps>;
/** Each entry's drawing, and the same drawing filled for the current one. */
const ICONS: Record<Exclude<MenuEntry, 'kamu'>, { line: IconType; solid: IconType }> = {
  'hari-ini': { line: TodayIcon, solid: TodaySolidIcon },
  tugas: { line: TasksIcon, solid: TasksSolidIcon },
  kalender: { line: CalendarIcon, solid: CalendarSolidIcon },
  kuliah: { line: CoursesIcon, solid: CoursesSolidIcon },
  nilai: { line: GradesIcon, solid: GradesSolidIcon },
  kabar: { line: BellIcon, solid: BellSolidIcon },
};

const ring = 'focus-ring:ring-2 focus-ring:ring-focus';

export interface ShellProps {
  page: Page;
  d: DashMessages;
  /** Unseen news, shown as a count next to the entry. */
  unseen: number;
  lastSyncAt: number | null;
  now: number;
  syncing: boolean;
  /** Resolves true when the click sent nothing and the data is recent ("Sudah terbaru"). */
  onRefresh: (() => Promise<boolean>) | null;
  /** The refresh button's text ("Perbarui" by default; "Muat ulang daftar" on Mata kuliah). */
  refreshLabel?: string;
  /** Whether "Diperbarui 5 menit lalu" belongs to this page's data; off where it would mislead. */
  showUpdated?: boolean;
  /** Kept for callers of 1.2.0: the notice is opened from the About page now. */
  onOpenPrivacy?: () => void;
  /** Pages left out of the sidebar (Jadwal and Nilai while the NEOSIA module is off). */
  hiddenPages?: ReadonlySet<Page>;
  /** Privacy mode: the eye button, only on pages with names, grades or credits. */
  /** The eye, on pages that show grades. */
  grades: { shown: boolean; toggle: () => void } | null;
  /** The profile at the bottom of the sidebar; without it, "Kamu" and a person. */
  you?: You;
  theme?: Theme;
  timeZone?: string;
  /** Another sky than the ordinary one. */
  sky?: ThemeSky | null;
  children: ReactNode;
}

export function DashboardShell({ page, d, unseen, lastSyncAt, now, syncing, onRefresh, refreshLabel, showUpdated = true, hiddenPages, grades, you, theme = 'system', timeZone = 'Asia/Makassar', sky = null, children }: ShellProps) {
  const { m, locale } = useI18n();
  const w = ext2Words(locale);
  const popup = popupWords(locale);
  const quiet = useQuietRefresh(onRefresh ?? (async () => false));
  const [tools, setTools] = useState<HTMLElement | null>(null);
  const [note, setNote] = useState<HTMLElement | null>(null);
  const [hero, setHero] = useState<HTMLElement | null>(null);
  const slots = useMemo<HeaderSlots>(() => ({ tools, note, hero }), [tools, note, hero]);

  const mood = skyMood(now, timeZone, useDark(theme));
  const skyTheme = isDarkSky(mood) ? 'dark' : 'light';
  const shape = page === 'ringkasan' ? 'today' : 'page';
  const entry = menuEntryOf(page);

  // On a narrow window the menu scrolls sideways: the current entry is brought to its middle.
  const menu = useRef<HTMLElement>(null);
  useLayoutEffect(() => {
    const at = menu.current?.querySelector<HTMLElement>('[aria-current]');
    if (menu.current && at) menu.current.scrollLeft = at.offsetLeft - menu.current.offsetLeft - (menu.current.clientWidth - at.offsetWidth) / 2;
  }, [entry]);

  const updatedAgo = lastSyncAt ? m.popup.updatedAgo(formatAgo(lastSyncAt, now, m)) : m.popup.neverUpdated;
  // The overview always says how old its data is; other pages only answer a click, and keep the age as the button's hint.
  const answer = syncing ? popup.updating : quiet.upToDate ? m.popup.upToDate : null;
  const updated = showUpdated ? (answer ?? (shape === 'today' ? updatedAgo : null)) : null;

  return (
    <div className="shell" data-shape={shape} data-sky={skyTheme}>
      <Sky mood={mood} shape={shape} other={sky?.urls} />

      <aside className="shell-side shell-glass" data-theme={skyTheme}>
        <a href={routeHash('ringkasan')} className={`shell-brand outline-none ${ring}`}>
          <Logo height={38} />
        </a>
        <nav ref={menu} aria-label={d.nav.label} className="shell-nav">
          {visibleMenu(hiddenPages).map((e) => {
            const current = e === entry;
            const Icon = current ? ICONS[e].solid : ICONS[e].line;
            return (
              <a key={e} href={routeHash(firstPageOf(e))} aria-current={current ? 'page' : undefined} className={`shell-entry ${ring}`}>
                <Icon className="shrink-0" />
                <span className="flex-1">{w.nav[e]}</span>
                {e === 'kabar' && unseen > 0 && (
                  <span className="flex h-6 min-w-6 items-center justify-center rounded-full bg-primary px-1.5 text-[13px] text-white tabular-nums shadow-none [background-image:none]">{unseen > 99 ? '99+' : unseen}</span>
                )}
              </a>
            );
          })}
        </nav>
        <a href={routeHash(firstPageOf('kamu'))} aria-current={entry === 'kamu' ? 'page' : undefined} aria-label={you && you.name !== w.nav.kamu ? `${w.nav.kamu}, ${you.name}` : w.nav.kamu} className={`shell-entry shell-you ${ring}`}>
          <span className="shell-avatar" aria-hidden="true">
            {you?.initial ?? <PersonIcon />}
          </span>
          <span className="shell-you-text">
            <span className="shell-you-name block truncate leading-[19px]" title={you?.name}>
              {you?.name ?? w.nav.kamu}
            </span>
            {you?.line && <span className="shell-you-line mt-0.5 block text-[13px] leading-4 font-medium">{you.line}</span>}
          </span>
        </a>
        <p className="shell-small">{m.disclaimerShort}</p>
      </aside>

      <main className="shell-main">
        <header className="shell-header" data-theme={skyTheme}>
          <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3">
            <div className={`min-w-0 ${shape === 'today' ? 'self-center' : ''}`}>
              {/* The overview's title is what fills its sky; the page's name stays for screen readers. "Kamu" goes by the nickname. */}
              <h1 className={shape === 'today' ? 'sr-only' : 'shell-title'}>{entry === 'kamu' && you ? you.name : w.nav[entry]}</h1>
              <div ref={setNote} className={`shell-note empty:hidden ${shape === 'today' ? '' : 'mt-2'}`} />
            </div>
            <div className={`flex flex-wrap items-center gap-2 ${shape === 'today' ? '' : 'mt-2.5'}`}>
              <span role="status" className={`text-[14.5px] ${updated ? 'mr-0.5' : 'sr-only'}`}>
                {onRefresh ? updated : null}
              </span>
              {/* The page's own actions (header-tools.tsx), before Perbarui. */}
              <span ref={setTools} className="contents" />
              {onRefresh && (
                <button type="button" onClick={quiet.click} disabled={syncing} title={showUpdated && !updated ? updatedAgo : undefined} className={`shell-button shell-glass ${ring}`}>
                  <RefreshIcon width={18} height={18} className={syncing ? 'motion-safe:animate-spin' : quiet.spinning ? 'motion-safe:animate-[spin_300ms_ease-out_1]' : ''} />
                  {refreshLabel ?? popup.refresh}
                </button>
              )}
              {/* The one eye for every grade on the page, closed while they are hidden. Privacy mode is a switch in Kamu. */}
              {grades && <GradesButton shown={grades.shown} onToggle={grades.toggle} label={grades.shown ? gradeWords(locale).hide : gradeWords(locale).show} />}
            </div>
          </div>
          <div ref={setHero} className="flex flex-1 flex-col empty:hidden" />
        </header>
        <div className="shell-sheet">
          <div className="shell-content">
            <HeaderSlotsContext.Provider value={slots}>{children}</HeaderSlotsContext.Provider>
          </div>
        </div>
      </main>
    </div>
  );
}

function GradesButton({ shown, onToggle, label }: { shown: boolean; onToggle: () => void; label: string }) {
  return (
    <TooltipProvider>
      <Tooltip>
        <TooltipTrigger asChild>
          <button type="button" data-round="" aria-pressed={shown} aria-label={label} onClick={onToggle} className={`shell-button shell-glass ${ring}`}>
            {shown ? <EyeIcon /> : <EyeOffIcon />}
          </button>
        </TooltipTrigger>
        <TooltipContent sideOffset={6}>{label}</TooltipContent>
      </Tooltip>
    </TooltipProvider>
  );
}
