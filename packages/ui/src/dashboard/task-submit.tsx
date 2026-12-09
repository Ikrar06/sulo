import { useEffect, useRef, useState, type ChangeEvent, type ReactNode } from 'react';
import { useI18n } from '../i18n';
import { AlertIcon, ClockIcon, ExternalIcon } from '../icons';
import { Button } from '../ui/button';
import { sikolaWriteWords } from '@sulo/core/i18n/sikola-write';
import { checkFile, type FileCheck } from '@sulo/core/write/submission-form';
import type { DashMessages } from '@sulo/core/i18n/dashboard';
import type { PrepareResult, SubmitFacts, SubmitResult } from '@sulo/core/write/submit';

/** "Kumpulkan dari Sulo": the page reads the form, then sends the file; both are one tap of the user's own. */
export interface TaskSubmitActions {
  prepare: (cmid: number) => Promise<PrepareResult>;
  send: (cmid: number, file: File) => Promise<SubmitResult>;
  /** The largest file this surface can carry (a browser message is capped below SIKOLA's limit). */
  maxBytes: number;
  /** A send to this assignment that never came back (the app closed mid-way): told once, until dismissed. */
  interrupted?: (cmid: number) => Promise<boolean>;
  dismissInterrupted?: (cmid: number) => Promise<void>;
}

type Phase =
  | { kind: 'idle' }
  | { kind: 'reading' }
  | { kind: 'confirm'; file: File; facts: SubmitFacts }
  | { kind: 'sending'; file: File }
  | { kind: 'done'; result: Exclude<SubmitResult['kind'], 'refused_file'> | Exclude<FileCheck, 'ok'> };

const sizeLabel = (bytes: number, locale: string): string => {
  const mb = bytes / (1024 * 1024);
  return mb >= 1
    ? `${new Intl.NumberFormat(locale, { maximumFractionDigits: 1 }).format(mb)} MB`
    : `${new Intl.NumberFormat(locale, { maximumFractionDigits: 0 }).format(Math.max(1, bytes / 1024))} KB`;
};

/**
 * The flow of "Kumpulkan", the same on the dashboard and the phone: pick a file, read the form (so the
 * file is checked against the assignment before anything is sent), confirm, send, one line of outcome.
 */
export function useTaskSubmit(cmid: number, actions: TaskSubmitActions) {
  const { locale } = useI18n();
  const w = sikolaWriteWords(locale);
  const input = useRef<HTMLInputElement>(null);
  const [phase, setPhase] = useState<Phase>({ kind: 'idle' });
  const [cutOff, setCutOff] = useState(false);

  useEffect(() => {
    let live = true;
    void actions.interrupted?.(cmid).then((v) => live && setCutOff(v)).catch(() => undefined);
    return () => {
      live = false;
    };
    // The check runs once per assignment opened; the actions object is rebuilt on every render.
  }, [cmid]);

  const dismissCutOff = () => {
    setCutOff(false);
    void actions.dismissInterrupted?.(cmid).catch(() => undefined);
  };

  const picked = async (file: File | undefined) => {
    if (input.current) input.current.value = '';
    if (!file) return;
    if (cutOff) dismissCutOff();
    setPhase({ kind: 'reading' });
    const form = await actions.prepare(cmid);
    if (form.kind !== 'ready') return setPhase({ kind: 'done', result: form.kind });
    const check = file.size > actions.maxBytes ? 'too_big' : checkFile(form.form, { name: file.name, size: file.size });
    setPhase(check === 'ok' ? { kind: 'confirm', file, facts: form.facts ?? { graded: false, late: false } } : { kind: 'done', result: check });
  };

  const send = async () => {
    if (phase.kind !== 'confirm') return;
    const file = phase.file;
    setPhase({ kind: 'sending', file });
    const result = await actions.send(cmid, file);
    setPhase({ kind: 'done', result: result.kind === 'refused_file' ? result.check : result.kind });
  };

  const message =
    phase.kind === 'done'
      ? {
          submitted: w.submitDone,
          exists: w.submitExists,
          too_big: w.submitTooBig,
          wrong_type: w.submitWrongType,
          too_many: w.submitTooMany,
          empty: w.submitEmpty,
          not_saved: w.submitNotSaved,
          closed: w.submitClosed,
          unsupported: w.submitUnsupported,
          failed: w.submitFailed,
        }[phase.result]
      : null;

  return {
    w,
    phase,
    busy: phase.kind === 'reading' || phase.kind === 'sending',
    /** The hidden file input; `pick` opens it. */
    input: { ref: input, type: 'file' as const, className: 'hidden', onChange: (e: ChangeEvent<HTMLInputElement>) => void picked(e.target.files?.[0]) },
    pick: () => input.current?.click(),
    send: () => void send(),
    cancel: () => setPhase({ kind: 'idle' }),
    status: phase.kind === 'reading' ? w.submitReading : phase.kind === 'sending' ? w.submitSending : null,
    confirm: phase.kind === 'confirm' ? w.submitConfirm(phase.file.name, sizeLabel(phase.file.size, locale)) : null,
    /** What the student should know before sending (live test, 9 Dec 2026): already graded, past its due time. */
    facts: phase.kind === 'confirm' ? phase.facts : null,
    message,
    offerSikola: (phase.kind === 'done' && phase.result !== 'exists' && phase.result !== 'empty') || (phase.kind === 'idle' && cutOff),
    /** The line about a send cut off earlier, while nothing else is happening. */
    cutOff: phase.kind === 'idle' && cutOff,
    dismissCutOff,
  };
}

/** One status line per fact: a line icon in a status color and the text, no box (docs/UI.md). */
export function SubmitWarnings({ facts, className }: { facts: SubmitFacts | null; className: string }) {
  const { locale } = useI18n();
  const w = sikolaWriteWords(locale);
  if (!facts) return null;
  const line = (icon: ReactNode, text: string) => (
    <p className={`flex items-start gap-2 ${className}`}>
      {icon}
      <span className="min-w-0 flex-1">{text}</span>
    </p>
  );
  return (
    <>
      {facts.graded && line(<AlertIcon aria-hidden="true" className="size-4 shrink-0 text-urgency-soon" />, w.submitGraded)}
      {facts.late && line(<ClockIcon aria-hidden="true" className="size-4 shrink-0 text-urgency-overdue" />, w.submitLate)}
    </>
  );
}

/** A send cut off earlier: one status line with its own dismiss, no box. */
export function SubmitCutOff({ show, onDismiss, className }: { show: boolean; onDismiss: () => void; className: string }) {
  const { locale } = useI18n();
  const w = sikolaWriteWords(locale);
  if (!show) return null;
  return (
    <p role="status" className={`flex items-start gap-2 ${className}`}>
      <AlertIcon aria-hidden="true" className="size-4 shrink-0 text-status-stale" />
      <span className="min-w-0 flex-1">{w.submitCutOff}</span>
      <button type="button" onClick={onDismiss} className="shrink-0 rounded-sm font-medium underline-offset-2 outline-none hover:underline focus-ring:ring-2 focus-ring:ring-focus">
        {w.submitDismiss}
      </button>
    </p>
  );
}

export function SubmitSection({ cmid, url, d, actions }: { cmid: number; url: string; d: DashMessages; actions: TaskSubmitActions }) {
  const s = useTaskSubmit(cmid, actions);
  const w = s.w;
  return (
    <div className="space-y-2">
      <p className="text-[14px] font-semibold">{w.submit}</p>
      {s.phase.kind === 'idle' && <p className="text-[12px] text-muted-foreground">{w.submitHelp}</p>}
      <SubmitCutOff show={s.cutOff} onDismiss={s.dismissCutOff} className="text-[12px]" />
      {s.status && (
        <p role="status" className="text-[12px] text-muted-foreground">
          {s.status}
        </p>
      )}
      {s.confirm && (
        <div className="space-y-1">
          <p className="text-[14px] [overflow-wrap:anywhere]">{s.confirm}</p>
          <SubmitWarnings facts={s.facts} className="text-[12px]" />
          <p className="text-[12px] text-muted-foreground">{w.submitNote}</p>
        </div>
      )}
      {s.message && (
        <p role="status" className="text-[14px] text-muted-foreground">
          {s.message}
        </p>
      )}
      <input {...s.input} />
      <div className="flex flex-wrap items-center gap-2">
        {s.confirm ? (
          <>
            <Button className="h-9" onClick={s.send}>
              {w.submitSend}
            </Button>
            <Button variant="ghost" className="h-9" onClick={s.cancel}>
              {d.common.cancel}
            </Button>
          </>
        ) : (
          <Button variant="outline" className="h-9" disabled={s.busy} onClick={s.pick}>
            {w.submitPick}
          </Button>
        )}
        {s.offerSikola && (
          <Button variant="outline" className="h-9" asChild>
            <a href={url} target="_blank" rel="noopener noreferrer">
              <ExternalIcon className="size-4" />
              {d.common.openInSikola}
            </a>
          </Button>
        )}
      </div>
    </div>
  );
}
