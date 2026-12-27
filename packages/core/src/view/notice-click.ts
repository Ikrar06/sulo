// Where a click on a notification leads, 2.0.0, and what its buttons do. It has to understand the ids of
// 1.2.0 too: a notification stays on the screen while Sulo is updated. Pure.

import { dashboardPath, routeHash } from '../dashboard/routes';
import { nudgeTarget } from '../neosia/nudges';
import { parseNotificationId } from '../reminders/run';
import type { ChangeLogEntry } from '../types';
import type { NewsTarget } from './news-page';
import type { NoticeButton, NoticeView } from './notice-text';

/** A page of Sulo's own, a page elsewhere, or SIKOLA's sign-in. */
export type ClickTarget = { path: `/dashboard.html${string}` } | { url: string } | { signIn: true };

export interface ClickFacts {
  hasTask: (eventId: number) => boolean;
  entry: (id: string) => ChangeLogEntry | null;
  /** The same place as its row in "Kabar". */
  newsTarget: (entry: ChangeLogEntry) => NewsTarget;
}

const page = (...at: Parameters<typeof dashboardPath>): ClickTarget => ({ path: dashboardPath(...at) });

export function clickTarget(id: string, facts: ClickFacts): ClickTarget {
  const { kind, eventId, entryId, courseId } = parseNotificationId(id);
  switch (kind) {
    case 'task':
      return eventId !== null && facts.hasTask(eventId) ? page('tugas', eventId) : page('tugas');
    case 'summary':
      return page('tugas');
    case 'changes': {
      if (courseId !== null) return page('kabar', courseId);
      const entry = entryId === null ? null : facts.entry(entryId);
      const to = entry && facts.newsTarget(entry);
      if (!to) return page('kabar');
      return 'hash' in to ? { path: `/dashboard.html${to.hash}` } : 'url' in to ? to : page('kabar');
    }
    case 'changes_summary':
      return page('kabar');
    case 'calendar':
      return page('kalender');
    case 'nudge':
      return { url: nudgeTarget(id) };
    case 'session':
      return { signIn: true };
    case 'test':
      return page('pengaturan', 'pengingat');
    default:
      // The morning, KRS, MKPK, "7 hari", and signed in again: all of it stands on "Hari ini".
      return { path: `/dashboard.html${routeHash('ringkasan')}` };
  }
}

/** Marks an id whose first button is not "Tunda": which button was pressed comes back as a number only. */
const DONE_ONLY = '|done';

export const withButtons = (id: string, buttons: NoticeView['buttons']): string => (buttons[0]?.act === 'done' && !id.endsWith(DONE_ONLY) ? `${id}${DONE_ONLY}` : id);

export function buttonOf(id: string, index: number): { act: NoticeButton; eventId: number } | null {
  const { kind, eventId } = parseNotificationId(id);
  if (kind !== 'task' || eventId === null || !Number.isFinite(eventId)) return null;
  return { act: index === 0 && !id.endsWith(DONE_ONLY) ? 'snooze' : 'done', eventId };
}
