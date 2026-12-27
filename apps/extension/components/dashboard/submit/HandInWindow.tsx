// The window between choosing files and SIKOLA (2.0.0, Figma 110:7435): what will be sent and where, one
// button that sends it, and, when something is in the way, one sentence and one way on. While it sends it
// cannot be closed, and it never sends twice by itself.

import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react';
import { Bone } from '@/components/kit/Bone';
import { FileIcon } from '@/components/kit/FileIcon';
import { CheckIcon, ClockIcon, CloseIcon, DoneIcon, EditIcon, ExternalIcon, InfoIcon, LockIcon, PlusIcon, UploadIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { submitWords, type Ext2SubmitWords } from '@sulo/core/i18n/ext2-submit';
import type { UnixSeconds } from '@sulo/core/types';
import { endingOf, kindOf, kindsOf, nameProblem, nameWithoutEnding, obstacleOf, renamed, roomIn, sizeLabel, type HandInProblem } from '@sulo/core/view/hand-in';
import type { KeptFile } from '@sulo/core/view/hand-in-record';
import { spanLabel } from '@sulo/core/view/task-words';
import { useI18n } from '@sulo/ui/i18n';
import { clockIn, useOver } from '@/components/wait-over';
import { AlertDialog, AlertDialogContent, AlertDialogTitle } from '@sulo/ui/ui/alert-dialog';
import { timeZone } from '../data';
import type { HandInGate, NamedFile, Reading, Sending, SendingStep, Trouble, Watch } from './gate';

type Ready = Extract<Reading, { kind: 'ready' }>;
type Phase = { kind: 'look' } | { kind: 'checking' } | { kind: 'sending'; step: SendingStep | null; keep: boolean; /** Only asking how it stands. */ asking?: true } | Trouble;

export interface Sent {
  at: UnixSeconds;
  files: readonly KeptFile[];
  /** What was in the submission before them, as far as SIKOLA showed it. */
  before: readonly KeptFile[] | null;
  /** Where the window and the files' pictures stood, for what flies out of it. */
  from: { panel: DOMRect; icons: DOMRect[] } | null;
}

/** A problem nothing in this window solves: only SIKOLA itself. */
const ELSEWHERE: ReadonlySet<HandInProblem> = new Set(['full', 'gone', 'closed', 'unsupported', 'not_saved', 'cut_off', 'unconfirmed', 'handed_in']);
/** There is no file to talk about any more. */
const NO_FILE: ReadonlySet<HandInProblem> = new Set(['closed', 'unsupported', 'handed_in']);
const ABOUT_NAMES: ReadonlySet<HandInProblem> = new Set(['bad_name', 'exists', 'same_name']);
const TO_CHECK: ReadonlySet<HandInProblem> = new Set(['not_saved', 'cut_off', 'unconfirmed']);

export interface HandInWindowProps {
  item: TaskItem;
  now: UnixSeconds;
  gate: HandInGate;
  files: readonly NamedFile[];
  /** On SIKOLA already, as a draft: then nothing is chosen, only handed in. */
  draft: readonly KeptFile[] | null;
  /** Handed in already: `files` takes its place, or without any it is removed. */
  drop: KeptFile | null;
  onFiles: (files: NamedFile[]) => void;
  /** Opens the browser's own file picker; `place` is the file to take the place of, null for one more. */
  onPick: (place: number | null) => void;
  /** Sending has begun: what comes after can be made ready. */
  onSending: () => void;
  onSent: (sent: Sent) => void;
  /** SIKOLA keeps them, but they are not handed in. */
  onDraft: (files: readonly KeptFile[], elsewhere: boolean) => void;
  /** The files chosen here do not fit any more: go on with the draft that is on SIKOLA. */
  onUseDraft: (files: readonly KeptFile[]) => void;
  /** The draft is not there any more. */
  onGone: () => void;
  onClose: () => void;
}

export function HandInWindow({ item, now, gate, files, draft, drop, onFiles, onPick, onSending, onSent, onDraft, onUseDraft, onGone, onClose }: HandInWindowProps) {
  const { m, locale } = useI18n();
  const w = submitWords(locale);
  const { task } = item;
  const cmid = task.cmId!;
  const saved = draft !== null;
  const removing = drop !== null && files.length === 0;
  const shown: readonly KeptFile[] = draft ?? (removing ? [drop] : files);
  const [phase, setPhase] = useState<Phase>({ kind: 'look' });
  const [ready, setReady] = useState<Ready | null>(null);
  /** Whether `ready` still holds: a form is used up by one send. */
  const [fresh, setFresh] = useState(false);
  /** The statement the student ticked. Other words have to be ticked again. */
  const [agreedTo, setAgreedTo] = useState('');
  const [renaming, setRenaming] = useState<number | null>(null);
  /** What is on SIKOLA is there because a draft was asked for. */
  const [kept, setKept] = useState(false);
  const panel = useRef<HTMLDivElement>(null);
  const live = useRef(true);
  useEffect(() => {
    live.current = true;
    return () => {
      live.current = false;
    };
  }, []);

  // Only what this window has read itself: limits kept from earlier may have changed since.
  const rules = ready?.rules ?? null;
  // What SIKOLA has kept is past its limits already.
  const obstacle = saved || removing ? null : obstacleOf(files, rules, gate);
  // SIKOLA is asked once the files are such that they could go, and not again for another choice of files.
  const asks = phase.kind === 'look' && !fresh && obstacle === null;
  useEffect(() => {
    if (!asks) return;
    setPhase({ kind: 'checking' });
    void gate.read(cmid, { onStep: () => undefined, left: () => !live.current }).then((r) => {
      if (!live.current) return;
      // Taken away, or handed in, on SIKOLA in the meantime.
      if (saved && (r.kind === 'ready' ? r.rules.fileCount === 0 : r.problem === 'handed_in')) {
        onGone();
        return setPhase(r.kind === 'ready' ? { kind: 'problem', problem: 'not_saved' } : r);
      }
      if (drop && r.kind === 'ready') {
        const there = r.there?.length ?? 0;
        // Changed on SIKOLA in the meantime; and the last file is never taken away.
        if (!r.there?.some((f) => f.name === drop.name) || (removing && there < 2)) return setPhase({ kind: 'problem', problem: 'gone' });
        r = { ...r, rules: { ...r.rules, fileCount: r.rules.fileCount - 1 } };
      }
      if (r.kind === 'ready') {
        setReady(r);
        setFresh(true);
      }
      setPhase(r.kind === 'ready' ? { kind: 'look' } : r);
    });
    // Asked once for each time there is something to ask.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [asks, gate, cmid]);

  const answered = (r: Sending) => {
    if (r.kind === 'problem' && r.problem === 'draft') onDraft(shown, r.elsewhere === true);
    if (!live.current) return;
    if (r.kind === 'problem') return setPhase(r);
    const box = panel.current;
    onSent({ at: r.at, files, before: saved ? null : (ready?.there ?? null), from: box && { panel: box.getBoundingClientRect(), icons: [...box.querySelectorAll('.hand-file img')].map((i) => i.getBoundingClientRect()) } });
  };
  const watch = (keep: boolean): Watch => ({
    onStep: (step) => live.current && setPhase({ kind: 'sending', step, keep }),
  });
  const send = (keep: boolean) => {
    setKept(keep);
    setFresh(false);
    setPhase({ kind: 'sending', step: null, keep });
    onSending();
    void gate.send(cmid, files, { keep, agreed: agreedTo, drop: drop ? [drop.name] : [] }, watch(keep)).then(answered);
  };
  const finish = () => {
    setFresh(false);
    setPhase({ kind: 'sending', step: null, keep: false });
    onSending();
    void gate.finish(cmid, agreedTo, watch(false)).then(answered);
  };
  const checkAgain = ({ sent = [], gone }: Pick<Trouble, 'sent' | 'gone'>) => {
    setPhase({ kind: 'sending', step: { step: 'makingSure' }, keep: kept, asking: true });
    onSending();
    void gate.check(cmid, { sent, gone }, watch(kept)).then((r) => {
      // SIKOLA has answered that they never arrived, so they may be sent after all.
      if (r.kind === 'problem' && r.problem === 'not_saved') return live.current && setPhase({ kind: 'look' });
      answered(r);
    });
  };
  const change = (next: NamedFile[]) => {
    setRenaming(null);
    // Another choice of files answers what was wrong with the last one.
    setPhase({ kind: 'look' });
    onFiles(next);
  };

  const sending = phase.kind === 'sending' ? phase : null;
  const checking = phase.kind === 'checking' || asks;
  const problem = phase.kind === 'problem' ? phase.problem : checking || sending ? null : (obstacle?.problem ?? null);
  const trouble = phase.kind === 'problem' ? phase : null;
  const which = (trouble ? trouble.which : obstacle?.which) ?? shown.map((_, i) => i);
  /** Until when asking again does nothing; null when it may. */
  const over = useOver(trouble?.until ?? null);
  const waits = over ? null : (trouble?.until ?? null);
  const many = shown.length > 1;
  const confirms = problem === null && !checking && !sending;
  /** The draft on SIKOLA can be handed in from here. */
  const finishable = problem === 'draft' && !trouble?.elsewhere;
  const statement = confirms ? (ready?.rules.statement ?? '') : finishable ? (trouble?.statement ?? '') : '';
  const agreed = statement === '' || agreedTo === statement;
  const removable = many && !saved && (confirms || problem === 'too_many');
  const renamable = (confirms && !saved && !removing) || (problem !== null && ABOUT_NAMES.has(problem));
  const left = rules ? roomIn(rules, gate) : gate.maxFiles;
  const names = files.map((f) => f.name);

  /** Escape leaves the name first, then the window. */
  const leave = () => {
    if (sending) return;
    if (renaming === null) onClose();
    else setRenaming(null);
  };
  if (renaming !== null)
    return (
      <Frame title={w.rename} onLeave={leave}>
        <Rename key={renaming} names={names} place={renaming} w={w} cancel={() => setRenaming(null)} onDone={(name) => change(files.map((x, i) => (i === renaming ? { ...x, name } : x)))} />
      </Frame>
    );

  const title = sending ? (sending.asking ? (removing ? w.notSureRemoved : w.title.cut_off(shown.length)) : removing ? w.removing : sending.keep ? w.keeping : w.sending) : problem === 'draft' && kept ? w.draftKept : problem ? (removing && problem === 'failed' ? w.notRemoved : removing && problem === 'cut_off' ? w.notSureRemoved : w.title[problem](which.length)) : saved ? w.confirmDraft : removing ? w.confirmRemove : drop ? w.confirmReplace : w.confirm(files.length);
  const hint = sending
    ? w.stay
    : problem === 'failed' && waits !== null
    ? w.waits(clockIn(waits, timeZone, m, w.waitsAt))
    : drop && problem === 'failed'
    ? w.unchanged
    : drop && problem === 'cut_off'
    ? w.cutOffChange
    : problem === 'draft' && trouble?.elsewhere
    ? w.draftWaits
    : problem && w.hint[problem]({ count: shown.length, size: sizeLabel(problem === 'over_sulo' ? gate.maxBytes : (rules?.maxBytes ?? gate.maxBytes), m.intl), kinds: w.kinds(kindsOf(rules?.accepted ?? [])), room: left, bySulo: !rules || rules.maxFiles === null || rules.maxFiles - rules.fileCount > gate.maxFiles });

  return (
    <Frame title={title} onLeave={leave} busy={checking || sending !== null} panel={panel}>
      {hint && <p className="mt-2 text-[15.5px] leading-[21px] text-muted-foreground">{hint}</p>}

      {!(problem && NO_FILE.has(problem)) && shown.length > 0 && (
        <ul className="hand-files">
          {shown.map((f, i) => {
            if (!which.includes(i)) return null;
            const up = sending?.step?.step === 'file' ? sending.step.at - 1 : shown.length;
            return (
              <li key={`${i} ${f.name}`} className="hand-file">
                <FileIcon name={f.name} />
                <span className="min-w-0 flex-1">
                  <span className="block text-[15.5px] leading-[19px] font-semibold tracking-[-0.2px]">
                    <MiddleText>{f.name}</MiddleText>
                  </span>
                  <span className="mt-0.5 block text-[14px] leading-[17px] text-muted-foreground">{[kindOf(endingOf(f.name)), sizeLabel(f.size, m.intl)].filter(Boolean).join(', ')}</span>
                </span>
                {(renamable || removable) && (
                  <span className="flex shrink-0 items-center">
                    {renamable && (
                      <button type="button" className="hand-tool" aria-label={w.renameOf(f.name)} title={w.rename} onClick={() => setRenaming(i)}>
                        <EditIcon width={18} height={18} />
                      </button>
                    )}
                    {removable && (
                      <button type="button" className="hand-tool" aria-label={w.removeOf(f.name)} onClick={() => change(files.filter((_, at) => at !== i))}>
                        <CloseIcon width={18} height={18} />
                      </button>
                    )}
                    {confirms && !many && !saved && !removing && (
                      <button type="button" className="hand-change" onClick={() => onPick(i)}>
                        {w.change}
                      </button>
                    )}
                  </span>
                )}
                {/* How far this one is, while they go one after another. */}
                {sending && many && !saved && i < up && <DoneIcon width={24} height={24} className="shrink-0 text-[var(--green)]" role="img" aria-label={w.uploaded} aria-hidden={false} />}
                {sending && many && !saved && i === up && <span className="hand-ring" />}
              </li>
            );
          })}
        </ul>
      )}
      {confirms && !saved && !drop && gate.maxFiles > 1 && files.length < left && (
        <div className="mt-2 flex items-center justify-between gap-3">
          <button type="button" className="hand-add" onClick={() => onPick(null)}>
            <PlusIcon width={18} height={18} />
            {w.add}
          </button>
          {rules?.maxFiles != null && <span className="text-[14px] leading-[18px] text-muted-foreground">{w.room(left - files.length)}</span>}
        </div>
      )}

      {checking && (
        <div className="hand-facts" aria-hidden="true">
          {[300, 260, 180].map((width) => (
            <Bone key={width} w={width} h={12} mt={4} />
          ))}
        </div>
      )}
      {finishable && (
        <div className="hand-facts">
          <Fact tone="soon" icon={<LockIcon width={20} height={20} />}>{w.locks}</Fact>
          {statement !== '' && <Statement text={statement} agreed={agreed} onAgree={setAgreedTo} />}
        </div>
      )}
      {confirms && ready && (
        <div className="hand-facts kit-arrived">
          {!removing && (
            <Fact icon={<UploadIcon width={20} height={20} />}>
              {w.into} <strong>{task.name}</strong>, {item.courseName}
            </Fact>
          )}
          {drop && !removing && (
            <Fact icon={<EditIcon width={20} height={20} />}>
              {w.inPlaceOf} <strong>{drop.name}</strong>
            </Fact>
          )}
          {removing && <Fact icon={<CheckIcon width={20} height={20} />}>{w.othersStay(ready.rules.fileCount)}</Fact>}
          {removing ? null : ready.late || (task.dueAt !== null && task.dueAt <= now) ? (
            <Fact tone="late" icon={<ClockIcon width={20} height={20} />}>{w.late}</Fact>
          ) : (
            task.dueAt !== null && <Fact icon={<ClockIcon width={20} height={20} />}>{w.onTime(spanLabel(task.dueAt - now, m))}</Fact>
          )}
          {!saved && !removing && <Fact icon={<InfoIcon width={20} height={20} />}>{w.fits}</Fact>}
          {!saved && !drop && ready.rules.fileCount > 0 && <Fact icon={<PlusIcon width={20} height={20} />}>{w.beside(ready.rules.fileCount)}</Fact>}
          {ready.graded && <Fact tone="soon" icon={<InfoIcon width={20} height={20} />}>{w.graded}</Fact>}
          {(ready.rules.drafts || saved) && <Fact tone="soon" icon={<LockIcon width={20} height={20} />}>{w.locks}</Fact>}
          {ready.rules.drafts === null && !saved && <Fact icon={<LockIcon width={20} height={20} />}>{w.mayLock}</Fact>}
          {statement !== '' && <Statement text={statement} agreed={agreed} onAgree={setAgreedTo} />}
        </div>
      )}

      <div className="hand-buttons">
        {!sending && (
          <button type="button" className="kit-button" data-size="medium" onClick={onClose}>
            {problem === 'draft' ? w.later : problem && ELSEWHERE.has(problem) ? w.close : w.cancel}
          </button>
        )}
        {checking || sending ? (
          <span className="hand-busy" role="status">
            <span className="hand-ring" />
            {checking ? w.checking : removing ? (sending!.step?.step === 'makingSure' ? w.makingSureRemoved : w.removing) : stepWords(sending!, shown.length, w)}
          </span>
        ) : (
          way()
        )}
      </div>
    </Frame>
  );

  /** The ways on, the likeliest last and in orange. */
  function way(): ReactNode {
    const main = { type: 'button', className: 'kit-button', 'data-kind': 'main', 'data-size': 'medium' } as const;
    const soft = { ...main, 'data-kind': undefined } as const;
    // The window stays, so what to do next is still there on the way back.
    const sikola = (label: string, kind?: 'main') => (
      <a className="kit-button" data-kind={kind} data-size="medium" href={task.url} target="_blank" rel="noopener noreferrer">
        {label}
        <ExternalIcon />
      </a>
    );
    if (problem === null)
      return (
        <>
          {ready?.rules.drafts && !saved && (
            <button {...soft} onClick={() => send(true)}>
              {w.saveDraft}
            </button>
          )}
          <button {...main} disabled={!agreed} onClick={() => (saved ? finish() : send(false))}>
            {removing ? w.removeNow : w.send}
          </button>
        </>
      );
    // What is fine need not be chosen all over again.
    const otherFile = (look: typeof main | typeof soft) =>
      which.length < files.length ? (
        <button {...look} onClick={() => change(files.filter((_, i) => !which.includes(i)))}>
          {w.without(which.length)}
        </button>
      ) : (
        <button {...look} onClick={() => onPick(0)}>
          {w.otherFile}
        </button>
      );
    if (trouble?.sent)
      return waits !== null ? (
        sikola(w.check, 'main')
      ) : (
        <>
          {sikola(w.check)}
          <button {...main} onClick={() => checkAgain(trouble)}>
            {w.checkAgain}
          </button>
        </>
      );
    if (TO_CHECK.has(problem) || (problem === 'draft' && !finishable)) return sikola(w.check, 'main');
    // Full with a draft: that draft can still be handed in from here.
    if (problem === 'full' && ready?.rules.drafts && ready.there?.length)
      return (
        <>
          {sikola(w.openSikola)}
          <button {...main} onClick={() => onUseDraft(ready.there!)}>
            {w.finishDraft}
          </button>
        </>
      );
    if (ELSEWHERE.has(problem)) return sikola(w.openSikola);
    switch (problem) {
      case 'draft':
        return <button {...main} disabled={!agreed} onClick={finish}>{w.sendNow}</button>;
      case 'failed':
        return (
          <button
            {...main}
            disabled={waits !== null}
            onClick={() => {
              setFresh(false);
              setPhase({ kind: 'look' });
            }}
          >
            {w.tryAgain}
          </button>
        );
      // The crosses beside them are the way on.
      case 'too_many':
        return null;
      case 'bad_name':
      case 'same_name':
      case 'exists':
        // With several, each is renamed from its own line.
        return which.length > 1 ? (
          otherFile(main)
        ) : (
          <>
            {otherFile(soft)}
            <button {...main} onClick={() => setRenaming(which[0]!)}>{w.rename}</button>
          </>
        );
      case 'over_sulo':
        return (
          <>
            {sikola(w.openSikola)}
            {otherFile(main)}
          </>
        );
      default:
        return otherFile(main);
    }
  }
}

function stepWords({ step, keep }: { step: SendingStep | null; keep: boolean }, count: number, w: Ext2SubmitWords): string {
  if (step?.step === 'makingSure') return w.makingSure;
  if (keep && (count === 1 || step?.step === 'saving')) return w.keeping;
  return step?.step === 'saving' ? w.saving : step?.step === 'file' && count > 1 ? w.sendingOf(step.at, count) : w.sending;
}

export function Frame({ title, onLeave, busy, panel, children }: { title: string; onLeave: () => void; busy?: boolean; panel?: RefObject<HTMLDivElement | null>; children: ReactNode }) {
  return (
    <AlertDialog open onOpenChange={(open) => !open && onLeave()}>
      <AlertDialogContent ref={panel} className="max-w-[480px] p-[30px]" aria-describedby={undefined} aria-busy={busy || undefined}>
        <AlertDialogTitle className="text-[25px] leading-[30px] tracking-[-0.8px]" aria-live="polite">
          {title}
        </AlertDialogTitle>
        {children}
      </AlertDialogContent>
    </AlertDialog>
  );
}

export function Fact({ icon, tone, children }: { icon: ReactNode; tone?: 'late' | 'soon'; children: ReactNode }) {
  return (
    <p className="hand-fact" data-tone={tone}>
      {icon}
      <span>{children}</span>
    </p>
  );
}

/** SIKOLA's own words, for the student alone to agree to. */
function Statement({ text, agreed, onAgree }: { text: string; agreed: boolean; onAgree: (to: string) => void }) {
  const toggle = () => onAgree(agreed ? '' : text);
  return (
    <div className="hand-statement">
      <button type="button" role="checkbox" aria-checked={agreed} aria-labelledby="hand-statement" className={`kit-check ${agreed ? 'kit-ticked' : ''}`} onClick={toggle}>
        {agreed && <CheckIcon width={14} height={14} />}
      </button>
      <span id="hand-statement" className="cursor-default" onClick={toggle}>
        {text}
      </span>
    </div>
  );
}

/** Another name for one file. Its ending stands behind the field and stays, because the lecturer's limits go by it. */
function Rename({ names, place, w, cancel, onDone }: { names: readonly string[]; place: number; w: Ext2SubmitWords; cancel: () => void; onDone: (name: string) => void }) {
  const [text, setText] = useState(() => nameWithoutEnding(names[place]!));
  const field = useRef<HTMLInputElement>(null);
  // Selected at first, so a new name can be typed straight over it.
  useEffect(() => field.current?.select(), []);
  const problem = nameProblem(names, place, text);
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        if (problem === null) onDone(renamed(names[place]!, text));
      }}
    >
      <label className="hand-name">
        <FileIcon name={names[place]!} size={32} />
        <input ref={field} autoFocus aria-label={w.rename} aria-describedby="hand-name-hint" value={text} onChange={(e) => setText(e.target.value)} />
        <span className="text-muted-foreground">{endingOf(names[place]!)}</span>
      </label>
      <p id="hand-name-hint" role="status" className="mt-2.5 text-[15px] leading-5 text-muted-foreground">
        {problem === null || text.trim() === '' ? w.nameHint : problem === 'same_name' ? w.nameTaken : w.nameBad}
      </p>
      <div className="hand-buttons">
        <button type="button" className="kit-button" data-size="medium" onClick={cancel}>
          {w.cancel}
        </button>
        <button type="submit" className="kit-button" data-kind="main" data-size="medium" disabled={problem !== null}>
          {w.useName}
        </button>
      </div>
    </form>
  );
}
