// Downloading a material: only when the student presses its button, one at a time. SIKOLA's own page of the
// file (its "view" with the notice "Click ... to view the file") names the file's address; that page is the one
// request Sulo makes, through the same client as everything else. The browser then downloads the file itself, so
// Sulo never holds it and a large one is no trouble. Whatever the page does not say plainly opens on SIKOLA.

import type { MoodleClient } from '../moodle/client';
import { SIKOLA_ORIGIN } from '../moodle/limits';
import { currentUser, readUser } from '../storage';
import type { KeyValueStore } from '../types';

export const RESOURCE_PATH = '/mod/resource/view.php';

/** `forceview`: the page about the file, and not a redirect to it. */
export const resourceViewPath = (cmid: number): string => `${RESOURCE_PATH}?id=${cmid}&forceview=1`;

export function isReadOnlyResourceUrl(pathAndQuery: string): boolean {
  const id = /^\/mod\/resource\/view\.php\?id=(\d{1,10})&forceview=1$/.exec(pathAndQuery)?.[1];
  return id !== undefined && Number(id) > 0;
}

const FILE_URL = /(?:href|src|data)="([^"]*\/pluginfile\.php\/\d+\/mod_resource\/content\/[^"]+)"/gi;

/** The file the page is about, to be downloaded and not shown; null when the page names none, or more than one. */
export function parseResourceFile(html: string, origin: string = SIKOLA_ORIGIN): string | null {
  const found = new Set<string>();
  for (const [, raw = ''] of html.matchAll(FILE_URL)) {
    try {
      const url = new URL(raw.replace(/&amp;/g, '&'), origin);
      // Another host, or a path that only contains the words, is not SIKOLA's file.
      if (url.origin === origin && /^\/pluginfile\.php\/\d+\/mod_resource\/content\/\d+\/.+/.test(url.pathname)) found.add(`${origin}${url.pathname}?forcedownload=1`);
    } catch {
      // Not an address.
    }
  }
  return found.size === 1 ? [...found][0]! : null;
}

export type MaterialOutcome = { status: 'ok'; url: string } | { status: 'unknown' } | { status: 'failed'; reason: string };

/** Where the browser can fetch the file of one of the student's own courses. Never throws. */
export async function materialFileForCurrent(deps: { client: MoodleClient; store: KeyValueStore }, cmid: number): Promise<MaterialOutcome> {
  try {
    const user = await currentUser(deps.store);
    if (user === null) return { status: 'failed', reason: 'NO_ACCOUNT' };
    const snapshots = await readUser(deps.store, user, 'snapshots');
    if (!Object.values(snapshots).some((s) => s.items[String(cmid)]?.module === 'resource')) return { status: 'failed', reason: 'NOT_A_FILE' };
    const page = await deps.client.fetchPage(resourceViewPath(cmid), { source: 'manual' });
    if (page.kind !== 'ok') return page.kind === 'bad_response' ? { status: 'unknown' } : { status: 'failed', reason: page.kind === 'refused' ? page.reason : page.kind };
    const url = parseResourceFile(page.html);
    return url === null ? { status: 'unknown' } : { status: 'ok', url };
  } catch (e) {
    return { status: 'failed', reason: e instanceof Error ? e.name : 'ERROR' };
  }
}
