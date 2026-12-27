// "Laporkan masalah": the whole text is on screen before anything is copied; the form then opens in a
// new tab, and the student pastes it there. Sulo itself sends nothing.

import { useEffect, useState } from 'react';
import { browser } from 'wxt/browser';
import { Window, WindowButtons } from '@/components/kit/Window';
import { formatAgo } from '@sulo/core/format/time';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';
import { FEEDBACK_FORM_URL } from '@sulo/core/links';
import { neosiaStatus } from '@sulo/core/neosia/view';
import { readTechLog } from '@sulo/core/net/tech-log';
import { readShownLog } from '@sulo/core/reminders/shown-log';
import { readSyncStatus } from '@sulo/core/storage';
import { problemReport, type AccountId } from '@sulo/core/view/you-page';
import { AlertDialogCancel } from '@sulo/ui/ui/alert-dialog';
import { useI18n } from '@sulo/ui/i18n';
import { useToast } from '@sulo/ui/ui/toast';
import { local, type DashboardActions, type DashboardData } from '../data';

export function ReportWindow({ w, data, actions, onClose }: { w: Ext2YouWords; data: DashboardData; actions: DashboardActions; onClose: () => void }) {
  const { m } = useI18n();
  const toast = useToast();
  const t = w.reportWindow;
  const [text, setText] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let alive = true;
    void Promise.all([readTechLog(local), readSyncStatus(local), readShownLog(local)]).then(([log, status, notifications]) => {
      if (!alive) return;
      const { lastSyncAt } = data.view;
      const neosia = data.neosia.module.enabled;
      const accounts: AccountId[] = [];
      if (data.user !== null && data.view.onboarded) accounts.push('sikola');
      if (neosia) accounts.push('neosia');
      if (data.sipakamase.module.enabled) accounts.push('sipakamase');
      setText(
        problemReport(
          {
            version: browser.runtime.getManifest().version,
            userAgent: navigator.userAgent,
            lastSyncAt,
            lastAttemptAt: status.lastAttemptAt,
            lastOutcome: status.lastOutcome,
            log,
            neosia: { enabled: neosia, lastSeenAt: neosiaStatus(data.neosia.snapshots).lastSeenAt },
            notifications,
            ago: lastSyncAt === null ? null : formatAgo(lastSyncAt, data.now, m),
            accounts,
          },
          t,
        ),
      );
    });
    return () => {
      alive = false;
    };
    // The report is of the moment the window was opened; it does not change while it is being read.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(text ?? '');
    } catch {
      setFailed(true);
      return;
    }
    onClose();
    toast.show({ message: t.copied });
    actions.openTab(FEEDBACK_FORM_URL);
  };

  return (
    <Window title={w.report} text={t.text} onClose={onClose}>
      {/* It scrolls, so the keyboard has to reach it. */}
      <pre className="you-report" tabIndex={0} aria-label={w.report}>
        {text}
      </pre>
      {failed && (
        <p role="status" className="you-window-text mt-3">
          {t.failed}
        </p>
      )}
      <WindowButtons>
        <AlertDialogCancel asChild>
          <button type="button" className="kit-button" data-size="medium">
            {w.cancel}
          </button>
        </AlertDialogCancel>
        <button type="button" className="kit-button" data-kind="main" data-size="medium" disabled={text === null} onClick={() => void copy()}>
          {t.copy}
        </button>
      </WindowButtons>
    </Window>
  );
}
