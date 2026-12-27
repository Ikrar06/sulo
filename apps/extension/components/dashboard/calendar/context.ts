// What the calendar's parts share: its words, how they write a time or a date, and the few things a click does.

import { createContext, useContext } from 'react';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import type { Messages } from '@sulo/core/i18n';
import type { Ext2CalendarWords } from '@sulo/core/i18n/ext2-calendar';
import type { CourseRecord, UnixSeconds } from '@sulo/core/types';

export interface CalendarContext {
  w: Ext2CalendarWords;
  m: Messages;
  now: UnixSeconds;
  today: string;
  /** Attendance is not shown while names and grades are hidden. */
  masked: boolean;
  /** "13:00" as the language writes it. */
  clock: (hhmm: string) => string;
  /** The same of the minute of a day. */
  minuteClock: (minute: number) => string;
  weekdayName: (day: string) => string;
  /** "16 November", with the year when it is another one. */
  dateLabel: (day: string) => string;
  courses: readonly CourseRecord[];
  taskItem: (eventId: number) => TaskItem | undefined;
  /** "4 tugas, 12 file" */
  contentsOf: (courseId: number) => string;
  /** Saves the timetable as a file, or one course of it; false while the campus has not said when the semester ends. */
  saveSchedule: (key?: string) => boolean;
}

export const CalendarSharedContext = createContext<CalendarContext | null>(null);
export const useCalendar = (): CalendarContext => useContext(CalendarSharedContext)!;
