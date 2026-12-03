import { describe, expect, it } from 'vitest';
import { answerAsk, ASK_STATE_KEY, askFrom, askToShow, noteStart, FIRST_OPENED_KEY, LATER_SEC, NEW_INSTALL_WAIT_SEC, noteFirstOpen, readAskState, shouldAsk, type AskState, type FirstOpened } from '@sulo/core/feedback/ask';
import { remoteConfigSchema } from '@sulo/core/remote/remote-config';
import { memoryStore } from './helpers';

const NOW = 1_796_170_000;
const DAY = 86_400;
const base = { enabled: true, minIntervalMinutes: 60, message: '', fetchedAt: NOW };
const config = (announcement: unknown) => ({ ...base, announcement });
const existing: FirstOpened = { at: NOW, existing: true };
const fresh: FirstOpened = { at: NOW, existing: false };
const none: AskState = {};
const ok = { onboarded: true, releaseNotice: false, problem: false };

describe('the ask in the public config', () => {
  it('reads an id, and offers the store only when asked to', () => {
    expect(askFrom(config({ id: 'ulasan-1' }))).toEqual({ id: 'ulasan-1', store: false, text: null });
    expect(askFrom(config({ id: 'ulasan-1', store: true }))).toEqual({ id: 'ulasan-1', store: true, text: null });
  });

  it('takes its own words only when both languages are there and short', () => {
    const text = { id: 'Sulo membantumu? Ceritakan lewat formulir singkat.', en: 'Is Sulo helping? Tell us in a short form.' };
    expect(askFrom(config({ id: 'a', text }))?.text).toEqual(text);
    expect(askFrom(config({ id: 'a', text: { id: 'Hanya satu bahasa' } }))?.text).toBeNull();
    expect(askFrom(config({ id: 'a', text: { id: 'x'.repeat(241), en: 'y' } }))?.text).toBeNull();
  });

  it('is nothing when missing, empty or odd, and never breaks the config', () => {
    for (const bad of [undefined, null, '', 'ulasan', 7, [], {}, { id: '' }, { id: 'Has Space' }, { id: 'x'.repeat(41) }, { id: 7 }]) {
      expect(askFrom(config(bad))).toBeNull();
      expect(remoteConfigSchema.safeParse(config(bad)).success).toBe(true);
    }
  });

  it('carries no link of its own: a link in the config is ignored', () => {
    expect(askFrom(config({ id: 'a', link: 'https://example.org/x', url: 'https://example.org/y' }))).toEqual({ id: 'a', store: false, text: null });
  });
});

describe('who is asked, and when', () => {
  const ask = { id: 'ulasan-1', store: false, text: null };

  it('someone who updated is asked at once; a new install waits 3 days', () => {
    expect(shouldAsk({ ask, state: none, first: existing, now: NOW + 60, ...ok })).toBe(true);
    expect(shouldAsk({ ask, state: none, first: fresh, now: NOW + NEW_INSTALL_WAIT_SEC - 1, ...ok })).toBe(false);
    expect(shouldAsk({ ask, state: none, first: fresh, now: NOW + NEW_INSTALL_WAIT_SEC, ...ok })).toBe(true);
  });

  it('never without an ask, before the first open is known, during onboarding, beside a release notice or a problem', () => {
    expect(shouldAsk({ ask: null, state: none, first: existing, now: NOW, ...ok })).toBe(false);
    expect(shouldAsk({ ask, state: none, first: null, now: NOW, ...ok })).toBe(false);
    expect(shouldAsk({ ask, state: none, first: existing, now: NOW, ...ok, onboarded: false })).toBe(false);
    expect(shouldAsk({ ask, state: none, first: existing, now: NOW, ...ok, releaseNotice: true })).toBe(false);
    expect(shouldAsk({ ask, state: none, first: existing, now: NOW, ...ok, problem: true })).toBe(false);
  });

  it('"Nanti" hides it for 3 days, then it shows once more; a second "Nanti" ends it', () => {
    const once: AskState = { 'ulasan-1': { laterAt: NOW, laters: 1, done: false } };
    expect(LATER_SEC).toBe(3 * 86_400);
    expect(shouldAsk({ ask, state: once, first: existing, now: NOW + LATER_SEC - 1, ...ok })).toBe(false);
    expect(shouldAsk({ ask, state: once, first: existing, now: NOW + LATER_SEC, ...ok })).toBe(true);
    const twice: AskState = { 'ulasan-1': { laterAt: NOW + LATER_SEC, laters: 2, done: true } };
    expect(shouldAsk({ ask, state: twice, first: existing, now: NOW + 90 * DAY, ...ok })).toBe(false);
  });

  it('an answer belongs to its id: a new ask shows again', () => {
    const done: AskState = { 'ulasan-1': { laterAt: null, laters: 0, done: true } };
    expect(shouldAsk({ ask, state: done, first: existing, now: NOW, ...ok })).toBe(false);
    expect(shouldAsk({ ask: { ...ask, id: 'survei-fitur' }, state: done, first: existing, now: NOW, ...ok })).toBe(true);
  });
});

describe('kept on the device', () => {
  it('the first open is written once, and remembers whether data was already there', async () => {
    const updated = memoryStore();
    expect(await noteFirstOpen(updated, NOW, true)).toEqual({ at: NOW, existing: true });
    expect(await noteFirstOpen(updated, NOW + DAY, false)).toEqual({ at: NOW, existing: true });
    const installed = memoryStore();
    expect(await noteFirstOpen(installed, NOW, false)).toEqual({ at: NOW, existing: false });
    expect(await installed.get(FIRST_OPENED_KEY)).toEqual({ at: NOW, existing: false });
  });

  it('answers: opened and "Tidak, terima kasih" end it; "Nanti" counts', async () => {
    const store = memoryStore();
    await answerAsk(store, 'a', 'later', NOW);
    expect(await readAskState(store)).toEqual({ a: { laterAt: NOW, laters: 1, done: false } });
    await answerAsk(store, 'a', 'later', NOW + LATER_SEC);
    expect((await readAskState(store)).a).toEqual({ laterAt: NOW + LATER_SEC, laters: 2, done: true });
    await answerAsk(store, 'b', 'opened', NOW);
    await answerAsk(store, 'c', 'never', NOW);
    const state = await readAskState(store);
    expect(state.b?.done).toBe(true);
    expect(state.c?.done).toBe(true);
  });

  it('a stored state that is not readable counts as none', async () => {
    const store = memoryStore({ [ASK_STATE_KEY]: 'broken' });
    expect(await readAskState(store)).toEqual({});
  });

  it('a start with a finished sync already stored is an update; without one, a new install', async () => {
    const updated = memoryStore({ 'global:currentUser': 5, 'u:5:sync': { lastSyncAt: NOW - DAY, lastCourseListAt: NOW - DAY } });
    expect(await noteStart(updated, NOW)).toEqual({ at: NOW, existing: true });
    const installed = memoryStore();
    expect(await noteStart(installed, NOW)).toEqual({ at: NOW, existing: false });
    // The first sync after installing does not turn it into an update.
    await installed.set('global:currentUser', 5);
    await installed.set('u:5:sync', { lastSyncAt: NOW + 60, lastCourseListAt: NOW + 60 });
    expect(await noteStart(installed, NOW + 120)).toEqual({ at: NOW, existing: false });
  });

  it('shows the stored config\'s ask to someone who updated, and nothing once it is emptied', async () => {
    const store = memoryStore({ 'global:remoteConfig': { ...base, announcement: { id: 'ulasan-1', store: true } }, [FIRST_OPENED_KEY]: { at: NOW, existing: true } });
    expect(await askToShow(store, NOW + 60, ok)).toEqual({ id: 'ulasan-1', store: true, text: null });
    await answerAsk(store, 'ulasan-1', 'never', NOW + 90);
    expect(await askToShow(store, NOW + 120, ok)).toBeNull();
    await store.set('global:remoteConfig', base);
    expect(await askToShow(store, NOW + 180, ok)).toBeNull();
  });
});
