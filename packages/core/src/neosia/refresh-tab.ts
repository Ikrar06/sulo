// NEOSIA pages opened from the user's click in the extension (1.1.0, several in a row since 2.0.0).
// One new tab goes to each page the click asked for. A page is done when NEOSIA itself has loaded
// everything Sulo needs from it; after a short wait the tab goes on, and after the last it closes.
// Sulo sends no request of its own. The first page may have to wait for a sign-in; without its data the
// tab stays as it is. A later page that stays without data (the KHS is locked until the survey is
// filled in) is passed over. Pure: the tab API is injected; the one tracked tab lives in session
// storage, never in a variable. Calls are made one after the other by the caller.

import type { KeyValueStore, UnixSeconds } from '../types';
import { sourceById, type SourceId } from './sources';
import type { Snapshots } from './store';

export const REFRESH_TAB_KEY = 'neosia:refreshTab';
/** One page alone: it is what the user came for, so it is watched only shortly. */
export const REFRESH_WATCH_SEC = 30;
/** The first of several: long enough to sign in. */
export const SIGN_IN_WATCH_SEC = 300;
/** A later page without its data is passed over after this. */
export const PAGE_WAIT_MS = 20_000;
/** After the data Sulo needs, for the rest of the page. */
export const REFRESH_SETTLE_MS = 2500;

/** What a click asks for. */
export const REFRESH_PAGES = { all: ['beranda', 'khs', 'krs'], home: ['beranda'], khs: ['khs'], krs: ['krs'] } as const satisfies Record<string, readonly SourceId[]>;
export type RefreshPages = keyof typeof REFRESH_PAGES;

export interface RefreshTab {
  tabId: number;
  pages: readonly SourceId[];
  /** Which of `pages` is open. */
  at: number;
  /** When it was opened. */
  since: UnixSeconds;
}

export async function startRefresh(session: KeyValueStore, which: RefreshPages, open: (url: string) => Promise<number | undefined>, now: UnixSeconds): Promise<boolean> {
  const pages = REFRESH_PAGES[which];
  const tabId = await open(sourceById(pages[0]!).url);
  if (tabId === undefined) return false;
  await session.set<RefreshTab>(REFRESH_TAB_KEY, { tabId, pages, at: 0, since: now });
  return true;
}

/** Data arrived from `tabId`: the place of the open page when that page is done, else null. */
export async function pageDone(session: KeyValueStore, tabId: number | undefined, snapshots: Snapshots, now: UnixSeconds): Promise<number | null> {
  const tab = await session.get<RefreshTab>(REFRESH_TAB_KEY);
  if (!tab || tab.tabId !== tabId) return null;
  if (now - tab.since > (tab.pages.length > 1 ? SIGN_IN_WATCH_SEC : REFRESH_WATCH_SEC)) {
    await session.remove(REFRESH_TAB_KEY);
    return null;
  }
  return sourceById(tab.pages[tab.at]!).requires.every((e) => (snapshots[e]?.seenAt ?? 0) >= tab.since) ? tab.at : null;
}

export type NextPage = { tabId: number; at: number; url: string } | { tabId: number; url: null };

/** Leaves page `at` of `tabId` (never of a later click's tab), once however often it is asked: the next page, or null as url when that was the last. */
export async function leavePage(session: KeyValueStore, tabId: number, at: number, now: UnixSeconds): Promise<NextPage | null> {
  const tab = await session.get<RefreshTab>(REFRESH_TAB_KEY);
  if (!tab || tab.tabId !== tabId || tab.at !== at) return null;
  const next = tab.pages[at + 1];
  if (next === undefined) {
    await session.remove(REFRESH_TAB_KEY);
    return { tabId: tab.tabId, url: null };
  }
  await session.set<RefreshTab>(REFRESH_TAB_KEY, { ...tab, at: at + 1, since: now });
  return { tabId: tab.tabId, at: at + 1, url: sourceById(next).url };
}
