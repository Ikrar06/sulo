// One connected account: what Sulo reads from it, its few settings, and "Putuskan", which asks first in
// the same window. Disconnecting SIKOLA is deleting everything: all of it hangs on that account.

import { useState } from 'react';
import { ChevronDownIcon } from '@/components/kit/icons';
import { QuestionButtons, Window, WindowButtons } from '@/components/kit/Window';
import { useWatch } from '@/components/use-watch';
import { formatAgo } from '@sulo/core/format/time';
import type { Locale } from '@sulo/core/i18n';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';
import { parseLoadChoice } from '@sulo/core/mkpk/load';
import { neosiaStatus, SKS_TARGET_MAX, SKS_TARGET_MIN } from '@sulo/core/neosia/view';
import { completion, sourceStatuses } from '@sulo/core/neosia/sources';
import { SIPAKAMASE_PAGES } from '@sulo/core/sipakamase/allowlist';
import { lastReadAt } from '@sulo/core/sipakamase/store';
import type { UnixSeconds } from '@sulo/core/types';
import { ACCOUNT_NAMES, type AccountId } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { useToast } from '@sulo/ui/ui/toast';
import type { DashboardActions, DashboardData } from '../data';
import { NeosiaChecklist } from '../NeosiaChecklist';
import { Row, SwitchRow } from './parts';

export interface AccountWindowProps {
  account: AccountId;
  w: Ext2YouWords;
  locale: Locale;
  data: DashboardData;
  actions: DashboardActions;
  dateOf: (at: UnixSeconds) => string;
  onClose: () => void;
}

export function AccountWindow({ account, w, data, actions, dateOf, onClose }: AccountWindowProps) {
  const { m } = useI18n();
  const toast = useToast();
  const [asking, setAsking] = useState(false);
  const [busy, setBusy] = useState(false);
  const name = ACCOUNT_NAMES[account];
  const t = w.window;

  const disconnect = async () => {
    setBusy(true);
    if (account === 'sikola') {
      await actions.send({ type: 'data/wipeAll' });
      window.close();
      return;
    }
    await actions.send({ type: account === 'neosia' ? 'neosia/disable' : 'sipakamase/disable' });
    onClose();
    toast.show({ message: t.disconnected(name) });
  };

  if (asking)
    return (
      <Window title={t.disconnectTitle(name)} text={t.disconnectText[account]} onClose={onClose}>
        <QuestionButtons cancel={w.cancel} confirm={t.disconnectNow} busy={busy} onCancel={() => setAsking(false)} onConfirm={() => void disconnect()} />
      </Window>
    );

  const readAt = account === 'neosia' ? neosiaStatus(data.neosia.snapshots).lastSeenAt : account === 'sipakamase' && data.sipakamase.data ? lastReadAt(data.sipakamase.data) : null;
  const when = account === 'sikola' ? (data.view.lastSyncAt === null ? null : t.updated(formatAgo(data.view.lastSyncAt, data.now, m))) : readAt === null ? null : t.lastData(dateOf(readAt));
  return (
    <Window title={name} text={t.status(when)} onClose={onClose}>
      <div className="mt-3">
        {account === 'sikola' && <WatchRow w={w} />}
        {account === 'neosia' && <NeosiaFields w={w} data={data} actions={actions} />}
        {account === 'sipakamase' && <SwitchRow title={t.mkpk} hint={t.mkpkLine} on={data.prefs.mkpkReminders} onChange={(mkpkReminders) => void actions.setPrefs({ mkpkReminders })} />}
      </div>
      <p className="you-window-title">{t.reads}</p>
      <p className="you-window-text">{t.readsText[account]}</p>
      {account === 'sipakamase' && (
        <>
          <p className="you-window-text mt-2">{t.browserClosed}</p>
          <a href={SIPAKAMASE_PAGES.kegiatan} target="_blank" rel="noopener noreferrer" className="you-text-link mt-2">
            {t.openSite}
          </a>
        </>
      )}
      <WindowButtons
        start={
          <button type="button" className="kit-button -ml-4" data-kind="plain" data-tone="danger" data-size="medium" onClick={() => setAsking(true)}>
            {t.disconnect(name)}
          </button>
        }
      >
        <button type="button" autoFocus className="kit-button" data-size="medium" onClick={onClose}>
          {w.done}
        </button>
      </WindowButtons>
    </Window>
  );
}

export function WatchRow({ w, id }: { w: Ext2YouWords; id?: string }) {
  const watch = useWatch();
  return <SwitchRow id={id} title={w.remind.watch} hint={watch?.stopped ? w.remind.watchStopped : w.remind.watchLine} on={watch?.chosen ?? false} disabled={watch?.stopped ?? false} onChange={(on) => watch?.set(on)} />;
}

function NeosiaFields({ w, data, actions }: { w: Ext2YouWords; data: DashboardData; actions: DashboardActions }) {
  const t = w.window;
  const { prefs, neosia, now } = data;
  const [target, setTarget] = useState(String(prefs.sksTarget));
  const valid = (text: string) => /^\d{3}$/.test(text) && Number(text) >= SKS_TARGET_MIN && Number(text) <= SKS_TARGET_MAX;
  const [missing] = useState(() => !completion(sourceStatuses(neosia.snapshots)).complete);
  return (
    <>
      <Row title={t.target} hint={t.targetHint}>
        {(label) => (
          <span className="flex items-center gap-2 text-[15px] text-muted-foreground">
            <input
              aria-labelledby={label}
              aria-invalid={!valid(target)}
              inputMode="numeric"
              maxLength={3}
              className="kit-field you-credits tabular-nums"
              value={target}
              onChange={(e) => {
                setTarget(e.target.value);
                if (valid(e.target.value)) void actions.setPrefs({ sksTarget: Number(e.target.value) });
              }}
              onBlur={() => !valid(target) && setTarget(String(prefs.sksTarget))}
            />
            {t.credits}
          </span>
        )}
      </Row>
      <Row title={t.load}>
        {(label) => (
          <Select value={prefs.mkpkLoad === null ? 'unset' : String(prefs.mkpkLoad)} onValueChange={(v) => void actions.setPrefs({ mkpkLoad: v === 'unset' ? null : parseLoadChoice(v === 'none' ? 'none' : Number(v)) })}>
            <SelectTrigger aria-labelledby={label} className="kit-field you-load">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="unset">{t.loads.unset}</SelectItem>
              <SelectItem value="20">{t.loads[20]}</SelectItem>
              <SelectItem value="10">{t.loads[10]}</SelectItem>
              <SelectItem value="none">{t.loads.none}</SelectItem>
            </SelectContent>
          </Select>
        )}
      </Row>
      {/* Open while something is missing: that is what the link from Hari ini is about. */}
      <details className="you-fold" open={missing}>
        <summary>
          <span className="flex-1">{t.pages}</span>
          <ChevronDownIcon width={18} height={18} />
        </summary>
        {neosiaStatus(neosia.snapshots).changedShape.length > 0 && <p className="you-window-text">{t.changedShape}</p>}
        <NeosiaChecklist snapshots={neosia.snapshots} now={now} onAll={() => void actions.send({ type: 'neosia/refresh', page: 'all' })} variant="settings" />
      </details>
    </>
  );
}
