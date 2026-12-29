// The sky of "Hari ini": what matters now, large, and one glass card with the next thing to do.
// What to show is decided in core (view/today-lead.ts).

import type { CSSProperties, ReactNode } from 'react';
import { GlassIcon, type GlassName } from '@/components/kit/GlassIcon';
import { MiddleText } from '@/components/kit/MiddleText';
import { daysBetween } from '@sulo/core/calendar/dates';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import { routeHash } from '@sulo/core/dashboard/routes';
import { NEOSIA_HOME, NEOSIA_KRS } from '@sulo/core/links';
import { SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import { ATTENDANCE_PATH } from '@sulo/core/presensi/urls';
import type { Task, UnixSeconds } from '@sulo/core/types';
import type { DateSpan, TodayCard, TodayLead } from '@sulo/core/view/today-lead';
import { dueInSentence, dueWithClock } from '@sulo/core/view/today-parts';
import { useToday, type Today } from './words';

interface LeadText {
  pill: string | null;
  /** A green dot: it is going on right now. */
  live?: boolean;
  title: string;
  line: string | null;
  bar?: { progress: number; from: string; to: string };
}

const roomOf = (c: LinkedMeeting, w: Today['w']) => (c.room ? w.room(c.room) : null);

function spanBar(span: DateSpan, from: string, to: string): LeadText['bar'] {
  return { progress: span.progress, from, to };
}

function leadText(lead: TodayLead<LinkedMeeting>, t: Today, today: string, now: UnixSeconds, timeZone: string, nameOf: (task: Task) => string): LeadText {
  const { w, clock } = t;
  /** "Besok", "Rabu", or "23 November" further on. */
  const dayName = (day: string) => {
    const n = daysBetween(today, day);
    return n === 1 ? w.lead.tomorrow : n < 7 ? t.weekday(day) : t.date(day);
  };
  const nextIs = ({ day, meeting }: { day: string; meeting: LinkedMeeting }) => w.lead.nextIs(`${daysBetween(today, day) === 1 ? w.lead.tomorrow.toLowerCase() : dayName(day)} ${clock(meeting.start)}`, meeting.displayName);
  switch (lead.kind) {
    case 'class': {
      const c = lead.meeting;
      const left = w.duration(lead.minutesLeft);
      return {
        pill: lead.started ? w.lead.now : w.lead.startsIn(left),
        live: lead.started,
        title: c.displayName,
        line: lead.started ? roomOf(c, w) : w.comma(clock(c.start), roomOf(c, w)),
        // Before it starts there is nothing to fill yet.
        bar: lead.started ? { progress: lead.progress, from: clock(c.start), to: w.lead.left(left) } : undefined,
      };
    }
    case 'soon':
      return { pill: w.lead.startsIn(w.duration(lead.minutesLeft)), title: lead.meeting.displayName, line: w.comma(clock(lead.meeting.start), roomOf(lead.meeting, w)) };
    case 'later':
      return { pill: w.lead.next, title: w.lead.starts(clock(lead.meeting.start)), line: w.comma(lead.meeting.displayName, roomOf(lead.meeting, w)) };
    case 'krs':
      return {
        pill: w.lead.krs,
        live: true,
        title: lead.span.daysLeft === 1 ? w.lead.tomorrow : w.lead.daysLeft(lead.span.daysLeft),
        line: w.lead.krsCloses(t.dayAndDate(lead.span.end)),
        bar: spanBar(lead.span, w.lead.opened(t.date(lead.span.start)), w.lead.closes(t.date(lead.span.end))),
      };
    case 'break':
      return {
        pill: w.lead.break,
        live: true,
        title: w.lead.breakTitle,
        line: w.lead.breakUntil(t.dayAndDate(lead.span.end)),
        bar: spanBar(lead.span, w.lead.breakFrom(t.date(lead.span.start)), w.lead.daysLeft(lead.span.daysLeft)),
      };
    case 'holiday':
      return { pill: w.lead.holiday, title: lead.name, line: lead.next ? nextIs(lead.next) : w.lead.noClass };
    case 'due':
    case 'nearest':
      return { pill: w.lead.due, title: dueWithClock(lead.task.dueAt!, now, timeZone, t.m), line: w.comma(lead.task.name, nameOf(lead.task)) };
    case 'rest':
      return { pill: w.lead.over, title: w.lead.rest, line: lead.next ? nextIs(lead.next) : null };
    case 'next':
      return { pill: w.lead.next, title: `${dayName(lead.day)} ${clock(lead.meeting.start)}`, line: w.comma(lead.meeting.displayName, roomOf(lead.meeting, w)) };
    case 'free':
      return { pill: null, title: w.lead.free, line: null };
    case 'greeting':
      return { pill: { holiday: w.lead.holiday, break: w.lead.break, free: null }[lead.day], title: lead.title, line: lead.line };
  }
}

export interface LeadProps {
  lead: TodayLead<LinkedMeeting>;
  card: TodayCard | null;
  today: string;
  now: UnixSeconds;
  timeZone: string;
  nameOf: (task: Task) => string;
  /** The phone's scanner may be mentioned (it can be switched off from afar). */
  scanner: boolean;
  /** Opens the file picker for this task; null where Sulo cannot hand it in. */
  handInOf: (task: Task) => (() => void) | null;
  /** Set where a skeleton stood before it (useArrived). */
  arrived?: string;
}

export function Lead({ lead, card, today, now, timeZone, nameOf, scanner, handInOf, arrived }: LeadProps) {
  const t = useToday();
  const text = leadText(lead, t, today, now, timeZone, nameOf);
  return (
    <div className={`today-lead ${arrived ?? ''}`}>
      <div className="today-now">
        {text.pill && (
          <p className="today-pill shell-glass">
            {text.live && <span aria-hidden="true" className="today-live" />}
            {text.pill}
          </p>
        )}
        <p className="today-title" style={{ '--letters': Array.from(text.title).length } as CSSProperties}>
          <MiddleText>{text.title}</MiddleText>
        </p>
        {text.line && (
          <div className="today-line">
            <MiddleText>{text.line}</MiddleText>
          </div>
        )}
        {text.bar && (
          <div className="today-span">
            <div aria-hidden="true" className="today-bar">
              <div style={{ width: `${Math.round(text.bar.progress * 1000) / 10}%` }} />
            </div>
            <p className="mt-1.5 flex justify-between gap-4">
              <span>{text.bar.from}</span>
              <span>{text.bar.to}</span>
            </p>
          </div>
        )}
      </div>
      {card?.kind === 'class' && lead.kind === 'greeting' && lead.next && <ClassCard next={lead.next} today={today} />}
      {card && card.kind !== 'class' && <Card card={card} now={now} timeZone={timeZone} nameOf={nameOf} scanner={scanner} handInOf={handInOf} />}
    </div>
  );
}

/** "Jumat mulai 10.20": the class the greeting left no line for. */
function ClassCard({ next: { day, meeting }, today }: { next: { day: string; meeting: LinkedMeeting }; today: string }) {
  const t = useToday();
  const n = daysBetween(today, day);
  const name = n === 1 ? t.w.lead.tomorrow : n < 7 ? t.weekday(day) : t.date(day);
  return <GlassCard icon="time" title={popupWords(t.locale).starts(name, t.clock(meeting.start))} line={t.w.comma(meeting.displayName, roomOf(meeting, t.w))} />;
}

function Card({ card, now, timeZone, nameOf, scanner, handInOf }: { card: Exclude<TodayCard, { kind: 'class' }> } & Pick<LeadProps, 'now' | 'timeZone' | 'nameOf' | 'scanner' | 'handInOf'>) {
  const t = useToday();
  const c = t.w.card;
  switch (card.kind) {
    case 'attendance':
      return (
        <GlassCard icon="attendance" title={{ missing: c.attendanceMissing, unknown: c.attendanceCheck, recorded: c.attendanceDone }[card.state]} line={card.status ? c.attendanceStatus[card.status] : scanner ? c.attendanceHow : null}>
          <CardLink href={`${SIKOLA_ORIGIN}${ATTENDANCE_PATH}?id=${card.cmid}`}>{c.attendanceOpen}</CardLink>
        </GlassCard>
      );
    case 'krs':
      // Handed in: only waiting is left, so nothing asks to be pressed.
      if (card.step === 'wait') return <GlassCard icon="reminder" title={c.krsSent} line={c.krsWaiting} />;
      return (
        <GlassCard icon={card.step === 'survey' ? 'survey' : 'krs'} title={c.nextStep} line={c.krs[card.step]}>
          <CardLink main href={card.step === 'fill' || card.step === 'check' ? NEOSIA_KRS : NEOSIA_HOME}>
            {c.openNeosia}
          </CardLink>
        </GlassCard>
      );
    case 'survey':
      return (
        <GlassCard icon="survey" title={c.survey} line={c.surveyWhy}>
          <CardLink main href={NEOSIA_HOME}>
            {c.openNeosia}
          </CardLink>
        </GlassCard>
      );
    case 'material':
      return (
        <GlassCard icon="material" title={c.material} line={card.name}>
          <a href={routeHash('mata-kuliah', card.courseId)} className="today-card-button">
            {c.openMaterial}
          </a>
        </GlassCard>
      );
    case 'task': {
      const handIn = handInOf(card.task);
      return (
        <GlassCard icon="task" title={card.task.name} line={t.w.comma(nameOf(card.task), dueInSentence(card.task.dueAt!, now, timeZone, t.m))}>
          {handIn && (
            <button type="button" data-main="" className="today-card-button" onClick={handIn}>
              {c.handIn}
            </button>
          )}
          <a href={routeHash('tugas', card.task.eventId)} className="today-card-button">
            {c.openTask}
          </a>
        </GlassCard>
      );
    }
  }
}

function GlassCard({ icon, title, line, children }: { icon: GlassName; title: string; line: string | null; children?: ReactNode }) {
  return (
    <section className="today-card shell-glass" aria-label={title}>
      <div className="flex items-center gap-3">
        <GlassIcon name={icon} size={46} />
        <div className="min-w-0 flex-1">
          <div className="text-[17px] leading-[21px] font-semibold tracking-[-0.3px]">
            <MiddleText>{title}</MiddleText>
          </div>
          {line && (
            <div className="today-card-line">
              <MiddleText>{line}</MiddleText>
            </div>
          )}
        </div>
      </div>
      {children && <div className="today-card-buttons">{children}</div>}
    </section>
  );
}

/** A page of SIKOLA or NEOSIA, in a new tab. */
function CardLink({ href, main = false, children }: { href: string; main?: boolean; children: ReactNode }) {
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" data-main={main || undefined} className="today-card-button">
      {children}
    </a>
  );
}
