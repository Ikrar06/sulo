// The IPK after each semester as a line, with the semester's own card under its point. The whole column
// answers a click, and the arrow keys walk through them. While covered there is no line at all: its
// shape alone would tell.

import { useLayoutEffect, useRef, type CSSProperties, type KeyboardEvent, type ReactNode } from 'react';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { useArrived } from '@/components/kit/motion';
import type { Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import { sksText } from '@sulo/core/mkpk/progress';
import { axisOf, type GradedSemester } from '@sulo/core/view/grades-page';
import { Private, usePrivacy } from '@sulo/ui/private';
import { useI18n } from '@sulo/ui/i18n';

/** Up to five semesters have room for everything; of more than ten the last ten are in sight. */
const FULL = 5;
const IN_SIGHT = 10;

export function Semesters({ semesters, picked, covered, w, cover, onPick }: { semesters: readonly GradedSemester[]; picked: string | null; covered: boolean; w: Ext2GradeWords; /** Stands where the line would be. */ cover: ReactNode; onPick: (id: string) => void }) {
  const { locale } = useI18n();
  const masked = usePrivacy();
  const scroller = useRef<HTMLDivElement>(null);
  const arrived = useArrived(covered);
  const small = semesters.length > FULL;
  const axis = axisOf(semesters.flatMap((s) => (s.ipk === null ? [] : [s.ipk])));
  const down = (value: number) => 1 - (value - axis.low) / (axis.high - axis.low);
  // One or two semesters keep the width of a fourth, and the line has room to grow.
  const slots = Math.max(semesters.length, 4);

  // The newest is at the right end.
  useLayoutEffect(() => {
    if (scroller.current) scroller.current.scrollLeft = scroller.current.scrollWidth;
  }, [semesters.length]);

  const walk = (e: KeyboardEvent) => {
    const step = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0;
    const next = semesters[semesters.findIndex((s) => s.id === picked) + step];
    if (step === 0 || !next) return;
    e.preventDefault();
    onPick(next.id);
    e.currentTarget.querySelectorAll('button')[semesters.indexOf(next)]?.focus();
  };

  const line = semesters.flatMap((s, i) => (s.ipk === null ? [] : [`${i + 0.5},${down(s.ipk) * 100}`])).join(' ');
  return (
    <div className="grades-chart" data-small={small || undefined} data-covered={covered || undefined}>
      {covered ? (
        cover
      ) : (
        <div aria-hidden="true" className={`grades-axis ${arrived ?? ''}`}>
          {w.axis(axis.lines).map((label, i) => (
            <span key={label} style={{ '--y': 1 - i / 2 } as CSSProperties}>
              {label}
            </span>
          ))}
        </div>
      )}
      {small && (
        <span aria-hidden="true" className="grades-ips">
          {w.ips}
        </span>
      )}
      <div ref={scroller} className="grades-scroll">
        <div role="group" aria-label={w.chart} className="grades-track" style={{ '--slots': slots, '--share': Math.max(1, slots / IN_SIGHT) } as CSSProperties} onKeyDown={walk}>
          {!covered && (
            <svg aria-hidden="true" viewBox={`0 0 ${slots} 100`} preserveAspectRatio="none" className={`grades-line ${arrived ?? ''}`}>
              <polyline points={line} vectorEffect="non-scaling-stroke" />
            </svg>
          )}
          {semesters.map((s) => {
            const sks = sksText(s.sks, locale);
            const ips = s.ips === null ? null : w.grade(s.ips);
            const chosen = s.id === picked;
            return (
              <button
                key={s.id}
                type="button"
                aria-pressed={chosen}
                tabIndex={chosen ? 0 : -1}
                aria-label={covered ? w.pickHidden(s.n, masked ? '•••' : sks) : w.pickSpoken(s.n, sks, ips, s.ipk === null ? null : w.grade(s.ipk))}
                onClick={() => onPick(s.id)}
                className="grades-column"
              >
                {s.ipk !== null && (
                  <span className={`grades-point ${arrived ?? ''}`} style={{ '--y': down(s.ipk) } as CSSProperties}>
                    <b>{w.grade(s.ipk)}</b>
                    <i />
                  </span>
                )}
                <span className="grades-card">
                  <span className="grades-card-name">{small ? w.semesterShort(s.n) : w.semester(s.n)}</span>
                  {!small && <span className="grades-card-ips">{w.ips}</span>}
                  {!small && (
                    <span className="grades-card-sks">
                      <Private>{w.sks(sks)}</Private>
                    </span>
                  )}
                  <span className="grades-card-value">{covered ? <Dots n={2} /> : (ips ?? '–')}</span>
                </span>
              </button>
            );
          })}
        </div>
      </div>
    </div>
  );
}

/** What stands for a hidden number. `label` for screen readers, where nothing around it says so already. */
export function Dots({ n, label, small = n === 2 }: { n: 2 | 3; label?: string; small?: boolean }) {
  return (
    <span {...(label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true })} className="grades-dots" data-large={!small || undefined}>
      <i />
      <i />
      {n === 3 && <i />}
    </span>
  );
}

/** "Nilaimu disembunyikan", with the one button that shows them. */
export function Cover({ title, text, button, onShow }: { title: string; text: string; button: string; onShow: () => void }) {
  return (
    <div className="grades-cover">
      <GlassIcon name="lock" size={64} />
      <h2>{title}</h2>
      <p>{text}</p>
      <button type="button" className="kit-button grades-dark" onClick={onShow}>
        {button}
      </button>
    </div>
  );
}
