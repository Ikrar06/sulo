// The popup's two menus: what the head's three dots hold, and what can be done with one task.

import type { ReactNode } from 'react';
import { BellIcon, ClockIcon, CoursesIcon, ExternalIcon, PersonIcon, RefreshIcon } from '@/components/kit/icons';
import { Menu, MenuRow } from '@/components/kit/Menu';
import type { CopyScope } from '@sulo/core/format/copy-list';
import { formatClock } from '@sulo/core/format/time';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { taskWords } from '@sulo/core/i18n/ext2-tasks';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import type { UnixSeconds } from '@sulo/core/types';
import type { TaskRow } from '@sulo/core/view/popup-view';
import { snoozeOptions, type SnoozeOption } from '@sulo/core/view/task-reminder';
import { useI18n } from '@sulo/ui/i18n';
import { CopyIcon } from '@sulo/ui/icons';
import { DropdownMenuSeparator } from '@sulo/ui/ui/dropdown-menu';

const ICON = { width: 18, height: 18 };

export interface HeadMenuProps {
  trigger: ReactNode;
  /** Another account is signed in: nothing of the stored one is offered. */
  settingsOnly: boolean;
  onCopy: (scope: CopyScope) => void;
  onReminders: () => void;
  onCourses: () => void;
  onSettings: () => void;
}

export function HeadMenu({ trigger, settingsOnly, onCopy, onReminders, onCourses, onSettings }: HeadMenuProps) {
  const w = popupWords(useI18n().locale).menu;
  return (
    <Menu trigger={trigger} align="end" className="popup-menu">
      {!settingsOnly && (
        <>
          <MenuRow icon={<CopyIcon {...ICON} />} title={w.copy.week} onSelect={() => onCopy('week')} />
          <MenuRow icon={<CopyIcon {...ICON} />} title={w.copy.all} onSelect={() => onCopy('all')} />
          <DropdownMenuSeparator />
          <MenuRow icon={<BellIcon {...ICON} />} title={w.reminders} onSelect={onReminders} />
          <MenuRow icon={<CoursesIcon {...ICON} />} title={w.courses} onSelect={onCourses} />
        </>
      )}
      <MenuRow icon={<PersonIcon {...ICON} />} title={w.settings} onSelect={onSettings} />
    </Menu>
  );
}

/** Times its reminder can be put off to; none while reminders are off or the deadline has passed. */
const optionsOf = (row: TaskRow, now: UnixSeconds, reminders: ReminderSettings, timeZone: string): SnoozeOption[] => (row.dueAt === null || row.dueAt <= now ? [] : snoozeOptions(row.dueAt, now, reminders, timeZone));

export interface RowMenuProps {
  row: TaskRow;
  now: UnixSeconds;
  timeZone: string;
  reminders: ReminderSettings;
  trigger: ReactNode;
  onOpenSikola: () => void;
  /** Null: back to the usual reminders. */
  onSnooze: (until: UnixSeconds | null) => void;
}

/** A task the student added has no page on SIKOLA; without a reminder either there is nothing to offer. */
export const hasRowMenu = (row: TaskRow, now: UnixSeconds, reminders: ReminderSettings, timeZone: string): boolean => row.url !== '' || row.snoozedUntil !== null || optionsOf(row, now, reminders, timeZone).length > 0;

export function RowMenu({ row, now, timeZone, reminders, trigger, onOpenSikola, onSnooze }: RowMenuProps) {
  const { m, locale } = useI18n();
  const w = taskWords(locale);
  const options = optionsOf(row, now, reminders, timeZone);
  return (
    <Menu trigger={trigger} align="end" className="popup-menu">
      {row.url !== '' && <MenuRow icon={<ExternalIcon {...ICON} />} title={w.openOnSikola} onSelect={onOpenSikola} />}
      {(options.length > 0 || row.snoozedUntil !== null) && <p className="px-3.5 pt-2 pb-1 text-[13px] leading-4 text-muted-foreground">{w.snoozeTitle}</p>}
      {options.map((o) => (
        <MenuRow key={o.kind} icon={<ClockIcon {...ICON} />} title={`${w.snooze[o.kind]}, ${formatClock(o.until, timeZone, m)}`} onSelect={() => onSnooze(o.until)} />
      ))}
      {row.snoozedUntil !== null && <MenuRow icon={<RefreshIcon {...ICON} />} title={w.snoozeCancel} onSelect={() => onSnooze(null)} />}
    </Menu>
  );
}
