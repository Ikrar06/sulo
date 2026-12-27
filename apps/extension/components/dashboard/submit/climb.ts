// The three pictures "Terkumpul" rises through, for each sky: where the files set off, a deck of cloud,
// and the sky the ticket hangs in. Loaded while the files are being sent, so the first frames never wait.

import type { SkyMood } from '@sulo/core/dashboard/sky-mood';

const FILES = import.meta.glob<string>('@/assets/climb/*.webp', { eager: true, query: '?url', import: 'default' });
const PARTS = ['sky', 'deck', 'start'] as const;

/** From the top down. */
export const climbOf = (mood: SkyMood): string[] =>
  PARTS.map((part) => Object.entries(FILES).find(([path]) => path.endsWith(`/${part}-${mood}.webp`))![1]);

/** At most this long: a slow disk must not hold back the news. */
const PATIENCE_MS = 1200;

export function loadClimb(mood: SkyMood): Promise<void> {
  const pictures = climbOf(mood).map((src) => {
    const image = new Image();
    image.src = src;
    return image.decode().catch(() => undefined);
  });
  return Promise.race([Promise.all(pictures).then(() => undefined), new Promise<void>((resolve) => setTimeout(resolve, PATIENCE_MS))]);
}
