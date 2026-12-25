// "Tambah tugas", "Ubah tugas" and "Tenggat pribadi" (2.0.0): one small window, its fields, two buttons.
// The page saves through core (tasks/own.ts, tasks/local-state.ts).

import { useId, useMemo, useState, type ReactNode } from 'react';
import '@/components/kit/kit.css';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { courseAlias } from '@sulo/core/courses/display-name';
import { localParts, zonedToUnix } from '@sulo/core/reminders/zoned';
import { cleanTitle, OWN_TITLE_MAX, type OwnTask, type OwnTaskInput } from '@sulo/core/tasks/own';
import type { CourseRecord, UnixSeconds } from '@sulo/core/types';
import { AlertDialog, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogTitle } from '@sulo/ui/ui/alert-dialog';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { timeZone } from '../data';
import { useTaskWords } from './words';

const NONE = 'none';
/** What most lecturers set; the hour a day alone stands for. */
const END_OF_DAY = '23:59';

interface Due {
  day: string;
  clock: string;
}
function dueFields(at: UnixSeconds | null): Due {
  if (at === null) return { day: '', clock: END_OF_DAY };
  const { dateKey, minuteOfDay } = localParts(at, timeZone);
  return { day: dateKey, clock: `${String(Math.floor(minuteOfDay / 60)).padStart(2, '0')}:${String(minuteOfDay % 60).padStart(2, '0')}` };
}
function dueAt({ day, clock }: Due): UnixSeconds | null {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return null;
  const [h, min] = (/^\d{2}:\d{2}$/.test(clock) ? clock : END_OF_DAY).split(':').map(Number) as [number, number];
  return zonedToUnix(day, h * 60 + min, timeZone);
}

/** `cancel` is the page's word for leaving; the window itself only lives while it is open, so its fields start fresh. */
function Window({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  return (
    <AlertDialog open onOpenChange={(open) => !open && onClose()}>
      <AlertDialogContent className="max-w-[480px] p-[30px]">
        <AlertDialogTitle className="text-[25px] leading-[30px] tracking-[-0.8px]">{title}</AlertDialogTitle>
        {children}
      </AlertDialogContent>
    </AlertDialog>
  );
}

function DueFields({ due, onChange, autoFocus = false }: { due: Due; onChange: (due: Due) => void; autoFocus?: boolean }) {
  const { w } = useTaskWords();
  const ids = { day: useId(), clock: useId() };
  return (
    <div className="grid grid-cols-[minmax(0,1fr)_140px] gap-3">
      <div>
        <label htmlFor={ids.day} className="kit-label">
          {w.due}
        </label>
        <input id={ids.day} type="date" autoFocus={autoFocus} className="kit-field" value={due.day} onChange={(e) => onChange({ ...due, day: e.target.value })} />
      </div>
      <div>
        <label htmlFor={ids.clock} className="kit-label">
          {w.clock}
        </label>
        <input id={ids.clock} type="time" className="kit-field" disabled={due.day === ''} value={due.day === '' ? '' : due.clock} onChange={(e) => onChange({ ...due, clock: e.target.value })} />
      </div>
    </div>
  );
}

function Buttons({ start, save, disabled, cancelLabel }: { start?: ReactNode; save: string; disabled: boolean; cancelLabel: string }) {
  return (
    <div className="mt-6 flex flex-wrap items-center justify-end gap-2.5">
      {start && <span className="mr-auto">{start}</span>}
      <AlertDialogCancel asChild>
        <button type="button" className="kit-button" data-size="medium">
          {cancelLabel}
        </button>
      </AlertDialogCancel>
      <button type="submit" className="kit-button" data-kind="main" data-size="medium" disabled={disabled}>
        {save}
      </button>
    </div>
  );
}

export function OwnTaskDialog({ editing, courses, cancelLabel, saveLabel, onClose, onSave, onRemove }: { editing: OwnTask | null; courses: readonly CourseRecord[]; cancelLabel: string; saveLabel: string; onClose: () => void; onSave: (input: OwnTaskInput) => void; onRemove: () => void }) {
  const { w } = useTaskWords();
  const ids = { title: useId(), course: useId() };
  const [title, setTitle] = useState(editing?.title ?? '');
  const [course, setCourse] = useState(editing?.courseId != null ? String(editing.courseId) : NONE);
  const [due, setDue] = useState(() => dueFields(editing?.dueAt ?? null));
  const [asking, setAsking] = useState(false);
  const followed = useMemo(() => {
    const active = activeCourseIds(courses);
    return courses
      .filter((c) => active.has(c.id) || c.id === editing?.courseId)
      .map((c) => ({ id: c.id, name: courseAlias(c) }))
      .sort((a, b) => a.name.localeCompare(b.name, 'id'));
  }, [courses, editing]);
  const ready = cleanTitle(title) !== null;

  if (asking)
    return (
      <Window title={w.removeQuestion} onClose={onClose}>
        <AlertDialogDescription className="mt-2 text-[15px] leading-[22px] text-muted-foreground">{w.removeHint}</AlertDialogDescription>
        <div className="mt-6 flex justify-end gap-2.5">
          <button type="button" autoFocus className="kit-button" data-size="medium" onClick={() => setAsking(false)}>
            {cancelLabel}
          </button>
          <button type="button" className="kit-button" data-kind="danger" data-size="medium" onClick={onRemove}>
            {w.remove}
          </button>
        </div>
      </Window>
    );
  return (
    <Window title={editing ? w.editTask : w.addTask} onClose={onClose}>
      <form
        className="mt-4 grid gap-4"
        onSubmit={(e) => {
          e.preventDefault();
          if (ready) onSave({ title, courseId: course === NONE ? null : (Number(course) as OwnTaskInput['courseId']), dueAt: dueAt(due) });
        }}
      >
        <div>
          <label htmlFor={ids.title} className="kit-label">
            {w.title}
          </label>
          <input id={ids.title} autoFocus className="kit-field" value={title} maxLength={OWN_TITLE_MAX} placeholder={w.titleExample} onChange={(e) => setTitle(e.target.value)} />
        </div>
        <div>
          <span id={ids.course} className="kit-label">
            {w.course}
          </span>
          <Select value={course} onValueChange={setCourse}>
            <SelectTrigger className="kit-field" aria-labelledby={ids.course}>
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={NONE}>{w.noCourse}</SelectItem>
              {followed.map((c) => (
                <SelectItem key={c.id} value={String(c.id)}>
                  {c.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <DueFields due={due} onChange={setDue} />
        <AlertDialogDescription className="text-[14.5px] leading-[20px] text-muted-foreground">{w.dueHint}</AlertDialogDescription>
        <Buttons
          save={saveLabel}
          disabled={!ready}
          cancelLabel={cancelLabel}
          start={
            editing && (
              <button type="button" className="kit-button -ml-4" data-kind="plain" data-tone="danger" data-size="medium" onClick={() => setAsking(true)}>
                {w.removeTask}
              </button>
            )
          }
        />
      </form>
    </Window>
  );
}

export function PersonalDueDialog({ at, cancelLabel, onClose, onSave }: { at: UnixSeconds | null; cancelLabel: string; onClose: () => void; onSave: (at: UnixSeconds | null) => void }) {
  const { w } = useTaskWords();
  const [due, setDue] = useState(() => dueFields(at));
  const chosen = dueAt(due);
  return (
    <Window title={w.personalDue} onClose={onClose}>
      <form
        className="mt-4 grid gap-4"
        onSubmit={(e) => {
          e.preventDefault();
          if (chosen !== null) onSave(chosen);
        }}
      >
        <DueFields due={due} onChange={setDue} autoFocus />
        <AlertDialogDescription className="text-[14.5px] leading-[20px] text-muted-foreground">{w.personalHelp}</AlertDialogDescription>
        <Buttons
          save={w.set}
          disabled={chosen === null}
          cancelLabel={cancelLabel}
          start={
            at !== null && (
              <button type="button" className="kit-button -ml-4" data-kind="plain" data-size="medium" onClick={() => onSave(null)}>
                {w.personalClear}
              </button>
            )
          }
        />
      </form>
    </Window>
  );
}
