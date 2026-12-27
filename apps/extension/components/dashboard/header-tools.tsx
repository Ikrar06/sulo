// What a page puts into the dashboard's header, on the sky above its sheet: its own buttons beside
// Perbarui, and one line under the title. The overview has no title there; it fills the whole space
// with what matters now (HeaderHero).

import { createContext, useContext, type ReactNode } from 'react';
import { createPortal } from 'react-dom';

export interface HeaderSlots {
  tools: HTMLElement | null;
  note: HTMLElement | null;
  hero: HTMLElement | null;
}

export const HeaderSlotsContext = createContext<HeaderSlots>({ tools: null, note: null, hero: null });

function into(slot: keyof HeaderSlots) {
  return function Slot({ children }: { children: ReactNode }) {
    const target = useContext(HeaderSlotsContext)[slot];
    return target ? createPortal(children, target) : null;
  };
}

/** The page's own buttons, before Perbarui. */
export const HeaderTools = into('tools');
/** One short line under the title. */
export const HeaderNote = into('note');
/** The overview's class, countdown or greeting. */
export const HeaderHero = into('hero');
