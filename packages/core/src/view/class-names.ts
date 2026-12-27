// The weekly classes as the pages show them (2.0.0). NEOSIA's short name is often just the official one cut
// off after some letters ("Kerja Lapang"), so for a class without a SIKOLA course the whole name is shown
// then. A short name of its own ("PBO") stays. Pure.

import { toDisplayCase } from '../courses/display-name';
import type { CourseMap } from '../neosia/course-map';
import { linkedMeetings, type LinkedMeeting } from '../neosia/linked';
import type { Snapshots } from '../neosia/store';
import { classMeetings } from '../neosia/view';
import type { CourseRecord } from '../types';

const plain = (name: string) => name.toLowerCase().replace(/[\s.]+/g, ' ').trim();

/** The short name is only the start of the official one. */
export const isCutOff = (short: string, name: string): boolean => plain(short) !== plain(name) && plain(name).startsWith(plain(short));

export function weeklyClasses(snapshots: Snapshots, courses: readonly CourseRecord[], map: CourseMap): LinkedMeeting[] {
  return linkedMeetings(classMeetings(snapshots), courses, map).map((m) =>
    m.course === null && m.shortName !== null && isCutOff(m.shortName, m.name) ? { ...m, displayName: toDisplayCase(m.name) } : m,
  );
}
