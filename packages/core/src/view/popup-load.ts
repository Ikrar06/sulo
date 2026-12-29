// What the popup says about classes and the academic calendar (2.0.0), from storage only: the timetable
// NEOSIA's module kept, holidays, and when the KRS is open. Without that module there is no word about
// classes, and the sky shows the nearest deadline instead.

import { readCalendar } from '../calendar/remote';
import { activeCourseIds } from '../courses/active-score';
import { buildTaskItems, type TaskItem } from '../dashboard/tasks';
import { readCourseMap } from '../neosia/course-map';
import type { LinkedMeeting } from '../neosia/linked';
import { readModuleState } from '../neosia/module';
import { holidayRanges } from '../neosia/schedule';
import { readSnapshots } from '../neosia/store';
import { krsStatus, krsWindow } from '../neosia/view';
import { localParts } from '../reminders/zoned';
import { readRemoteConfig } from '../remote/remote-config';
import { greetingOn, parseThemes, type Greeting } from '../remote/theme';
import type { UserData } from '../storage';
import type { CourseId, KeyValueStore, UnixSeconds } from '../types';
import { weeklyClasses } from './class-names';
import type { LeadInput } from './today-lead';

export interface PopupContext extends Pick<LeadInput<LinkedMeeting>, 'meetings' | 'holidays' | 'events' | 'krs'> {
  /** Null in privacy mode: someone may be looking along. */
  attendance: { courseId: CourseId; cmid: number }[] | null;
  /** For where a piece of news leads. */
  tasks: readonly TaskItem[];
  followed: ReadonlySet<CourseId>;
  /** For a day without classes (remote/theme.ts). */
  greeting: Greeting | null;
}

export const NO_CONTEXT: PopupContext = { meetings: [], holidays: [], events: [], krs: null, attendance: null, tasks: [], followed: new Set(), greeting: null };

export async function loadPopupContext(store: KeyValueStore, user: UserData | null, privacyMode: boolean, now: UnixSeconds, timeZone: string): Promise<PopupContext> {
  if (user === null) return NO_CONTEXT;
  const [calendar, module, config] = await Promise.all([readCalendar(store), readModuleState(store), readRemoteConfig(store)]);
  const events = calendar.kegiatan;
  const [snapshots, courseMap] = module.enabled ? await Promise.all([readSnapshots(store), readCourseMap(store)]) : [{}, {}];
  const opens = events.filter((k) => k.kategori === 'krs' && !k.perkiraan && k.audiens !== 'calon_mahasiswa');
  return {
    meetings: module.enabled ? weeklyClasses(snapshots, user.courses, courseMap) : [],
    holidays: holidayRanges(calendar),
    events,
    krs: module.enabled ? { window: krsWindow(snapshots, localParts(now, timeZone).dateKey, opens), status: krsStatus(snapshots) } : null,
    attendance: privacyMode ? null : (user.presensi?.recap?.rows.map(({ courseId, cmid }) => ({ courseId, cmid })) ?? null),
    tasks: buildTaskItems(user),
    followed: activeCourseIds(user.courses),
    greeting: greetingOn(parseThemes(config.themes), localParts(now, timeZone).dateKey),
  };
}
