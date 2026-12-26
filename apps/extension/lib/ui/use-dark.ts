import { useSyncExternalStore } from 'react';
import type { Theme } from '@sulo/core/prefs';

const LIGHT = '(prefers-color-scheme: light)';
const watchSystem = (onChange: () => void) => {
  const query = window.matchMedia(LIGHT);
  query.addEventListener('change', onChange);
  return () => query.removeEventListener('change', onChange);
};

/** Dark or light as the page shows it: the setting, or the system's own (dark unless it asks for light, as the tokens do). Light where there is no browser. */
export function useDark(theme: Theme): boolean {
  const systemLight = useSyncExternalStore(watchSystem, () => window.matchMedia(LIGHT).matches, () => true);
  return theme === 'system' ? !systemLight : theme === 'dark';
}
