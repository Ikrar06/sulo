// The quiet ask for feedback on the overview (1.2.0, core feedback/ask.ts): one line, a button that opens the
// form in a new tab, "Nanti saja" and "Tidak, terima kasih". Nothing is sent by Sulo; the links are Sulo's own.
import { useEffect, useState } from 'react';
import { answerAsk, askToShow, type FeedbackAsk } from '@sulo/core/feedback/ask';
import { feedbackWords } from '@sulo/core/i18n/feedback';
import { CHROME_STORE_URL, FEEDBACK_FORM_URL, isShownLink } from '@sulo/core/links';
import { useI18n } from '@sulo/ui/i18n';
import { Button } from '@sulo/ui/ui/button';
import { InfoCircleIcon } from '@sulo/ui/dashboard-icons';
import { local } from './data';

export function FeedbackAskLine({ now, onboarded, problem }: { now: number; onboarded: boolean; problem: boolean }) {
  const { locale } = useI18n();
  const w = feedbackWords(locale);
  const [ask, setAsk] = useState<FeedbackAsk | null>(null);

  // Decided once per visit of the page: it does not appear or vanish while the student is reading.
  useEffect(() => {
    let alive = true;
    void askToShow(local, now, { onboarded, releaseNotice: false, problem })
      .then((a) => alive && setAsk(a))
      .catch(() => undefined);
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [onboarded, problem]);

  if (ask === null || !isShownLink(FEEDBACK_FORM_URL)) return null;
  const answer = (kind: 'opened' | 'later' | 'never') => {
    setAsk(null);
    void answerAsk(local, ask.id, kind, Math.floor(Date.now() / 1000)).catch(() => undefined);
  };
  const text = ask.text ? (locale === 'en' ? ask.text.en : ask.text.id) : w.text;
  return (
    <section className="flex flex-wrap items-center gap-x-3 gap-y-2 rounded-xl border border-border bg-surface px-4 py-3" aria-label={w.label}>
      <InfoCircleIcon className="size-4 shrink-0 text-muted-foreground" />
      <p className="min-w-0 flex-1 basis-64 text-[14px]">{text}</p>
      <Button variant="outline" asChild>
        <a href={FEEDBACK_FORM_URL} target="_blank" rel="noopener noreferrer" onClick={() => answer('opened')}>
          {w.open}
        </a>
      </Button>
      {ask.store && (
        <Button variant="ghost" asChild>
          <a href={CHROME_STORE_URL} target="_blank" rel="noopener noreferrer" onClick={() => answer('opened')}>
            {w.store}
          </a>
        </Button>
      )}
      <Button variant="ghost" onClick={() => answer('later')}>
        {w.later}
      </Button>
      <Button variant="ghost" onClick={() => answer('never')}>
        {w.never}
      </Button>
    </section>
  );
}
