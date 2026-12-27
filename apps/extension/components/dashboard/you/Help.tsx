// Questions and answers, one open at a time (core i18n/ext2-help.ts), and "Tentang Sulo".

import { browser } from 'wxt/browser';
import { ChevronDownIcon, CloseIcon, SearchIcon } from '@/components/kit/icons';
import { AppIcon } from '@/components/kit/Logo';
import { useUpdate } from '@/components/Notices';
import type { Locale } from '@sulo/core/i18n';
import { findHelp, type HelpWords } from '@sulo/core/i18n/ext2-help';
import { noticeWords } from '@sulo/core/i18n/ext2-notices';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';
import { CREATOR_LINKS, FEEDBACK_FORM_URL, isShownLink, REPO_URL, TRAKTEER_URL, whatsNewPage } from '@sulo/core/links';
import { LinkRow, Part } from './parts';

export function HelpSearch({ h, query, onQuery, className = '' }: { h: HelpWords; query: string; onQuery: (query: string) => void; className?: string }) {
  return (
    <div role="search" className={`you-search ${className}`}>
      <SearchIcon width={18} height={18} />
      <input type="text" aria-label={h.search} placeholder={h.search} value={query} autoComplete="off" onChange={(e) => onQuery(e.target.value)} onKeyDown={(e) => e.key === 'Escape' && onQuery('')} />
      {query !== '' && (
        <button type="button" aria-label={h.clear} title={h.clear} onClick={() => onQuery('')}>
          <CloseIcon width={16} height={16} />
        </button>
      )}
    </div>
  );
}

export function Help({ h, query, onQuery, open, onOpen }: { h: HelpWords; query: string; onQuery: (query: string) => void; open: string | null; onOpen: (id: string | null) => void }) {
  const groups = findHelp(h.groups, query);
  return (
    <>
      <HelpSearch h={h} query={query} onQuery={onQuery} className="you-search-inline" />
      <p role="status" className="sr-only">
        {query.trim() !== '' && groups.length === 0 ? h.none : ''}
      </p>
      {groups.length === 0 ? (
        <div className="you-none">
          <h2>{h.none}</h2>
          <p className="you-note">{h.noneLine}</p>
          <a href={FEEDBACK_FORM_URL} target="_blank" rel="noopener noreferrer" className="kit-button mt-4" data-size="medium">
            {h.ask}
          </a>
        </div>
      ) : (
        groups.map((group) => (
          <Part key={group.title} title={group.title}>
            {group.entries.map((e) => {
              const shown = open === e.id;
              return (
                <div key={e.id} id={`faq-${e.id}`} className="you-question">
                  <h3>
                    <button type="button" aria-expanded={shown} aria-controls={`answer-${e.id}`} onClick={() => onOpen(shown ? null : e.id)}>
                      <span className="flex-1">{e.q}</span>
                      <ChevronDownIcon width={18} height={18} />
                    </button>
                  </h3>
                  <p id={`answer-${e.id}`} hidden={!shown}>
                    {e.a}
                  </p>
                </div>
              );
            })}
          </Part>
        ))
      )}
    </>
  );
}

/** `ready`: a newer version the browser already has. */
export function About({ w, locale, ready }: { w: Ext2YouWords; locale: Locale; ready: string | null }) {
  const n = noticeWords(locale);
  const update = useUpdate();
  const t = w.aboutPage;
  const maker = CREATOR_LINKS.find((l) => l.id === 'web');
  return (
    <>
      <div className="you-app">
        <AppIcon size={64} />
        <div className="min-w-0 flex-1">
          <h2>{w.version(browser.runtime.getManifest().version)}</h2>
          <p className="you-note" role="status">
            {ready === null ? t.versionLine : update.state === 'notYet' ? n.notYet : n.ready(ready)}
          </p>
        </div>
        {ready !== null && (
          <button type="button" className="kit-button shrink-0" data-size="medium" aria-disabled={update.state === 'busy' || undefined} onClick={() => void update.start()}>
            {update.state === 'busy' ? n.updating : n.reload}
          </button>
        )}
      </div>
      <Part title={t.what}>
        <p className="you-text">{t.whatText}</p>
      </Part>
      <Part title={t.rest}>
        <LinkRow title={t.whatsNew} href={whatsNewPage(locale)} outside />
        <LinkRow title={w.privacy.policy} href={browser.runtime.getURL('/privacy.html')} outside />
        {isShownLink(REPO_URL) && <LinkRow title={t.source} href={REPO_URL} outside />}
        {isShownLink(TRAKTEER_URL) && <LinkRow title={t.treat} href={TRAKTEER_URL} outside />}
        {maker && isShownLink(maker.url) && <LinkRow title={t.maker} hint="Ikrar" href={maker.url} outside />}
      </Part>
    </>
  );
}
