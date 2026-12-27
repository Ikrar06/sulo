// What stands under a course's name: materials and tasks on the left, attendance on the right.

import { useEffect, useState, type ReactNode } from 'react';
import { CheckIcon, DownloadIcon, ExternalIcon } from '@/components/kit/icons';
import { Bone } from '@/components/kit/Bone';
import { FileIcon } from '@/components/kit/FileIcon';
import { MiddleText } from '@/components/kit/MiddleText';
import { TaskCheck } from '@/components/kit/TaskCheck';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { routeHash } from '@sulo/core/dashboard/routes';
import { calendarDaysBetween, formatClock, localDateKey } from '@sulo/core/format/time';
import type { Messages } from '@sulo/core/i18n';
import type { Ext2CourseWords } from '@sulo/core/i18n/ext2-courses';
import type { Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import type { Ext2TaskWords } from '@sulo/core/i18n/ext2-tasks';
import type { MaterialOutcome } from '@sulo/core/materials/file';
import { remarkText, sessionTimeText } from '@sulo/core/presensi/display';
import type { SessionRow } from '@sulo/core/presensi/types';
import type { UnixSeconds } from '@sulo/core/types';
import { formatGrade } from '@sulo/core/tasks/grade-view';
import { attendancePieces, type courseGrades, type CourseTasks, type Material } from '@sulo/core/view/course-page';
import { rowDue, statusWord } from '@sulo/core/view/task-words';
import { timeZone } from '../data';
import { Dots } from '../grades/Semesters';
import '../grades/grades.css';
import { NothingYet } from './CourseList';
import { useFillOnce } from './fill';

export function Part({ title, aside, children }: { title: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <section aria-label={title}>
      <div className="courses-head">
        <h3>{title}</h3>
        {aside && <span>{aside}</span>}
      </div>
      {children}
    </section>
  );
}

// ---------- Materials ----------

const FIRST = 4;

/** `items` null: Sulo has not read this course's contents yet. */
export function Materials({ items, w, onDownload }: { items: Material[] | null; w: Ext2CourseWords; onDownload: (item: Material) => Promise<MaterialOutcome['status']> }) {
  const [all, setAll] = useState(false);
  if (items === null || items.length === 0)
    return (
      <Part title={w.materials}>
        <NothingYet title={w.noMaterials.title} text={items === null ? w.materialsUnread : w.noMaterials.text} />
      </Part>
    );
  const shown = all ? items : items.slice(0, FIRST);
  return (
    <Part title={w.materials} aside={w.materialsCount(items.length)}>
      <ul>
        {shown.map((item) => (
          <MaterialRow key={item.cmId} item={item} w={w} onDownload={onDownload} />
        ))}
      </ul>
      {items.length > FIRST && (
        <button type="button" aria-expanded={all} className="course-more" onClick={() => setAll(!all)}>
          {all ? w.showLess : w.showMore(items.length - FIRST)}
        </button>
      )}
    </Part>
  );
}

/** How long it says that the browser took over. */
const TAKEN_MS = 4000;

function MaterialRow({ item, w, onDownload }: { item: Material; w: Ext2CourseWords; onDownload: (item: Material) => Promise<MaterialOutcome['status']> }) {
  const [state, setState] = useState<'idle' | 'finding' | 'taken' | 'failed'>('idle');
  useEffect(() => {
    if (state !== 'taken' && state !== 'failed') return;
    const timer = setTimeout(() => setState('idle'), TAKEN_MS);
    return () => clearTimeout(timer);
  }, [state]);
  const download = async () => {
    if (state === 'finding') return;
    setState('finding');
    const found = await onDownload(item);
    setState(found === 'ok' ? 'taken' : found === 'failed' ? 'failed' : 'idle');
  };
  const kind = item.fresh ? w.freshKind(w.kind[item.kind]) : w.kind[item.kind];
  const said = { idle: item.section ? `${kind}, ${item.section}` : kind, finding: w.finding, taken: w.downloading, failed: w.downloadFailed }[state];
  return (
    <li className="flex items-center gap-2.5">
      <a href={item.url} target="_blank" rel="noopener noreferrer" className="course-material">
        <FileIcon name={item.file} />
        <span className="min-w-0 flex-1">
          <MiddleText className="course-item-name">{item.name}</MiddleText>
          <span className="course-item-line truncate">
            {said}
            {state === 'idle' && <span className="sr-only">, {w.opensSikola}</span>}
          </span>
        </span>
        {!item.isFile && (
          <span className="course-out">
            <ExternalIcon width={18} height={18} />
          </span>
        )}
      </a>
      {item.isFile && (
        <button type="button" className="course-out course-save" data-state={state} aria-label={w.download(item.name)} title={w.download(item.name)} aria-disabled={state === 'finding' || undefined} onClick={() => void download()}>
          {state === 'finding' ? (
            <svg className="course-ring" viewBox="0 0 24 24" width={20} height={20} fill="none" aria-hidden="true">
              <circle cx="12" cy="12" r="9" stroke="currentColor" strokeWidth="2.5" opacity="0.2" />
              <path d="M12 3a9 9 0 0 1 9 9" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" />
            </svg>
          ) : state === 'taken' ? (
            <CheckIcon width={18} height={18} />
          ) : (
            <DownloadIcon width={18} height={18} />
          )}
        </button>
      )}
      <span role="status" className="sr-only">
        {state === 'idle' ? '' : said}
      </span>
    </li>
  );
}

// ---------- Tasks ----------

const OPEN_MAX = 4;
const DONE_MAX = 2;

export function Tasks({ tasks, now, m, w, t, onDone, checkLabel }: { tasks: CourseTasks; now: UnixSeconds; m: Messages; w: Ext2CourseWords; t: Ext2TaskWords; onDone: (item: TaskItem, done: boolean) => void; checkLabel: (name: string, done: boolean) => string }) {
  const { open, done } = tasks;
  const shown = [...open.slice(0, OPEN_MAX), ...done.slice(0, DONE_MAX)];
  if (shown.length === 0)
    return (
      <Part title={w.tasks}>
        <NothingYet {...w.noTasks} />
      </Part>
    );
  const rest = open.length + done.length - shown.length;
  return (
    <Part title={w.tasks} aside={w.tasksOpen(open.length)}>
      <ul>
        {shown.map((item) => {
          const finished = item.status !== 'pending';
          const [line, end, tone] = finished ? [statusWord(item, t), '', undefined] : dueWords(item.task.dueAt, now, m, w, t);
          return (
            <li key={item.task.eventId} className="course-task">
              {/* What SIKOLA itself calls finished cannot be unticked here. */}
              <TaskCheck large checked={finished} label={checkLabel(item.task.name, finished)} onChange={(on) => onDone(item, on)} />
              <a href={routeHash('tugas', item.task.eventId)} className="course-task-main">
                <span className="min-w-0 flex-1">
                  <MiddleText className={`course-item-name ${finished ? 'text-muted-foreground line-through' : ''}`}>{item.task.name}</MiddleText>
                  <span className="course-item-line">{line}</span>
                </span>
                {end && (
                  <span className="course-task-end" data-tone={tone}>
                    {end}
                  </span>
                )}
              </a>
            </li>
          );
        })}
      </ul>
      {rest > 0 && (
        <a href={routeHash('tugas')} className="course-more">
          {w.moreTasks(rest)}
        </a>
      )}
    </Part>
  );
}

/** "Hari ini" and "20.40", "Rabu, 18 November" and "16.00", "Terlambat" and "2 hari". */
function dueWords(due: UnixSeconds | null, now: UnixSeconds, m: Messages, w: Ext2CourseWords, t: Ext2TaskWords): [string, string, 'late' | 'soon' | undefined] {
  if (due === null) return [w.noDue, '', undefined];
  if (due < now) return [w.late, rowDue(due, now, timeZone, m, t), 'late'];
  const days = calendarDaysBetween(now, due, timeZone);
  const day = days === 0 ? w.today : days === 1 ? t.tomorrow : new Intl.DateTimeFormat(m.intl, { timeZone, weekday: 'long', day: 'numeric', month: 'long' }).format(due * 1000);
  return [day, formatClock(due, timeZone, m), days === 0 ? 'soon' : undefined];
}

// ---------- Grades ----------

export interface GradesProps {
  items: ReturnType<typeof courseGrades>;
  shown: boolean;
  /** Null in privacy mode: they stay covered. */
  onShow: ((shown: boolean) => void) | null;
  m: Messages;
  w: Ext2CourseWords;
  g: Pick<Ext2GradeWords, 'show' | 'hide' | 'hidden'>;
}

/** Nothing at all until there is a first one. Under the one cover of every grade in Sulo. */
export function Grades({ items, shown, onShow, m, w, g }: GradesProps) {
  const [all, setAll] = useState(false);
  if (items.length === 0) return null;
  return (
    <Part title={w.grades} aside={w.gradesCount(items.length)}>
      <ul>
        {(all ? items : items.slice(0, FIRST)).map((item) => (
          <li key={item.task.eventId}>
            <a href={routeHash('tugas', item.task.eventId)} className="course-task-main">
              <MiddleText className="course-item-name min-w-0 flex-1">{item.task.name}</MiddleText>
              <span className="course-task-end">{shown ? formatGrade(item.gradeRead, m.intl) : <Dots n={3} small label={g.hidden} />}</span>
            </a>
          </li>
        ))}
      </ul>
      <div className="flex flex-wrap gap-x-5">
        {onShow && (
          <button type="button" className="course-more" onClick={() => onShow(!shown)}>
            {shown ? g.hide : g.show}
          </button>
        )}
        {items.length > FIRST && (
          <button type="button" aria-expanded={all} className="course-more" onClick={() => setAll(!all)}>
            {all ? w.showLess : w.showMore(items.length - FIRST)}
          </button>
        )}
      </div>
    </Part>
  );
}

// ---------- Attendance ----------

export interface AttendancePartProps {
  /** Null before SIKOLA's list was read. */
  sessions: readonly SessionRow[] | null;
  /** Recorded meetings according to the recap, while there is no list. */
  taken: number | null;
  percent: string | null;
  /** SIKOLA's own page, where the student marks attendance. */
  url: string | null;
  /** Shown while a class of this course is today. */
  today: string | null;
  loading: boolean;
  masked: boolean;
  ago: string | null;
  note: string;
  now: UnixSeconds;
  m: Messages;
  locale: 'id' | 'en';
  w: Ext2CourseWords;
}

export function AttendancePart({ sessions, taken, percent, url, today, loading, masked, ago, note, now, locale, w }: AttendancePartProps) {
  const [all, setAll] = useState(false);
  const { pieces, legend, meetings } = attendancePieces(sessions ?? []);
  const fills = useFillOnce('bar', pieces.length > 0);
  const count = sessions ? pieces.length : (taken ?? 0);
  const waiting = loading && sessions === null;
  return (
    <Part title={w.attendance(masked ? null : percent)} aside={count > 0 ? w.attendanceCount(count) : undefined}>
      {waiting ? (
        <div className="mt-2 grid gap-3" role="status" aria-label={w.loading}>
          <Bone w="100%" h={24} radius={8} />
          <Bone w="70%" h={11} />
        </div>
      ) : count === 0 ? (
        <NothingYet {...w.noAttendance} />
      ) : (
        // The pieces give the percentage away as surely as the number.
        !masked &&
        pieces.length > 0 && (
          <>
            <div className={`course-pieces ${fills ? 'course-pieces-fill' : ''}`} aria-hidden="true">
              {pieces.map((status, i) => (
                <span key={i} data-status={status} />
              ))}
            </div>
            <ul className="course-legend">
              {legend.map(({ status, n }) => (
                <li key={status}>
                  <span aria-hidden="true" data-status={status} />
                  {w.counted[status](n)}
                </li>
              ))}
            </ul>
          </>
        )
      )}
      {today !== null && url && (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-x-3 gap-y-2">
          <span className="min-w-0">
            <span className="course-item-name block">{w.todayMeeting}</span>
            {today && <span className="course-item-line">{today}</span>}
          </span>
          <a href={url} target="_blank" rel="noopener noreferrer" className="kit-button" data-size="small">
            <ExternalIcon width={18} height={18} />
            {w.openAttendance}
          </a>
        </div>
      )}
      {meetings.length > 0 && (
        <button type="button" aria-expanded={all} className="course-more" onClick={() => setAll(!all)}>
          {all ? w.hideMeetings : w.allMeetings}
        </button>
      )}
      {all && (
        <ul className="course-meetings">
          {meetings.map((s) => {
            const isToday = s.at !== null && localDateKey(s.at, timeZone) === localDateKey(now, timeZone);
            const remark = masked ? '' : remarkText(s.remarks, locale);
            return (
              <li key={s.number}>
                <span className="min-w-0 flex-1">
                  <span className="course-item-name block">{isToday ? w.today : s.dateText}</span>
                  <span className="course-item-line">{w.meetingLine(s.number, sessionTimeText(s.timeText, locale))}</span>
                  {s.description && <span className="course-item-line">{s.description}</span>}
                  {remark && <span className="course-item-line">{remark}</span>}
                </span>
                <span className="course-status" data-status={s.status}>
                  {s.notYet ? w.status.notYet : s.status === 'unknown' ? s.statusText : w.status[s.status]}
                </span>
              </li>
            );
          })}
        </ul>
      )}
      <p role="status" className="mt-1 text-[13.5px] leading-[18px] text-muted-foreground empty:hidden">
        {note || (all && ago ? w.readAgo(ago) : null)}
      </p>
    </Part>
  );
}
