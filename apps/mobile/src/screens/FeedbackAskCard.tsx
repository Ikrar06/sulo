// The quiet ask for feedback on Ringkasan (1.2.0, core feedback/ask.ts): one calm card. The button opens the
// form in the phone's browser; nothing is sent by Sulo. The phone has no store to review Sulo in, so the form only.
import { useEffect, useState } from 'react';
import { answerAsk, askToShow, type FeedbackAsk } from '@sulo/core/feedback/ask';
import { feedbackWords } from '@sulo/core/i18n/feedback';
import { FEEDBACK_FORM_URL, isShownLink } from '@sulo/core/links';
import { useI18n } from '@sulo/ui/i18n';
import { Card } from '@sulo/ui/mobile/cards';
import { PillButton } from '@sulo/ui/mobile/controls';
import { useMobileData } from '../shell/data';

export function FeedbackAskCard({ releaseNotice, problem }: { releaseNotice: boolean; problem: boolean }) {
  const { locale } = useI18n();
  const w = feedbackWords(locale);
  const { platform, actions, data } = useMobileData();
  const [ask, setAsk] = useState<FeedbackAsk | null>(null);
  const onboarded = data?.user?.onboarding.completedAt != null;

  // Decided once per visit of the screen: it does not appear or vanish while the student is reading.
  useEffect(() => {
    let alive = true;
    void askToShow(platform.store, platform.clock.now(), { onboarded, releaseNotice, problem })
      .then((a) => alive && setAsk(a))
      .catch(() => undefined);
    return () => {
      alive = false;
    };
  }, [platform, onboarded, releaseNotice, problem]);

  if (ask === null || !isShownLink(FEEDBACK_FORM_URL)) return null;
  const answer = (kind: 'opened' | 'later' | 'never') => {
    setAsk(null);
    void answerAsk(platform.store, ask.id, kind, platform.clock.now()).catch(() => undefined);
  };
  return (
    <Card className="mb-4" inner="space-y-3">
      <p className="text-m15 font-semibold">{w.label}</p>
      <p className="text-m13 text-muted-foreground">{ask.text ? (locale === 'en' ? ask.text.en : ask.text.id) : w.text}</p>
      <div className="flex flex-wrap gap-2">
        <PillButton
          kind="primary"
          small
          onPress={() => {
            actions.openExternal(FEEDBACK_FORM_URL);
            answer('opened');
          }}
        >
          {w.open}
        </PillButton>
        <PillButton small onPress={() => answer('later')}>
          {w.later}
        </PillButton>
        <PillButton small onPress={() => answer('never')}>
          {w.never}
        </PillButton>
      </div>
    </Card>
  );
}
