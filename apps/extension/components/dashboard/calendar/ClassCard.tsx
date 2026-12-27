// What a class of the timetable opens: who teaches it, its course, and a way into the student's own
// calendar. A class that no SIKOLA course has claimed asks which one it is.

import { useState, type ReactNode } from 'react';
import { CalendarPlusIcon, CloseIcon, CoursesIcon } from '@/components/kit/icons';
import { courseNameWithClass } from '@sulo/core/courses/display-name';
import { routeHash } from '@sulo/core/dashboard/routes';
import { setCourseLink } from '@sulo/core/neosia/course-map';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import { likelyCourses } from '@sulo/core/view/calendar-page';
import { Private } from '@sulo/ui/private';
import { Popover, PopoverContent, PopoverTrigger } from '@sulo/ui/ui/popover';
import { local } from '../data';
import { useCalendar } from './context';

export function ClassCard({ meeting, day, holiday, children }: { meeting: LinkedMeeting; day: string; holiday: string | null; /** The button that opens it. */ children: ReactNode }) {
  const { w, clock, weekdayName, courses, contentsOf, saveSchedule } = useCalendar();
  const [open, setOpen] = useState(false);
  const [unavailable, setUnavailable] = useState(false);
  const asks = meeting.course === null && !meeting.optedOut;
  const choices = asks ? likelyCourses(meeting.name, courses.map((course) => ({ id: course.id, name: courseNameWithClass(course) }))) : [];
  const link = (id: number | null) => {
    setOpen(false);
    void setCourseLink(local, meeting.key, id);
  };
  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>{children}</PopoverTrigger>
      <PopoverContent side="right" align="start" collisionPadding={16} className="cal-card" data-wide={asks || undefined} aria-label={meeting.displayName}>
        <div className="px-3">
          <h3 className="cal-card-title">{meeting.displayName}</h3>
          <p className="cal-card-line">{[weekdayName(day), w.time(clock(meeting.start), clock(meeting.end)), meeting.room].filter(Boolean).join(', ')}</p>
          {holiday && <p className="cal-card-line">{holiday}</p>}
          {meeting.lecturers.length > 0 && (
            <>
              <p className="cal-card-line mt-2.5">{w.lecturers}</p>
              {meeting.lecturers.map((name) => (
                <p key={name} className="text-[14px] leading-[19px] font-semibold">
                  <Private>{name}</Private>
                </p>
              ))}
            </>
          )}
          {asks && (
            <>
              <p className="cal-card-line mt-2.5">{w.unlinked}</p>
              <p className="mt-0.5 mb-1 text-[15px] leading-[19px] font-semibold">{w.which}</p>
            </>
          )}
        </div>
        <div className="cal-card-rows">
          {meeting.course && (
            <a href={routeHash('mata-kuliah', meeting.course.id)} className="cal-card-row">
              <CoursesIcon width={18} height={18} />
              <span>
                <b>{w.openCourse}</b>
                <span>{w.openCourseHint}</span>
              </span>
            </a>
          )}
          {choices.map((choice) => (
            <button key={choice.id} type="button" className="cal-card-row" onClick={() => link(choice.id)}>
              <CoursesIcon width={18} height={18} />
              <span>
                <b>{choice.name}</b>
                <span>{contentsOf(choice.id)}</span>
              </span>
            </button>
          ))}
          {asks && (
            <button type="button" className="cal-card-row" onClick={() => link(null)}>
              <CloseIcon width={18} height={18} />
              <span>
                <b>{w.notOnSikola}</b>
                <span>{w.notOnSikolaHint}</span>
              </span>
            </button>
          )}
          {!asks && (
            <button type="button" className="cal-card-row" onClick={() => (saveSchedule(meeting.key) ? setOpen(false) : setUnavailable(true))}>
              <CalendarPlusIcon width={18} height={18} />
              <span>
                <b>{w.add}</b>
                <span role="status">{unavailable ? w.addClassUnavailable : w.addClassHint}</span>
              </span>
            </button>
          )}
        </div>
      </PopoverContent>
    </Popover>
  );
}
