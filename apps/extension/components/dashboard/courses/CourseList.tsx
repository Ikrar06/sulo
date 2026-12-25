// The list of Kuliah: the followed courses with their attendance rings, then the others behind one row.

import type { ReactNode } from 'react';
import { ChevronDownIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { Switch } from '@/components/kit/Switch';
import { courseAlias } from '@sulo/core/courses/display-name';
import { sikolaName } from '@sulo/core/courses/row';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { Ext2CourseWords } from '@sulo/core/i18n/ext2-courses';
import type { CourseId, CourseRecord } from '@sulo/core/types';
import { useFillOnce } from './fill';
import { Tile } from './Tile';

export interface CourseRowData {
  course: CourseRecord;
  color: number | null;
  /** The next class, or the course's code. */
  line: string;
  fresh: boolean;
  /** Null: no ring at all, which is not the same as 0. */
  percent: number | null;
}

export function CourseList({ rows, selected, w }: { rows: readonly CourseRowData[]; selected: CourseId | null; w: Ext2CourseWords }) {
  const rings = rows.some((r) => r.percent !== null);
  const fills = useFillOnce('rings', rings);
  return (
    <section aria-label={w.semester}>
      <div className="courses-head">
        <h2>{w.semester}</h2>
        {rings && <span>{w.percentNote}</span>}
      </div>
      <ul>
        {rows.map(({ course, color, line, fresh, percent }) => {
          const name = courseAlias(course);
          return (
            <li key={course.id}>
              <a id={`course-${course.id}`} href={routeHash('mata-kuliah', course.id)} aria-current={course.id === selected || undefined} className="courses-row">
                <Tile name={name} color={color} />
                <span className="min-w-0 flex-1">
                  <span className="flex min-w-0 items-center gap-2">
                    <MiddleText className="courses-name">{name}</MiddleText>
                    {fresh && <span className="courses-fresh">{w.fresh}</span>}
                  </span>
                  {line && <span className="courses-line">{line}</span>}
                </span>
                {percent !== null && <Ring percent={percent} fills={fills} label={w.percentOf(String(Math.round(percent)))} />}
              </a>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

function Ring({ percent, fills, label }: { percent: number; fills: boolean; label: string }) {
  const share = Math.max(0, Math.min(100, percent));
  return (
    <span className="courses-ring" role="img" aria-label={label}>
      <svg viewBox="0 0 44 44" width={44} height={44} aria-hidden="true">
        <circle cx={22} cy={22} r={19.5} />
        {share > 0 && <circle cx={22} cy={22} r={19.5} pathLength={100} strokeDasharray={`${share} 100`} className={fills ? 'courses-ring-fills' : undefined} data-share="" />}
      </svg>
      <span aria-hidden="true">{Math.round(percent)}</span>
    </span>
  );
}

export interface OtherCoursesProps {
  courses: readonly CourseRecord[];
  unfollowed: number;
  isFollowed: (course: CourseRecord) => boolean;
  selected: CourseId | null;
  open: boolean;
  onOpen: (open: boolean) => void;
  onFollow: (id: CourseId, follow: boolean) => void;
  w: Ext2CourseWords;
}

export function OtherCourses({ courses, unfollowed, isFollowed, selected, open, onOpen, onFollow, w }: OtherCoursesProps) {
  if (courses.length === 0) return null;
  return (
    <section className="mt-1">
      <button type="button" aria-expanded={open} className="courses-others" onClick={() => onOpen(!open)}>
        {w.others(unfollowed)}
        <ChevronDownIcon width={18} height={18} />
      </button>
      {open && (
        <>
          <p className="text-[14px] leading-[18px] text-muted-foreground">{w.othersHint}</p>
          <ul className="mt-2">
            {courses.map((c) => {
              const name = courseAlias(c);
              return (
                <li key={c.id} className="flex items-center gap-3">
                  <a href={routeHash('mata-kuliah', c.id)} aria-current={c.id === selected || undefined} className="courses-row min-w-0 flex-1">
                    <Tile name={name} color={null} />
                    <span className="min-w-0 flex-1">
                      <MiddleText className="courses-name">{name}</MiddleText>
                      <span className="courses-line">{c.parsed.code ?? sikolaName(c)}</span>
                    </span>
                  </a>
                  <Switch on={isFollowed(c)} onChange={(on) => onFollow(c.id, on)} label={`${w.follow}: ${name}`} />
                </li>
              );
            })}
          </ul>
        </>
      )}
    </section>
  );
}

/** A quiet sentence where a part has nothing to show. */
export function NothingYet({ title, text }: { title: string; text: ReactNode }) {
  return (
    <div className="course-nothing">
      <p>{title}</p>
      <p>{text}</p>
    </div>
  );
}
