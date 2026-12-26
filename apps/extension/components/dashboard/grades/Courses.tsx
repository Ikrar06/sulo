// The courses of one semester: name, credits, letter.

import type { CSSProperties } from 'react';
import { MiddleText } from '@/components/kit/MiddleText';
import type { Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import { sksText } from '@sulo/core/mkpk/progress';
import type { CourseGrade } from '@sulo/core/view/grades-page';
import { Private } from '@sulo/ui/private';
import { useI18n } from '@sulo/ui/i18n';
import { Dots } from './Semesters';

export function Courses({ title, term, aside, courses, covered, w }: { title: string; term?: string; aside: string; courses: readonly CourseGrade[]; covered: boolean; w: Ext2GradeWords }) {
  const { locale } = useI18n();
  const half = Math.ceil(courses.length / 2);
  return (
    <section aria-label={title} className="grades-courses">
      <div className="grades-head">
        <h2>
          {title}
          {term && <span>{term}</span>}
        </h2>
        <p>{aside}</p>
      </div>
      <ul style={{ '--rows': half } as CSSProperties}>
        {courses.map((c, i) => (
          <li key={`${c.key} ${i}`} title={c.code ?? undefined} data-out={c.notes.includes('notCounted') || undefined} data-foot={i === half - 1 || undefined}>
            <span className="min-w-0 flex-1">
              <MiddleText className="grades-name">{c.name}</MiddleText>
              {c.notes.length > 0 && <span className="grades-small">{c.notes.map((n) => w.notes[n]).join(', ')}</span>}
            </span>
            <span className="grades-sks">
              <Private>{w.sks(sksText(c.sks, locale))}</Private>
            </span>
            <Letter letter={c.letter} covered={covered} w={w} />
          </li>
        ))}
      </ul>
    </section>
  );
}

export function Letter({ letter, covered, w }: { letter: string | null; covered: boolean; w: Ext2GradeWords }) {
  return (
    <span className="grades-letter">
      {covered ? (
        <Dots n={2} label={w.hidden} />
      ) : (
        <>
          <span aria-hidden="true">{letter ?? '–'}</span>
          <span className="sr-only">{letter === null ? w.noGrade : w.gradeOf(w.spoken(letter))}</span>
        </>
      )}
    </span>
  );
}
