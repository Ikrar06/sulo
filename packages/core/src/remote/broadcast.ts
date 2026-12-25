// Messages from the owner to everyone (2.0.0), told by config.json's `broadcasts`: the file Sulo already reads, so
// no new request. Never a notification, and never a link: the button comes from a fixed list.
//
// Each one is read by itself. One that is not entirely valid is left out; the others and the rest of the config
// stay in force. `end` is required, so a forgotten message still goes away. Pure.

import type { UnixSeconds } from '../types';

export type BroadcastLevel = 'info' | 'gangguan' | 'penting';
export type BroadcastAction = 'none' | 'open-sikola' | 'open-update';
export type SuloApp = 'android' | 'ios' | 'extension';
export interface BothLanguages {
  id: string;
  en: string;
}

export interface Broadcast {
  id: string;
  level: BroadcastLevel;
  title: BothLanguages;
  /** The one short line under the title in the row. */
  line: BothLanguages;
  body: BothLanguages;
  start: UnixSeconds;
  /** Exclusive. */
  end: UnixSeconds;
  apps: readonly SuloApp[];
  /** versionCode, both inclusive. */
  minVersion: number;
  maxVersion: number;
  action: BroadcastAction;
}

export const BROADCASTS_MAX = 10;
export const BROADCAST_LONGEST_SEC = 60 * 86_400;
const APPS: readonly SuloApp[] = ['android', 'ios', 'extension'];
/** Most pressing first. */
const LEVELS: readonly BroadcastLevel[] = ['penting', 'gangguan', 'info'];
const ACTIONS: readonly BroadcastAction[] = ['none', 'open-sikola', 'open-update'];
const ID = /^[a-z0-9][a-z0-9-]{0,39}$/;
const LINK = /https?:|www\./i;
const VERSION_MAX = 2_100_000_000;

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);
const isWhole = (v: unknown): v is number => typeof v === 'number' && Number.isInteger(v) && v >= 0;

/** Both languages, trimmed, not empty and not longer than `max`; null otherwise. */
export function bothLanguages(raw: unknown, max: number): BothLanguages | null {
  if (!isObject(raw) || typeof raw.id !== 'string' || typeof raw.en !== 'string') return null;
  const both = { id: raw.id.trim(), en: raw.en.trim() };
  return [both.id, both.en].every((t) => t !== '' && t.length <= max && !LINK.test(t)) ? both : null;
}

function parseOne(raw: unknown): Broadcast | null {
  if (!isObject(raw) || typeof raw.id !== 'string' || !ID.test(raw.id)) return null;
  const level = LEVELS.find((l) => l === raw.level);
  const title = bothLanguages(raw.title, 45);
  const line = bothLanguages(raw.line, 45);
  const body = bothLanguages(raw.body, 500);
  if (!level || !title || !line || !body) return null;
  if (!isWhole(raw.start) || !isWhole(raw.end) || raw.end <= raw.start || raw.end - raw.start > BROADCAST_LONGEST_SEC) return null;
  const apps = raw.apps === undefined ? APPS : Array.isArray(raw.apps) ? raw.apps : [];
  if (apps.length === 0 || !apps.every((a) => APPS.includes(a as SuloApp))) return null;
  const minVersion = raw.minVersion === undefined ? 0 : raw.minVersion;
  const maxVersion = raw.maxVersion === undefined ? VERSION_MAX : raw.maxVersion;
  if (!isWhole(minVersion) || !isWhole(maxVersion) || maxVersion < minVersion) return null;
  const action = raw.action === undefined ? 'none' : ACTIONS.find((a) => a === raw.action);
  if (!action) return null;
  return { id: raw.id, level, title, line, body, start: raw.start, end: raw.end, apps: apps as SuloApp[], minVersion, maxVersion, action };
}

/** The valid ones, in the file's order. Of two with one id the first counts. */
export function parseBroadcasts(raw: unknown): Broadcast[] {
  if (!Array.isArray(raw)) return [];
  const valid = raw.slice(0, BROADCASTS_MAX).map(parseOne).filter((b): b is Broadcast => b !== null);
  return valid.filter((b, i) => valid.findIndex((other) => other.id === b.id) === i);
}

export interface BroadcastReader {
  app: SuloApp;
  /** versionCode */
  version: number;
  now: UnixSeconds;
}

/** Meant for this app and version, now. The closed ones too: they stay in Kabar, read, until they end. Most pressing first, then the newest. */
export function broadcastsFor(all: readonly Broadcast[], reader: BroadcastReader): Broadcast[] {
  return all
    .filter((b) => b.apps.includes(reader.app) && reader.version >= b.minVersion && reader.version <= b.maxVersion && b.start <= reader.now && reader.now < b.end)
    .sort((a, b) => LEVELS.indexOf(a.level) - LEVELS.indexOf(b.level) || b.start - a.start);
}

/** `penting` stays until it ends. */
export const canClose = (b: Pick<Broadcast, 'level'>): boolean => b.level !== 'penting';
