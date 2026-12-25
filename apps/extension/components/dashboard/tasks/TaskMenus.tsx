// The two menus of a task, the same on its row and in its details: into a calendar, and the rest.

import type { ReactNode } from 'react';
import { CalendarIcon, ClockIcon, DownloadIcon, EditIcon, ExternalIcon, RefreshIcon } from '@/components/kit/icons';
import { Menu, MenuRow } from '@/components/kit/Menu';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { taskCalendarUrl } from '@sulo/core/format/gcal';
import { taskEvent, taskIcs, taskIcsName } from '@sulo/core/format/task-event';
import { formatClock } from '@sulo/core/format/time';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import { momentLabel } from '@sulo/core/view/task-words';
import { isOwnTask } from '@sulo/core/tasks/own';
import type { UnixSeconds } from '@sulo/core/types';
import { snoozeOptions } from '@sulo/core/view/task-reminder';
import { timeZone } from '../data';
import { useTaskWords } from './words';

interface MenuProps {
  item: TaskItem;
  trigger: ReactNode;
  align?: 'start' | 'end';
  onOpenChange?: (open: boolean) => void;
}

/** Whether a reminder of this task can still be put off, or already was. */
export const isSnoozed = (item: TaskItem, now: UnixSeconds): boolean =>
  item.status === 'pending' && item.task.dueAt !== null && item.state.snoozedUntil !== null && item.state.snoozedUntil > now && item.state.snoozedUntil < item.task.dueAt;

export const canSnooze = (item: TaskItem, now: UnixSeconds, by: ReminderSettings): boolean =>
  by.enabled && item.status === 'pending' && item.task.dueAt !== null && item.task.dueAt > now && (isSnoozed(item, now) || snoozeOptions(item.task.dueAt, now, by, timeZone).length > 0);

/** Made here and saved by the browser: nothing is sent. */
function downloadIcs(item: TaskItem, dueAt: UnixSeconds, details: (course: string) => string, now: UnixSeconds) {
  const input = { name: item.task.name, courseName: item.courseName, dueAt, url: item.task.url };
  const href = URL.createObjectURL(new Blob([taskIcs(taskEvent(input, details), `tugas-${item.task.eventId}@sulo`, now)], { type: 'text/calendar;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = href;
  link.download = taskIcsName(item.task);
  link.click();
  setTimeout(() => URL.revokeObjectURL(href), 1000);
}

export function CalendarMenu({ item, trigger, align, onOpenChange, now }: MenuProps & { now: UnixSeconds }) {
  const { m, w } = useTaskWords();
  const { task } = item;
  if (task.dueAt === null) return null;
  const dueAt = task.dueAt;
  const details = m.popup.row.calendarDetails;
  return (
    <Menu trigger={trigger} align={align} onOpenChange={onOpenChange}>
      <MenuRow icon={<CalendarIcon />} title={w.google} hint={w.googleHint} href={taskCalendarUrl({ name: task.name, courseName: item.courseName, dueAt, url: task.url }, details)} />
      <MenuRow icon={<DownloadIcon />} title={w.laptop} hint={w.laptopHint} onSelect={() => downloadIcs(item, dueAt, details, now)} />
    </Menu>
  );
}

interface SnoozeProps {
  item: TaskItem;
  now: UnixSeconds;
  reminders: ReminderSettings;
  onSnooze: (until: UnixSeconds | null) => void;
}

function SnoozeRows({ item, now, reminders, onSnooze }: SnoozeProps) {
  const { m, w } = useTaskWords();
  if (!canSnooze(item, now, reminders)) return null;
  return (
    <>
      {snoozeOptions(item.task.dueAt!, now, reminders, timeZone).map((o) => (
        <MenuRow key={o.kind} icon={<ClockIcon width={18} height={18} />} title={`${w.snooze[o.kind]}, ${formatClock(o.until, timeZone, m)}`} onSelect={() => onSnooze(o.until)} />
      ))}
      {isSnoozed(item, now) && <MenuRow icon={<RefreshIcon width={18} height={18} />} title={w.snoozeCancel} onSelect={() => onSnooze(null)} />}
    </>
  );
}

export function SnoozeMenu({ trigger, ...rows }: SnoozeProps & { trigger: ReactNode }) {
  const { m, w } = useTaskWords();
  return (
    <Menu trigger={trigger} align="end">
      <p className="px-3.5 pt-1.5 pb-1 text-[13.5px] leading-[17px] text-muted-foreground">{w.snoozeQuestion(momentLabel(rows.item.task.dueAt!, rows.now, timeZone, m, w))}</p>
      <SnoozeRows {...rows} />
    </Menu>
  );
}

/** Never empty: a task has its page on SIKOLA, or it is the student's own and can be changed. */
export function MoreMenu({ item, trigger, align = 'end', onOpenChange, onEdit, ...snooze }: MenuProps & SnoozeProps & { onEdit: () => void }) {
  const { w } = useTaskWords();
  return (
    <Menu trigger={trigger} align={align} onOpenChange={onOpenChange}>
      {isOwnTask(item.task) ? (
        <MenuRow icon={<EditIcon width={18} height={18} />} title={w.editTask} hint={w.editHint} onSelect={onEdit} />
      ) : (
        <MenuRow icon={<ExternalIcon />} title={w.openOnSikola} hint={w.sikolaHint} href={item.task.url} />
      )}
      {canSnooze(item, snooze.now, snooze.reminders) && <p className="px-3.5 pt-2.5 pb-1 text-[13.5px] text-muted-foreground">{w.snoozeTitle}</p>}
      <SnoozeRows item={item} {...snooze} />
    </Menu>
  );
}
