// "Simulasi IPK": letters tried on this semester's courses. It starts empty and nothing of it is kept.

import { useMemo, useState, type FormEvent } from 'react';
import { MiddleText } from '@/components/kit/MiddleText';
import { PlusIcon } from '@/components/kit/icons';
import { Segments } from '@/components/kit/Segments';
import { GRADE_LETTERS } from '@sulo/core/grades/scale';
import { readTranscript } from '@sulo/core/grades/transcript';
import type { Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import type { Snapshots } from '@sulo/core/neosia/store';
import { enrolledTries, repeatable, simulate, type Try } from '@sulo/core/view/grades-page';
import { Popover, PopoverContent, PopoverTrigger } from '@sulo/ui/ui/popover';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { Dots } from './Semesters';

const REMOVE = 'remove';
const CREDITS = (['1', '2', '3', '4', '5', '6'] as const).map((n) => [n, n] as const);

export function Simulation({ snapshots, covered, date, w }: { snapshots: Snapshots; covered: boolean; date: string; w: Ext2GradeWords }) {
  const rows = useMemo(() => readTranscript(snapshots.getTranskripMahasiswa?.data), [snapshots]);
  const enrolled = useMemo(() => enrolledTries(snapshots), [snapshots]);
  const [letters, setLetters] = useState<Record<string, string>>({});
  const [removed, setRemoved] = useState<ReadonlySet<string>>(new Set());
  const [added, setAdded] = useState<readonly Try[]>([]);
  const tries = [...enrolled, ...added].filter((t) => !removed.has(t.id)).map((t) => ({ ...t, letter: letters[t.id] ?? null }));
  const { now, then } = simulate(rows, tries);
  const changed = Object.keys(letters).length > 0 || removed.size > 0 || added.length > 0;

  const choose = (id: string, letter: string) => {
    if (letter !== REMOVE) return setLetters({ ...letters, [id]: letter });
    setLetters(Object.fromEntries(Object.entries(letters).filter(([key]) => key !== id)));
    if (added.some((t) => t.id === id)) setAdded(added.filter((t) => t.id !== id));
    else setRemoved(new Set([...removed, id]));
  };
  const reset = () => {
    setLetters({});
    setRemoved(new Set());
    setAdded([]);
  };

  return (
    <section aria-label={w.simulation}>
      <div className="grades-head">
        <h2>{w.simulation}</h2>
        {changed && (
          <button type="button" className="grades-link" onClick={reset}>
            {w.reset}
          </button>
        )}
      </div>
      <p className="grades-hint">{w.simulationHint}</p>
      {tries.length === 0 && <p className="grades-none">{w.noCourses}</p>}
      <ul>
        {tries.map((t) => (
          <li key={t.id} className="grades-try">
            <span className="min-w-0 flex-1">
              <MiddleText className="grades-name">{t.name}</MiddleText>
              {/* A retake says the old grade was low. */}
              {t.id.startsWith('again') && !covered && <span className="grades-small">{w.repeats}</span>}
            </span>
            <Select value={t.letter ?? ''} onValueChange={(letter) => letter !== '' && choose(t.id, letter)}>
              <SelectTrigger aria-label={w.chooseFor(t.name)} className="grades-pick">
                <SelectValue placeholder={w.choose} />
              </SelectTrigger>
              <SelectContent align="end">
                {GRADE_LETTERS.map((letter) => (
                  <SelectItem key={letter} value={letter}>
                    {letter}
                  </SelectItem>
                ))}
                <SelectItem value={REMOVE}>{w.remove}</SelectItem>
              </SelectContent>
            </Select>
          </li>
        ))}
      </ul>
      <AddCourse repeats={covered ? [] : repeatable(rows, tries)} w={w} onAdd={(t) => setAdded([...added, t])} />
      <div className="grades-estimate" role="status">
        <span>{w.estimate}</span>
        {then === null ? <b>{w.start}</b> : covered ? <Dots n={2} label={w.hidden} /> : <b>{w.grade(then)}</b>}
        {then !== null && !covered && now !== null && <p>{then === now ? w.same : (then > now ? w.up : w.down)(w.grade(Math.abs(then - now)))}</p>}
      </div>
      <p className="grades-source">{w.simulationNote(date)}</p>
    </section>
  );
}

function AddCourse({ repeats, w, onAdd }: { repeats: readonly Try[]; w: Ext2GradeWords; onAdd: (added: Try) => void }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState('');
  const [sks, setSks] = useState<(typeof CREDITS)[number][0]>('3');
  const add = (t: Try) => {
    onAdd(t);
    setOpen(false);
    setName('');
    setSks('3');
  };
  const submit = (e: FormEvent) => {
    e.preventDefault();
    add({ id: `own ${crypto.randomUUID()}`, name: name.trim() || w.nameless, sks: Number(sks), letter: null, replaces: null });
  };
  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>
        <button type="button" className="grades-add">
          <PlusIcon width={18} height={18} />
          {w.add}
        </button>
      </PopoverTrigger>
      <PopoverContent align="end" aria-label={w.add} className="grades-adding">
        <form onSubmit={submit}>
          <label>
            <span className="kit-label">{w.name}</span>
            <input value={name} maxLength={80} autoComplete="off" placeholder={w.namePlaceholder} onChange={(e) => setName(e.target.value)} className="kit-field" />
          </label>
          <div>
            <span className="kit-label">{w.credits}</span>
            <Segments label={w.credits} options={CREDITS} value={sks} onChange={setSks} />
          </div>
          <button type="submit" className="kit-button grades-dark" data-size="medium">
            {w.addThis}
          </button>
        </form>
        {repeats.length > 0 && (
          <div className="grades-repeats">
            <h3 className="kit-label">{w.repeat}</h3>
            <ul>
              {repeats.map((t) => (
                <li key={t.id}>
                  <button type="button" onClick={() => add(t)}>
                    <MiddleText className="min-w-0 flex-1">{t.name}</MiddleText>
                    <PlusIcon width={18} height={18} />
                  </button>
                </li>
              ))}
            </ul>
          </div>
        )}
      </PopoverContent>
    </Popover>
  );
}
