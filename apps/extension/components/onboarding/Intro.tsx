// The introduction (Figma 70:3612, 99:6072): what Sulo is for in three points, beside the popup itself.

import { useMemo } from 'react';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { CheckIcon, EditIcon, EyeIcon, LockIcon } from '@/components/kit/icons';
import { Window } from '@/components/kit/Window';
import { NO_ACTIONS, PopupView } from '@/components/popup/PopupView';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import type { Theme } from '@sulo/core/prefs';
import { DEFAULT_REMINDERS } from '@sulo/core/reminders/settings';
import type { UnixSeconds } from '@sulo/core/types';
import { samplePopup } from '@sulo/core/view/setup-sample';
import { useI18n } from '@sulo/ui/i18n';
import { onSky } from './Frame';

const POINTS = ['task', 'reminder', 'lock'] as const;

export function Intro({ mood, now, timeZone, theme, onStart, onWhy }: { mood: SkyMood; now: UnixSeconds; timeZone: string; theme: Theme; onStart: () => void; onWhy: () => void }) {
  const { m, locale } = useI18n();
  const w = setupWords(locale).intro;
  // Made once for each sky: its minutes do not run.
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const sample = useMemo(() => samplePopup(now, mood, timeZone, m), [mood, timeZone, m]);
  return (
    <div className="setup-intro">
      <div className="setup-words" data-theme={onSky(mood)}>
        <h1 id="setup-title" tabIndex={-1} data-rise="">
          {w.title}
        </h1>
        <p data-rise="">{w.line}</p>
        <ul>
          {w.points.map((point, i) => (
            <li key={point.title} data-rise="">
              <GlassIcon name={POINTS[i]!} size={46} />
              <span className="min-w-0">
                <span className="block text-[16.5px] leading-5 font-semibold tracking-[-0.3px]">{point.title}</span>
                <span className="block text-[14px] leading-[18px]">{point.line}</span>
              </span>
            </li>
          ))}
        </ul>
        <div className="setup-buttons">
          <button type="button" className="kit-button" data-kind="main" onClick={onStart}>
            {w.start}
          </button>
          <WhyButton onWhy={onWhy} />
        </div>
      </div>
      {/* A picture of it: nothing in it can be pressed, focused or read out. */}
      <div className="setup-sample" data-rise="2" inert aria-hidden="true">
        <PopupView {...NO_ACTIONS} {...sample} timeZone={timeZone} dueFormat="both" reminders={DEFAULT_REMINDERS} theme={theme} mascotStill />
      </div>
    </div>
  );
}

export function WhyButton({ onWhy }: { onWhy: () => void }) {
  const { locale } = useI18n();
  return (
    <button type="button" className="kit-button" data-kind="plain" onClick={onWhy}>
      {setupWords(locale).why.title}
    </button>
  );
}

const WHY_ICONS = [LockIcon, EyeIcon, EditIcon, CheckIcon] as const;

/** `outdated`: the notice changed since it was read. */
export function WhyWindow({ outdated, onClose }: { outdated?: string; onClose: () => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale).why;
  return (
    <Window title={w.title} onClose={onClose} text={outdated ?? ''}>
      <ul className="setup-why">
        {w.points.map((point, i) => {
          const Icon = WHY_ICONS[i]!;
          return (
            <li key={point}>
              <Icon width={22} height={22} />
              {point}
            </li>
          );
        })}
      </ul>
      <div className="mt-6 flex items-center justify-between gap-4">
        <a href="/privacy.html" target="_blank" rel="noopener noreferrer" className="setup-link">
          {w.policy}
        </a>
        <button type="button" autoFocus className="kit-button" data-size="medium" onClick={onClose}>
          {w.gotIt}
        </button>
      </div>
    </Window>
  );
}
