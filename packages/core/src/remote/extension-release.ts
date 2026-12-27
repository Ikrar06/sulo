// The oldest extension version that still reads SIKOLA (2.0.0), from the public config's
// extension.release: { minVersionCode, requiredFrom?, readOnlyAllowed? }. The browser brings new versions by
// itself, so there is no address here. Read whole: anything odd makes it absent, and a broken file never
// stops anyone. Pure.

import type { RemoteConfig, UnixSeconds } from '../types';
import { versionCodeOf } from './release';

export interface ExtensionRelease {
  minVersionCode: number;
  /** When it starts to apply; null: at once. */
  requiredFrom: UnixSeconds | null;
  /** "Lihat data terakhir" on the required window. */
  readOnlyAllowed: boolean;
}

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);
const isWhole = (v: unknown): v is number => typeof v === 'number' && Number.isInteger(v) && v > 0 && v < 2_100_000_000;

export function parseExtensionRelease(extension: unknown): ExtensionRelease | null {
  if (!isObject(extension) || !isObject(extension.release)) return null;
  const { minVersionCode, requiredFrom, readOnlyAllowed } = extension.release;
  if (!isWhole(minVersionCode)) return null;
  if (requiredFrom !== undefined && !isWhole(requiredFrom)) return null;
  if (readOnlyAllowed !== undefined && typeof readOnlyAllowed !== 'boolean') return null;
  return { minVersionCode, requiredFrom: requiredFrom ?? null, readOnlyAllowed: readOnlyAllowed !== false };
}

export type ExtensionUpdate = { kind: 'none' } | { kind: 'before'; day: UnixSeconds } | { kind: 'required'; readOnlyAllowed: boolean };

/** Where the installed version ("2.0.0") stands. */
export function extensionUpdate(config: Pick<RemoteConfig, 'extension'>, version: string, now: UnixSeconds): ExtensionUpdate {
  const release = parseExtensionRelease(config.extension);
  const installed = versionCodeOf(version);
  if (release === null || installed === null || installed >= release.minVersionCode) return { kind: 'none' };
  if (release.requiredFrom !== null && now < release.requiredFrom) return { kind: 'before', day: release.requiredFrom };
  return { kind: 'required', readOnlyAllowed: release.readOnlyAllowed };
}
