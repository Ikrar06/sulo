// The sky behind the extension's dashboard and popup (2.0.0): it shows the real hour by the
// browser's own clock, in the same slots as the greeting (mobile-greeting.ts), so words and sky
// change together. Dark mode is not night: its morning, noon and afternoon are the same skies
// dimmed, and only the night has stars. The same rule as the native apps' SkyMood.kt.

import { localParts } from '../reminders/zoned';
import type { UnixSeconds } from '../types';
import { greetSlot } from './mobile-greeting';

export const SKY_MOODS = ['morning', 'noon', 'afternoon', 'night', 'morning-dark', 'noon-dark', 'afternoon-dark'] as const;
export type SkyMood = (typeof SKY_MOODS)[number];

export function skyMood(now: UnixSeconds, timeZone: string, dark: boolean): SkyMood {
  const slot = greetSlot(Math.floor(localParts(now, timeZone).minuteOfDay / 60));
  if (slot === 'malam' || slot === 'tengahMalam') return 'night';
  const hour = slot === 'pagi' ? 'morning' : slot === 'siang' ? 'noon' : 'afternoon';
  return dark ? `${hour}-dark` : hour;
}

/** Light words belong on it. True for the night in light mode too: it looks the same in both. */
export function isDarkSky(mood: SkyMood): boolean {
  return mood === 'night' || mood.endsWith('-dark');
}
