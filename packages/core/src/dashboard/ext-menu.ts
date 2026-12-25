// The extension's sidebar in 2.0.0: six entries and "Kamu" (the profile at the bottom) in place of
// the eleven of 1.2.0. Every old page keeps its hash, because notifications and the popup link to
// it; here it only says which entry it belongs to.

import type { Page } from './routes';

export const MENU = ['hari-ini', 'tugas', 'kalender', 'kuliah', 'nilai', 'kabar'] as const;
export type MenuEntry = (typeof MENU)[number] | 'kamu';

/** An entry's pages; the first one is where the entry opens. */
const PAGES_OF: Record<MenuEntry, readonly Page[]> = {
  'hari-ini': ['ringkasan'],
  tugas: ['tugas'],
  kalender: ['kalender', 'jadwal'],
  kuliah: ['mata-kuliah', 'presensi'],
  nilai: ['nilai'],
  kabar: ['kabar'],
  kamu: ['pengaturan', 'bantuan', 'tentang'],
};

export function menuEntryOf(page: Page): MenuEntry {
  return (Object.keys(PAGES_OF) as MenuEntry[]).find((entry) => PAGES_OF[entry].includes(page))!;
}

export function firstPageOf(entry: MenuEntry): Page {
  return PAGES_OF[entry][0]!;
}

/** The pages of one entry that can be opened now; an entry with a single page has nothing to choose from. */
export function siblingPages(page: Page, hidden?: ReadonlySet<Page>): Page[] {
  const entry = menuEntryOf(page);
  // Courses and attendance are one page now, under both hashes; so are the calendar and the timetable.
  if (entry === 'kuliah' || entry === 'kalender') return [];
  const pages = PAGES_OF[entry].filter((p) => !hidden?.has(p));
  return pages.length > 1 ? pages : [];
}

/** The sidebar's entries: one whose pages are all hidden (Nilai without NEOSIA) is left out. */
export function visibleMenu(hidden?: ReadonlySet<Page>): (typeof MENU)[number][] {
  return MENU.filter((entry) => PAGES_OF[entry].some((p) => !hidden?.has(p)));
}
