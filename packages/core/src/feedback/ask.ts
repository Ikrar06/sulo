// "Ada waktu untuk memberi masukan?" (1.2.0): a quiet ask set from the public config, so the owner hears how
// Sulo is doing. The config carries only an id (and whether the Chrome Web Store may be offered beside the
// form); the links are Sulo's own constants, never the config's. Nothing is sent by Sulo: the button opens the
// feedback form in the browser. Answers are kept on the device per id, so a new ask shows again.
//
// Who is asked: someone who already used Sulo before this version, at once (the next open after the release
// notice); a new install after 3 days. Never during onboarding, beside a release notice or a problem line,
// and never as a notification. "Nanti" hides it 3 days, then it shows once more; "Tidak, terima kasih" and
// opening the form end it for that id. Emptying `announcement` in the config stops it everywhere. Pure, plus
// small store helpers.

import { readRemoteConfig } from '../remote/remote-config';
import { currentUser, readUser } from '../storage';
import type { KeyValueStore, RemoteConfig, UnixSeconds } from '../types';

export const ASK_STATE_KEY = 'global:feedbackAsk';
export const FIRST_OPENED_KEY = 'global:firstOpenedAt';
/** "Nanti saja" hides the ask this long (owner, 3 Dec 2026: 3 days, not 7; the answers are wanted soon and it still shows at most twice). */
export const LATER_SEC = 3 * 86_400;
/** A new install is asked after this long (owner, 2 Dec 2026: 3 days). */
export const NEW_INSTALL_WAIT_SEC = 3 * 86_400;
const ID = /^[a-z0-9][a-z0-9-]{0,39}$/;
const TEXT_MAX = 240;

export interface FeedbackAsk {
  id: string;
  /** The extension may offer the Chrome Web Store listing beside the form, to everyone alike. */
  store: boolean;
  /** The ask's own sentence in both languages; null: the app's words. */
  text: { id: string; en: string } | null;
}

export interface AskAnswer {
  laterAt: UnixSeconds | null;
  laters: number;
  done: boolean;
}
export type AskState = Readonly<Record<string, AskAnswer>>;

/** When this version first ran here, and whether an earlier version's data was already there. */
export interface FirstOpened {
  at: UnixSeconds;
  existing: boolean;
}

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);
const sentence = (v: unknown): v is string => typeof v === 'string' && v.trim().length > 0 && v.length <= TEXT_MAX;

/** The ask in force, or null. Anything odd is no ask; it never makes the config invalid. */
export function askFrom(config: Pick<RemoteConfig, 'announcement'>): FeedbackAsk | null {
  const raw = config.announcement;
  if (!isObject(raw) || typeof raw.id !== 'string' || !ID.test(raw.id)) return null;
  const t = raw.text;
  const text = isObject(t) && sentence(t.id) && sentence(t.en) ? { id: t.id.trim(), en: t.en.trim() } : null;
  return { id: raw.id, store: raw.store === true, text };
}

export interface AskInput {
  ask: FeedbackAsk | null;
  state: AskState;
  first: FirstOpened | null;
  now: UnixSeconds;
  onboarded: boolean;
  /** A release notice is on screen: the ask waits for another open. */
  releaseNotice: boolean;
  /** A problem line is on screen (session ended, offline, a failed read): not the moment. */
  problem: boolean;
}

/** Why the ask shows or does not, in the order the rules are checked. */
export type AskVerdict = 'show' | 'no_ask' | 'no_first_open' | 'not_onboarded' | 'release_notice' | 'problem' | 'new_install' | 'done' | 'later';

export function askVerdict(input: AskInput): AskVerdict {
  const { ask, first, now } = input;
  if (ask === null) return 'no_ask';
  if (first === null) return 'no_first_open';
  if (!input.onboarded) return 'not_onboarded';
  if (input.releaseNotice) return 'release_notice';
  if (input.problem) return 'problem';
  if (!first.existing && now - first.at < NEW_INSTALL_WAIT_SEC) return 'new_install';
  const answer = input.state[ask.id];
  if (!answer) return 'show';
  if (answer.done) return 'done';
  return answer.laterAt === null || now - answer.laterAt >= LATER_SEC ? 'show' : 'later';
}

export const shouldAsk = (input: AskInput): boolean => askVerdict(input) === 'show';

const answerOk = (v: unknown): v is AskAnswer =>
  isObject(v) && (v.laterAt === null || typeof v.laterAt === 'number') && typeof v.laters === 'number' && typeof v.done === 'boolean';

export async function readAskState(store: KeyValueStore): Promise<AskState> {
  const raw = await store.get<unknown>(ASK_STATE_KEY);
  if (!isObject(raw)) return {};
  return Object.fromEntries(Object.entries(raw).filter(([id, v]) => ID.test(id) && answerOk(v))) as AskState;
}

/** Records the user's answer. A second "Nanti" for the same ask ends it. */
export async function answerAsk(store: KeyValueStore, id: string, answer: 'opened' | 'later' | 'never', now: UnixSeconds): Promise<void> {
  if (!ID.test(id)) return;
  const state = await readAskState(store);
  const prev = state[id] ?? { laterAt: null, laters: 0, done: false };
  const laters = answer === 'later' ? prev.laters + 1 : prev.laters;
  const next: AskAnswer = answer === 'later' ? { laterAt: now, laters, done: laters >= 2 } : { ...prev, done: true };
  await store.set(ASK_STATE_KEY, { ...state, [id]: next });
}

export async function readFirstOpened(store: KeyValueStore): Promise<FirstOpened | null> {
  const raw = await store.get<unknown>(FIRST_OPENED_KEY);
  return isObject(raw) && typeof raw.at === 'number' && typeof raw.existing === 'boolean' ? { at: raw.at, existing: raw.existing } : null;
}

/**
 * Written once, the first time this version runs. `hadData`: a sync from an earlier version is already
 * stored (an update, not an install). Not judged from tasks: they come and go with SIKOLA.
 */
export async function noteFirstOpen(store: KeyValueStore, now: UnixSeconds, hadData: boolean): Promise<FirstOpened> {
  const known = await readFirstOpened(store);
  if (known) return known;
  const first = { at: now, existing: hadData };
  await store.set(FIRST_OPENED_KEY, first);
  return first;
}

/** Whether an earlier run already left a finished sync for the current account. */
async function hadSync(store: KeyValueStore): Promise<boolean> {
  const userId = await currentUser(store);
  return userId !== null && (await readUser(store, userId, 'sync')).lastSyncAt !== null;
}

/** At every start of the app or the worker, before any sync of this run: records the first open, once. */
export async function noteStart(store: KeyValueStore, now: UnixSeconds): Promise<FirstOpened> {
  return (await readFirstOpened(store)) ?? noteFirstOpen(store, now, await hadSync(store));
}

/** The verdict for right now, with the ask when it shows (reads the stored config, the answers and the first open). */
export async function askNow(store: KeyValueStore, now: UnixSeconds, ctx: Pick<AskInput, 'onboarded' | 'releaseNotice' | 'problem'>): Promise<{ verdict: AskVerdict; ask: FeedbackAsk | null }> {
  const ask = askFrom(await readRemoteConfig(store));
  const [state, first] = await Promise.all([readAskState(store), readFirstOpened(store)]);
  const verdict = askVerdict({ ask, state, first, now, ...ctx });
  return { verdict, ask: verdict === 'show' ? ask : null };
}

/** The ask to show right now, or null. */
export async function askToShow(store: KeyValueStore, now: UnixSeconds, ctx: Pick<AskInput, 'onboarded' | 'releaseNotice' | 'problem'>): Promise<FeedbackAsk | null> {
  return (await askNow(store, now, ctx)).ask;
}
