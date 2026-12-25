// The rows of a day, in the panel beside the month (on their line) and in the list: classes, deadlines,
// and what lasts whole days.

import { MiddleText } from '@/components/kit/MiddleText';
import { CalendarPlusIcon, CheckIcon, ChevronDownIcon } from '@/components/kit/icons';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import type { Kegiatan } from '@sulo/core/calendar/schema';
import { routeHash } from '@sulo/core/dashboard/routes';
import { courseWords } from '@sulo/core/i18n/ext2-courses';
import type { DatedRow, DayFacts, TimedRow } from '@sulo/core/view/calendar-page';
import { useI18n } from '@sulo/ui/i18n';
import { CalendarMenu } from '../tasks/TaskMenus';
import { ClassCard } from './ClassCard';
import { useCalendar, type CalendarContext } from './context';

/** "9 sampai 14 November", "30 November sampai 5 Desember", "Perkiraan Desember sampai Februari 2027". */
export function eventRange(e: Pick<Kegiatan, 'mulai' | 'selesai' | 'perkiraan'>, { w, m, dateLabel, today }: CalendarContext): string {
  const end = e.selesai ?? e.mulai;
  const sameMonth = e.mulai.slice(0, 7) === end.slice(0, 7);
  if (e.perkiraan) {
    const month = (day: string) => formatDateKey(day, m.intl, { month: 'long', ...(day.slice(0, 4) === today.slice(0, 4) ? {} : { year: 'numeric' }) });
    return w.about(sameMonth ? month(end) : w.range(month(e.mulai), month(end)));
  }
  if (e.mulai === end) return dateLabel(end);
  return w.range(sameMonth ? formatDateKey(e.mulai, m.intl, { day: 'numeric' }) : dateLabel(e.mulai), dateLabel(end));
}

function Status({ row }: { row: Extract<TimedRow, { kind: 'class' }> }) {
  const { w, masked } = useCalendar();
  const { locale } = useI18n();
  if (row.status !== null && !masked) {
    return (
      <span className="cal-status" data-status={row.status}>
        {row.status === 'present' && <CheckIcon width={14} height={14} />}
        {courseWords(locale).status[row.status]}
      </span>
    );
  }
  return row.now ? (
    <span className="cal-status" data-status="now">
      {w.now}
    </span>
  ) : null;
}

/** `inList`: the kind is said in words too, where rows of many days stand under each other. */
export function Timed({ row, day, inList = false }: { row: TimedRow; day: string; inList?: boolean }) {
  const shared = useCalendar();
  const { w, now, minuteClock, taskItem } = shared;
  const inside = (name: string, line: string) => (
    <>
      <span aria-hidden="true" className="cal-mark" data-kind={row.kind} data-status={row.kind === 'class' && row.past && row.status === 'present' && !shared.masked ? 'present' : undefined} />
      <span className="cal-time">{minuteClock(row.minute)}</span>
      <span className="min-w-0 flex-1">
        <span className="cal-name">
          <MiddleText>{name}</MiddleText>
        </span>
        {line !== '' && <span className="cal-line">{line}</span>}
      </span>
    </>
  );
  if (row.kind === 'task') {
    const item = taskItem(row.task.eventId);
    return (
      <li className="cal-row">
        <a href={routeHash('tugas', row.task.eventId)} className="cal-row-main">
          {inside(row.task.name, inList ? w.dueOf(row.task.own ? null : row.task.courseName) : w.due)}
        </a>
        {item && (
          <CalendarMenu
            item={item}
            now={now}
            align="end"
            trigger={
              <button type="button" className="kit-button" data-round="" data-size="small" aria-label={`${w.add}: ${row.task.name}`} title={w.add}>
                <CalendarPlusIcon width={18} height={18} />
              </button>
            }
          />
        )}
      </li>
    );
  }
  const { meeting } = row;
  const notes = [inList ? w.classIn(meeting.room) : meeting.room, meeting.course === null && !meeting.optedOut && w.unlinkedShort, row.holiday && w.onHoliday].filter(Boolean).join(', ');
  const main = inside(meeting.displayName, notes.charAt(0).toUpperCase() + notes.slice(1));
  return (
    <li className="cal-row" data-now={(row.now && !inList) || undefined} data-past={(row.past && !inList) || undefined}>
      {meeting.course ? (
        <a href={routeHash('mata-kuliah', meeting.course.id)} className="cal-row-main">
          {main}
        </a>
      ) : (
        <ClassCard meeting={meeting} day={day} holiday={row.holiday}>
          <button type="button" className="cal-row-main">
            {main}
          </button>
        </ClassCard>
      )}
      <Status row={row} />
    </li>
  );
}

export function Dated({ row }: { row: DatedRow }) {
  const shared = useCalendar();
  const { w } = shared;
  if (row.kind === 'holiday') {
    return (
      <li className="cal-dated">
        <span aria-hidden="true" className="cal-mark" data-kind="libur" />
        <span className="min-w-0 flex-1">
          <span className="cal-name">{row.holiday.nama}</span>
          <span className="cal-line">{row.holiday.jenis === 'cuti_bersama' ? w.jointLeave : w.holiday}</span>
        </span>
      </li>
    );
  }
  const { event } = row;
  const check = event.status_verifikasi === 'perlu_cek';
  // What the source says besides: another date in another document, the rules per intake year.
  const more = [...event.nilai_lain.map((n) => `${n.sumber}: ${eventRange({ ...n, perkiraan: false }, shared)}`), ...(event.catatan && !check ? [event.catatan] : []), ...event.rincian];
  return (
    <li className="cal-dated">
      <span aria-hidden="true" className="cal-mark" data-kind={row.group} />
      <div className="min-w-0 flex-1">
        <span className="cal-name">{event.judul}</span>
        <span className="cal-line">{[eventRange(event, shared), check && w.check].filter(Boolean).join(', ')}</span>
        {more.length > 0 && (
          <details className="cal-more">
            <summary>
              {w.details}
              <ChevronDownIcon width={14} height={14} />
            </summary>
            <ul lang="id">
              {more.map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          </details>
        )}
      </div>
    </li>
  );
}

/** One day of the list: its date at the left, its rows beside it. */
export function ListDay({ facts }: { facts: DayFacts }) {
  const { m, today, weekdayName } = useCalendar();
  return (
    <section className="cal-list-day" aria-label={`${weekdayName(facts.day)}, ${formatDateKey(facts.day, m.intl, { day: 'numeric', month: 'long' })}`}>
      <h3 data-today={facts.day === today || undefined}>
        <b>{formatDateKey(facts.day, m.intl, { day: 'numeric' })}</b>
        <span>{weekdayName(facts.day)}</span>
      </h3>
      <ul className="min-w-0 flex-1">
        {facts.dated.map((row) => (
          <Dated key={row.id} row={row} />
        ))}
        {facts.timed.map((row) => (
          <Timed key={row.id} row={row} day={facts.day} inList />
        ))}
      </ul>
    </section>
  );
}
