// A task's details in the panel beside the list (2.0.0): what is asked, how long is left, and what the
// student keeps about it. Everything written here stays in this browser.

import { useEffect, useRef, useState, type ReactNode } from 'react';
import { CalendarPlusIcon, CheckIcon, ChevronLeftIcon, CloseIcon, EditIcon, ExternalIcon, MoreIcon, PlusIcon, UploadIcon } from '@/components/kit/icons';
import { FileIcon } from '@/components/kit/FileIcon';
import { MiddleText } from '@/components/kit/MiddleText';
import { routeHash } from '@sulo/core/dashboard/routes';
import { isFinishedItem, type TaskItem } from '@sulo/core/dashboard/tasks';
import { countdownOrLate, formatAgo } from '@sulo/core/format/time';
import type { DashMessages } from '@sulo/core/i18n/dashboard';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import type { ReminderSettings } from '@sulo/core/reminders/settings';
import type { TaskDetails, TaskDetailsOutcome } from '@sulo/core/tasks/details-service';
import type { TaskGradeOutcome } from '@sulo/core/tasks/grade-service';
import { formatGrade, gradeLine } from '@sulo/core/tasks/grade-view';
import { NOTE_MAX, STEP_MAX, STEPS_MAX } from '@sulo/core/tasks/local-state';
import { isOwnTask } from '@sulo/core/tasks/own';
import type { UnixSeconds } from '@sulo/core/types';
import { endingOf, kindOf, sizeLabel } from '@sulo/core/view/hand-in';
import { recordOf, type KeptFile } from '@sulo/core/view/hand-in-record';
import { nextReminder } from '@sulo/core/view/task-reminder';
import { momentLabel, spanLabel, taskFigures } from '@sulo/core/view/task-words';
import { useTaskGrade } from '@sulo/ui/dashboard/task-grade';
import { Private } from '@sulo/ui/private';
import { timeZone } from '../data';
import type { HandInGate } from '../submit/gate';
import { CutOff, Limits } from '../submit/PanelNotes';
import { Brief } from './Brief';
import { CalendarMenu, canSnooze, MoreMenu, SnoozeMenu } from './TaskMenus';
import { useTaskWords } from './words';

export interface PanelActions {
  onDone: (done: boolean) => void;
  onSnooze: (until: UnixSeconds | null) => void;
  /** Its own deadline, for a task the lecturer gave none. */
  onPersonalDue: () => void;
  onEdit: () => void;
  onAddStep: (text: string) => void;
  onToggleStep: (id: string) => void;
  onRemoveStep: (id: string) => void;
  onNote: (note: string) => void;
  onShowGrades: (shown: boolean) => void;
  /** Only for an assignment that can have a grade by now: one read, only when asked. */
  onGrade: ((cmid: number, again: boolean) => Promise<TaskGradeOutcome>) | null;
  /** Opens the file picker; null where Sulo cannot hand it in. */
  onHandIn: (() => void) | null;
  /** Hands in the draft SIKOLA keeps; null where there is none, or only SIKOLA can. */
  onFinishDraft: (() => void) | null;
  /** Handed in and not due yet: one more file goes beside the others; null where there is no room, or no way. */
  onAddFile: (() => void) | null;
  /** SIKOLA still lets what is handed in be changed. */
  changeable: boolean;
  /** What can be done about one file that is handed in; null where nothing can. */
  onReplaceFile: ((file: KeptFile) => void) | null;
  onRemoveFile: ((file: KeptFile) => void) | null;
  /** Takes back all of it; null where nothing can be done. */
  onWithdraw: (() => void) | null;
  handIn: HandInGate;
  /** Asks SIKOLA what the lecturer wrote, unless that is known. */
  onDetails: (cmid: number) => Promise<TaskDetailsOutcome>;
}

export interface TaskPanelProps {
  item: TaskItem;
  d: DashMessages;
  now: UnixSeconds;
  countdown: boolean;
  reminders: ReminderSettings;
  gradesShown: boolean;
  /** What the lecturer wrote and accepts, as far as it is known. */
  details: TaskDetails | null;
  actions: PanelActions;
}

export function TaskPanel({ item, d, now, countdown, reminders, gradesShown, details, actions }: TaskPanelProps) {
  const { m, w, locale } = useTaskWords();
  const { task, status } = item;
  const own = isOwnTask(task);
  const figures = taskFigures(item, now, timeZone, m, w);
  const due = task.dueAt;
  const waiting = status === 'pending' && due !== null && due > now;
  // Known only from its course's grade report: finished, so there is no deadline to set for it.
  const undated = !own && !task.fromReport && status === 'pending' && (due === null || item.personalDue);
  const cmid = task.cmId;
  const hasGrade = cmid !== null && (item.gradeRead !== null || actions.onGrade !== null);
  const steps = status === 'pending' || item.state.steps.length > 0;
  // A finished task shows what was written, but no longer asks for more. Once here, the field stays while the panel does.
  const noted = useRef(false);
  noted.current ||= !isFinishedItem(item) || item.state.note !== '';
  const kept = recordOf(item);
  const left = hasGrade || undated || waiting;

  return (
    <article className="tasks-detail" aria-label={task.name}>
      <a href={routeHash('tugas')} className="tasks-back kit-button mb-4 self-start" data-size="small">
        <ChevronLeftIcon width={18} height={18} />
        {w.back}
      </a>
      <h2 className="tasks-title">{task.name}</h2>
      <p className="mt-1.5 text-[16px] leading-5 text-muted-foreground">{item.courseName}</p>
      <dl className="tasks-figures">
        {figures.rows.map(([key, value]) => (
          <div key={key}>
            <dt>{w.figures[key]}</dt>
            <dd data-due-at={key === 'left' && countdown && due !== null ? due : undefined}>{key === 'left' && countdown && due !== null ? countdownOrLate(due, now, timeZone, m) : value}</dd>
          </div>
        ))}
      </dl>
      {figures.line && <p className="mt-2 text-[14px] leading-[18px] text-muted-foreground">{figures.line}</p>}

      <div className="tasks-actions">
        {own ? (
          <button type="button" className="kit-button" onClick={actions.onEdit}>
            <EditIcon width={18} height={18} />
            {w.editTask}
          </button>
        ) : actions.onFinishDraft && actions.onHandIn ? (
          <>
            <button type="button" className="kit-button" data-kind="main" onClick={actions.onFinishDraft}>
              <UploadIcon width={18} height={18} />
              {submitWords(locale).finishDraft}
            </button>
            <button type="button" className="kit-button" onClick={actions.onHandIn}>
              <PlusIcon width={18} height={18} />
              {submitWords(locale).add}
            </button>
          </>
        ) : actions.onHandIn && !kept?.elsewhere ? (
          <button type="button" className="kit-button" data-kind="main" onClick={actions.onHandIn}>
            <UploadIcon width={18} height={18} />
            {submitWords(locale).pick}
          </button>
        ) : actions.onAddFile || actions.changeable ? (
          <>
            {actions.onAddFile && (
              <button type="button" className="kit-button" onClick={actions.onAddFile}>
                <PlusIcon width={18} height={18} />
                {submitWords(locale).add}
              </button>
            )}
            <a className="kit-button" href={task.url} target="_blank" rel="noopener noreferrer">
              {/* The files below can be changed right here. */}
              {actions.onReplaceFile ? <ExternalIcon /> : <EditIcon width={18} height={18} />}
              {actions.onReplaceFile ? w.openOnSikola : w.changeOnSikola}
            </a>
          </>
        ) : (
          <a className="kit-button" data-kind={status === 'pending' ? 'main' : undefined} href={task.url} target="_blank" rel="noopener noreferrer">
            <ExternalIcon />
            {status === 'pending' && task.module === 'assign' ? w.handInOnSikola : w.openOnSikola}
          </a>
        )}
        {due !== null && !isFinishedItem(item) && (
          <CalendarMenu
            item={item}
            now={now}
            trigger={
              <button type="button" className="kit-button">
                <CalendarPlusIcon />
                {w.addToCalendar}
              </button>
            }
          />
        )}
        {/* Beside a draft's two buttons there is no room left: the menu has it too. */}
        {actions.onHandIn && !actions.onFinishDraft && (
          <a className="kit-button" data-round="" href={task.url} target="_blank" rel="noopener noreferrer" aria-label={w.openOnSikola} title={w.openOnSikola}>
            <ExternalIcon />
          </a>
        )}
        {(!own || canSnooze(item, now, reminders)) && (
          <MoreMenu
            item={item}
            now={now}
            reminders={reminders}
            onSnooze={actions.onSnooze}
            onEdit={actions.onEdit}
            trigger={
              <button type="button" aria-label={w.more} title={w.more} className="kit-button" data-round="">
                <MoreIcon width={18} height={18} />
              </button>
            }
          />
        )}
      </div>

      {status === 'pending' && !own && (task.module !== 'assign' || details?.elsewhere) && <p className="mt-4 text-[14.5px] leading-[18px] text-muted-foreground">{w.onSikola}</p>}
      {actions.onHandIn && cmid !== null && (
        <>
          <Limits cmid={cmid} gate={actions.handIn} />
          <CutOff cmid={cmid} url={task.url} gate={actions.handIn} />
        </>
      )}
      {actions.changeable && cmid !== null && <CutOff cmid={cmid} url={task.url} gate={actions.handIn} />}

      {!own && cmid !== null && task.module === 'assign' && <Brief cmid={cmid} url={task.url} details={details} w={w} read={actions.onDetails} />}

      {((kept && kept.files.length > 0) || actions.onWithdraw) && (
        <div className="mt-7">
          {kept && kept.files.length > 0 && <Files title={kept.draft ? w.filesDraft : w.filesHandedIn} files={kept.files} onReplace={actions.onReplaceFile} onRemove={kept.files.length > 1 ? actions.onRemoveFile : null} />}
          {actions.onWithdraw && (
            <button type="button" className="hand-add mt-1.5" data-tone="danger" onClick={actions.onWithdraw}>
              <CloseIcon width={18} height={18} />
              {submitWords(locale).withdraw.open}
            </button>
          )}
        </div>
      )}

      <div className="tasks-columns" data-two={(left && steps) || undefined}>
        {left && (
          <div>
            {hasGrade && <Grade item={item} d={d} now={now} shown={gradesShown} onShow={actions.onShowGrades} onGrade={actions.onGrade} />}
            {item.graded && !own && (
              <a href={task.url} target="_blank" rel="noopener noreferrer" className="tasks-comment">
                <span className="min-w-0 flex-1">
                  <span className="kit-card-title">{w.comment}</span>
                  <span className="kit-card-hint">{w.commentHint}</span>
                </span>
                <ExternalIcon />
              </a>
            )}
            {undated && (
              <Part title={w.personalDue}>
                <Card title={due === null ? w.personalNone : momentLabel(due, now, timeZone, m, w)} hint={due === null ? w.personalNoneHint : w.personalHint}>
                  <CardButton onClick={actions.onPersonalDue}>{due === null ? w.set : w.change}</CardButton>
                </Card>
              </Part>
            )}
            {waiting && (
              <Part title={w.reminder}>
                <ReminderCard item={item} now={now} reminders={reminders} onSnooze={actions.onSnooze} />
              </Part>
            )}
          </div>
        )}
        <div>
          {steps && <Steps item={item} actions={actions} />}
          {noted.current && <Note key={task.eventId} saved={item.state.note} onNote={actions.onNote} />}
        </div>
      </div>

      {/* SIKOLA has it: there is nothing left to say about being finished. */}
      {!(kept && !kept.draft) && (
        <div className="tasks-foot">
          <span>{status === 'done' ? w.doneAlready : own ? w.doneQuestionOwn : w.doneQuestion}</span>
          <button type="button" className="kit-button -mr-4" data-kind="plain" data-size="small" onClick={() => actions.onDone(status !== 'done')}>
            {status === 'done' ? w.markUndone : w.markDone}
          </button>
        </div>
      )}
    </article>
  );
}

function Part({ title, aside, children }: { title: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <section aria-label={title}>
      <div className="tasks-part">
        <h3>{title}</h3>
        {aside && <span className="text-[14px] leading-[18px] text-muted-foreground tabular-nums">{aside}</span>}
      </div>
      {children}
    </section>
  );
}

/** What SIKOLA has from here, as it was sent. */
function Files({ title, files, onReplace, onRemove }: { title: string; files: readonly KeptFile[]; onReplace: PanelActions['onReplaceFile']; onRemove: PanelActions['onRemoveFile'] }) {
  const { m, locale } = useTaskWords();
  const s = submitWords(locale);
  return (
    <Part title={title}>
      <ul className="hand-files">
        {files.map((f) => (
          <li key={f.name} className="hand-file">
            <FileIcon name={f.name} />
            <span className="min-w-0 flex-1">
              <span className="block text-[15.5px] leading-[19px] font-semibold tracking-[-0.2px]">
                <MiddleText>{f.name}</MiddleText>
              </span>
              <span className="mt-0.5 block text-[14px] leading-[17px] text-muted-foreground">{[kindOf(endingOf(f.name)), sizeLabel(f.size, m.intl)].filter(Boolean).join(', ')}</span>
            </span>
            {onReplace && (
              <button type="button" className="hand-change" aria-label={s.replaceOf(f.name)} onClick={() => onReplace(f)}>
                {s.replace}
              </button>
            )}
            {onRemove && (
              <button type="button" className="hand-change" aria-label={s.removeHandedIn(f.name)} onClick={() => onRemove(f)}>
                {s.remove}
              </button>
            )}
          </li>
        ))}
      </ul>
    </Part>
  );
}

function Card({ title, hint, children }: { title: ReactNode; hint: string | null; children?: ReactNode }) {
  return (
    <div className="kit-card">
      <span className="min-w-0 flex-1">
        <span className="kit-card-title">{title}</span>
        {hint && <span className="kit-card-hint">{hint}</span>}
      </span>
      {children}
    </div>
  );
}

const CardButton = ({ children, ...props }: { children: ReactNode; onClick?: () => void; disabled?: boolean }) => (
  <button type="button" className="kit-button" data-kind="card" data-size="small" {...props}>
    {children}
  </button>
);

function ReminderCard({ item, now, reminders, onSnooze }: { item: TaskItem; now: UnixSeconds; reminders: ReminderSettings; onSnooze: PanelActions['onSnooze'] }) {
  const { m, w } = useTaskWords();
  if (!reminders.enabled) return <Card title={w.remindersOff} hint={w.remindersOffHint} />;
  const next = nextReminder(item.task.dueAt!, item.state.snoozedUntil, now, reminders, timeZone);
  return (
    <Card title={next === null ? w.noReminder : next.stage === null ? w.snoozed : w.beforeDue(spanLabel(next.stage * 60, m))} hint={next === null ? w.noReminderHint : momentLabel(next.at, now, timeZone, m, w)}>
      {canSnooze(item, now, reminders) && (
        <SnoozeMenu
          item={item}
          now={now}
          reminders={reminders}
          onSnooze={onSnooze}
          trigger={
            <button type="button" className="kit-button" data-kind="card" data-size="small">
              {w.change}
            </button>
          }
        />
      )}
    </Card>
  );
}

/** Covered until someone chooses to look; one cover for every grade (prefs.gradesShown). */
function Grade({ item, d, now, shown, onShow, onGrade }: { item: TaskItem; d: DashMessages; now: UnixSeconds; shown: boolean; onShow: (shown: boolean) => void; onGrade: PanelActions['onGrade'] }) {
  const { m, w } = useTaskWords();
  const t = d.tugas;
  const cmid = item.task.cmId!;
  const read = useTaskGrade(async (again) => (onGrade ? onGrade(cmid, again) : { status: 'failed', reason: 'NO_ANSWER' }));
  const line = read.state.phase === 'shown' ? gradeLine(read.state.outcome, m.intl) : null;
  const busy = read.state.phase === 'loading';
  const known = line?.kind === 'value' ? line.text : item.gradeRead ? formatGrade(item.gradeRead, m.intl) : null;
  const visible = known !== null && (shown || line?.kind === 'value');
  const problem =
    line === null || line.kind === 'value'
      ? null
      : { none: t.gradeNone, not_shown: t.gradeNotShown, unknown: t.gradeUnknown, failed: t.gradeFailed, expired: t.gradeExpired, wait: t.gradeWait }[line.kind];
  const checked = line && 'fetchedAt' in line ? t.gradeChecked(formatAgo(line.fetchedAt, now, m)) : null;
  const hide = () => {
    read.hide();
    if (shown) onShow(false);
  };
  return (
    <Part title={w.grade} aside={checked}>
      <div role="status">
        {visible ? (
          <Card title={<span className="text-[20px] leading-6 tabular-nums"><Private>{known}</Private></span>} hint={null}>
            <CardButton onClick={hide}>{w.gradeHide}</CardButton>
          </Card>
        ) : (
          <Card title={known !== null ? w.gradeKnown : busy ? t.gradeLoading : (problem ?? w.gradeUnknown)} hint={null}>
            {known !== null ? (
              <CardButton onClick={() => onShow(true)}>{w.gradeShow}</CardButton>
            ) : (
              onGrade &&
              line?.kind !== 'expired' &&
              line?.kind !== 'wait' && (
                <CardButton disabled={busy} onClick={line === null ? read.see : read.again}>
                  {line === null ? w.gradeCheck : t.gradeAgain}
                </CardButton>
              )
            )}
          </Card>
        )}
      </div>
    </Part>
  );
}

function Steps({ item, actions }: { item: TaskItem; actions: PanelActions }) {
  const { w } = useTaskWords();
  const { steps } = item.state;
  // The step just ticked here, for its short move.
  const [ticked, setTicked] = useState<string | null>(null);
  const toggle = (id: string, done: boolean) => {
    setTicked(done ? null : id);
    actions.onToggleStep(id);
  };
  return (
    <Part title={w.steps} aside={steps.length > 0 ? w.stepsCount(steps.filter((s) => s.done).length, steps.length) : null}>
      <ul>
        {steps.map((s) => (
          <li key={s.id} className="tasks-step">
            <button type="button" role="checkbox" aria-checked={s.done} aria-labelledby={`step-${s.id}`} className={`kit-check ${s.done && ticked === s.id ? 'kit-ticked' : ''}`} onClick={() => toggle(s.id, s.done)}>
              {s.done && <CheckIcon width={14} height={14} />}
            </button>
            <span id={`step-${s.id}`} onClick={() => toggle(s.id, s.done)} className={`min-w-0 flex-1 cursor-default [overflow-wrap:anywhere] ${s.done ? 'text-muted-foreground line-through' : ''}`}>
              {s.text}
            </span>
            <button type="button" className="tasks-step-remove" aria-label={`${w.removeStep}: ${s.text}`} title={w.removeStep} onClick={() => actions.onRemoveStep(s.id)}>
              <CloseIcon width={16} height={16} />
            </button>
          </li>
        ))}
      </ul>
      {item.status === 'pending' && steps.length < STEPS_MAX && <NewStep key={item.task.eventId} onAdd={actions.onAddStep} />}
    </Part>
  );
}

/** A row that turns into a field in its own place; Enter adds the step and leaves the field open for the next. */
function NewStep({ onAdd }: { onAdd: (text: string) => void }) {
  const { w } = useTaskWords();
  const [text, setText] = useState<string | null>(null);
  const field = useRef<HTMLInputElement>(null);
  const writing = text !== null;
  useEffect(() => {
    if (writing) field.current?.focus();
  }, [writing]);
  const add = () => {
    if (text?.trim()) onAdd(text);
  };
  if (!writing)
    return (
      <button type="button" className="tasks-step rounded-lg font-semibold text-muted-foreground outline-none hover:text-foreground focus-ring:ring-2 focus-ring:ring-focus" onClick={() => setText('')}>
        <span className="flex w-[22px] justify-center">
          <PlusIcon width={18} height={18} />
        </span>
        {w.addStep}
      </button>
    );
  return (
    <div className="tasks-step">
      <span className="flex w-[22px] shrink-0 justify-center text-muted-foreground">
        <PlusIcon width={18} height={18} />
      </span>
      <input
        ref={field}
        className="min-w-0 flex-1 bg-transparent outline-none placeholder:text-muted-foreground"
        aria-label={w.addStep}
        placeholder={w.stepExample}
        maxLength={STEP_MAX}
        value={text}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
            add();
            setText('');
          }
          if (e.key === 'Escape') setText(null);
        }}
        // What was typed is kept when the field is left.
        onBlur={() => {
          add();
          setText(null);
        }}
      />
    </div>
  );
}

function Note({ saved, onNote }: { saved: string; onNote: (note: string) => void }) {
  const { w } = useTaskWords();
  // Null until something is typed: another tab may write here too, and what stands there is not this one's to put back.
  const [typed, setTyped] = useState<string | null>(null);
  const note = typed ?? saved;
  // Saved while writing: there is no button to forget. A moment's rest, so that not every letter is written down.
  const save = useRef(onNote);
  save.current = onNote;
  useEffect(() => {
    if (typed === null) return;
    const timer = setTimeout(() => save.current(typed), 500);
    return () => clearTimeout(timer);
  }, [typed]);
  return (
    <Part title={w.note}>
      <textarea
        className="tasks-note"
        aria-label={w.note}
        rows={3}
        maxLength={NOTE_MAX}
        placeholder={w.noteExample}
        value={note}
        onChange={(e) => setTyped(e.target.value)}
        onBlur={() => {
          if (typed !== null && typed !== saved) onNote(typed);
          setTyped(null);
        }}
      />
    </Part>
  );
}
