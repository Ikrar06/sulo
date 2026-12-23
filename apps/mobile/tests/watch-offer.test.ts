import { describe, expect, it } from 'vitest';
import { DEFAULT_WATCH, offersWatchAfterExpiry } from '../src/watch';

describe('offer to turn watching on after the session ended', () => {
  it('offers once the session ended with watching off and allowed', () => {
    expect(offersWatchAfterExpiry(DEFAULT_WATCH, true, true)).toBe(true);
  });

  it('never while the session is fine, watching is on, the maintainer has it off, or after an answer', () => {
    expect(offersWatchAfterExpiry(DEFAULT_WATCH, true, false)).toBe(false);
    expect(offersWatchAfterExpiry({ ...DEFAULT_WATCH, enabled: true }, true, true)).toBe(false);
    expect(offersWatchAfterExpiry(DEFAULT_WATCH, false, true)).toBe(false);
    expect(offersWatchAfterExpiry({ ...DEFAULT_WATCH, expiredOfferAnswered: true }, true, true)).toBe(false);
  });
});
