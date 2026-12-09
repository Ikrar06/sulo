import { useRef, useState } from 'react';
import { useI18n } from '../i18n';
import { ExternalIcon } from '../icons';
import { Button } from '../ui/button';
import { sikolaWriteWords } from '@sulo/core/i18n/sikola-write';
import { checkFile, type FileCheck } from '@sulo/core/write/submission-form';
import type { DashMessages } from '@sulo/core/i18n/dashboard';
import type { PrepareResult, SubmitResult } from '@sulo/core/write/submit';

/** "Kumpulkan dari Sulo": the page reads the form, then sends the file; both are one tap of the user's own. */
export interface TaskSubmitActions {
  prepare: (cmid: number) => Promise<PrepareResult>;
  send: (cmid: number, file: File) => Promise<SubmitResult>;
  /** The largest file this surface can carry (a browser message is capped below SIKOLA's limit). */
  maxBytes: number;
}

type Phase =
  | { kind: 'idle' }
  | { kind: 'reading' }
  | { kind: 'confirm'; file: File }
  | { kind: 'sending'; file: File }
  | { kind: 'done'; result: Exclude<SubmitResult['kind'], 'refused_file'> | Exclude<FileCheck, 'ok'> };

const sizeLabel = (bytes: number, locale: string): string => {
  const mb = bytes / (1024 * 1024);
  return mb >= 1
    ? `${new Intl.NumberFormat(locale, { maximumFractionDigits: 1 }).format(mb)} MB`
    : `${new Intl.NumberFormat(locale, { maximumFractionDigits: 0 }).format(Math.max(1, bytes / 1024))} KB`;
};

export function SubmitSection({ cmid, url, d, actions }: { cmid: number; url: string; d: DashMessages; actions: TaskSubmitActions }) {
  const { locale } = useI18n();
  const w = sikolaWriteWords(locale);
  const input = useRef<HTMLInputElement>(null);
  const [phase, setPhase] = useState<Phase>({ kind: 'idle' });

  const picked = async (file: File | undefined) => {
    if (input.current) input.current.value = '';
    if (!file) return;
    setPhase({ kind: 'reading' });
    const form = await actions.prepare(cmid);
    if (form.kind !== 'ready') return setPhase({ kind: 'done', result: form.kind });
    const check = file.size > actions.maxBytes ? 'too_big' : checkFile(form.form, { name: file.name, size: file.size });
    setPhase(check === 'ok' ? { kind: 'confirm', file } : { kind: 'done', result: check });
  };

  const send = async (file: File) => {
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
  const offerSikola = phase.kind === 'done' && phase.result !== 'exists' && phase.result !== 'empty';

  return (
    <div className="space-y-2">
      <p className="text-[14px] font-semibold">{w.submit}</p>
      {phase.kind === 'idle' && <p className="text-[12px] text-muted-foreground">{w.submitHelp}</p>}
      {(phase.kind === 'reading' || phase.kind === 'sending') && (
        <p role="status" className="text-[12px] text-muted-foreground">
          {phase.kind === 'reading' ? w.submitReading : w.submitSending}
        </p>
      )}
      {phase.kind === 'confirm' && (
        <div className="space-y-1">
          <p className="text-[14px] [overflow-wrap:anywhere]">{w.submitConfirm(phase.file.name, sizeLabel(phase.file.size, locale))}</p>
          <p className="text-[12px] text-muted-foreground">{w.submitNote}</p>
        </div>
      )}
      {message && (
        <p role="status" className="text-[14px] text-muted-foreground">
          {message}
        </p>
      )}
      <input ref={input} type="file" className="hidden" onChange={(e) => void picked(e.target.files?.[0])} />
      <div className="flex flex-wrap items-center gap-2">
        {phase.kind === 'confirm' ? (
          <>
            <Button className="h-9" onClick={() => void send(phase.file)}>
              {w.submitSend}
            </Button>
            <Button variant="ghost" className="h-9" onClick={() => setPhase({ kind: 'idle' })}>
              {d.common.cancel}
            </Button>
          </>
        ) : (
          <Button variant="outline" className="h-9" disabled={phase.kind === 'reading' || phase.kind === 'sending'} onClick={() => input.current?.click()}>
            {w.submitPick}
          </Button>
        )}
        {offerSikola && (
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
