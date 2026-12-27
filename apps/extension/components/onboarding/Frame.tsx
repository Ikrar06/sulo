// The page of the first use, 2.0.0 (Figma 70:3612 and on): one sky over the whole window, the hour's own,
// with the words on it or one panel in the middle. What stands on the sky carries data-theme of its own;
// a panel keeps the page's.

import { useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { ChevronLeftIcon } from '@/components/kit/icons';
import { Logo } from '@/components/kit/Logo';
import { climbOf } from '@/components/dashboard/submit/climb';
import { isDarkSky, type SkyMood } from '@sulo/core/dashboard/sky-mood';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import type { BarStands } from '@sulo/core/view/setup-page';
import { useI18n } from '@sulo/ui/i18n';
import '@/components/kit/kit.css';
import { move, rise } from './move';
import './setup.css';

export const onSky = (mood: SkyMood) => (isDarkSky(mood) ? 'dark' : undefined);

/** In the order they come: a panel further on slides in from the right. */
const ORDER = ['intro', 'connect', 'reading', 'courses', 'name', 'look', 'remind', 'done'];
/** What stands on the sky itself, without a panel. */
const ON_SKY = ['intro', 'done'];

/** `step` names what is shown: a new one takes the place of the last by a move (move.ts), and its title, or its first field, takes the focus. */
export function Frame({ mood, step, children }: { mood: SkyMood; step: string; children: ReactNode }) {
  const { m } = useI18n();
  // While the move is being prepared the page before stands as it was.
  const [held, setHeld] = useState(step);
  const newest = useRef(step);
  const first = useRef(true);
  const main = useRef<HTMLElement>(null);
  const same = held === step;
  useLayoutEffect(() => {
    newest.current = step;
    if (held === step) return;
    const [from, to] = [ORDER.indexOf(held), ORDER.indexOf(step)];
    move(ON_SKY.includes(held) || ON_SKY.includes(step) ? 'page' : 'panel', from >= 0 && to >= 0 && to < from, () => setHeld(newest.current));
  }, [held, step]);
  // What a page showed last is what leaves.
  const last = useRef(children);
  useLayoutEffect(() => {
    if (same) last.current = children;
  });
  useLayoutEffect(() => {
    (document.getElementById('setup-first') ?? document.getElementById('setup-title'))?.focus({ preventScroll: true });
    window.scrollTo(0, 0);
    // Piece by piece, except a panel that opens the page, and the introduction on the way back: that comes in from the sides.
    if (first.current ? ON_SKY.includes(held) : held !== 'intro') rise(main.current!);
    first.current = false;
  }, [held]);
  return (
    <div className="setup">
      <div className="setup-sky" data-dark={isDarkSky(mood) || undefined} aria-hidden="true">
        <img src={climbOf(mood)[0]} alt="" draggable={false} />
      </div>
      <header className="setup-top" data-theme={onSky(mood)}>
        <Logo height={38} />
      </header>
      <main ref={main} key={held} className="setup-main">
        {same ? children : last.current}
      </main>
      <footer className="setup-foot" data-theme={onSky(mood)}>
        {m.disclaimerShort}
      </footer>
    </div>
  );
}

/** `bar`: where it stands in the first use; without it the panel stands on its own. `beside`: at the right of the title. */
export function Panel({ bar, onBack, wide = false, title, line, beside, children }: { bar?: BarStands; onBack?: () => void; wide?: boolean; title: string; line?: ReactNode; beside?: ReactNode; children?: ReactNode }) {
  const { m, locale } = useI18n();
  return (
    <section className="setup-panel" data-wide={wide || undefined} aria-labelledby="setup-title">
      {bar && (
        <div className="setup-steps">
          {onBack && (
            <button type="button" className="kit-button" data-round="" data-size="small" aria-label={setupWords(locale).back} onClick={onBack}>
              <ChevronLeftIcon width={20} height={20} />
            </button>
          )}
          <div role="img" aria-label={m.onboarding.stepLabel(bar.at, bar.of)}>
            {Array.from({ length: bar.of }, (_, i) => (
              <span key={i} data-on={i < bar.at || undefined} />
            ))}
          </div>
        </div>
      )}
      <div className="setup-body">
        <div className="setup-head">
          <div className="min-w-0 flex-1">
            <h1 id="setup-title" tabIndex={-1}>
              {title}
            </h1>
            {line && <p className="setup-line">{line}</p>}
          </div>
          {beside}
        </div>
        {children}
      </div>
    </section>
  );
}
