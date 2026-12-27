// How the first use goes from one page to the next: the sky, the logo and the bar of steps stand still.
// Between panels the panel takes its new height, and what is on it slides out as the next slides in. The
// introduction parts to both sides and the panel comes up between; going back is the reverse. The browser's own
// view transitions draw it from pictures, so nothing is laid out again on the way. Without them, or where
// less motion is asked for, the page simply changes.

import { flushSync } from 'react-dom';
import { lessMotion } from '@/components/kit/motion';

/** `panel`: from one panel to another; `page`: to or from what stands on the sky itself; `fade`: the same page in another look. */
export type Move = 'panel' | 'page' | 'fade';

let current: ViewTransition | null = null;

export function move(kind: Move, back: boolean, change: () => void): void {
  if (lessMotion() || typeof document.startViewTransition !== 'function') return change();
  const root = document.documentElement;
  root.dataset.move = kind;
  root.style.setProperty('--setup-way', back ? '-1' : '1');
  const moving = document.startViewTransition(() => flushSync(change));
  current = moving;
  // One that follows quickly takes over; only the last one clears up.
  void moving.finished.finally(() => {
    if (current === moving) delete root.dataset.move;
  });
  // A hidden tab skips it. The page has changed all the same.
  moving.ready.catch(() => undefined);
}

/** Rows and lines that rise into their place one after the other, once, as a page comes: [data-rise], with its place in the line where it has one. */
export function rise(root: ParentNode): void {
  if (lessMotion()) return;
  root.querySelectorAll('[data-rise]').forEach((el, i) => {
    const place = Number((el as HTMLElement).dataset.rise) || i;
    el.animate([{ opacity: 0, transform: 'translateY(22px)' }, {}], { delay: 90 + 60 * Math.min(place, 9), duration: 380, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)', fill: 'backwards' });
  });
}
