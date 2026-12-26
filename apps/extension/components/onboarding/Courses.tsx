// "Pantau yang mana?" (Figma 70:3957), and the same list later as "Mata kuliahmu".

import { useMemo, useState, type ReactNode } from 'react';
import { Tile } from '@/components/dashboard/courses/Tile';
import { CheckIcon, ChevronDownIcon, SearchIcon } from '@/components/kit/icons';
import { isCourseActive } from '@sulo/core/courses/active-score';
import { assignCourseColors } from '@sulo/core/courses/colors';
import { courseAlias, courseNameWithClass } from '@sulo/core/courses/display-name';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import type { CourseId, CourseRecord } from '@sulo/core/types';
import { courseChoice, type BarStands } from '@sulo/core/view/setup-page';
import { useI18n } from '@sulo/ui/i18n';
import '@/components/dashboard/courses/courses.css';
import { Panel } from './Frame';

interface ListProps {
  courses: CourseRecord[];
  onToggle: (id: CourseId, on: boolean) => void;
}

export function Courses({ bar, courses, onToggle, saving, onNext }: ListProps & { bar: BarStands; saving: boolean; onNext: () => void }) {
  const { locale } = useI18n();
  const { courses: w, next } = setupWords(locale);
  // As it was offered: ticking one must not change what the line says.
  const [offered] = useState(() => courses.some(isCourseActive));
  const chosen = courses.filter(isCourseActive).length;
  // Nothing to choose from is no reason to stop here.
  if (courses.length === 0) {
    return (
      <Panel bar={bar} title={w.empty.title} line={w.empty.line}>
        <div className="setup-buttons">
          <button type="button" className="kit-button" data-kind="main" disabled={saving} onClick={onNext}>
            {next}
          </button>
        </div>
      </Panel>
    );
  }
  return (
    <Panel bar={bar} wide title={w.title} line={offered ? w.line : w.choose}>
      <List courses={courses} onToggle={onToggle} />
      <Actions>
        <button type="button" className="kit-button tabular-nums" data-kind="main" disabled={chosen === 0 || saving} onClick={onNext}>
          {chosen === 0 ? w.none : w.go(chosen)}
        </button>
      </Actions>
    </Panel>
  );
}

export function ManageCourses({ courses, onToggle, busy, reloading, note, onSave, onReload }: ListProps & { busy: boolean; reloading: boolean; note: string | null; onSave: () => void; onReload: () => void }) {
  const { locale } = useI18n();
  const { manage: w, courses: c } = setupWords(locale);
  const none = !courses.some(isCourseActive);
  return (
    <Panel wide title={w.title} line={w.line}>
      <List courses={courses} onToggle={onToggle} />
      <Actions>
        <button type="button" className="kit-button" data-kind="main" disabled={none || busy || reloading} onClick={onSave}>
          {none ? c.none : w.save}
        </button>
        <button type="button" className="kit-button" disabled={busy || reloading} onClick={onReload}>
          {reloading ? w.reloading : w.reload}
        </button>
        <p role="status" className="min-w-0 flex-1 text-[14.5px] leading-5 text-muted-foreground">
          {note}
        </p>
      </Actions>
    </Panel>
  );
}

/** They stay in sight under a long list. */
const Actions = ({ children }: { children: ReactNode }) => <div className="setup-buttons setup-buttons-stay">{children}</div>;

function List({ courses, onToggle }: ListProps) {
  const { locale } = useI18n();
  const w = setupWords(locale).courses;
  const [query, setQuery] = useState('');
  // Unfolded where one of them is chosen, so the number on the button can be counted, and where there is nothing else.
  const [open, setOpen] = useState(() => {
    const { now, older } = courseChoice(courses, '');
    return now.length === 0 || older.some(isCourseActive);
  });
  const colors = useMemo(() => assignCourseColors(courses), [courses]);
  const { now, older, olderCount, searchable } = courseChoice(courses, query);
  const searching = query.trim() !== '';
  const rows = (list: CourseRecord[]) => (
    <div className="setup-courses">
      {list.map((course) => {
        const on = isCourseActive(course);
        const name = courseNameWithClass(course);
        return (
          <button key={course.id} type="button" role="checkbox" aria-checked={on} title={course.fullname} className="setup-course" data-rise="" onClick={() => onToggle(course.id, !on)}>
            <Tile name={courseAlias(course)} color={on ? (colors.get(course.id) ?? null) : null} />
            <span className="min-w-0 flex-1">{name}</span>
            <span className="setup-tick" aria-hidden="true">
              {on && <CheckIcon width={16} height={16} />}
            </span>
          </button>
        );
      })}
    </div>
  );
  return (
    <div className="mt-6">
      {searchable && (
        <label className="setup-search">
          <SearchIcon width={19} height={19} />
          <input type="search" className="kit-field" placeholder={w.search} aria-label={w.search} value={query} onChange={(e) => setQuery(e.target.value)} />
        </label>
      )}
      {rows(now)}
      {searching && now.length + older.length === 0 && <p className="py-4 text-[15px] leading-5 text-muted-foreground">{w.nothing}</p>}
      {searching && older.length > 0 && rows(older)}
      {!searching && olderCount > 0 && (
        <>
          <button type="button" className="setup-older" aria-expanded={open} onClick={() => setOpen(!open)}>
            <span className="flex-1 text-left text-[16.5px] leading-5 font-semibold tracking-[-0.3px]">{w.older}</span>
            <span className="text-[14px] leading-[18px] text-muted-foreground">{w.count(olderCount)}</span>
            <ChevronDownIcon width={18} height={18} />
          </button>
          {open && rows(older)}
        </>
      )}
    </div>
  );
}
