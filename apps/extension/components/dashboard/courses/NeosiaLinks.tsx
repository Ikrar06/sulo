// NEOSIA courses that were not linked to a SIKOLA course by their code, each with a choice. A choice made
// here wins over the code (neosia:courseMap); it stays listed so that it can be changed.

import { useMemo } from 'react';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { courseNameWithClass } from '@sulo/core/courses/display-name';
import type { Ext2CourseWords } from '@sulo/core/i18n/ext2-courses';
import { setCourseLink } from '@sulo/core/neosia/course-map';
import { distinctCourses, type LinkedMeeting } from '@sulo/core/neosia/linked';
import type { CourseRecord } from '@sulo/core/types';
import { local } from '../data';

const NONE = 'none';

export function NeosiaLinks({ meetings, courses, w }: { meetings: readonly LinkedMeeting[]; courses: readonly CourseRecord[]; w: Ext2CourseWords }) {
  const rows = useMemo(() => distinctCourses(meetings).filter((m) => m.how !== 'code'), [meetings]);
  const sorted = useMemo(() => [...courses].sort((a, b) => courseNameWithClass(a).localeCompare(courseNameWithClass(b), 'id')), [courses]);
  if (rows.length === 0) return null;
  return (
    <section aria-label={w.neosia} className="mt-7">
      <div className="courses-head">
        <h2>{w.neosia}</h2>
      </div>
      <p className="text-[14px] leading-[18px] text-muted-foreground">{w.neosiaHint}</p>
      <ul className="mt-3 grid gap-3">
        {rows.map((r) => (
          <li key={r.key} className="grid gap-1.5">
            <p className="course-item-name">{r.displayName}</p>
            {r.code && <p className="course-item-line">{r.code}</p>}
            <Select value={r.course ? String(r.course.id) : NONE} onValueChange={(v) => void setCourseLink(local, r.key, v === NONE ? null : Number(v))}>
              <SelectTrigger aria-label={`${w.neosiaChoose}: ${r.displayName}`} className="kit-field">
                <SelectValue placeholder={w.neosiaChoose} />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={NONE}>{w.neosiaNone}</SelectItem>
                {sorted.map((c) => (
                  <SelectItem key={c.id} value={String(c.id)}>
                    {courseNameWithClass(c)}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </li>
        ))}
      </ul>
    </section>
  );
}
