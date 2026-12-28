// What the popup shows until its data has been read: the same sky and sheet, still empty, so the window
// opens at its full size at once. It also stands there when the data cannot be read at all.

import { popupWords } from '@sulo/core/i18n/ext2-popup';
import type { Locale } from '@sulo/core/i18n';
import type { Theme } from '@sulo/core/prefs';
import type { UnixSeconds } from '@sulo/core/types';
import { skyMood } from '@sulo/core/dashboard/sky-mood';
import { useDark } from '@/lib/ui/use-dark';
import { POPUP_SKY } from './sky';
import './popup.css';

export function Opening({ now, timeZone, theme, locale, failed, onOpenDashboard }: { now: UnixSeconds; timeZone: string; theme: Theme; locale: Locale; failed: boolean; onOpenDashboard: () => void }) {
  const mood = skyMood(now, timeZone, useDark(theme));
  const p = popupWords(locale);
  return (
    <div className="popup" aria-busy={!failed || undefined}>
      <div className="popup-top popup-opening">
        <div className="popup-sky" data-dim={mood.endsWith('-dark') || undefined} style={{ backgroundImage: `url("${POPUP_SKY.short[mood]}")` }} />
      </div>
      <main className="popup-sheet">
        <div className="popup-list">{failed && <p role="alert">{p.unreadable}</p>}</div>
        {failed && (
          <div className="popup-buttons">
            <button type="button" className="kit-button" onClick={onOpenDashboard}>
              {p.dashboard}
            </button>
          </div>
        )}
      </main>
    </div>
  );
}
