// "Semua siap" (Figma 70:4034): Sulo hops once, without light or stars around it, and the one thing that
// was turned on for the student stands there with its switch.

import { GlassIcon } from '@/components/kit/GlassIcon';
import { Switch } from '@/components/kit/Switch';
import { useWatch } from '@/components/use-watch';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { useI18n } from '@sulo/ui/i18n';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import { onSky } from './Frame';

export function Ready({ mood, name, line, watch, onOpen }: { mood: SkyMood; name: string; line: string; /** Offered after a first setup, not after changing accounts. */ watch: boolean; onOpen: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).ready;
  return (
    <div className="setup-ready" data-theme={onSky(mood)}>
      <SuloMascot mood="happy" size={214} effects={false} reaction={{ name: 'celebrate', key: 1 }} />
      <h1 id="setup-title" tabIndex={-1}>
        {w.title(name)}
      </h1>
      <p>{line}</p>
      {watch && <WatchCard first />}
      <button type="button" className="kit-button" data-kind="main" onClick={onOpen}>
        {w.dashboard}
      </button>
    </div>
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
      <GlassIcon name="reminder" size={42} />
      <span className="min-w-0 flex-1">
        <span className="block text-[16px] leading-5 font-semibold tracking-[-0.3px]">{title}</span>
        <span className="block text-[14px] leading-[18px]">{line}</span>
      </span>
      <Switch on={on} label={title} disabled={disabled} onChange={onChange} />
    </div>
  );
}
