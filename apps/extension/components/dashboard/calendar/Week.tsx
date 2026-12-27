// The week: seven columns, the deadlines on top, the classes at their hours, and the minute it is now.

import { MiddleText } from '@/components/kit/MiddleText';
import { forwardRef, type ButtonHTMLAttributes } from 'react';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import { blockLayout } from '@sulo/core/neosia/week-grid';
import { HOUR_HEIGHT, type WeekView } from '@sulo/core/view/calendar-page';
import { ClassCard } from './ClassCard';
import { useCalendar } from './context';

/** Minutes around an hour in which the pill of now would cover its number. */
const NOW_COVERS = 20;

const Block = forwardRef<HTMLButtonElement, { meeting: LinkedMeeting; note: string | null } & ButtonHTMLAttributes<HTMLButtonElement>>(function Block({ meeting, note, ...rest }, ref) {
  const { w, clock } = useCalendar();
  const time = w.time(clock(meeting.start), clock(meeting.end));
  const place = [meeting.room, note].filter(Boolean).join(', ');
  const layout = blockLayout(meeting);
  return (
    <button ref={ref} type="button" title={[meeting.displayName, time, place].filter(Boolean).join(', ')} className="cal-block" data-color={meeting.color ?? 'none'} data-layout={layout} {...rest}>
      <b>{meeting.displayName}</b>
      {layout !== 'short' && <span>{time}</span>}
      {layout === 'tall' && place !== '' && <span>{place}</span>}
    </button>
  );
});

export function Week({ view, minute }: { view: WeekView; /** Of today. */ minute: number }) {
  const { w, m, today, minuteClock, weekdayName } = useCalendar();
  const { start, end, columns } = view;
  const hours = Array.from({ length: (end - start) / 60 + 1 }, (_, i) => start + i * 60);
  const template = { gridTemplateColumns: `62px ${columns.map((c) => (c.narrow ? 'minmax(0, 1fr)' : 'minmax(0, 1.5fr)')).join(' ')}` };
  const todayAt = columns.findIndex((c) => c.day === today);
  const nowTop = ((minute - start) / 60) * HOUR_HEIGHT;
  const showsNow = todayAt >= 0 && minute >= start && minute <= end;
  const dues = columns.some((c) => c.timed.some((r) => r.kind === 'task'));
  const free = (c: WeekView['columns'][number]) => c.dated.find((r) => r.kind === 'holiday');
  return (
    <div className="cal-week">
      <div className="cal-week-head" style={template}>
        <span />
        {columns.map((c) => (
          <h3 key={c.day} data-today={c.day === today || undefined}>
            <span>{weekdayName(c.day)}</span>
            <abbr aria-hidden="true">{formatDateKey(c.day, m.intl, { weekday: 'short' })}</abbr> <b>{formatDateKey(c.day, m.intl, { day: 'numeric' })}</b>
          </h3>
        ))}
      </div>
      {(dues || columns.some(free)) && (
        <div className="cal-week-due" style={template}>
          <span className="cal-week-label">{dues ? w.due : ''}</span>
          {columns.map((c) => {
            const holiday = free(c);
            return (
              <div key={c.day} className="grid min-w-0 content-start gap-[3px]" /* lint-ui-allow: 3 px between the pills, as in the month */>
                {holiday?.kind === 'holiday' && (
                  <span className="cal-pill" data-kind="libur" title={holiday.holiday.nama}>
                    {holiday.holiday.nama}
                  </span>
                )}
                {c.timed.map(
                  (r) =>
                    r.kind === 'task' && (
                      <a key={r.id} href={routeHash('tugas', r.task.eventId)} className="cal-pill" data-kind="tugas" title={`${r.task.name}, ${minuteClock(r.minute)}`}>
                        <MiddleText box>{r.task.name}</MiddleText>
                      </a>
                    ),
                )}
              </div>
            );
          })}
        </div>
      )}
      <div className="cal-week-body" style={{ ...template, height: ((end - start) / 60) * HOUR_HEIGHT + 12 }}>
        {hours.map((h) => (
          <div key={h} aria-hidden="true" className="cal-hour" style={{ top: ((h - start) / 60) * HOUR_HEIGHT }}>
            {/* The pill of now stands in its place. */}
            {!(showsNow && Math.abs(h - minute) < NOW_COVERS) && <span>{minuteClock(h)}</span>}
          </div>
        ))}
        {columns.map((c, i) => (
          <div key={c.day} className="cal-column" style={{ gridColumn: i + 2 }} role="group" aria-label={weekdayName(c.day)}>
            {c.blocks.map(({ row, top, height, lane, lanes }) => (
              <div key={row.id} className="cal-block-place" style={{ top, height, left: `${(lane / lanes) * 100}%`, width: `${100 / lanes}%` }}>
                <ClassCard meeting={row.meeting} day={c.day} holiday={row.holiday}>
                  <Block meeting={row.meeting} note={row.holiday ? w.onHoliday : row.meeting.course === null && !row.meeting.optedOut ? w.unlinkedShort : null} />
                </ClassCard>
              </div>
            ))}
          </div>
        ))}
        {showsNow && (
          <div role="img" aria-label={`${w.now}, ${minuteClock(minute)}`} className="cal-now" style={{ top: nowTop, gridColumn: `1 / ${todayAt + 2}` }}>
            <span>{minuteClock(minute)}</span>
          </div>
        )}
      </div>
    </div>
  );
}
