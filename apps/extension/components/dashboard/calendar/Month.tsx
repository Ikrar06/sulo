// The month: a line per week, deadlines and holidays by name, classes as a number, exams as a bar over
// their days. A day is a button; the panel beside the month says the rest. Arrow keys walk through the days.

import { MiddleText } from '@/components/kit/MiddleText';
import { useRef, type KeyboardEvent } from 'react';
import { addDays } from '@sulo/core/calendar/dates';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import type { MonthCell, MonthWeek } from '@sulo/core/view/calendar-page';
import { useCalendar } from './context';

const STEPS: Record<string, number> = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 };
/** What fits in a day before the rest becomes a number; one less under an exam's bar. */
const MAX_NAMES = 2;

export function Month({ weeks, chosen, onChoose }: { weeks: readonly MonthWeek[]; chosen: string; onChoose: (day: string) => void }) {
  const { w, m, today, weekdayName, dateLabel } = useCalendar();
  const grid = useRef<HTMLDivElement>(null);
  const move = (e: KeyboardEvent) => {
    const step = STEPS[e.key];
    if (step === undefined) return;
    e.preventDefault();
    onChoose(addDays(chosen, step));
    requestAnimationFrame(() => grid.current?.querySelector<HTMLElement>('[aria-pressed="true"]')?.focus());
  };

  const day = (cell: MonthCell, i: number, week: MonthWeek) => {
    const bar = week.bars.find((b) => b.from <= i && i <= b.to);
    const names = [...(cell.holiday ? [{ key: cell.holiday.id, text: cell.holiday.nama, kind: 'libur' }] : []), ...cell.tasks.map((t) => ({ key: String(t.eventId), text: t.name, kind: 'tugas' }))];
    const room = MAX_NAMES - (bar ? 1 : 0);
    // One name too many would take the line that says how many there are.
    const shown = names.slice(0, room);
    const spoken = [cell.day === today && w.today, `${weekdayName(cell.day)}, ${dateLabel(cell.day)}`, cell.tasks.length > 0 && w.dues(cell.tasks.length), cell.classes > 0 && w.classes(cell.classes), bar?.event.judul, cell.holiday?.nama].filter(Boolean).join(', ');
    return (
      <button key={cell.day} type="button" className="cal-day" aria-label={spoken} aria-pressed={cell.day === chosen} aria-current={cell.day === today ? 'date' : undefined} tabIndex={cell.day === chosen ? 0 : -1} data-out={!cell.inMonth || undefined} data-free={cell.holiday !== null || undefined} onClick={() => onChoose(cell.day)}>
        <span className="cal-day-number">{formatDateKey(cell.day, m.intl, { day: 'numeric' })}</span>
        {bar && <span className="cal-day-under" />}
        {shown.map((n) => (
          <span key={n.key} className="cal-pill" data-kind={n.kind}>
            <MiddleText box>{n.text}</MiddleText>
          </span>
        ))}
        {names.length > room && <span className="cal-day-count">{w.moreTasks(names.length - room)}</span>}
        {cell.classes > 0 && <span className="cal-day-count">{w.classes(cell.classes)}</span>}
      </button>
    );
  };

  return (
    <div ref={grid} className="cal-month" onKeyDown={move}>
      <div className="cal-month-head" aria-hidden="true">
        {weeks[0]!.cells.map((c) => (
          <span key={c.day}>
            <span>{weekdayName(c.day)}</span>
            <abbr>{formatDateKey(c.day, m.intl, { weekday: 'short' })}</abbr>
          </span>
        ))}
      </div>
      {weeks.map((week) => (
        <div key={week.cells[0]!.day} className="cal-month-week">
          {week.cells.map((cell, i) => day(cell, i, week))}
          {week.bars.map((bar) => (
            <span key={bar.event.id} aria-hidden="true" className="cal-exam" style={{ left: `calc(${(bar.from / 7) * 100}% + 4px)`, width: `calc(${((bar.to - bar.from + 1) / 7) * 100}% - 8px)` }}>
              {bar.event.judul}
            </span>
          ))}
        </div>
      ))}
    </div>
  );
}
