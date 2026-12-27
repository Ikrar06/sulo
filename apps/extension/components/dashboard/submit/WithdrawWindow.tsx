// Asked before everything that is handed in to a task is taken back (owner decision, 27 Dec 2026): what goes, and
// until when it can be handed in again. It is never done twice by itself.

import { useEffect, useRef, useState } from 'react';
import { FileIcon } from '@/components/kit/FileIcon';
import { ClockIcon, ExternalIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import type { UnixSeconds } from '@sulo/core/types';
import type { KeptFile } from '@sulo/core/view/hand-in-record';
import { inSentence, momentLabel } from '@sulo/core/view/task-words';
import type { WithdrawAnswer } from '@sulo/core/write/withdraw';
import { useI18n } from '@sulo/ui/i18n';
import { timeZone } from '../data';
import { useTaskWords } from '../tasks/words';
import type { HandInGate } from './gate';
import { Fact, Frame } from './HandInWindow';

type Trouble = Exclude<WithdrawAnswer, 'withdrawn'>;

export interface WithdrawWindowProps {
  item: TaskItem;
  now: UnixSeconds;
  gate: HandInGate;
  /** As far as Sulo knows them. */
  files: readonly KeptFile[];
  onWithdrawn: () => void;
  onClose: () => void;
}

export function WithdrawWindow({ item: { task }, now, gate, files, onWithdrawn, onClose }: WithdrawWindowProps) {
  const { m, locale } = useI18n();
  const { w: tasks } = useTaskWords();
  const w = submitWords(locale).withdraw;
  const [busy, setBusy] = useState(false);
  const [trouble, setTrouble] = useState<Trouble | null>(null);
  const live = useRef(true);
  useEffect(() => {
    live.current = true;
    return () => void (live.current = false);
  }, []);

  /** `look`: only asks SIKOLA how it stands. */
  const run = (look: boolean) => {
    setBusy(true);
    void gate.withdraw(task.cmId!, look).then((answer) => {
      // Said to the page also when this window is gone.
      if (answer === 'withdrawn') return onWithdrawn();
      if (!live.current) return;
      setBusy(false);
      setTrouble(answer);
    });
  };
  const leave = () => busy || onClose();

  return (
    <Frame title={busy ? w.busy : trouble ? w.title[trouble] : w.ask} onLeave={leave} busy={busy}>
      <p className="mt-2 text-[15.5px] leading-[21px] text-muted-foreground">{busy ? submitWords(locale).stay : trouble ? w.hint[trouble] : w.askHint}</p>
      {!busy && !trouble && (
        <>
          {files.length > 0 && (
            <ul className="hand-files">
              {files.map((f) => (
                <li key={f.name} className="hand-file">
                  <FileIcon name={f.name} />
                  <span className="min-w-0 flex-1 text-[15.5px] leading-[19px] font-semibold tracking-[-0.2px]">
                    <MiddleText>{f.name}</MiddleText>
                  </span>
                </li>
              ))}
            </ul>
          )}
          {task.dueAt !== null && (
            <div className="hand-facts">
              <Fact tone="soon" icon={<ClockIcon width={20} height={20} />}>
                {w.again} <strong>{inSentence(momentLabel(task.dueAt, now, timeZone, m, tasks))}</strong>
              </Fact>
            </div>
          )}
        </>
      )}
      <div className="hand-buttons">
        {busy ? (
          <span className="hand-busy" role="status">
            <span className="hand-ring" />
            {w.busy}
          </span>
        ) : (
          <>
            <button type="button" className="kit-button" data-size="medium" onClick={onClose}>
              {trouble ? submitWords(locale).close : w.keep}
            </button>
            {trouble && trouble !== 'failed' && (
              <a className="kit-button" data-kind={trouble === 'cut_off' ? undefined : 'main'} data-size="medium" href={task.url} target="_blank" rel="noopener noreferrer">
                {tasks.openOnSikola}
                <ExternalIcon />
              </a>
            )}
            {(trouble === null || trouble === 'failed' || trouble === 'cut_off') && (
              <button type="button" className="kit-button" data-kind="main" data-size="medium" onClick={() => run(trouble === 'cut_off')}>
                {trouble === null ? w.now : trouble === 'failed' ? w.retry : w.look}
              </button>
            )}
          </>
        )}
      </div>
    </Frame>
  );
}
