// "Studimu" on Hari ini: up to four cards. Which ones is decided in core (view/today-parts.ts).
// The GPA and the MKPK are hidden until asked for, for screen readers too, by one eye; privacy mode
// hides every number here.

import type { ReactNode } from 'react';
import { EyeIcon, EyeOffIcon } from '@/components/kit/icons';
import { Section, SectionLink } from '@/components/kit/Section';
import { routeHash } from '@sulo/core/dashboard/routes';
import { sksText } from '@sulo/core/mkpk/progress';
import type { StudyTile } from '@sulo/core/view/today-parts';
import { Private, usePrivacy } from '@sulo/ui/private';
import { useToday } from './words';

export function Study({ tiles, neosiaOn, gradesShown, onGradesShown }: { tiles: readonly StudyTile[]; neosiaOn: boolean; gradesShown: boolean; onGradesShown: (shown: boolean) => void }) {
  const { w } = useToday();
  if (tiles.length === 0) return null;
  return (
    <Section title={w.study.title} aside={<SectionLink href={routeHash(neosiaOn ? 'nilai' : 'mata-kuliah')}>{w.tasks.all}</SectionLink>}>
      <div className="today-tiles">
        {tiles.map((tile) => (
          <TileOf key={tile.kind} tile={tile} gradesShown={gradesShown} onGradesShown={onGradesShown} />
        ))}
      </div>
    </Section>
  );
}

function TileOf({ tile, gradesShown, onGradesShown }: { tile: StudyTile; gradesShown: boolean; onGradesShown: (shown: boolean) => void }) {
  const { w, locale, date, number } = useToday();
  const masked = usePrivacy();
  const s = w.study;
  const shown = gradesShown && !masked;
  switch (tile.kind) {
    case 'gpa': {
      return (
        <Tile
          label={s.gpa}
          tool={
            tile.ipk !== null && !masked ? (
              <button type="button" aria-pressed={gradesShown} aria-label={gradesShown ? s.hide : s.show} title={gradesShown ? s.hide : s.show} onClick={() => onGradesShown(!gradesShown)} className="today-eye">
                {gradesShown ? <EyeIcon width={18} height={18} /> : <EyeOffIcon width={18} height={18} />}
              </button>
            ) : null
          }
          value={tile.ipk === null ? '–' : shown ? number2(tile.ipk, locale) : <Hidden label={s.hidden} />}
          note={tile.passed === null ? null : <Private>{s.credits(tile.passed, tile.target)}</Private>}
          bar={tile.passed === null || masked ? 0 : tile.passed / tile.target}
        />
      );
    }
    case 'mkpk':
      return (
        <Tile
          label={s.mkpk}
          value={shown ? sksText(tile.passed, locale) : <Hidden label={s.hidden} />}
          unit={shown ? s.unit : undefined}
          note={tile.scale ? s.mkpkOf(tile.scale) : s.mkpkNoScale}
          bar={tile.scale === null ? null : shown ? tile.passed / tile.scale : 0}
        />
      );
    case 'attendance':
      return (
        <Tile
          label={s.attendance}
          value={<Private>{number(Math.round(tile.average))}%</Private>}
          note={tile.lowest ? <Lowest name={tile.lowest.name} percent={`${number(Math.round(tile.lowest.percent))}%`} /> : s.allEven}
          bar={masked ? 0 : tile.average / 100}
        />
      );
    case 'exam':
      return tile.daysLeft === 0 ? (
        <Tile label={s.exam[tile.exam]} value={s.running} small note={s.until(date(tile.end))} bar={tile.week ? tile.week.n / tile.week.of : null} />
      ) : (
        <Tile label={s.exam[tile.exam]} value={tile.daysLeft} unit={s.dayUnit(tile.daysLeft)} note={tile.week ? s.weekOf(tile.week.n, tile.week.of) : date(tile.start)} bar={tile.week ? tile.week.n / tile.week.of : null} />
      );
    case 'quota':
      return <Tile label={s.quota} value={<Private>{tile.max}</Private>} unit={s.unit} note={tile.taken > 0 ? <Private>{s.quotaTaken(tile.taken)}</Private> : s.quotaNone} bar={masked ? 0 : tile.taken / tile.max} />;
    case 'krsOpens':
      return <Tile label={s.krsOpens} value={tile.daysLeft} unit={s.dayUnit(tile.daysLeft)} note={s.range(date(tile.start), date(tile.end))} bar={null} />;
    case 'studyLeft':
      return <Tile label={s.left} value={tile.left} unit={s.semesterUnit(tile.left)} note={tile.semester === null ? s.leftMax(tile.max) : s.leftOf(tile.semester, tile.max)} bar={(tile.max - tile.left) / tile.max} />;
  }
}

/** A GPA with two decimals, in the language's own way of writing them. */
const number2 = (n: number, locale: 'id' | 'en') => n.toLocaleString(locale === 'id' ? 'id-ID' : 'en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** One line: a long course name gives way, the percentage never does. */
function Lowest({ name, percent }: { name: string; percent: string }) {
  const { w } = useToday();
  const text = w.study.lowest(name, percent);
  return (
    <Private>
      <span className="flex" title={text}>
        <span className="truncate">{text.slice(0, -percent.length).trimEnd()}</span>
        <span className="shrink-0 pl-1">{percent}</span>
      </span>
    </Private>
  );
}

function Hidden({ label }: { label: string }) {
  return (
    <span role="img" aria-label={label} className="today-hidden">
      <i />
      <i />
      <i />
    </span>
  );
}

function Tile({ label, tool, value, unit, note, bar, small = false }: { label: string; tool?: ReactNode; value: ReactNode; unit?: string; note: ReactNode; /** 0 to 1; null leaves the bar out. */ bar: number | null; small?: boolean }) {
  return (
    <div className="today-tile">
      <div className="flex items-center justify-between">
        <h3 className="text-[14.5px] leading-[18px] font-medium tracking-normal text-muted-foreground">{label}</h3>
        {tool}
      </div>
      <p className={`today-tile-value ${small ? 'today-tile-small' : ''}`}>
        {value}
        {unit && <span className="today-tile-unit">{unit}</span>}
      </p>
      {note !== null && <div className="today-tile-note">{note}</div>}
      {bar !== null && (
        <div aria-hidden="true" className="today-tile-bar">
          <div style={{ width: `${Math.min(100, Math.max(0, bar * 100))}%` }} />
        </div>
      )}
    </div>
  );
}
