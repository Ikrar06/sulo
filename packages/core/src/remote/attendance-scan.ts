// The attendance scanner's remote switch (1.2.0), from the public config: `mobile.attendanceScan.enabled`.
// Unlike the other switches its default is OFF: the scanner ships dark and opens only when the config says
// `true`, so the owner turns it on after a real-class test and can turn it off the same day. Anything else
// (missing, not a boolean, a section that is not an object, no config read yet) is off, never permission.

import type { RemoteConfig } from '../types';

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

export function attendanceScanAllowed(config: Pick<RemoteConfig, 'enabled' | 'mobile'>): boolean {
  if (!config.enabled || !isObject(config.mobile)) return false;
  const scan = config.mobile.attendanceScan;
  return isObject(scan) && scan.enabled === true;
}
