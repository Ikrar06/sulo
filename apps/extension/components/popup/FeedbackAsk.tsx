// The quiet ask for feedback in the popup (1.2.0, core feedback/ask.ts): a small block under the status line,
// only when nothing else needs the student's attention. The button opens the form in a new tab; nothing is
// sent by Sulo, and the links are Sulo's own.
import { useEffect, useState } from 'react';
import { answerAsk, askToShow, type FeedbackAsk as Ask } from '@sulo/core/feedback/ask';
import { feedbackWords } from '@sulo/core/i18n/feedback';
import { CHROME_STORE_URL, FEEDBACK_FORM_URL, isShownLink } from '@sulo/core/links';
import type { KeyValueStore } from '@sulo/core/types';
import { useI18n } from '@sulo/ui/i18n';
import { Button } from '@sulo/ui/ui/button';

export function PopupFeedbackAsk({ store, now }: { store: KeyValueStore; now: number }) {
  const { locale } = useI18n();
  const w = feedbackWords(locale);
  const [ask, setAsk] = useState<Ask | null>(null);

  // Decided once when the popup opens: it does not appear or vanish while the list is being read.
  useEffect(() => {
    let alive = true;
    void askToShow(store, now, { onboarded: true, releaseNotice: false, problem: false })
      .then((a) => alive && setAsk(a))
      .catch(() => undefined);
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [store]);

  if (ask === null || !isShownLink(FEEDBACK_FORM_URL)) return null;
  const answer = (kind: 'opened' | 'later' | 'never') => {
    setAsk(null);
    void answerAsk(store, ask.id, kind, Math.floor(Date.now() / 1000)).catch(() => undefined);
  };
  const quiet = 'rounded text-[12px] text-muted-foreground underline underline-offset-2 outline-none hover:text-foreground focus-ring:ring-2 focus-ring:ring-focus';
  return (
    <section aria-label={w.label} className="space-y-2 rounded-lg bg-surface-raised px-3 py-2.5 text-[13px] leading-snug">
      <p>{ask.text ? (locale === 'en' ? ask.text.en : ask.text.id) : w.text}</p>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
        <Button size="xs" variant="outline" asChild>
          <a href={FEEDBACK_FORM_URL} target="_blank" rel="noopener noreferrer" onClick={() => answer('opened')}>
            {w.open}
          </a>
        </Button>
        {ask.store && (
          <a className={quiet} href={CHROME_STORE_URL} target="_blank" rel="noopener noreferrer" onClick={() => answer('opened')}>
            {w.store}
          </a>
        )}
        <button type="button" className={quiet} onClick={() => answer('later')}>
          {w.later}
        </button>
        <button type="button" className={quiet} onClick={() => answer('never')}>
          {w.never}
        </button>
      </div>
    </section>
  );
}
