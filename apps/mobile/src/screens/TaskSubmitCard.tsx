// "Kumpulkan" in a task's details (owner decision 9 Dec 2026): pick one file, Sulo reads the assignment's
// form on SIKOLA and checks the file against it, the user confirms, the file goes in beside what is already
// there (core write/submit.ts, natively checked again by SikolaSubmit). Only for an assignment, only while
// the maintainer has the submit switch on. Sulo never presses "Kirim untuk dinilai".

import { mobileDash } from '@sulo/core/i18n/mobile';
import { clearSubmitInterrupted, MESSAGE_FILE_MAX_BYTES, submitInterrupted } from '@sulo/core/write/submit-current';
import { SubmitCutOff, SubmitWarnings, useTaskSubmit, type TaskSubmitActions } from '@sulo/ui/dashboard/task-submit';
import { useI18n } from '@sulo/ui/i18n';
import { ExternalIcon } from '@sulo/ui/icons';
import { Card } from '@sulo/ui/mobile/cards';
import { PillButton } from '@sulo/ui/mobile/controls';
import { useMemo } from 'react';
import { useMobileData } from '../shell/data';
import { submitPrepare, submitSend } from '../sikola-write';

export function TaskSubmitCard({ cmid, url }: { cmid: number; url: string }) {
  const { locale } = useI18n();
  const d = mobileDash(locale);
  const { actions, platform } = useMobileData();
  // The bridge to the native side carries the file as text, so the same cap as a browser message.
  const submit = useMemo<TaskSubmitActions>(
    () => ({
      prepare: (id) => submitPrepare(platform, id),
      send: (id, file) => submitSend(platform, id, file),
      maxBytes: MESSAGE_FILE_MAX_BYTES,
      interrupted: (id) => submitInterrupted(platform.store, id),
      dismissInterrupted: (id) => clearSubmitInterrupted(platform.store, id),
    }),
    [platform],
  );
  const s = useTaskSubmit(cmid, submit);
  const w = s.w;

  return (
    <Card>
      <h3 className="text-m15 font-semibold">{w.submit}</h3>
      {s.phase.kind === 'idle' && <p className="mt-1 text-m13 text-muted-foreground">{w.submitHelp}</p>}
      <SubmitCutOff show={s.cutOff} onDismiss={s.dismissCutOff} className="mt-2 text-m13" />
      {s.status && (
        <p role="status" className="mt-1 text-m13 text-muted-foreground">
          {s.status}
        </p>
      )}
      {s.confirm && (
        <>
          <p className="mt-1 text-m15 [overflow-wrap:anywhere]">{s.confirm}</p>
          <SubmitWarnings facts={s.facts} className="mt-2 text-m13" />
          <p className="mt-2 text-m13 text-muted-foreground">{w.submitNote}</p>
        </>
      )}
      {s.message && (
        <p role="status" className="m-data-in mt-1 text-m13 text-muted-foreground">
          {s.message}
        </p>
      )}
      <input {...s.input} />
      <div className="mt-3 flex flex-wrap gap-2">
        {s.confirm ? (
          <>
            <PillButton small kind="primary" onPress={s.send}>
              {w.submitSend}
            </PillButton>
            <PillButton small onPress={s.cancel}>
              {d.common.cancel}
            </PillButton>
          </>
        ) : (
          <PillButton small disabled={s.busy} onPress={s.pick}>
            {w.submitPick}
          </PillButton>
        )}
        {s.offerSikola && (
          <PillButton small icon={ExternalIcon} onPress={() => actions.openExternal(url)}>
            {d.common.openInSikola}
          </PillButton>
        )}
      </div>
    </Card>
  );
}
