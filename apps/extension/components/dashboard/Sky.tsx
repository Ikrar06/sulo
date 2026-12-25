// The sky behind the dashboard: one picture per hour and theme (core dashboard/sky-mood.ts), drawn
// by the project's own renderer. "today" is the tall one of the overview, "page" has its clouds
// higher, just above the sheet of every other page. Pictures only: nothing here moves, except the
// 0.6 s fade when the hour changes the mood.

import { useEffect, useRef, useState, useSyncExternalStore } from 'react';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import type { Theme } from '@sulo/core/prefs';
import pageAfternoon from '@/assets/sky/page-afternoon.webp';
import pageAfternoonDark from '@/assets/sky/page-afternoon-dark.webp';
import pageMorning from '@/assets/sky/page-morning.webp';
import pageMorningDark from '@/assets/sky/page-morning-dark.webp';
import pageNight from '@/assets/sky/page-night.webp';
import pageNoon from '@/assets/sky/page-noon.webp';
import pageNoonDark from '@/assets/sky/page-noon-dark.webp';
import todayAfternoon from '@/assets/sky/today-afternoon.webp';
import todayAfternoonDark from '@/assets/sky/today-afternoon-dark.webp';
import todayMorning from '@/assets/sky/today-morning.webp';
import todayMorningDark from '@/assets/sky/today-morning-dark.webp';
import todayNight from '@/assets/sky/today-night.webp';
import todayNoon from '@/assets/sky/today-noon.webp';
import todayNoonDark from '@/assets/sky/today-noon-dark.webp';

export type SkyShape = 'today' | 'page';

const PICTURES: Record<SkyShape, Record<SkyMood, string>> = {
  today: {
    morning: todayMorning,
    noon: todayNoon,
    afternoon: todayAfternoon,
    night: todayNight,
    'morning-dark': todayMorningDark,
    'noon-dark': todayNoonDark,
    'afternoon-dark': todayAfternoonDark,
  },
  page: {
    morning: pageMorning,
    noon: pageNoon,
    afternoon: pageAfternoon,
    night: pageNight,
    'morning-dark': pageMorningDark,
    'noon-dark': pageNoonDark,
    'afternoon-dark': pageAfternoonDark,
  },
};

const LIGHT = '(prefers-color-scheme: light)';
const watchSystem = (onChange: () => void) => {
  const query = window.matchMedia(LIGHT);
  query.addEventListener('change', onChange);
  return () => query.removeEventListener('change', onChange);
};

/** Dark or light as the page shows it: the setting, or the system's own (dark unless it asks for light, as the tokens do). */
export function useDark(theme: Theme): boolean {
  const systemLight = useSyncExternalStore(watchSystem, () => window.matchMedia(LIGHT).matches);
  return theme === 'system' ? !systemLight : theme === 'dark';
}

const FADE_MS = 600;

export function Sky({ mood, shape }: { mood: SkyMood; shape: SkyShape }) {
  const last = useRef(mood);
  const [leaving, setLeaving] = useState<SkyMood | null>(null);
  useEffect(() => {
    if (last.current === mood) return;
    setLeaving(last.current);
    last.current = mood;
    const timer = window.setTimeout(() => setLeaving(null), FADE_MS);
    return () => window.clearTimeout(timer);
  }, [mood]);
  return (
    <div className="shell-sky" aria-hidden="true">
      {leaving && <div className="shell-sky-picture" style={{ backgroundImage: `url("${PICTURES[shape][leaving]}")` }} />}
      <div key={mood} className={`shell-sky-picture ${leaving ? 'shell-sky-in' : ''}`} style={{ backgroundImage: `url("${PICTURES[shape][mood]}")` }} />
    </div>
  );
}
