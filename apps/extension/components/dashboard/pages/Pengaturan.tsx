// "Kamu", 2.0.0: accounts and settings, help, and "Tentang Sulo" on one page (hashes #pengaturan,
// #bantuan, #tentang and the sections of 1.2.0; core view/you-page.ts knows them all). The parts stand
// at the left, the chosen one in the middle, help and the rest at the right.

import { lazy, Suspense, useEffect, useState } from 'react';
import { browser } from 'wxt/browser';
import { ChevronRightIcon, EditIcon } from '@/components/kit/icons';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { AppIcon } from '@/components/kit/Logo';
import { routeHash } from '@sulo/core/dashboard/routes';
import { formatAgo } from '@sulo/core/format/time';
import { helpId, helpWords, TOP_QUESTIONS } from '@sulo/core/i18n/ext2-help';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { FEEDBACK_FORM_URL } from '@sulo/core/links';
import { YOU_TABS, youPlace, type YouTab } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { HeaderNote, HeaderTools } from '../header-tools';
import type { PageProps } from '../types';
import { Accounts } from '../you/Accounts';
import { About, Help, HelpSearch } from '../you/Help';
import { LinkRow, Part } from '../you/parts';
import { ReportWindow } from '../you/ReportWindow';
import { CampusDates, PrivacyAndData, Reminders, Sending } from '../you/Settings';
import '../you/you.css';

/** Development builds only: the branch is false in production, so the module is never bundled. */
const DevDiagnostics = import.meta.env.MODE === 'development' ? lazy(() => import('../DevDiagnostics')) : null;
/** Usage statistics and their export: development builds only (M7.1). */
const UsageStats = import.meta.env.MODE === 'development' ? lazy(() => import('../UsageStats')) : null;
// Tester and development builds: what the radar stored (counts and codes).
const RadarDiagnosis = import.meta.env.MODE !== 'production' ? lazy(() => import('../RadarDiagnosis')) : null;

const hashOf = (tab: YouTab) => (tab === 'akun' ? routeHash('pengaturan') : routeHash('pengaturan', tab));

export function PengaturanPage({ data, actions, route }: PageProps) {
  const { m, locale } = useI18n();
  const w = youWords(locale);
  const h = helpWords(locale);
  const place = youPlace(route);
  const { view, part } = place;
  const [query, setQuery] = useState('');
  const [answer, setAnswer] = useState<string | null>(null);
  const [reporting, setReporting] = useState(false);
  const [editing, setEditing] = useState(0);
  const { lastSyncAt } = data.view;

  const askedAnswer = route.page === 'bantuan' && route.detail ? helpId(route.detail) : null;
  const showAnswer = (id: string) => {
    setQuery('');
    setAnswer(id);
  };
  useEffect(() => {
    if (askedAnswer !== null) showAnswer(askedAnswer);
    // The address itself: two addresses can lead to one answer (helpId).
  }, [askedAnswer, route.detail]);
  // The name is only put under the cursor once per click on "Ubah profil".
  useEffect(() => {
    if (view !== 'akun') setEditing(0);
  }, [view]);
  // After the answer or the part is there.
  useEffect(() => {
    const target = askedAnswer !== null ? `faq-${askedAnswer}` : part;
    if (target !== null) document.getElementById(target)?.scrollIntoView({ block: askedAnswer !== null ? 'nearest' : 'start' });
  }, [askedAnswer, part, view]);
  useEffect(() => {
    if (place.window === 'laporan') setReporting(true);
  }, [place.window]);

  const search = (next: string) => {
    setQuery(next);
    if (view !== 'bantuan' && next.trim() !== '') location.hash = routeHash('bantuan');
  };
  const settings = { w, data, actions };

  return (
    <div className="you">
      <HeaderNote>{lastSyncAt === null ? m.popup.neverUpdated : m.popup.updatedAgo(formatAgo(lastSyncAt, data.now, m))}</HeaderNote>
      <HeaderTools>
        <button
          type="button"
          className="shell-button shell-glass outline-none focus-ring:ring-2 focus-ring:ring-focus"
          onClick={() => {
            if (view !== 'akun') location.hash = routeHash('pengaturan');
            setEditing((n) => n + 1);
          }}
        >
          <EditIcon width={17} height={17} />
          {w.edit}
        </button>
      </HeaderTools>

      <nav aria-label={w.tabsLabel} className="you-tabs">
        {YOU_TABS.map((tab) => (
          <a key={tab} href={hashOf(tab)} aria-current={tab === view ? 'page' : undefined}>
            {w.tabs[tab]}
          </a>
        ))}
      </nav>

      <div className="you-main">
        {view === 'akun' && <Accounts {...settings} asked={place.window === 'neosia' || place.window === 'sipakamase' ? place.window : null} editing={editing} />}
        {view === 'pengingat' && <Reminders {...settings} />}
        {view === 'kalender' && <CampusDates {...settings} />}
        {view === 'kirim' && <Sending {...settings} />}
        {view === 'privasi' && <PrivacyAndData {...settings} />}
        {view === 'bantuan' && <Help h={h} query={query} onQuery={search} open={answer} onOpen={setAnswer} />}
        {view === 'tentang' && <About ready={data.notices.ready} w={w} locale={locale} />}
        {view === 'privasi' && (
          <Suspense fallback={null}>
            {UsageStats && <UsageStats data={data} />}
            {RadarDiagnosis && <RadarDiagnosis data={data} />}
            {DevDiagnostics && <DevDiagnostics data={data} />}
          </Suspense>
        )}
      </div>

      <aside className="you-side">
        <Part title={h.title}>
          <HelpSearch h={h} query={query} onQuery={search} className="you-search-side" />
          {TOP_QUESTIONS.map((id) => (
            <a key={id} href={routeHash('bantuan', id)} className="you-top" onClick={() => showAnswer(id)}>
              <span className="min-w-0 flex-1">{h.groups.flatMap((g) => g.entries).find((e) => e.id === id)!.q}</span>
              <ChevronRightIcon width={17} height={17} className="shrink-0" />
            </a>
          ))}
          <a href={routeHash('bantuan')} aria-current={view === 'bantuan' ? 'page' : undefined} className="you-text-link">
            {h.all}
          </a>
        </Part>
        <Part title={w.more}>
          <LinkRow icon={<GlassIcon name="feedback" size={46} />} title={w.feedback} hint={w.feedbackLine} href={FEEDBACK_FORM_URL} outside />
          <LinkRow icon={<GlassIcon name="fix" size={46} />} title={w.report} hint={w.reportLine} onClick={() => setReporting(true)} />
          <LinkRow icon={<GlassIcon name="lock" size={46} />} title={w.privacyRow} hint={w.privacyRowLine} href={hashOf('privasi')} current={view === 'privasi'} />
          <LinkRow icon={<AppIcon size={38} />} title={w.aboutSulo} hint={w.version(browser.runtime.getManifest().version)} href={routeHash('tentang')} current={view === 'tentang'} />
        </Part>
      </aside>

      {reporting && <ReportWindow {...settings} onClose={() => setReporting(false)} />}
    </div>
  );
}
