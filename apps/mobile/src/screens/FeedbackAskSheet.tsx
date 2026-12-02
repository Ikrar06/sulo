// The ask for feedback on Ringkasan (1.2.0, core feedback/ask.ts), as a sheet over a dimmed screen (owner,
// 2 Dec 2026: it should stand out and be answered or closed). It rises once the screen has settled, never over
// another sheet. Closing it any other way (the scrim, Back, a drag) counts as "Nanti saja". The button opens the
// form in the phone's browser; nothing is sent by Sulo. The phone has no store to review Sulo in, so the form only.
import { useEffect, useRef, useState } from 'react';
import { answerAsk, askToShow, type FeedbackAsk } from '@sulo/core/feedback/ask';
import { feedbackWords } from '@sulo/core/i18n/feedback';
import { FEEDBACK_FORM_URL, isShownLink } from '@sulo/core/links';
import { useI18n } from '@sulo/ui/i18n';
import { PillButton } from '@sulo/ui/mobile/controls';
import { Sheet } from '@sulo/ui/mobile/sheet';
import { openSheetCount } from '@sulo/ui/mobile/sheet-motion';
import { useMobileData } from '../shell/data';

/** The screen's own entrance is over before the sheet rises (ms). */
export const ASK_RISE_DELAY_MS = 700;

type Answer = 'opened' | 'later' | 'never';

export function FeedbackAskSheet({ releaseNotice, problem }: { releaseNotice: boolean; problem: boolean }) {
  const { locale } = useI18n();
  const w = feedbackWords(locale);
  const { platform, actions, data } = useMobileData();
  const [ask, setAsk] = useState<FeedbackAsk | null>(null);
  const [open, setOpen] = useState(false);
  const answered = useRef(false);
  const onboarded = data?.user?.onboarding.completedAt != null;

  // Decided once per visit of the screen.
  useEffect(() => {
    let alive = true;
    let timer: ReturnType<typeof setTimeout> | null = null;
    void askToShow(platform.store, platform.clock.now(), { onboarded, releaseNotice, problem })
      .then((a) => {
        if (!alive || a === null || !isShownLink(FEEDBACK_FORM_URL)) return;
        setAsk(a);
        timer = setTimeout(() => alive && openSheetCount() === 0 && setOpen(true), ASK_RISE_DELAY_MS);
      })
      .catch(() => undefined);
    return () => {
      alive = false;
      if (timer !== null) clearTimeout(timer);
    };
  }, [platform, onboarded, releaseNotice, problem]);

  if (ask === null) return null;
  const answer = (kind: Answer) => {
    if (answered.current) return;
    answered.current = true;
    setOpen(false);
    void answerAsk(platform.store, ask.id, kind, platform.clock.now()).catch(() => undefined);
  };
  return (
    <Sheet open={open} onOpenChange={(o) => !o && answer('later')} title={w.label}>
      <p className="text-m15r text-muted-foreground">{ask.text ? (locale === 'en' ? ask.text.en : ask.text.id) : w.text}</p>
      <div className="mt-4 flex flex-col gap-2">
        <PillButton
          full
          kind="primary"
          onPress={() => {
            actions.openExternal(FEEDBACK_FORM_URL);
            answer('opened');
          }}
        >
          {w.open}
        </PillButton>
        <div className="grid grid-cols-2 gap-2">
          <PillButton full onPress={() => answer('later')}>
            {w.later}
          </PillButton>
          <PillButton full onPress={() => answer('never')}>
            {w.never}
          </PillButton>
        </div>
      </div>
    </Sheet>
  );
}
