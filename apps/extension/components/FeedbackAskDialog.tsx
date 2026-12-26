// The ask for feedback (1.2.0, core feedback/ask.ts), as a dialog over a dimmed page in the popup and on the
// overview (owner, 2 Dec 2026: it should stand out and be answered or closed). It opens once the page has
// settled; Escape counts as "Nanti saja". The buttons are plain links that open a new tab; nothing is sent by
// Sulo, and the links are Sulo's own.
import { useEffect, useRef, useState } from 'react';
import { answerAsk, askToShow, type FeedbackAsk } from '@sulo/core/feedback/ask';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { feedbackWords } from '@sulo/core/i18n/feedback';
import { CHROME_STORE_URL, FEEDBACK_ASK_URL, isShownLink } from '@sulo/core/links';
import type { KeyValueStore } from '@sulo/core/types';
import { useI18n } from '@sulo/ui/i18n';
import { AlertDialog, AlertDialogContent, AlertDialogDescription, AlertDialogTitle } from '@sulo/ui/ui/alert-dialog';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import './kit/kit.css';

/** The page's own entrance is over before the dialog opens (ms). */
const ASK_OPEN_DELAY_MS = 600;

type Answer = 'opened' | 'later' | 'never';

/** `problem`: not the moment. A problem line is on screen, or a class or a deadline is near (goodMomentToAsk). */
export function FeedbackAskDialog({ store, now, onboarded, problem }: { store: KeyValueStore; now: number; onboarded: boolean; problem: boolean }) {
  const { locale } = useI18n();
  const w = feedbackWords(locale);
  const [ask, setAsk] = useState<FeedbackAsk | null>(null);
  const [open, setOpen] = useState(false);
  const answered = useRef(false);

  // Decided once per visit of the page.
  useEffect(() => {
    let alive = true;
    let timer: ReturnType<typeof setTimeout> | null = null;
    void askToShow(store, now, { onboarded, releaseNotice: false, problem })
      .then((a) => {
        if (!alive || a === null || !isShownLink(FEEDBACK_ASK_URL)) return;
        setAsk(a);
        // Never over another window or menu; the next visit asks.
        timer = setTimeout(() => alive && !document.querySelector('[role="alertdialog"], [role="dialog"], [role="menu"]') && setOpen(true), ASK_OPEN_DELAY_MS);
      })
      .catch(() => undefined);
    return () => {
      alive = false;
      if (timer !== null) clearTimeout(timer);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [store, onboarded, problem]);

  if (ask === null) return null;
  const answer = (kind: Answer) => {
    if (answered.current) return;
    answered.current = true;
    setOpen(false);
    void answerAsk(store, ask.id, kind, Math.floor(Date.now() / 1000)).catch(() => undefined);
  };
  return (
    <AlertDialog open={open} onOpenChange={(o) => !o && answer('later')}>
      <AlertDialogContent className="max-w-[460px] p-[30px]">
        <div className="kit-peek" aria-hidden="true">
          <SuloMascot mood="happy" size={104} motion="off" />
        </div>
        <AlertDialogTitle className="text-[25px] leading-[30px] tracking-[-0.8px]">{youWords(locale).ask.title}</AlertDialogTitle>
        <AlertDialogDescription className="mt-2 text-[15px] leading-[22px] text-muted-foreground">{ask.text ? (locale === 'en' ? ask.text.en : ask.text.id) : youWords(locale).ask.text}</AlertDialogDescription>
        <div className="mt-4 grid gap-2">
          <a href={FEEDBACK_ASK_URL} target="_blank" rel="noopener noreferrer" className="kit-button" data-kind="main" data-size="medium" onClick={() => answer('opened')}>
            {w.open}
          </a>
          {ask.store && (
            <a href={CHROME_STORE_URL} target="_blank" rel="noopener noreferrer" className="kit-button" data-size="medium" onClick={() => answer('opened')}>
              {w.store}
            </a>
          )}
          <div className="grid grid-cols-2 gap-2">
            <button type="button" className="kit-button" data-kind="plain" data-size="medium" onClick={() => answer('later')}>
              {w.later}
            </button>
            <button type="button" className="kit-button" data-kind="plain" data-size="medium" onClick={() => answer('never')}>
              {w.never}
            </button>
          </div>
        </div>
      </AlertDialogContent>
    </AlertDialog>
  );
}
