// "Atur mata kuliah": nickname, color and following. Each change counts at once; nothing leaves this browser.

import { useRef, useState, type KeyboardEvent, type RefObject } from 'react';
import { CheckIcon } from '@/components/kit/icons';
import { Switch } from '@/components/kit/Switch';
import { COURSE_COLOR_COUNT } from '@sulo/core/courses/colors';
import { ALIAS_MAX } from '@sulo/core/courses/edit';
import { sikolaName, type CourseEdit } from '@sulo/core/courses/row';
import type { Ext2CourseWords } from '@sulo/core/i18n/ext2-courses';
import type { CourseRecord } from '@sulo/core/types';
import { Part } from './Parts';

const COLORS = Array.from({ length: COURSE_COLOR_COUNT }, (_, i) => i + 1);

export interface SettingsProps {
  course: CourseRecord;
  /** The color it has now, chosen or not; null while it is not followed. */
  color: number | null;
  followed: boolean;
  field: RefObject<HTMLInputElement | null>;
  onEdit: (edit: CourseEdit) => void;
  w: Ext2CourseWords;
}

export function Settings({ course, color, followed, field, onEdit, w }: SettingsProps) {
  const [draft, setDraft] = useState(course.alias ?? '');
  const saved = useRef(draft);
  const save = (value: string) => {
    if (value.trim() === saved.current.trim()) return;
    saved.current = value;
    onEdit({ kind: 'alias', value });
  };
  return (
    <Part title={w.settings}>
      <label className="kit-label mt-1" htmlFor="course-nickname">
        {w.nickname}
      </label>
      <input
        ref={field}
        id="course-nickname"
        className="kit-field"
        maxLength={ALIAS_MAX}
        placeholder={sikolaName(course)}
        value={draft}
        autoComplete="off"
        onChange={(e) => setDraft(e.target.value)}
        onBlur={() => save(draft)}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && !e.nativeEvent.isComposing) save(draft);
          if (e.key === 'Escape') setDraft(saved.current);
        }}
      />
      {course.alias && <p className="course-item-line mt-1.5">{w.onSikola(sikolaName(course))}</p>}

      {followed && color !== null && (
        <>
          <div className="mt-4 flex items-baseline justify-between gap-3">
            <span className="kit-label">{w.color}</span>
            {/* Back to the color Sulo gives by itself. */}
            {course.color ? (
              <button type="button" className="course-more mt-0" onClick={() => onEdit({ kind: 'color', value: null })}>
                {w.colorAuto}
              </button>
            ) : (
              <span className="text-[14px] text-muted-foreground">{w.colorAuto}</span>
            )}
          </div>
          <Swatches value={color} label={w.color} names={w.colorNames} onChange={(value) => onEdit({ kind: 'color', value })} />
        </>
      )}

      <div className="mt-4 flex items-center justify-between gap-4">
        <span className="min-w-0">
          <span className="course-item-name block">{w.followThis}</span>
          <span className="course-item-line">{followed ? w.followHint : w.othersHint}</span>
        </span>
        <Switch on={followed} onChange={(value) => onEdit({ kind: 'monitor', value })} label={w.followThis} />
      </div>
    </Part>
  );
}

function Swatches({ value, label, names, onChange }: { value: number; label: string; names: readonly string[]; onChange: (value: number) => void }) {
  const group = useRef<HTMLDivElement>(null);
  const move = (e: KeyboardEvent) => {
    const step = e.key === 'ArrowRight' || e.key === 'ArrowDown' ? 1 : e.key === 'ArrowLeft' || e.key === 'ArrowUp' ? -1 : 0;
    if (step === 0) return;
    e.preventDefault();
    const next = (value - 1 + step + COLORS.length) % COLORS.length;
    onChange(next + 1);
    group.current?.querySelectorAll('button')[next]?.focus();
  };
  return (
    <div ref={group} role="radiogroup" aria-label={label} className="course-swatches" onKeyDown={move}>
      {COLORS.map((color) => (
        <button key={color} type="button" role="radio" aria-checked={color === value} aria-label={names[color - 1]} title={names[color - 1]} tabIndex={color === value ? 0 : -1} className="course-swatch" data-color={color} onClick={() => onChange(color)}>
          {color === value && <CheckIcon width={16} height={16} />}
        </button>
      ))}
    </div>
  );
}
