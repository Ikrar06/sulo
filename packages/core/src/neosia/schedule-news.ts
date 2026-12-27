// Classes NEOSIA moved: another day, other hours or another room, between two reads of the KRS. Pure.

import type { Change, CourseRecord } from '../types';
import type { CourseMap } from './course-map';
import { linkedMeetings, type LinkedMeeting } from './linked';
import type { IngestResult, NeosiaSnapshot } from './store';
import { classMeetings, krsSemester } from './view';

/** One class of a course, so a student who changed classes themselves hears nothing. */
const classKey = (m: LinkedMeeting) => `${m.key}|${m.className ?? ''}`;

function timesOf(snapshot: NeosiaSnapshot, courses: readonly CourseRecord[], map: CourseMap) {
  const out = new Map<string, { meeting: LinkedMeeting; times: string }>();
  // In their order of day and hour.
  for (const meeting of linkedMeetings(classMeetings({ belanja_krs: snapshot }), courses, map)) {
    const key = classKey(meeting);
    const time = `${meeting.weekday} ${meeting.start}-${meeting.end} ${meeting.room ?? ''}`;
    out.set(key, { meeting, times: [out.get(key)?.times, time].filter(Boolean).join(', ') });
  }
  return out;
}

export function scheduleChanges(result: IngestResult, courses: readonly CourseRecord[], map: CourseMap): Change[] {
  if (result.kind !== 'stored' || result.endpoint !== 'belanja_krs' || result.baseline || !result.changed || result.previous === null) return [];
  const [then, now] = [result.previous, result.next].map((s) => krsSemester({ belanja_krs: s }));
  const semester = now!.kode ?? (now!.tahunAjaran && now!.jenis ? `${now!.tahunAjaran} ${now!.jenis}` : null);
  if (semester === null || JSON.stringify(then) !== JSON.stringify(now)) return [];
  const before = timesOf(result.previous, courses, map);
  return [...timesOf(result.next, courses, map)].flatMap(([key, { meeting, times }]): Change[] => {
    const old = before.get(key);
    return old && old.times !== times ? [{ kind: 'schedule_changed', courseId: meeting.course?.id ?? null, key: `${semester}:${key}:${times}`, name: meeting.displayName }] : [];
  });
}
