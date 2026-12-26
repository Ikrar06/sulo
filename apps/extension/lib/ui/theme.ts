// Manual theme (dashboard settings): "system" removes data-theme so the CSS
// follows prefers-color-scheme; "light" and "dark" set it on <html>
// (assets/tailwind.css). Tiny on purpose: every page imports it.

import type { Prefs, Theme } from '@sulo/core/prefs';

export function applyTheme(root: { setAttribute(n: string, v: string): void; removeAttribute(n: string): void }, theme: Theme): void {
  if (theme === 'system') root.removeAttribute('data-theme');
  else root.setAttribute('data-theme', theme);
}

/** "Gerakan" set to the lighter one: the same as when the device asks for less motion (assets/theme.css, components/kit/motion.ts). */
export function applyLook(root: Parameters<typeof applyTheme>[0], { theme, animation }: Pick<Prefs, 'theme' | 'animation'>): void {
  applyTheme(root, theme);
  if (animation === 'lite') root.setAttribute('data-motion', 'less');
  else root.removeAttribute('data-motion');
}

const STILL = { lite: true } as const;
const FREE = {} as const;

/** For the MascotScopeContext around a whole page. */
export const mascotScope = (animation: Prefs['animation']): { lite?: boolean } => (animation === 'lite' ? STILL : FREE);
