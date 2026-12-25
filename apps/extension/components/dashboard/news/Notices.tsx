// Beside the list: which changes may also come as a notification, and the quiet hours. The same
// preferences as in Pengaturan; every switch counts at once.

import { Switch } from '@/components/kit/Switch';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { Locale } from '@sulo/core/i18n';
import type { Ext2NewsWords } from '@sulo/core/i18n/ext2-news';
import { UPDATE_CATEGORIES, type UpdateSettings } from '@sulo/core/radar/settings';
import type { ReminderSettings } from '@sulo/core/reminders/settings';

/** "22.00" from minutes after midnight. */
const clock = (minutes: number, locale: Locale) => [Math.floor(minutes / 60), minutes % 60].map((n) => String(n).padStart(2, '0')).join(locale === 'id' ? '.' : ':');
const NOON = 12 * 60;

type Quiet = ReminderSettings['quiet'];
export interface NoticesProps {
  w: Ext2NewsWords;
  locale: Locale;
  updates: UpdateSettings;
  quiet: Quiet;
  onUpdates: (next: UpdateSettings) => void;
  onQuiet: (next: Quiet) => void;
}

export function Notices({ w, locale, updates, quiet, onUpdates, onQuiet }: NoticesProps) {
  const range = w.quiet.range(clock(quiet.startMin, locale), clock(quiet.endMin, locale));
  return (
    <aside className="news-side">
      <h2>{w.notices.title}</h2>
      <p className="news-note">{w.notices.note}</p>
      <div className="mt-2">
        {UPDATE_CATEGORIES.map((key) => (
          <Row key={key} title={w.notices.names[key]} hint={w.notices.hints[key]} on={updates[key]} onChange={(on) => onUpdates({ ...updates, [key]: on })} />
        ))}
      </div>
      <h2 className="mt-5">{w.quiet.title}</h2>
      <Row title={range} label={`${w.quiet.title}, ${range}`} hint={w.quiet.note(quiet.startMin > quiet.endMin && quiet.endMin <= NOON)} on={quiet.enabled} onChange={(enabled) => onQuiet({ ...quiet, enabled })} />
      <a href={routeHash('pengaturan', 'pengingat')} className="news-link">
        {w.quiet.change}
      </a>
    </aside>
  );
}

function Row({ title, label = title, hint, on, onChange }: { title: string; label?: string; hint?: string; on: boolean; onChange: (on: boolean) => void }) {
  return (
    <div className="news-notice">
      <span className="min-w-0 flex-1">
        <span className="news-title">{title}</span>
        {hint && <span className="news-line">{hint}</span>}
      </span>
      <Switch on={on} label={label} onChange={onChange} />
    </div>
  );
}
