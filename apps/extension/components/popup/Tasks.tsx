// The popup's list of tasks: groups that fold, and rows whose time gives way to two buttons while the
// row is pointed at. A row just ticked stays where it was for five seconds, with "Urungkan".

import { useState } from 'react';
import { ChevronDownIcon, CalendarPlusIcon, ClockIcon, MoreIcon } from '@/components/kit/icons';
import { TaskCheck } from '@/components/kit/TaskCheck';
import { countdownLabel } from '@sulo/core/format/countdown';
import { formatDueClock } from '@sulo/core/format/time';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import type { DueFormat } from '@sulo/core/prefs';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import type { UnixSeconds } from '@sulo/core/types';
import { popupDue, type PopupGroup } from '@sulo/core/view/popup-page';
import type { TaskRow } from '@sulo/core/view/popup-view';
import { useI18n } from '@sulo/ui/i18n';
import { hasRowMenu, RowMenu } from './Menus';

export interface TaskListProps {
  groups: readonly PopupGroup[];
  /** Rows just marked done; true once they are on their way out. */
  lingering: ReadonlyMap<number, boolean>;
  now: UnixSeconds;
  timeZone: string;
  dueFormat: DueFormat;
  reminders: ReminderSettings;
  onDone: (row: TaskRow) => void;
  onUndo: (eventId: number) => void;
  /** Its details in Sulo. */
  onOpen: (row: TaskRow) => void;
  onOpenSikola: (row: TaskRow) => void;
  onAddToCalendar: (row: TaskRow) => void;
  onSnooze: (eventId: number, until: UnixSeconds | null) => void;
}

export function TaskList({ groups, ...rest }: TaskListProps) {
  return groups.map((group) => <Group key={group.key} group={group} {...rest} />);
}

function Group({ group, ...rest }: { group: PopupGroup } & Omit<TaskListProps, 'groups'>) {
  const w = popupWords(useI18n().locale);
  const [open, setOpen] = useState(group.open);
  const id = `popup-group-${group.key}`;
  const waiting = group.rows.filter((r) => !rest.lingering.has(r.eventId)).length;
  return (
    <section>
      <h2>
        <button type="button" className="popup-group" aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)}>
          <span>{w.groups[group.key]}</span>
          <span className="tabular-nums">{waiting}</span>
          <ChevronDownIcon width={16} height={16} className={`ml-auto ${open ? '' : '-rotate-90'}`} />
        </button>
      </h2>
      <ul id={id} hidden={!open}>
        {open && group.rows.map((row) => (rest.lingering.has(row.eventId) ? <DoneRow key={row.eventId} row={row} leaving={rest.lingering.get(row.eventId)!} onUndo={() => rest.onUndo(row.eventId)} /> : <Row key={row.eventId} row={row} {...rest} />))}
      </ul>
    </section>
  );
}

function Row({ row, now, timeZone, dueFormat, reminders, onDone, onOpen, onOpenSikola, onAddToCalendar, onSnooze }: { row: TaskRow } & Omit<TaskListProps, 'groups'>) {
  const { m, locale } = useI18n();
  const w = popupWords(locale);
  const due = popupDue(row.dueAt, dueFormat, now, timeZone, m);
  const withMenu = hasRowMenu(row, now, reminders, timeZone);
  const later = row.snoozedUntil === null ? null : m.popup.row.snoozedUntil(formatDueClock(row.snoozedUntil, now, timeZone, m));
  return (
    <li data-flip-key={row.eventId} className="popup-row">
      <TaskCheck large checked={false} onChange={() => onDone(row)} label={`${m.popup.row.markDone}: ${row.name}`} />
      <button type="button" className="popup-row-main" aria-label={w.openTask(row.name)} onClick={() => onOpen(row)}>
        <span className="popup-row-name" title={row.name}>
          {row.name}
        </span>
        <span className="popup-row-line">
          <span className="truncate" title={row.courseName}>
            {row.courseName}
          </span>
          {row.marker && <span className="popup-marker">{w.marker[row.marker]}</span>}
          {later && (
            <span className="shrink-0" title={later}>
              <ClockIcon width={15} height={15} />
              <span className="sr-only">{later}</span>
            </span>
          )}
        </span>
      </button>
      {due && (
        <span className="popup-due" data-tone={due.tone} title={row.fullDate}>
          {/* The shared ticker rewrites these words each second (countdown-ticker.ts). */}
          <span data-due-at={due.ticking ? row.dueAt! : undefined} aria-label={due.ticking ? (countdownLabel((row.dueAt! - now) * 1000, locale) ?? undefined) : undefined}>
            {due.primary}
          </span>
          <span className="popup-due-line">{due.secondary}</span>
        </span>
      )}
      {(row.dueAt !== null || withMenu) && (
        <span className="popup-actions">
          {row.dueAt !== null && (
            <button type="button" className="popup-action" aria-label={w.addToCalendar(row.name)} title={m.popup.row.addToCalendar} onClick={() => onAddToCalendar(row)}>
              <CalendarPlusIcon width={18} height={18} />
            </button>
          )}
          {withMenu && (
            <RowMenu
              row={row}
              now={now}
              timeZone={timeZone}
              reminders={reminders}
              onOpenSikola={() => onOpenSikola(row)}
              onSnooze={(until) => onSnooze(row.eventId, until)}
              trigger={
                <button type="button" className="popup-action" aria-label={w.rowMenu(row.name)}>
                  <MoreIcon width={18} height={18} />
                </button>
              }
            />
          )}
        </span>
      )}
    </li>
  );
}

function DoneRow({ row, leaving, onUndo }: { row: TaskRow; leaving: boolean; onUndo: () => void }) {
  const { m, locale } = useI18n();
  const w = popupWords(locale);
  return (
    <li data-flip-key={row.eventId} className={`popup-row ${leaving ? 'db-collapse' : ''}`} data-done="">
      <TaskCheck large checked onChange={onUndo} label={`${m.popup.row.undo}: ${row.name}`} />
      <span className="min-w-0 flex-1">
        <span className="popup-row-name" title={row.name}>
          {row.name}
        </span>
        <span role="status" className="popup-row-line">
          {w.marked}
        </span>
      </span>
      <button type="button" className="kit-button popup-undo" onClick={onUndo}>
        {w.undo}
      </button>
    </li>
  );
}
