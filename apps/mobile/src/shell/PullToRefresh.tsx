// Pull to update: drag down from the top of a screen past a threshold and
// let go. Touch only, no dependency. The screen follows the finger by
// transform alone, written straight to the element: no state per move, no
// layout, no transition while the finger is down. State changes only when
// the label appears or changes (a few renders per pull), and what is on the
// screen never renders again for it. Reduced motion skips the easing back.

import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react';
import { RefreshIcon } from '@sulo/ui/icons';
import { dur } from '../perf';

/** How far to pull (px, after damping) before letting go updates. */
export const PULL_THRESHOLD = 64;
const MAX_PULL = 96;
/** The label shows once the pull is past this (px, after damping). */
export const PULL_SHOWN = 8;
/** The way back to rest after letting go (ms, before the tier's scale). */
export const SETTLE_MS = 200;

/** Finger travel to shown distance: half the travel, up to MAX_PULL (so the threshold needs 128 px of pull). */
export function damp(dy: number): number {
  return dy <= 0 ? 0 : Math.min(MAX_PULL, dy / 2);
}

export type PullStage = 'rest' | 'pull' | 'ready';

/** What the label says at a pull: nothing yet, "pull", or "let go" from the threshold on. */
export function pullStage(pull: number): PullStage {
  return pull >= PULL_THRESHOLD ? 'ready' : pull > PULL_SHOWN ? 'pull' : 'rest';
}

/** The icon's turn (degrees): three quarters of a turn at the threshold, and on past it. */
export function pullRotation(pull: number): number {
  return Math.round((Math.max(0, pull) / PULL_THRESHOLD) * 270);
}

/** How far Ringkasan's mascot dips with the pull (px): 10 at the threshold, never more. */
export function mascotDip(pull: number): number {
  return Math.min(10, (Math.max(0, pull) / PULL_THRESHOLD) * 10);
}

export function PullToRefresh({ children, onRefresh, disabled, labels, scroller }: { children: ReactNode; onRefresh: () => void; disabled: boolean; labels: { pull: string; release: string }; scroller: RefObject<HTMLElement | null> }) {
  const box = useRef<HTMLDivElement | null>(null);
  const icon = useRef<HTMLSpanElement | null>(null);
  const start = useRef<number | null>(null);
  const pulled = useRef(0);
  const mascot = useRef<HTMLElement | null>(null);
  const timer = useRef<number | null>(null);
  const [stage, setStage] = useState<PullStage>('rest');

  const clear = () => {
    const el = box.current;
    if (!el) return;
    el.style.transition = '';
    el.style.transform = '';
    el.style.willChange = '';
  };
  useEffect(
    () => () => {
      if (timer.current !== null) window.clearTimeout(timer.current);
    },
    [],
  );

  // React touch events also bubble up from portals (a bottom sheet opened on
  // this screen): only touches on the screen itself pull.
  const onScreen = (e: React.TouchEvent) => e.currentTarget.contains(e.target as Node);
  const onStart = (e: React.TouchEvent) => {
    // Not while the last pull is still on its way back.
    if (disabled || timer.current !== null || !onScreen(e) || (scroller.current?.scrollTop ?? 0) > 0) return;
    start.current = e.touches[0]!.clientY;
    pulled.current = 0;
    // The pull, for what follows it: Ringkasan's mascot dips up to 10 px. Written on that element, not on the
    // root, so a pull does not make the browser work out the style of every element on each move. Found once per pull.
    mascot.current = document.querySelector<HTMLElement>('.m-mascot-pull');
  };
  const share = (px: number) => mascot.current?.style.setProperty('--m-pull-y', `${mascotDip(px).toFixed(1)}px`);
  // Nothing here stops the page: an upward move, or a screen that is not at its top, scrolls as usual.
  const onMove = (e: React.TouchEvent) => {
    const el = box.current;
    if (start.current === null || !el) return;
    const next = damp(e.touches[0]!.clientY - start.current);
    if (next === pulled.current) return;
    if (pulled.current === 0) {
      el.style.transition = 'none';
      el.style.willChange = 'transform';
    }
    pulled.current = next;
    el.style.transform = `translateY(${next}px)`;
    if (icon.current) icon.current.style.transform = `rotate(${pullRotation(next)}deg)`;
    share(next);
    // The same value leaves React with nothing to do: a render only when the label appears or changes.
    setStage(pullStage(next));
  };
  const onEnd = () => {
    if (start.current === null) return;
    start.current = null;
    const el = box.current;
    const pull = pulled.current;
    pulled.current = 0;
    share(0);
    mascot.current = null;
    if (pull >= PULL_THRESHOLD) onRefresh();
    if (pull === 0 || !el) return;
    const rest = () => {
      timer.current = null;
      clear();
      setStage('rest');
    };
    const ms = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : dur(SETTLE_MS);
    if (ms === 0) return rest();
    // The label rides back up with the screen and leaves once it is out of sight.
    el.style.transition = `transform ${ms}ms ease-out`;
    el.style.transform = 'translateY(0px)';
    timer.current = window.setTimeout(rest, ms + 20);
  };

  return (
    <div ref={box} className="relative" onTouchStart={onStart} onTouchMove={onMove} onTouchEnd={onEnd} onTouchCancel={onEnd}>
      {/* Just above the screen, out of the flow (no gap at rest): the pull brings it down from under the bar. */}
      <div aria-hidden={stage === 'rest'} className="pointer-events-none absolute inset-x-0 bottom-full flex justify-center text-m12 text-muted-foreground">
        {stage !== 'rest' && (
          <span className="mb-2 inline-flex items-center gap-2" role="status">
            <span
              className="inline-flex"
              ref={(el) => {
                icon.current = el;
                // Mounted in the middle of a pull: starts at the turn the pull already has.
                if (el) el.style.transform = `rotate(${pullRotation(pulled.current)}deg)`;
              }}
            >
              <RefreshIcon className="size-4" />
            </span>
            {stage === 'ready' ? labels.release : labels.pull}
          </span>
        )}
      </div>
      {children}
    </div>
  );
}
