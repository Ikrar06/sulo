// "Hubungkan dengan SIKOLA" (Figma 70:3804, 70:3848) and the first reading after it (70:3885, 99:6258).
// Nobody types anything here: the student signs in on SIKOLA's own page, in its own tab.

import { useEffect, useState, type ReactNode } from 'react';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { ClockIcon, DoneIcon, ExternalIcon, InfoIcon, RefreshIcon } from '@/components/kit/icons';
import { systemClock } from '@sulo/core/clock';
import { formatClock } from '@sulo/core/format/time';
import type { Messages } from '@sulo/core/i18n';
import { setupWords, type FailedReason } from '@sulo/core/i18n/ext2-setup';
import type { OnboardingStages } from '@sulo/core/onboarding/stages';
import { localParts } from '@sulo/core/reminders/zoned';
import type { UnixSeconds } from '@sulo/core/types';
import { readingParts, type BarStands, type PartStands, type ReadingEnd } from '@sulo/core/view/setup-page';
import { dueInSentence } from '@sulo/core/view/today-parts';
import { useI18n } from '@sulo/ui/i18n';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import { Panel } from './Frame';
import { WhyButton } from './Intro';

export type ConnectPhase = 'checking' | 'need_login' | 'waiting' | 'connected';

export function Connect({ bar, phase, switching, onBack, onOpen, onWhy }: { bar: BarStands; phase: ConnectPhase; /** Another account is signed in to SIKOLA already. */ switching: boolean; onBack?: () => void; onOpen: () => void; onWhy: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).connect;
  const waits = phase === 'waiting';
  return (
    <Panel bar={bar} onBack={onBack} title={w.title} line={switching ? w.other : w.line}>
      <div className="setup-connect" role="status">
        <div key={phase} className="setup-faded">
          {phase === 'need_login' ? (
            <ol>
              {w.steps.map((step, i) => (
                <li key={step}>
                  <span aria-hidden="true">{i + 1}</span>
                  {step}
                </li>
              ))}
            </ol>
          ) : phase === 'connected' ? (
            <Note icon={<DoneIcon width={22} height={22} className="setup-done" />} {...w.connected} />
          ) : (
            <Note icon={<RefreshIcon width={21} height={21} className="setup-turning" />} title={waits ? w.waiting.title : w.checking} line={waits ? w.waiting.line : undefined} />
          )}
        </div>
      </div>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind={phase === 'need_login' ? 'main' : undefined} disabled={phase === 'checking' || phase === 'connected'} onClick={onOpen}>
          {waits ? w.again : w.open}
          <ExternalIcon width={19} height={19} />
        </button>
        <WhyButton onWhy={onWhy} />
      </div>
    </Panel>
  );
}

const Note = ({ icon, title, line }: { icon: ReactNode; title: string; line?: string }) => (
  <div className="setup-note">
    {icon}
    <span className="min-w-0">
      <span className="block text-[16.5px] leading-5 font-semibold tracking-[-0.3px]">{title}</span>
      {line && <span className="block text-[14px] leading-[18px] text-muted-foreground">{line}</span>}
    </span>
  </div>
);

// ---------- The first reading ----------

/** A short pause ends at `until`; the day's limit ends tomorrow. */
export type Rest = { kind: 'short'; until: UnixSeconds } | { kind: 'day' };

const PICTURE = { tasks: 'task', courses: 'material', attendance: 'attendance' } as const;
const MARK: Record<PartStands, ReactNode> = {
  done: <DoneIcon width={22} height={22} className="setup-done" />,
  now: <RefreshIcon width={20} height={20} className="setup-turning" />,
  later: null,
  waits: <ClockIcon width={20} height={20} />,
  failed: <InfoIcon width={20} height={20} />,
};

export interface ReadingProps {
  bar: BarStands;
  stages: OnboardingStages['stages'];
  counts: { tasks: number; courses: number };
  failed: FailedReason | null;
  /** SIKOLA is not asked again before this, whatever is pressed. */
  until: UnixSeconds | null;
  rest: Rest | null;
  timeZone: string;
  onAgain: () => void;
  onOpen: () => void;
}

export function Reading({ bar, stages, counts, failed, until, rest, timeZone, onAgain, onOpen }: ReadingProps) {
  const { m, locale } = useI18n();
  const words = setupWords(locale);
  const w = words.reading;
  const over = useOver(rest?.kind === 'short' ? rest.until : failed ? until : null);
  const end: ReadingEnd = rest ? 'resting' : failed ? 'failed' : 'running';
  const title = rest ? (rest.kind === 'day' ? words.rest.dayTitle : words.rest.title) : failed ? words.failed.title : w.title;
  const line = rest ? (rest.kind === 'day' ? words.rest.dayLine : over ? words.rest.over : words.rest.until(formatClock(rest.until, timeZone, m))) : failed ? `${words.failed.reasons[failed]}${until === null || over ? '' : ` ${words.failed.until(clockIn(until, timeZone, m, words.failed.at))}`}` : w.line;
  const lineOf: Record<PartStands, string> = { done: w.ready, now: w.now, later: w.later, waits: w.waits, failed: w.unread };
  return (
    <Panel bar={bar} title={title} line={line} beside={<SuloMascot mood={rest ? 'sleepy' : failed ? 'sad' : 'busy'} size={92} effects={false} className="setup-beside" />}>
      <ul className="setup-parts" aria-live="polite">
        {readingParts(stages, end).map(({ part, stands }) => (
          <li key={part} data-stands={stands} data-rise="">
            <GlassIcon name={PICTURE[part]} size={42} />
            <span className="min-w-0 flex-1 text-[16.5px] leading-5 font-semibold tracking-[-0.3px]">{w.parts[part]}</span>
            <span className="text-[14px] leading-[18px] text-muted-foreground tabular-nums">{stands === 'done' && part !== 'attendance' ? w[part](counts[part]) : lineOf[stands]}</span>
            <span className="setup-mark">{MARK[stands]}</span>
          </li>
        ))}
      </ul>
      {(failed || rest?.kind === 'short') && (
        <div className="setup-buttons">
          <button type="button" className="kit-button" data-kind={failed === 'action' ? undefined : 'main'} disabled={!over} onClick={onAgain}>
            {rest ? words.rest.go : words.failed.again}
          </button>
          {failed === 'action' && (
            <button type="button" className="kit-button" data-kind="main" onClick={onOpen}>
              {words.connect.open}
              <ExternalIcon width={19} height={19} />
            </button>
          )}
        </div>
      )}
    </Panel>
  );
}

/** "pukul 14.12", or "besok 02.10" when the wait goes past midnight. */
function clockIn(at: UnixSeconds, timeZone: string, m: Messages, words: (clock: string) => string): string {
  const now = systemClock.now();
  return localParts(at, timeZone).dateKey === localParts(now, timeZone).dateKey ? words(formatClock(at, timeZone, m)) : dueInSentence(at, now, timeZone, m);
}

/** True once a wait is over, by a timer: the button turns on by itself, and nothing is sent by itself. */
function useOver(until: UnixSeconds | null): boolean {
  const left = until === null ? 0 : until * 1000 - Date.now();
  const [, tick] = useState(0);
  useEffect(() => {
    if (left <= 0) return;
    const timer = window.setTimeout(() => tick((n) => n + 1), left + 250);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [until]);
  return left <= 0;
}
