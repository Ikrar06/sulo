// The weekly classes as the pages show them (2.0.0). Pure.

import type { CourseMap } from '../neosia/course-map';
import { linkedMeetings, type LinkedMeeting } from '../neosia/linked';
import type { Snapshots } from '../neosia/store';
import { classMeetings } from '../neosia/view';
import type { CourseRecord } from '../types';

export const weeklyClasses = (snapshots: Snapshots, courses: readonly CourseRecord[], map: CourseMap): LinkedMeeting[] => linkedMeetings(classMeetings(snapshots), courses, map);
