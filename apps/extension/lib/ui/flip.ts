// FLIP for lists (Tahap 2, audit b1): when rows above leave or arrive, the
// rows that stay glide from where they were to where they are, with a
// transform only (180 ms), instead of jumping. Rows carry data-flip-key.
// Nothing moves under prefers-reduced-motion. No layout animation at all.

import { useLayoutEffect, useRef, type RefObject } from 'react';
import { lessMotion } from '@/components/kit/motion';

const DURATION_MS = 180;

/**
 * How far down the list a row lies, from the layout alone. Not from getBoundingClientRect: that moves
 * with the list's own scrolling and with a glide still running, and each would count as a new move.
 */
export function topInside(row: HTMLElement, list: HTMLElement): number {
  let top = row.offsetTop;
  let parent = row.offsetParent as HTMLElement | null;
  while (parent && parent !== list && list.contains(parent)) {
    top += parent.offsetTop;
    parent = parent.offsetParent as HTMLElement | null;
  }
  return parent === list ? top : top - list.offsetTop;
}

export function useFlip(container: RefObject<HTMLElement | null>): void {
  const tops = useRef(new Map<string, number>());
  // Every render: compare each row's top with the last one, then remember.
  useLayoutEffect(() => {
    const root = container.current;
    if (!root) return;
    const rows = [...root.querySelectorAll<HTMLElement>('[data-flip-key]')];
    const next = new Map<string, number>();
    for (const row of rows) {
      const key = row.dataset.flipKey!;
      const top = topInside(row, root);
      next.set(key, top);
      const before = tops.current.get(key);
      if (before === undefined || lessMotion() || typeof row.animate !== 'function') continue;
      const dy = before - top;
      if (Math.abs(dy) < 1) continue;
      // Added to a glide still running, so a second change goes on from where the row is seen.
      row.animate([{ transform: `translateY(${dy}px)` }, { transform: 'translateY(0)' }], { duration: DURATION_MS, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)', composite: 'add' });
    }
    tops.current = next;
  });
}
