// What the popup says about classes and the academic calendar (2.0.0), from storage only: the timetable
// NEOSIA's module kept, holidays, and when the KRS is open. Without that module there is no word about
// classes, and the sky shows the nearest deadline instead.

import { readCalendar } from '../calendar/remote';
import { activeCourseIds } from '../courses/active-score';
import { buildTaskItems, type TaskItem } from '../dashboard/tasks';
import { readCourseMap } from '../neosia/course-map';
import { linkedMeetings, type LinkedMeeting } from '../neosia/linked';
import { readModuleState } from '../neosia/module';
import { holidayRanges } from '../neosia/schedule';
import { readSnapshots } from '../neosia/store';
import { classMeetings, krsStatus, krsWindow } from '../neosia/view';
import { localParts } from '../reminders/zoned';
import type { UserData } from '../storage';
import type { CourseId, KeyValueStore, UnixSeconds } from '../types';
import type { LeadInput } from './today-lead';

export interface PopupContext extends Pick<LeadInput<LinkedMeeting>, 'meetings' | 'holidays' | 'events' | 'krs'> {
  /** Null in privacy mode: someone may be looking along. */
  attendance: { courseId: CourseId; cmid: number }[] | null;
  /** For where a piece of news leads. */
  tasks: readonly TaskItem[];
  followed: ReadonlySet<CourseId>;
}

export const NO_CONTEXT: PopupContext = { meetings: [], holidays: [], events: [], krs: null, attendance: null, tasks: [], followed: new Set() };

export async function loadPopupContext(store: KeyValueStore, user: UserData | null, privacyMode: boolean, now: UnixSeconds, timeZone: string): Promise<PopupContext> {
  if (user === null) return NO_CONTEXT;
  const [calendar, module] = await Promise.all([readCalendar(store), readModuleState(store)]);
  const events = calendar.kegiatan;
  const [snapshots, courseMap] = module.enabled ? await Promise.all([readSnapshots(store), readCourseMap(store)]) : [{}, {}];
  const opens = events.filter((k) => k.kategori === 'krs' && !k.perkiraan && k.audiens !== 'calon_mahasiswa');
  return {
    meetings: module.enabled ? linkedMeetings(classMeetings(snapshots), user.courses, courseMap) : [],
    holidays: holidayRanges(calendar),
    events,
    krs: module.enabled ? { window: krsWindow(snapshots, localParts(now, timeZone).dateKey, opens), status: krsStatus(snapshots) } : null,
    attendance: privacyMode ? null : (user.presensi?.recap?.rows.map(({ courseId, cmid }) => ({ courseId, cmid })) ?? null),
    tasks: buildTaskItems(user),
    followed: activeCourseIds(user.courses),
  };
}
