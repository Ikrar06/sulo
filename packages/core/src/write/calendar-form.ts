// The form Moodle's own "New event" dialog posts (calendar/classes/local/event/
// forms/create.php in MOODLE_404_STABLE), for one user event: a name and a
// start time, nothing else (no course, group, description, duration or repeat).
// The start time goes as the date selector's parts, which Moodle reads in the
// student's own SIKOLA time zone; SIKOLA's default is the campus zone, so the
// parts are written there, and the caller checks the time SIKOLA answers with.
// Pure.

import { SESSKEY_FORM_MARKER } from '../moodle/write-calls';
import type { UnixSeconds, UserId } from '../types';

/** The time zone SIKOLA reads the parts in (its default for students; Unhas is in Makassar). */
export const SIKOLA_TIME_ZONE = 'Asia/Makassar';
/** Moodle's event name field (calendar_event name, PARAM_TEXT, at most 255). */
const NAME_MAX = 255;

export interface TimeParts {
  day: number;
  month: number;
  year: number;
  hour: number;
  minute: number;
}

/** The wall-clock parts of a moment in a zone, as the date selector takes them. */
export function timeParts(at: UnixSeconds, timeZone: string = SIKOLA_TIME_ZONE): TimeParts {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    year: 'numeric',
    month: 'numeric',
    day: 'numeric',
    hour: 'numeric',
    minute: 'numeric',
    hourCycle: 'h23',
  }).formatToParts(new Date(at * 1000));
  const part = (type: Intl.DateTimeFormatPartTypes): number => Number(parts.find((p) => p.type === type)?.value ?? NaN);
  return { day: part('day'), month: part('month'), year: part('year'), hour: part('hour'), minute: part('minute') };
}

/** The urlencoded form for one new user event, with the sesskey marker the gateway fills. */
export function userEventForm(userId: UserId, name: string, at: UnixSeconds): string {
  const t = timeParts(at);
  const form = new URLSearchParams();
  form.set('id', '0');
  form.set('userid', String(userId));
  form.set('modulename', '');
  form.set('instance', '0');
  form.set('visible', '1');
  form.set('sesskey', SESSKEY_FORM_MARKER);
  form.set('_qf__core_calendar_local_event_forms_create', '1');
  form.set('name', name.slice(0, NAME_MAX));
  form.set('timestart[day]', String(t.day));
  form.set('timestart[month]', String(t.month));
  form.set('timestart[year]', String(t.year));
  form.set('timestart[hour]', String(t.hour));
  form.set('timestart[minute]', String(t.minute));
  form.set('eventtype', 'user');
  form.set('duration', '0');
  return form.toString();
}
