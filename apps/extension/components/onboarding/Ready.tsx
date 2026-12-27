// "Semua siap" (Figma 70:4034): Sulo jumps up from below and lands, without light or stars around it. The
// two accounts that may follow are offered under it, as the phone does while signing in.

import { useEffect, useState, type ReactNode } from 'react';
import { CheckIcon } from '@/components/kit/icons';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { lessMotion } from '@/components/kit/motion';
import { Switch } from '@/components/kit/Switch';
import { useWatch } from '@/components/use-watch';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { ACCOUNT_NAMES } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import '@/components/dashboard/you/you.css';
import { onSky } from './Frame';

/** As long as `setup-land` in setup.css: then it is down, and glad. */
const LAND_MS = 560;

export interface OptionalAccount {
  id: 'neosia' | 'sipakamase';
  connected: boolean;
  /** Why connecting did not work, where it was tried. */
  notice: 'denied' | 'failed' | null;
  busy: boolean;
  onConnect: () => void;
}

export function Ready({ mood, name, line, accounts, children, onOpen }: { mood: SkyMood; name: string; line: string; accounts: readonly OptionalAccount[]; children?: ReactNode; onOpen: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).ready;
  const [landed, setLanded] = useState(false);
  useEffect(() => {
    const timer = window.setTimeout(() => setLanded(true), lessMotion() ? 0 : LAND_MS);
    return () => window.clearTimeout(timer);
  }, []);
  return (
    <div className="setup-ready" data-theme={onSky(mood)}>
      <div className="setup-lands">
        <SuloMascot mood="happy" size={190} effects={false} reaction={landed ? { name: 'celebrate', key: 1 } : null} />
      </div>
      <h1 id="setup-title" tabIndex={-1} data-rise="5">
        {w.title(name)}
      </h1>
      <p data-rise="6">{line}</p>
      {accounts.length > 0 && (
        <ul className="setup-accounts" data-rise="7">
          {accounts.map((account) => (
            <Account key={account.id} {...account} />
          ))}
        </ul>
      )}
      <button type="button" className="kit-button" data-kind="main" data-rise="8" onClick={onOpen}>
        {w.dashboard}
      </button>
      {children}
    </div>
  );
}

function Account({ id, connected, notice, busy, onConnect }: OptionalAccount) {
  const { locale } = useI18n();
  const w = setupWords(locale).ready;
  const you = youWords(locale);
  const name = ACCOUNT_NAMES[id];
  return (
    <li>
      <span className="you-tile" data-account={id} aria-hidden="true">
        {id === 'neosia' ? 'N' : 'M'}
      </span>
      <span className="min-w-0 flex-1">
        <span className="block text-[16px] leading-5 font-semibold tracking-[-0.3px]">
          {name}
          {!connected && <span className="setup-optional"> {w.optional}</span>}
        </span>
        <span className="block text-[14px] leading-[18px]">{you.accountLine[notice ?? id]}</span>
      </span>
      {connected ? (
        <span className="you-pill">
          <CheckIcon width={14} height={14} />
          {w.connected}
        </span>
      ) : (
        <button type="button" className="kit-button" data-size="small" aria-label={you.actOn(w.connect, name)} disabled={busy} onClick={onConnect}>
          {w.connect}
        </button>
      )}
    </li>
  );
}

/** "Pantau tugas baru" with its switch. `first`: on where nobody has chosen yet. */
export function WatchCard({ first = false }: { first?: boolean }) {
  const { locale } = useI18n();
  const w = youWords(locale).remind;
  const state = useWatch(first);
  return state && <WatchRow title={w.watch} line={state.stopped ? w.watchStopped : w.watchLine} on={state.chosen} disabled={state.stopped} onChange={state.set} />;
}

export function WatchRow({ title, line, on, disabled = false, onChange }: { title: string; line: string; on: boolean; disabled?: boolean; onChange: (on: boolean) => void }) {
  return (
    <div className="setup-watch">
      <GlassIcon name="task" size={42} />
      <span className="min-w-0 flex-1">
        <span className="block text-[16px] leading-5 font-semibold tracking-[-0.3px]">{title}</span>
        <span className="block text-[14px] leading-[18px]">{line}</span>
      </span>
      <Switch on={on} label={title} disabled={disabled} onChange={onChange} />
    </div>
  );
}
