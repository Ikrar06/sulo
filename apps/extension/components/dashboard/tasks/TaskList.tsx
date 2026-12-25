// The list of Tugas: groups with their rows. A row is a link to its details; its two buttons take the
// place of the time only while the pointer or the keyboard is on it.

import { useRef, useState, type FocusEvent, type MouseEvent } from 'react';
import { CalendarPlusIcon, MoreIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { TaskCheck } from '@/components/kit/TaskCheck';
import { useFlip } from '@/lib/ui/flip';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { countdownLabel } from '@sulo/core/format/countdown';
import { countdownOrLate, formatDue } from '@sulo/core/format/time';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import { gradeBadge } from '@sulo/core/tasks/grade-view';
import type { UnixSeconds } from '@sulo/core/types';
import { isFinishedGroup, type ListGroup, type ListGroupKey } from '@sulo/core/view/task-list';
import { finishedDue, rowDue } from '@sulo/core/view/task-words';
import type { useDoneUndo } from '@sulo/ui/dashboard/done-undo';
import { timeZone } from '../data';
import { CalendarMenu, MoreMenu } from './TaskMenus';
import { useTaskWords } from './words';

export interface RowActions {
  onDone: (item: TaskItem, done: boolean) => void;
  onSnooze: (item: TaskItem, until: UnixSeconds | null) => void;
  onEdit: (item: TaskItem) => void;
}

export interface TaskListProps extends RowActions {
  groups: readonly ListGroup[];
  /** The task the panel shows. */
  selected: number | null;
  now: UnixSeconds;
  countdown: boolean;
  reminders: ReminderSettings;
  grades: { gradesShown: boolean; privacyMode: boolean };
  collapsing: ReturnType<typeof useDoneUndo>['collapsing'];
}

export function TaskList({ groups, ...row }: TaskListProps) {
  const { w } = useTaskWords();
  const list = useRef<HTMLDivElement>(null);
  useFlip(list);
  return (
    <div ref={list}>
      {groups.map(({ key, items }) => (
        <section key={key} aria-label={w.groups[key]} data-late={key === 'overdue' || undefined} className="tasks-group">
          <div className="mb-1.5 flex items-baseline justify-between gap-4">
            <h2>{w.groups[key]}</h2>
            {items.length > 1 && <span className="text-[14.5px] leading-[18px] text-muted-foreground tabular-nums">{items.length}</span>}
          </div>
          <ul>
            {items.map((item) => (
              <TaskRow key={item.task.eventId} item={item} group={key} {...row} />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

/** Beside the list a pick is no step back in the browser's history; where it takes the list's place it is. */
function pick(e: MouseEvent<HTMLAnchorElement>) {
  if (e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0 || !matchMedia('(min-width: 1100px)').matches) return;
  e.preventDefault();
  location.replace(e.currentTarget.href);
}

function TaskRow({ item, group, selected, now, countdown, reminders, grades, collapsing, onDone, onSnooze, onEdit }: { item: TaskItem; group: ListGroupKey } & Omit<TaskListProps, 'groups'>) {
  const { m, locale, w } = useTaskWords();
  const { task, status } = item;
  const [near, setNear] = useState(false);
  const [menu, setMenu] = useState(false);
  const done = status === 'done';
  const finished = isFinishedGroup(group) || group === 'unfollowed';
  const due = task.dueAt;
  const ticking = countdown && !finished && !done && due !== null && due >= now;
  const grade = gradeBadge(item.gradeRead, grades, m.intl);
  const time = due === null ? '' : finished || done ? finishedDue(due, now, timeZone, m, w) : ticking ? countdownOrLate(due, now, timeZone, m) : rowDue(due, now, timeZone, m, w);
  const tone = finished || done ? 'quiet' : group === 'overdue' ? 'late' : group === 'today' ? 'soon' : undefined;
  const active = (near || menu) && !done;
  const left = (e: FocusEvent) => {
    if (!e.currentTarget.contains(e.relatedTarget)) setNear(false);
  };
  const button = (label: string, icon: typeof MoreIcon) => {
    const Icon = icon;
    return (
      <button type="button" aria-label={`${label}: ${task.name}`} title={label} className="kit-button" data-kind="card" data-size="small" data-round="">
        <Icon width={18} height={18} />
      </button>
    );
  };
  return (
    <li
      id={`task-${task.eventId}`}
      data-flip-key={task.eventId}
      data-on={selected === task.eventId || undefined}
      data-active={active || undefined}
      className={`tasks-row ${collapsing.has(task.eventId) ? 'db-collapse' : ''}`}
      onPointerEnter={() => setNear(true)}
      onPointerLeave={() => setNear(false)}
      onFocus={() => setNear(true)}
      onBlur={left}
    >
      <TaskCheck large checked={done} onChange={(v) => onDone(item, v)} label={`${done ? w.markUndone : w.markDone}: ${task.name}`} />
      <a href={routeHash('tugas', task.eventId)} onClick={pick} aria-current={selected === task.eventId ? 'true' : undefined} className="tasks-row-main">
        <span className="min-w-0 flex-1">
          <span className={`block text-[16.5px] leading-5 tracking-[-0.2px] ${done ? 'text-muted-foreground line-through' : 'font-semibold'}`}>
            <MiddleText>{task.name}</MiddleText>
          </span>
          <span className="mt-0.5 block truncate text-[14px] leading-[17px] text-muted-foreground">{item.courseName}</span>
        </span>
        {!active && (
          <span className="flex shrink-0 flex-col items-end">
            {grade && <span className="tasks-row-time">{grade.kind === 'value' ? grade.text : grade.kind === 'masked' ? '•••' : w.status.graded}</span>}
            <span className="tasks-row-time" data-tone={grade ? 'quiet' : tone} title={due === null ? undefined : formatDue(due, locale, timeZone)}>
              <span data-due-at={ticking ? due : undefined} aria-label={ticking ? (countdownLabel((due - now) * 1000, locale) ?? undefined) : undefined}>
                {time}
              </span>
            </span>
          </span>
        )}
      </a>
      {active && (
        <span className="flex shrink-0 gap-1">
          {!finished && due !== null && <CalendarMenu item={item} now={now} align="end" trigger={button(w.addToCalendar, CalendarPlusIcon)} onOpenChange={setMenu} />}
          <MoreMenu item={item} now={now} reminders={reminders} trigger={button(w.more, MoreIcon)} onOpenChange={setMenu} onSnooze={(until) => onSnooze(item, until)} onEdit={() => onEdit(item)} />
        </span>
      )}
    </li>
  );
}
