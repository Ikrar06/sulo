// "Tanggal penting" on Hari ini: the next three dates of the academic calendar.

import { MiddleText } from '@/components/kit/MiddleText';
import { Section } from '@/components/kit/Section';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import type { ImportantDate } from '@sulo/core/view/today-parts';
import { useToday } from './words';

export function Dates({ dates, year }: { dates: readonly ImportantDate[]; year: string }) {
  const { m, w, weekday } = useToday();
  if (dates.length === 0) return null;
  return (
    <Section title={w.dates.title} aside={w.dates.source(year)}>
      <ul className="mt-3">
        {dates.map((d) => (
          <li key={d.id} className="today-date">
            <span aria-hidden="true" className="today-date-day">
              <span>{formatDateKey(d.date, m.intl, { month: 'short' })}</span>
              <b>{formatDateKey(d.date, m.intl, { day: 'numeric' })}</b>
            </span>
            <div className="today-row-main">
              <div className="min-w-0 flex-1">
                <div className="text-[16.5px] leading-5 font-semibold tracking-[-0.2px]">
                  <MiddleText>{d.title}</MiddleText>
                </div>
                <p className="mt-0.5 text-[14.5px] leading-[18px] text-muted-foreground">{d.edge === 'opens' ? w.dates.opens(weekday(d.date)) : d.edge === 'closes' ? w.dates.closes(weekday(d.date)) : weekday(d.date)}</p>
              </div>
              <span className="today-row-time">{d.daysLeft === 0 ? w.dates.today : d.daysLeft === 1 ? w.dates.tomorrow : w.days(d.daysLeft)}</span>
            </div>
          </li>
        ))}
      </ul>
    </Section>
  );
}
