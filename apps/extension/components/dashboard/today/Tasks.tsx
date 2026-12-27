// "Tugasmu" on Hari ini: the next fourteen days as a strip, then the nearest tasks.

import { useRef } from 'react';
import { MiddleText } from '@/components/kit/MiddleText';
import { Section } from '@/components/kit/Section';
import { TaskCheck } from '@/components/kit/TaskCheck';
import { useFlip } from '@/lib/ui/flip';
import type { LoadDay } from '@sulo/core/dashboard/load-map';
import { limitGroups, type OverviewGroup } from '@sulo/core/dashboard/overview';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { countdownLabel } from '@sulo/core/format/countdown';
import { calendarDaysBetween, countdownOrLate, formatDue } from '@sulo/core/format/time';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import type { DashMessages } from '@sulo/core/i18n/dashboard';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import type { UnixSeconds } from '@sulo/core/types';
import { DOTS_MAX, dueLabel, FULL_DAY, fullestDay } from '@sulo/core/view/today-parts';
import type { useDoneUndo } from '@sulo/ui/dashboard/done-undo';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import { CalendarHoverButton, FADES_FOR_CALENDAR } from '../CalendarHoverButton';
import { useToday } from './words';

export type Row = TaskItem & { dueAt: number | null };

/** Rows on the overview; the rest is one link. */
export const ROWS_MAX = 7;

export interface TasksProps {
  d: DashMessages;
  now: UnixSeconds;
  timeZone: string;
  today: string;
  groups: readonly OverviewGroup<Row>[];
  /** Tasks still to do, undated ones included. */
  open: number;
  /** Not one task this semester. */
  never: boolean;
  /** One of them is already named above, so it is not in `groups`. */
  named: boolean;
  days: readonly LoadDay[];
  done: ReturnType<typeof useDoneUndo>;
  countdown: boolean;
  onOpen: (url: string) => void;
  /** While files are held over the page: which rows take them, and the one under the pointer. */
  drop: { takes: (row: Row) => boolean; over: string | null } | null;
}

export function Tasks({ d, now, timeZone, today, groups, open, never, named, days, done, countdown, onOpen, drop }: TasksProps) {
  const { m, w, weekday, locale } = useToday();
  const handIn = submitWords(locale);
  const list = useRef<HTMLUListElement>(null);
  useFlip(list);
  const shown = limitGroups(groups, ROWS_MAX);
  const rows = shown.groups.flatMap((g) => g.rows);
  const more = open - (named ? 1 : 0) - rows.filter((r) => r.status === 'pending').length;
  const full = fullestDay(days);
  const note = open === 0 ? w.tasks.none : full ? w.tasks.openFull(open, `${weekday(full.dateKey)} ${formatDateKey(full.dateKey, m.intl, { day: 'numeric' })}`) : w.tasks.open(open);

  return (
    <Section title={w.tasks.title} aside={drop ? <span className="drop-word">{handIn.dragToTask}</span> : note}>
      <Days days={days} today={today} d={d} />
      {rows.length === 0 && named ? null : rows.length === 0 ? (
        <div className="flex flex-col items-center px-4 pt-7 pb-3 text-center">
          <SuloMascot mood={done.justCleared ? 'celebrate' : 'happy'} size={96} followCursor effects />
          <p className="mt-3 text-[16.5px] leading-5 font-semibold">{never ? w.tasks.neverTitle : w.tasks.emptyTitle}</p>
          <p className="mt-1 text-[14.5px] leading-[18px] text-muted-foreground">{never ? w.tasks.neverText : w.tasks.emptyText}</p>
        </div>
      ) : (
        <ul ref={list} className="mt-3.5">
          {rows.map((row) => (
            <TaskRow key={row.task.eventId} row={row} d={d} now={now} timeZone={timeZone} done={done} countdown={countdown} onOpen={onOpen} drop={!drop ? undefined : !drop.takes(row) ? 'no' : drop.over === String(row.task.eventId) ? 'over' : 'yes'} />
          ))}
        </ul>
      )}
      {more > 0 && (
        <a href={routeHash('tugas')} className="mt-2 ml-10 inline-block rounded py-1 text-[15px] leading-[18px] text-muted-foreground outline-none hover:text-foreground focus-ring:ring-2 focus-ring:ring-focus">
          {w.tasks.more(more)}
        </a>
      )}
    </Section>
  );
}

/** Two weeks, a column a day. A day opens that day in the calendar. */
function Days({ days, today, d }: { days: readonly LoadDay[]; today: string; d: DashMessages }) {
  const { m, w, dayAndDate } = useToday();
  return (
    <ol className="today-days">
      {days.map((day) => {
        const n = day.tasks.length;
        const events = [...new Set(day.events.map((e) => d.kalender.kategori[e.kategori] ?? e.judul))].join(', ');
        const label = w.tasks.day(dayAndDate(day.dateKey), n, events);
        return (
          <li key={day.dateKey}>
            <a href={routeHash('kalender', day.dateKey)} aria-label={label} title={label} aria-current={day.dateKey === today ? 'date' : undefined} data-full={n >= FULL_DAY || undefined} className="today-day">
              <span className="today-day-name">{formatDateKey(day.dateKey, m.intl, { weekday: 'short' })}</span>
              <span className="today-day-date">{formatDateKey(day.dateKey, m.intl, { day: 'numeric' })}</span>
              <span className="today-day-load">{n > DOTS_MAX ? n : Array.from({ length: n }, (_, i) => <i key={i} />)}</span>
            </a>
          </li>
        );
      })}
    </ol>
  );
}

function TaskRow({ row, d, now, timeZone, done, countdown, onOpen, drop }: { row: Row; drop: 'yes' | 'no' | 'over' | undefined } & Pick<TasksProps, 'd' | 'now' | 'timeZone' | 'done' | 'countdown' | 'onOpen'>) {
  const { m, locale, w } = useToday();
  const { task, dueAt } = row;
  const isDone = row.status === 'done';
  const ticking = countdown && dueAt !== null && dueAt >= now;
  const time = dueAt === null ? w.tasks.undated : ticking ? countdownOrLate(dueAt, now, timeZone, m) : dueLabel(dueAt, now, timeZone, m);
  const withButton = dueAt !== null && !isDone;
  const tone = isDone || dueAt === null ? 'none' : dueAt < now ? 'late' : isToday(dueAt, now, timeZone) ? 'soon' : undefined;
  return (
    <li data-flip-key={task.eventId} data-drop={drop} data-task={task.eventId} className={`today-row group ${done.collapsing.has(task.eventId) ? 'db-collapse' : ''}`}>
      <TaskCheck checked={isDone} onChange={(v) => (v ? done.mark(task.eventId) : done.unmark(task.eventId))} label={`${isDone ? d.tugas.markUndone : d.tugas.markDone}: ${task.name}`} />
      <a href={routeHash('tugas', task.eventId)} className="today-row-main">
        <span className="min-w-0 flex-1">
          <span className={`block text-[16.5px] leading-5 tracking-[-0.2px] ${isDone ? 'text-muted-foreground line-through' : 'font-semibold'}`}>
            <MiddleText>{task.name}</MiddleText>
          </span>
          <span className="mt-0.5 block truncate text-[14.5px] leading-[18px] text-muted-foreground">{row.courseName}</span>
        </span>
        <span className={`today-row-time ${withButton ? FADES_FOR_CALENDAR : ''}`} data-tone={tone} title={dueAt === null ? undefined : formatDue(dueAt, locale, timeZone)}>
          {drop === 'over' ? <span className="drop-word">{submitWords(locale).dropHere}</span> : <span data-due-at={ticking ? dueAt : undefined} aria-label={ticking ? (countdownLabel((dueAt - now) * 1000, locale) ?? undefined) : undefined}>
            {time}
          </span>}
        </span>
      </a>
      {withButton && (
        <span className="absolute top-1/2 right-0 -translate-y-1/2">
          <CalendarHoverButton name={task.name} courseName={row.courseName} dueAt={dueAt} url={task.url} onOpen={onOpen} />
        </span>
      )}
    </li>
  );
}

const isToday = (dueAt: UnixSeconds, now: UnixSeconds, timeZone: string) => calendarDaysBetween(now, dueAt, timeZone) === 0;
