// Another SIKOLA account is signed in (Tahap 2, e2): the choice right on the dashboard. "Pakai akun ini"
// asks first, because it deletes the previous account's data in Sulo (not on SIKOLA); "Nanti saja" keeps
// that data hidden until the previous account is back.

import { useState } from 'react';
import { QuestionButtons, Window } from '@/components/kit/Window';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { useI18n } from '@sulo/ui/i18n';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';

export function MismatchCard({ deferred, onUseNew, onDefer }: { deferred: boolean; onUseNew: () => void; onDefer: () => void }) {
  const words = youWords(useI18n().locale);
  const w = words.other;
  const [asking, setAsking] = useState(false);
  return (
    <div className="kit-empty">
      <SuloMascot mood="stale" size={112} followCursor />
      <h2>{deferred ? w.deferredTitle : w.title}</h2>
      <p>{deferred ? w.deferredText : w.text}</p>
      <div>
        {!deferred && (
          <button type="button" className="kit-button" onClick={onDefer}>
            {w.later}
          </button>
        )}
        <button type="button" className="kit-button" data-kind={deferred ? undefined : 'main'} onClick={() => setAsking(true)}>
          {w.use}
        </button>
      </div>
      {asking && (
        <Window title={w.question} text={w.warning} onClose={() => setAsking(false)}>
          <QuestionButtons
            cancel={words.cancel}
            confirm={w.use}
            onCancel={() => setAsking(false)}
            onConfirm={() => {
              setAsking(false);
              onUseNew();
            }}
          />
        </Window>
      )}
    </div>
  );
}
