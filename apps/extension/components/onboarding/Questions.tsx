// The questions after the courses, one to a page, as on the phone (native Questions.kt): what to be
// called, how Sulo looks, and when it reminds. Everything here is also in "Kamu".

import { useState, type FormEvent } from 'react';
import { climbOf } from '@/components/dashboard/submit/climb';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { Segments } from '@/components/kit/Segments';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';
import type { Locale } from '@sulo/core/i18n';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { NICKNAME_MAX, normalizeNickname, type DueFormat, type Prefs, type Theme } from '@sulo/core/prefs';
import { STAGE_OPTIONS, type ReminderSettings } from '@sulo/core/reminders/settings';
import type { UnixSeconds } from '@sulo/core/types';
import type { BarStands } from '@sulo/core/view/setup-page';
import { intakeYears } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import '@/components/dashboard/you/you.css';
import { Panel } from './Frame';
import { WatchCard } from './Ready';

interface Question {
  bar: BarStands;
  onBack: () => void;
  onNext: () => void;
}

const NO_YEAR = 'none';

export function Name({ bar, nickname, year, now, timeZone, onBack, onNext, onSave }: Question & { nickname: string; year: number | null; now: UnixSeconds; timeZone: string; onSave: (patch: Pick<Prefs, 'nickname' | 'angkatan'>) => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale);
  const you = youWords(locale);
  const [name, setName] = useState(nickname);
  const [intake, setIntake] = useState(year);
  const save = (e: FormEvent) => {
    e.preventDefault();
    onSave({ nickname: normalizeNickname(name), angkatan: intake });
    onNext();
  };
  return (
    <Panel bar={bar} onBack={onBack} title={w.name.title} line={w.name.line}>
      <form onSubmit={save}>
        <div className="setup-fields">
          <label data-rise="">
            <span className="kit-label">{you.nickname}</span>
            <input id="setup-first" className="kit-field" maxLength={NICKNAME_MAX} autoComplete="off" value={name} onChange={(e) => setName(e.target.value)} />
          </label>
          <div data-rise="">
            <span className="kit-label" id="setup-year">
              {you.year}
            </span>
            <Select value={intake === null ? NO_YEAR : String(intake)} onValueChange={(v) => setIntake(v === NO_YEAR ? null : Number(v))}>
              <SelectTrigger aria-labelledby="setup-year" className="kit-field tabular-nums">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={NO_YEAR}>{you.noYear}</SelectItem>
                {intakeYears(now, timeZone, year).map((y) => (
                  <SelectItem key={y} value={String(y)}>
                    {y}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
        </div>
        <div className="setup-buttons">
          <button type="submit" className="kit-button" data-kind="main">
            {w.next}
          </button>
          <button type="button" className="kit-button" data-kind="plain" onClick={onNext}>
            {w.skip}
          </button>
        </div>
      </form>
    </Panel>
  );
}

const THEMES: readonly Theme[] = ['light', 'dark', 'system'];

/** Every choice counts at once, on this very page. */
export function Look({ bar, mood, theme, dueFormat, onTheme, onLocale, onDueFormat, onBack, onNext }: Question & { mood: SkyMood; theme: Theme; dueFormat: DueFormat; onTheme: (theme: Theme) => void; onLocale: (locale: Locale) => void; onDueFormat: (format: DueFormat) => void }) {
  const { locale } = useI18n();
  const w = setupWords(locale);
  const you = youWords(locale);
  return (
    <Panel bar={bar} onBack={onBack} title={w.look.title} line={w.look.line}>
      <div role="radiogroup" aria-label={you.mode} className="setup-looks">
        {THEMES.map((t) => (
          <label key={t} data-rise="">
            <input type="radio" name="setup-theme" className="sr-only" checked={theme === t} onChange={() => onTheme(t)} />
            <span className="setup-look" aria-hidden="true">
              {t !== 'dark' && <Miniature mood={mood} theme="light" />}
              {t !== 'light' && <Miniature mood={mood} theme="dark" half={t === 'system'} />}
            </span>
            {you.modes[t]}
          </label>
        ))}
      </div>
      <div className="setup-choice" data-rise="">
        <span>{you.language}</span>
        <Segments label={you.language} options={[['id', 'Indonesia'], ['en', 'English']]} value={locale} onChange={onLocale} />
      </div>
      <div className="setup-choice" data-rise="">
        <span>{you.dueText}</span>
        <Segments label={you.dueText} options={[['both', you.dueTexts.clock], ['countdown', you.dueTexts.countdown]]} value={dueFormat === 'countdown' ? 'countdown' : 'both'} onChange={onDueFormat} />
      </div>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={onNext}>
          {w.next}
        </button>
      </div>
    </Panel>
  );
}

/** The dashboard in small: the sky of the hour with a sheet on it. */
function Miniature({ mood, theme, half = false }: { mood: SkyMood; theme: 'light' | 'dark'; half?: boolean }) {
  const hour = mood.replace('-dark', '');
  const sky = (theme === 'dark' && hour !== 'night' ? `${hour}-dark` : hour) as SkyMood;
  return (
    <span className="setup-mini" data-theme={theme} data-half={half || undefined}>
      <img src={climbOf(sky)[0]} alt="" draggable={false} />
      <span>
        <i />
        <i />
        <i />
      </span>
    </span>
  );
}

export function Remind({ bar, reminders, onStages, onBack, onNext }: Omit<Question, 'onNext'> & { reminders: ReminderSettings; onStages: (stages: ReminderSettings['stages']) => void; onNext: (enabled: boolean) => void }) {
  const { m, locale } = useI18n();
  const w = setupWords(locale);
  const t = w.remind;
  const { stages } = reminders;
  const long = (stage: number) => (stage >= 1440 ? m.time.days(stage / 1440) : m.time.hours(stage / 60));
  const sample = t.sample(long(Math.min(...stages)));
  return (
    <Panel bar={bar} onBack={onBack} title={t.title} line={t.line}>
      <div className="setup-notice" role="img" aria-label={`${sample.title}. ${sample.line}`}>
        <GlassIcon name="reminder" size={42} />
        <span className="min-w-0">
          <span className="block text-[16px] leading-5 font-semibold tracking-[-0.3px] tabular-nums">{sample.title}</span>
          <span className="block text-[14px] leading-[18px] text-muted-foreground">{sample.line}</span>
        </span>
      </div>
      <div data-rise="4">
        <h2 id="setup-before" className="setup-before">
          {t.before}
        </h2>
        <div role="group" aria-labelledby="setup-before" className="setup-chips">
          {STAGE_OPTIONS.map((stage) => {
            const chosen = stages.includes(stage);
            const last = chosen && stages.length === 1;
            return (
              <button key={stage} type="button" className="you-chip" aria-pressed={chosen} aria-disabled={last || undefined} title={last ? youWords(locale).remind.atLeastOne : undefined} onClick={() => !last && onStages((chosen ? stages.filter((s) => s !== stage) : [...stages, stage]).sort((a, b) => b - a))}>
                {long(stage)}
              </button>
            );
          })}
        </div>
      </div>
      <div className="setup-watching" data-rise="5">
        <WatchCard first />
      </div>
      <div className="setup-buttons">
        <button type="button" className="kit-button" data-kind="main" onClick={() => onNext(true)}>
          {t.on}
        </button>
        <button type="button" className="kit-button" data-kind="plain" onClick={() => onNext(false)}>
          {t.later}
        </button>
      </div>
    </Panel>
  );
}
