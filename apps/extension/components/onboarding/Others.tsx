// What the same page is opened for later: another account, a saved choice, and what is new.

import { ExternalIcon } from '@/components/kit/icons';
import { dashboardPath } from '@sulo/core/dashboard/routes';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import { siteNames } from '@sulo/core/i18n/ext2-names';
import { sipakamaseWords } from '@sulo/core/i18n/sipakamase';
import { entryText, type WhatsNewEntry } from '@sulo/core/onboarding/whats-new';
import { useI18n } from '@sulo/ui/i18n';
import { Panel } from './Frame';
import { WatchCard } from './Ready';

const newTab = { target: '_blank', rel: 'noopener noreferrer' } as const;

/** Another SIKOLA account is signed in: the same two ways on as in the popup. */
export function OtherAccount({ onUse, onLater }: { onUse: () => void; onLater: () => void }) {
  const { locale } = useI18n();
  const w = popupWords(locale).account;
  return (
    <Panel title={w.title} line={w.text}>
      <p className="mt-4 text-[15.5px] leading-[22px]">{w.note}</p>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={onUse}>
          {w.use}
        </button>
        <button type="button" className="kit-button" onClick={onLater}>
          {w.later}
        </button>
      </div>
    </Panel>
  );
}

/** Someone signed in to SIKOLA with another account while this page was open. */
export function AccountChanged({ onReload }: { onReload: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).changed;
  return (
    <Panel title={w.title} line={w.line}>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={onReload}>
          {w.reload}
        </button>
      </div>
    </Panel>
  );
}

export function Saved({ note, onBack, onClose }: { note: string | null; onBack: () => void; onClose: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).manage;
  return (
    <Panel title={w.saved.title} line={w.saved.line}>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={onBack}>
          {w.back}
        </button>
        <button type="button" className="kit-button" onClick={onClose}>
          {w.close}
        </button>
      </div>
      {note && (
        <p role="status" className="mt-4 text-[14.5px] leading-5 text-muted-foreground">
          {note}
        </p>
      )}
    </Panel>
  );
}

export function NothingChanged() {
  const { locale } = useI18n();
  return <Panel title={setupWords(locale).manage.same} />;
}

export function WhatsNew({ entries, privacyChanged, onDone }: { entries: readonly WhatsNewEntry[]; privacyChanged: boolean; onDone: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).news;
  return (
    <Panel title={w.title}>
      <ul className="setup-news">
        {siteNames(entries).map((entry) => {
          const { title, body } = entryText(entry, locale);
          return (
            <li key={`${entry.noticeVersion}-${entry.id}`}>
              <h2>{title}</h2>
              <p>{body}</p>
              {entry.action === 'watch' && <WatchCard />}
              {entry.action === 'sipakamase' && (
                <a className="kit-button" data-size="small" href={dashboardPath('pengaturan', 'sipakamase')} {...newTab}>
                  {siteNames(sipakamaseWords(locale).connectCta)}
                  <ExternalIcon width={17} height={17} />
                </a>
              )}
            </li>
          );
        })}
      </ul>
      {privacyChanged && (
        <p className="mt-5 text-[15px] leading-[22px]">
          {w.privacy}{' '}
          <a className="setup-link" href="/privacy.html" {...newTab}>
            {w.policy}
          </a>
        </p>
      )}
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={onDone}>
          {w.ok}
        </button>
      </div>
    </Panel>
  );
}
