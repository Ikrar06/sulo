import type { UnixSeconds } from './types';

/** Less than `windowSec` ago. A time still to come was written while the device's clock was wrong, and holds nothing back. */
export const isWithin = (at: UnixSeconds, windowSec: number, now: UnixSeconds): boolean => at <= now && now - at < windowSec;
