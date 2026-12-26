// The popup's own skies: "short" behind the title, with its clouds just above the sheet, and "full"
// where a message takes the whole popup. Drawn by the project's renderer, like the dashboard's.

import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import fullAfternoon from '@/assets/sky/full-afternoon.webp';
import fullAfternoonDark from '@/assets/sky/full-afternoon-dark.webp';
import fullMorning from '@/assets/sky/full-morning.webp';
import fullMorningDark from '@/assets/sky/full-morning-dark.webp';
import fullNight from '@/assets/sky/full-night.webp';
import fullNoon from '@/assets/sky/full-noon.webp';
import fullNoonDark from '@/assets/sky/full-noon-dark.webp';
import shortAfternoon from '@/assets/sky/popup-afternoon.webp';
import shortAfternoonDark from '@/assets/sky/popup-afternoon-dark.webp';
import shortMorning from '@/assets/sky/popup-morning.webp';
import shortMorningDark from '@/assets/sky/popup-morning-dark.webp';
import shortNight from '@/assets/sky/popup-night.webp';
import shortNoon from '@/assets/sky/popup-noon.webp';
import shortNoonDark from '@/assets/sky/popup-noon-dark.webp';

export const POPUP_SKY: Record<'short' | 'full', Record<SkyMood, string>> = {
  short: { morning: shortMorning, noon: shortNoon, afternoon: shortAfternoon, night: shortNight, 'morning-dark': shortMorningDark, 'noon-dark': shortNoonDark, 'afternoon-dark': shortAfternoonDark },
  full: { morning: fullMorning, noon: fullNoon, afternoon: fullAfternoon, night: fullNight, 'morning-dark': fullMorningDark, 'noon-dark': fullNoonDark, 'afternoon-dark': fullAfternoonDark },
};
