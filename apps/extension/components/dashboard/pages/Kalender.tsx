// "Kalender" (2.0.0): the week, the month and the list of one calendar: classes from NEOSIA, deadlines
// from SIKOLA and the campus's own dates. It answers to both old addresses, #kalender (with or without a
// day) and #jadwal, which opens on the week. One day is chosen; the month, the week and the line under
// the title follow it. Nothing here asks SIKOLA for anything: it lays out what the checks have stored.

import { useEffect, useMemo, useState, type ReactNode } from 'react';
import { useI18n } from '@sulo/ui/i18n';
import { Popover, PopoverContent, PopoverTrigger } from '@sulo/ui/ui/popover';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { CalendarPlusIcon, ChevronLeftIcon, ChevronRightIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { useArrived } from '@/components/kit/motion';
import { Segments } from '@/components/kit/Segments';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import { addDays } from '@sulo/core/calendar/dates';
import { routeHash } from '@sulo/core/dashboard/routes';
import { buildTaskItems } from '@sulo/core/dashboard/tasks';
import { localDateKey } from '@sulo/core/format/time';
import { calendarWords } from '@sulo/core/i18n/ext2-calendar';
import { neosiaWords } from '@sulo/core/i18n/neosia';
import { NEOSIA_KRS } from '@sulo/core/links';
import { weeklyClasses } from '@sulo/core/view/class-names';
import { mondayOf, scheduleIcs, semesterRange } from '@sulo/core/neosia/schedule';
import { fromOtherSemester, sourceDone } from '@sulo/core/neosia/sources';
import { krsSemester, neosiaStatus } from '@sulo/core/neosia/view';
import { attendanceCmids } from '@sulo/core/presensi/service';
import { localParts } from '@sulo/core/reminders/zoned';
import { CALENDAR_KINDS, calendarDays, kindsShown, listDays, monthWeeks, nextRows, turned, weekLine, weekView, withKind, type CalendarKind, type DueTask, type Facts } from '@sulo/core/view/calendar-page';
import { materialsOf } from '@sulo/core/view/course-page';
import { CalendarSharedContext, type CalendarContext } from '../calendar/context';
import { Install } from '../calendar/Install';
import { ListLoading, PanelLoading } from '../calendar/Loading';
import { Month } from '../calendar/Month';
import { Dated, ListDay, Timed } from '../calendar/Rows';
import { Week } from '../calendar/Week';
import { timeZone } from '../data';
import { HeaderNote, HeaderTools } from '../header-tools';
import { NeosiaChecklist } from '../NeosiaChecklist';
import type { PageProps } from '../types';
import '@/components/kit/kit.css';
import '../calendar/calendar.css';

type View = 'week' | 'month' | 'list';

/** Under this the seven columns are too narrow for a class: the week becomes a list. */
const WIDE = '(min-width: 1240px)';

function useWide(): boolean {
  const [wide, setWide] = useState(() => typeof window !== 'undefined' && matchMedia(WIDE).matches);
  useEffect(() => {
    const query = matchMedia(WIDE);
    const on = () => setWide(query.matches);
    query.addEventListener('change', on);
    return () => query.removeEventListener('change', on);
  }, []);
  return wide;
}

/** Made here and saved by the browser: nothing is sent. */
function saveFile(text: string) {
  const href = URL.createObjectURL(new Blob([text], { type: 'text/calendar;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = href;
  link.download = 'jadwal-kuliah-sulo.ics';
  link.click();
  setTimeout(() => URL.revokeObjectURL(href), 1000);
}

export function KalenderPage({ d, data, actions, route }: PageProps) {
  const { m, locale } = useI18n();
  const w = calendarWords(locale);
  const { now, today, calendar, prefs, user } = data;
  const neosiaOn = data.neosia.module.enabled;
  const wide = useWide();

  // ---------- Which view, which day ----------
  // #kalender/2026-11-27 (a day of Hari ini's strip) opens on that day, #jadwal on the week.
  const asked = route.detail !== null && /^\d{4}-\d{2}-\d{2}$/.test(route.detail) ? route.detail : null;
  const [picked, setPicked] = useState<View>(route.page === 'jadwal' ? 'week' : 'month');
  /** Null follows today, also past midnight. */
  const [chosen, setChosen] = useState<string | null>(asked);
  useEffect(() => {
    if (route.page === 'jadwal') setPicked('week');
    if (asked === null) return;
    setPicked('month');
    setChosen(asked);
  }, [route.page, asked]);
  const view: View = !neosiaOn && picked === 'week' ? 'month' : picked;
  const day = chosen ?? today;
  const month = day.slice(0, 7);
  const choose = (next: string) => setChosen(next === today ? null : next);

  // ---------- What there is to show ----------
  const items = useMemo(() => (user ? buildTaskItems(user, d.tugas.own).filter((i) => i.status === 'pending' && i.task.dueAt !== null) : []), [user, d.tugas.own]);
  const courses = useMemo(() => user?.courses ?? [], [user]);
  const meetings = useMemo(() => (neosiaOn ? weeklyClasses(data.neosia.snapshots, courses, data.neosia.courseMap) : []), [neosiaOn, data.neosia, courses]);
  const sessions = useMemo(() => {
    const cmids = new Map(user ? [...attendanceCmids(user.snapshots), ...(user.presensi?.recap?.rows ?? []).map((r) => [r.courseId, r.cmid] as const)] : []);
    return new Map([...cmids].map(([course, cmid]) => [course, user?.presensi?.details[String(cmid)]?.sessions ?? []]));
  }, [user]);
  const facts: Facts = useMemo(
    () => ({
      calendar,
      tasks: items.map((i): DueTask => ({ eventId: i.task.eventId, name: i.task.name, courseName: i.courseName, own: i.courseName === d.tugas.own, dueAt: i.task.dueAt! })),
      meetings,
      sessions,
      now,
      timeZone,
    }),
    [calendar, items, meetings, sessions, now, d.tugas.own],
  );
  const days = useMemo(() => calendarDays(facts), [facts]);
  const classesOn = prefs.calendarClasses;
  const kinds = useMemo(() => kindsShown(prefs.calendarFilter, neosiaOn && classesOn), [prefs.calendarFilter, neosiaOn, classesOn]);
  const toggle = (kind: CalendarKind) => (kind === 'kuliah' ? void actions.setPrefs({ calendarClasses: !classesOn }) : void actions.setPrefs({ calendarFilter: withKind(prefs.calendarFilter, kind, !kinds.has(kind)) }));

  const loading = user !== null && data.view.syncing && data.view.lastSyncAt === null;
  const arrived = useArrived(loading);

  // ---------- How it is written ----------
  const clock = (hhmm: string) => (locale === 'id' ? hhmm.replace(':', '.') : hhmm);
  const dateLabel = (key: string) => formatDateKey(key, m.intl, { day: 'numeric', month: 'long', ...(key.slice(0, 4) === today.slice(0, 4) ? {} : { year: 'numeric' }) });
  const shared: CalendarContext = {
    w,
    m,
    now,
    today,
    masked: prefs.privacyMode,
    clock,
    minuteClock: (minute) => clock(`${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`),
    weekdayName: (key) => formatDateKey(key, m.intl, { weekday: 'long' }),
    dateLabel,
    courses,
    taskItem: (eventId) => items.find((i) => i.task.eventId === eventId),
    contentsOf: (id) => w.tasksAndFiles(items.filter((i) => i.task.courseId === id).length, materialsOf(user?.snapshots[String(id)], now)?.length ?? 0),
    saveSchedule: (key) => {
      const stamp = new Date(now * 1000).toISOString().replace(/[-:]/g, '').replace(/\.\d{3}/, '');
      const text = scheduleIcs(key === undefined ? meetings : meetings.filter((x) => x.key === key), calendar, semesterRange(calendar, today), krsSemester(data.neosia.snapshots), stamp);
      if (text !== null) saveFile(text);
      return text !== null;
    },
  };

  const line = weekLine(calendar, day);
  const note = { week: () => (line.kind === 'week' ? w.week(line.nomor, line.total) : ''), before: () => (line.kind === 'before' ? w.starts(dateLabel(line.startsOn)) : ''), excluded: () => w.excluded, break: () => w.breakTime, after: () => w.outside, expired: () => w.expired, unavailable: () => w.unknownWeek }[line.kind]();

  const monday = mondayOf(day);
  const sunday = addDays(monday, 6);
  const heading =
    view !== 'week' ? formatDateKey(day, m.intl, { month: 'long', year: 'numeric' }) : w.range(monday.slice(0, 7) === sunday.slice(0, 7) ? formatDateKey(monday, m.intl, { day: 'numeric' }) : dateLabel(monday), dateLabel(sunday));
  const unit = view === 'week' ? 'week' : 'month';
  const status = neosiaStatus(data.neosia.snapshots);

  // ---------- The parts ----------
  const list = view === 'list' ? listDays(month, days, calendar, kinds) : [];
  const panelDay = days.on(day, kinds);
  const next = nextRows(facts, days, day, kinds);

  const weekBody = () => {
    const words = neosiaWords(locale);
    // The timetable comes with NEOSIA's home page; until that was read, the list of what to open.
    if (!sourceDone(data.neosia.snapshots, 'beranda')) {
      return (
        <div className="grid gap-4">
          {status.changedShape.includes('belanja_krs') && <p className="cal-quiet">{words.changedShape}</p>}
          <NeosiaChecklist snapshots={data.neosia.snapshots} now={now} onAll={() => void actions.send({ type: 'neosia/refresh', page: 'all' })} highlight="beranda" />
        </div>
      );
    }
    const openKrs = (
      <a href={NEOSIA_KRS} target="_blank" rel="noopener noreferrer" className="kit-button" data-kind="card" data-size="small">
        {w.openKrs}
      </a>
    );
    const range = semesterRange(calendar, today);
    const other = fromOtherSemester(krsSemester(data.neosia.snapshots), range ? { tahunAjaran: calendar.tahun_ajaran, semester: range.semester } : null) === true;
    const about = meetings.length === 0 ? words.krs.status.empty : other ? words.refresh.otherSemester : null;
    const noClass = meetings.length > 0 && !days.taught(monday);
    const columns = weekView(day, days, meetings);
    return (
      <>
        {about && (
          <div className="kit-card mb-4">
            <p className="min-w-0 flex-1 text-[15px] leading-5">{about}</p>
            {openKrs}
          </div>
        )}
        {noClass && <p className="cal-quiet mb-3">{w.noClassWeek}.</p>}
        {wide ? (
          <Week view={columns} minute={localParts(now, timeZone).minuteOfDay} />
        ) : (
          columns.columns.filter((c) => c.timed.length > 0 || c.dated.length > 0).map((c) => <ListDay key={c.day} facts={{ day: c.day, timed: c.timed, dated: c.dated }} />)
        )}
      </>
    );
  };

  return (
    <CalendarSharedContext.Provider value={shared}>
      <HeaderTools>
        <div className="cal-views">
          <Segments label={w.view} options={[...(neosiaOn ? ([['week', w.views.week]] as const) : []), ['month', w.views.month], ['list', w.views.list]]} value={view} onChange={setPicked} />
        </div>
        <Popover>
          <PopoverTrigger asChild>
            <button type="button" aria-label={w.add} title={w.add} className="shell-button shell-glass cal-add focus-ring:ring-2 focus-ring:ring-focus">
              <CalendarPlusIcon width={18} height={18} />
              <span>{w.add}</span>
            </button>
          </PopoverTrigger>
          <PopoverContent align="end" collisionPadding={16} className="cal-card cal-card-install" aria-label={w.add}>
            <Install calendar={calendar} classes={meetings.length > 0} />
          </PopoverContent>
        </Popover>
      </HeaderTools>
      <HeaderNote>{note}</HeaderNote>

      <div className="cal" data-view={view} aria-busy={loading || undefined}>
        <div className="cal-main">
          <div className="cal-bar">
            <button type="button" className="kit-button" data-round="" data-size="medium" aria-label={w.previous[unit]} title={w.previous[unit]} onClick={() => choose(turned(day, -1, unit, today))}>
              <ChevronLeftIcon width={18} height={18} />
            </button>
            <button type="button" className="kit-button" data-round="" data-size="medium" aria-label={w.next[unit]} title={w.next[unit]} onClick={() => choose(turned(day, 1, unit, today))}>
              <ChevronRightIcon width={18} height={18} />
            </button>
            <button type="button" className="kit-button" data-size="medium" aria-label={w.todayAria} onClick={() => setChosen(null)}>
              {w.today}
            </button>
            <h2 aria-live="polite">{heading}</h2>
            {view === 'week' ? (
              status.lastSeenAt !== null && <p className="cal-quiet cal-bar-end">{w.source(dateLabel(localDateKey(status.lastSeenAt, timeZone)))}</p>
            ) : (
              <div role="group" aria-label={w.kindsLabel} className="cal-kinds cal-bar-end">
                {CALENDAR_KINDS.filter((k) => k !== 'kuliah' || neosiaOn).map((k) => (
                  <button key={k} type="button" aria-pressed={kinds.has(k)} data-kind={k} onClick={() => toggle(k)}>
                    <span aria-hidden="true" />
                    {w.kinds[k]}
                  </button>
                ))}
              </div>
            )}
          </div>

          {view === 'week' && weekBody()}
          {view === 'month' && <Month weeks={monthWeeks(month, days, kinds)} chosen={day} onChoose={choose} />}
          {view === 'list' &&
            (loading ? (
              <ListLoading />
            ) : list.length === 0 ? (
              <div className="cal-none">
                <GlassIcon name="calendar" size={104} />
                <h3>{w.listEmpty}</h3>
                <p className="cal-quiet">{w.listEmptyHint}</p>
              </div>
            ) : (
              <div className={arrived}>
                {list.map((f, i) => {
                  const title = f.day.slice(0, 7);
                  return (
                    <div key={f.day}>
                      {title !== (list[i - 1]?.day ?? day).slice(0, 7) && <h3 className="cal-list-month">{formatDateKey(f.day, m.intl, { month: 'long', year: 'numeric' })}</h3>}
                      <ListDay facts={f} />
                    </div>
                  );
                })}
              </div>
            ))}
        </div>

        {view === 'list' && (
          <aside className="cal-side">
            <Install calendar={calendar} classes={meetings.length > 0} />
          </aside>
        )}
        {view === 'month' && (
          <aside className={`cal-side ${arrived ?? ''}`} aria-label={`${shared.weekdayName(day)}, ${dateLabel(day)}`}>
            {loading ? (
              <PanelLoading />
            ) : (
              <>
                <h2 aria-live="polite">
                  {shared.weekdayName(day)}, {dateLabel(day)}
                </h2>
                {panelDay.timed.length === 0 && panelDay.dated.length === 0 ? (
                  <div className="cal-nothing">
                    <p>{w.nothing}</p>
                    <p className="cal-quiet">{meetings.length > 0 ? w.noClassNoDue : w.noDue}</p>
                  </div>
                ) : (
                  <>
                    <ul className="cal-day-line">
                      {panelDay.timed.map((row) => (
                        <Timed key={row.id} row={row} day={day} />
                      ))}
                    </ul>
                    <ul>
                      {panelDay.dated.map((row) => (
                        <Dated key={row.id} row={row} />
                      ))}
                    </ul>
                  </>
                )}
                {next.length > 0 && (
                  <>
                    <h2 className="mt-7">{w.upNext}</h2>
                    <ul className="mt-1">
                      {next.map((row) => (
                        <li key={row.kind === 'task' ? row.task.eventId : row.event.id}>
                          <NextLink row={row} onChoose={choose}>
                            <span aria-hidden="true" className="cal-date">
                              <b>{formatDateKey(row.day, m.intl, { day: 'numeric' })}</b>
                              <span>{formatDateKey(row.day, m.intl, row.day.slice(0, 7) === month ? { weekday: 'short' } : { month: 'short' })}</span>
                            </span>
                            <span className="min-w-0 flex-1">
                              <span className="cal-name">
                                <MiddleText>{row.kind === 'task' ? row.task.name : row.event.judul}</MiddleText>
                              </span>
                              <span className="cal-line">
                                {row.kind === 'task'
                                  ? w.dueAt(shared.minuteClock(localParts(row.task.dueAt, timeZone).minuteOfDay))
                                  : [row.event.selesai !== null && row.event.selesai !== row.event.mulai && w.until(dateLabel(row.event.selesai)), w.daysLeft(row.daysLeft)].filter(Boolean).join(', ').replace(/^./, (c) => c.toUpperCase())}
                              </span>
                            </span>
                          </NextLink>
                        </li>
                      ))}
                    </ul>
                  </>
                )}
              </>
            )}
          </aside>
        )}
      </div>
    </CalendarSharedContext.Provider>
  );
}

/** A deadline opens its task, a campus date its day. */
function NextLink({ row, onChoose, children }: { row: ReturnType<typeof nextRows>[number]; onChoose: (day: string) => void; children: ReactNode }) {
  return row.kind === 'task' ? (
    <a href={routeHash('tugas', row.task.eventId)} className="cal-next">
      {children}
    </a>
  ) : (
    <button type="button" className="cal-next" onClick={() => onChoose(row.day)}>
      {children}
    </button>
  );
}
