import { describe, expect, it } from 'vitest';
import { isReadOnlyResourceUrl, materialFileForCurrent, parseResourceFile, resourceViewPath } from '@sulo/core/materials/file';
import type { MoodleClient, PageOutcome } from '@sulo/core/moodle/client';
import { SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import { itemsFromState } from '@sulo/core/radar/snapshot';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import { materialsOf } from '@sulo/core/view/course-page';
import { memoryStore } from './helpers';

const FILE = `${SIKOLA_ORIGIN}/pluginfile.php/812/mod_resource/content/3/Modul%206.pdf`;
const page = (inside: string) => `<html><body><a href="${SIKOLA_ORIGIN}/my/">x</a>${inside}</body></html>`;

describe('the address of a file', () => {
  it('is the one the page names, as a download', () => {
    expect(parseResourceFile(page(`<div class="resourceworkaround"><a href="${FILE}" onclick="x">Modul 6.pdf</a></div>`))).toBe(`${FILE}?forcedownload=1`);
    // Shown inside the page: the same file twice, with and without parameters.
    expect(parseResourceFile(page(`<object data="${FILE}?embed=1&amp;x=2"><a href="${FILE}">Modul 6.pdf</a></object>`))).toBe(`${FILE}?forcedownload=1`);
  });
  it('is nothing when the page is not plain about it', () => {
    expect(parseResourceFile(page(''))).toBeNull();
    expect(parseResourceFile(page(`<a href="${FILE}">a</a><a href="${FILE.replace('812', '813')}">b</a>`))).toBeNull();
    expect(parseResourceFile(page('<a href="https://contoh.test/pluginfile.php/812/mod_resource/content/3/a.pdf">a</a>'))).toBeNull();
    expect(parseResourceFile(page(`<a href="${SIKOLA_ORIGIN}/keluar?u=/pluginfile.php/812/mod_resource/content/3/a.pdf">a</a>`))).toBeNull();
  });
  it('is asked for by id only', () => {
    expect(isReadOnlyResourceUrl(resourceViewPath(70))).toBe(true);
    for (const path of ['/mod/resource/view.php?id=70', '/mod/resource/view.php?id=0&forceview=1', '/mod/resource/view.php?id=70&forceview=1&sesskey=x', '/mod/resource/view.php?id=70&redirect=1']) expect(isReadOnlyResourceUrl(path)).toBe(false);
  });
});

describe('the download button', () => {
  const store = (module = 'resource') => memoryStore({ [CURRENT_USER_KEY]: 5, [userKey(5, 'snapshots')]: { 7: { courseId: 7, items: { 70: { cmId: 70, module } } } } });
  const client = (answer: PageOutcome) => {
    const asked: string[] = [];
    return { asked, client: { fetchPage: async (path: string) => (asked.push(path), answer) } as unknown as MoodleClient };
  };

  it('makes one request, for a file of a course it knows', async () => {
    const { asked, client: c } = client({ kind: 'ok', html: page(`<a href="${FILE}">a</a>`) });
    expect(await materialFileForCurrent({ client: c, store: store() }, 70)).toEqual({ status: 'ok', url: `${FILE}?forcedownload=1` });
    expect(asked).toEqual(['/mod/resource/view.php?id=70&forceview=1']);
    expect(await materialFileForCurrent({ client: c, store: store() }, 71)).toMatchObject({ status: 'failed' });
    expect(await materialFileForCurrent({ client: c, store: store('quiz') }, 70)).toMatchObject({ status: 'failed' });
    expect(asked).toHaveLength(1);
  });
  it('tells a refusal from a page it cannot read', async () => {
    expect(await materialFileForCurrent({ client: client({ kind: 'refused', reason: 'BUDGET_EXHAUSTED' }).client, store: store() }, 70)).toEqual({ status: 'failed', reason: 'BUDGET_EXHAUSTED' });
    expect(await materialFileForCurrent({ client: client({ kind: 'ok', html: page('') }).client, store: store() }, 70)).toEqual({ status: 'unknown' });
  });
});

describe('the section of a material', () => {
  it('is kept with it, and empty when SIKOLA gives none', () => {
    const cm = (id: number, sectionid: number) => ({ id, module: 'resource', name: `M${id}`, sectionid, visible: true, uservisible: true });
    const state = { course: { id: 7 }, section: [{ id: 1, title: ' Pekan 3 ' }, { id: 2, rawtitle: '' }], cm: [cm(70, 1), cm(71, 2)] } as unknown as Parameters<typeof itemsFromState>[0];
    const items = Object.fromEntries(itemsFromState(state).map((i) => [i.cmId, { ...i, firstSeenAt: 0, missCount: 0 }]));
    expect(materialsOf({ userId: 5, courseId: 7, fetchedAt: 0, parserVersion: 1, items }, 10)!.map((m) => [m.cmId, m.section, m.isFile])).toEqual([[71, '', true], [70, 'Pekan 3', true]]);
  });
});
