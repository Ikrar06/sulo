// A wait Sulo keeps after SIKOLA failed to answer: when it ends, in words, and whether it is over by now.

import { useEffect, useState } from 'react';
import { systemClock } from '@sulo/core/clock';
import { formatClock } from '@sulo/core/format/time';
import type { Messages } from '@sulo/core/i18n';
import { localParts } from '@sulo/core/reminders/zoned';
import type { UnixSeconds } from '@sulo/core/types';
import { dueInSentence } from '@sulo/core/view/today-parts';

/** Today: only the clock, in the caller's words; another day: that day too. */
export function clockIn(at: UnixSeconds, timeZone: string, m: Messages, words: (clock: string) => string): string {
  const now = systemClock.now();
  return localParts(at, timeZone).dateKey === localParts(now, timeZone).dateKey ? words(formatClock(at, timeZone, m)) : dueInSentence(at, now, timeZone, m);
}

/** True once a wait is over, by a timer: the button turns on by itself, and nothing is sent by itself. */
export function useOver(until: UnixSeconds | null): boolean {
  const left = until === null ? 0 : until * 1000 - Date.now();
  const [, tick] = useState(0);
  useEffect(() => {
    if (left <= 0) return;
    const timer = globalThis.setTimeout(() => tick((n) => n + 1), left + 250);
    return () => globalThis.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [until]);
  return left <= 0;
}
