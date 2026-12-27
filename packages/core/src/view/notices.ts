// Messages from Sulo and new versions in the extension (2.0.0): at most one row, on Hari ini and in the
// popup. The order is the phone's (native/shared NoticeStore.kt): a version with a date, then messages from
// the most pressing on, then a version that is ready. What was closed stays in Kabar until it ends.

import { broadcastsFor, canClose, parseBroadcasts, type Broadcast } from '../remote/broadcast';
import { extensionUpdate } from '../remote/extension-release';
import { RELEASE_RESHOW_SEC, versionCodeOf } from '../remote/release';
import type { KeyValueStore, RemoteConfig, UnixSeconds } from '../types';

export const NOTICES_KEY = 'global:notices';
/** The version the browser has fetched and uses after a restart. */
export const UPDATE_READY_KEY = 'global:updateReady';
const CLOSED_MAX = 50;

export interface NoticeMemory {
  /** Messages closed, by id. */
  closed: readonly string[];
  later: { version: string; at: UnixSeconds } | null;
}
export const NO_MEMORY: NoticeMemory = { closed: [], later: null };

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

export async function readNoticeMemory(store: KeyValueStore): Promise<NoticeMemory> {
  const raw = await store.get<unknown>(NOTICES_KEY);
  if (!isObject(raw)) return NO_MEMORY;
  const later = isObject(raw.later) && typeof raw.later.version === 'string' && typeof raw.later.at === 'number' ? { version: raw.later.version, at: raw.later.at } : null;
  return { closed: Array.isArray(raw.closed) ? raw.closed.filter((id): id is string => typeof id === 'string') : [], later };
}

export async function closeMessage(store: KeyValueStore, id: string): Promise<void> {
  const memory = await readNoticeMemory(store);
  await store.set<NoticeMemory>(NOTICES_KEY, { ...memory, closed: [...memory.closed.filter((c) => c !== id), id].slice(-CLOSED_MAX) });
}

/** "Nanti saja": the row comes back after three days. */
export async function updateLater(store: KeyValueStore, version: string, now: UnixSeconds): Promise<void> {
  await store.set<NoticeMemory>(NOTICES_KEY, { ...(await readNoticeMemory(store)), later: { version, at: now } });
}

export type Notice =
  | { kind: 'message'; message: Broadcast; closes: boolean }
  /** `before`: this version stops then. Otherwise it can wait. */
  | { kind: 'update'; version: string | null; before: UnixSeconds | null };

export interface Notices {
  /** This version no longer reads SIKOLA. */
  required: { readOnlyAllowed: boolean } | null;
  row: Notice | null;
  /** Every message in force, closed ones too. */
  live: readonly Broadcast[];
  closed: readonly Broadcast[];
  /** Newer than the one running; null: none has arrived. */
  ready: string | null;
}

export const NO_NOTICES: Notices = { required: null, row: null, live: [], closed: [], ready: null };

export interface NoticeInput {
  config: Pick<RemoteConfig, 'broadcasts' | 'extension'>;
  memory: NoticeMemory;
  ready: string | null;
  /** The running version, "2.0.0". */
  version: string;
  now: UnixSeconds;
}

export function buildNotices({ config, memory, ready: arrived, version, now }: NoticeInput): Notices {
  const installed = versionCodeOf(version) ?? 0;
  const ready = arrived !== null && (versionCodeOf(arrived) ?? 0) > installed ? arrived : null;
  const update = extensionUpdate(config, version, now);
  const live = broadcastsFor(parseBroadcasts(config.broadcasts), { app: 'extension', version: installed, now });
  const isClosed = (b: Broadcast) => canClose(b) && memory.closed.includes(b.id);
  const message = live.find((b) => !isClosed(b));
  const waits = ready !== null && memory.later?.version === ready && now - memory.later.at < RELEASE_RESHOW_SEC;
  const row: Notice | null =
    update.kind === 'required'
      ? null
      : update.kind === 'before'
        ? { kind: 'update', version: ready, before: update.day }
        : message
          ? { kind: 'message', message, closes: canClose(message) }
          : ready !== null && !waits
            ? { kind: 'update', version: ready, before: null }
            : null;
  return { required: update.kind === 'required' ? { readOnlyAllowed: update.readOnlyAllowed } : null, row, live, closed: live.filter(isClosed), ready };
}

/** SIKOLA cannot be read and Sulo's own message says why: the message is told instead of the plain line. */
export const explains = (row: Notice | null, trouble: string | undefined): boolean => trouble === 'stale' && row?.kind === 'message' && row.message.level === 'gangguan';

export async function loadNotices(store: KeyValueStore, config: RemoteConfig, version: string, now: UnixSeconds): Promise<Notices> {
  const [memory, ready] = await Promise.all([readNoticeMemory(store), store.get<unknown>(UPDATE_READY_KEY)]);
  return buildNotices({ config, memory, ready: typeof ready === 'string' ? ready : null, version, now });
}
