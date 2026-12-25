// Two lines in a task's details: what the lecturer accepts, as far as it is known, and a send that never came back.

import { useEffect, useState } from 'react';
import { CloseIcon } from '@/components/kit/icons';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import { kindsOf, sizeLabel } from '@sulo/core/view/hand-in';
import { useI18n } from '@sulo/ui/i18n';
import type { HandInGate } from './gate';

export function Limits({ cmid, gate }: { cmid: number; gate: HandInGate }) {
  const { m, locale } = useI18n();
  const w = submitWords(locale);
  const rules = gate.known(cmid);
  if (!rules) return null;
  const bySulo = rules.maxBytes === null || rules.maxBytes > gate.maxBytes;
  return (
    <p className="mt-3 text-[14.5px] leading-[19px] text-muted-foreground">
      {w.pickHint(w.limits(rules.maxFiles, kindsOf(rules.accepted), sizeLabel(bySulo ? gate.maxBytes : rules.maxBytes!, m.intl), bySulo))}
    </p>
  );
}

export function CutOff({ cmid, url, gate }: { cmid: number; url: string; gate: HandInGate }) {
  const { m, locale } = useI18n();
  const w = submitWords(locale);
  const [told, setTold] = useState(false);
  useEffect(() => {
    let live = true;
    void gate.interrupted(cmid).then((cut) => live && setTold(cut));
    return () => {
      live = false;
    };
  }, [cmid, gate]);
  if (!told) return null;
  const dismiss = () => {
    setTold(false);
    void gate.dismissInterrupted(cmid);
  };
  return (
    <div className="kit-card mt-4" role="status">
      <span className="min-w-0 flex-1">
        <span className="kit-card-title">{w.title.cut_off(1)}</span>
        <span className="kit-card-hint">{w.cutOffEarlier}</span>
      </span>
      <a className="kit-button" data-kind="card" data-size="small" href={url} target="_blank" rel="noopener noreferrer" onClick={dismiss}>
        {w.check}
      </a>
      <button type="button" className="hand-tool" aria-label={w.close} onClick={dismiss}>
        <CloseIcon width={18} height={18} />
      </button>
    </div>
  );
}
