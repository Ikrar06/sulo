// "Akun dan tampilan": the three accounts, how Sulo looks, and what it calls you. What a row says and
// offers is decided in core (view/you-page.ts).

import { useEffect, useRef, useState } from 'react';
import { browser } from 'wxt/browser';
import { CheckIcon, RefreshIcon } from '@/components/kit/icons';
import { Segments } from '@/components/kit/Segments';
import { routeHash } from '@sulo/core/dashboard/routes';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';
import { sikolaUrl } from '@sulo/core/links';
import { neosiaStatus } from '@sulo/core/neosia/view';
import { NICKNAME_MAX, normalizeNickname } from '@sulo/core/prefs';
import { localParts } from '@sulo/core/reminders/zoned';
import { SIPAKAMASE_PAGES } from '@sulo/core/sipakamase/allowlist';
import type { RefreshResult } from '@sulo/core/sipakamase/run';
import { lastReadAt } from '@sulo/core/sipakamase/store';
import { formatClock } from '@sulo/core/format/time';
import type { UnixSeconds } from '@sulo/core/types';
import { ACCOUNT_NAMES, accountRows, intakeYears, type AccountId, type AccountRow } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { useToast } from '@sulo/ui/ui/toast';
import { timeZone, type DashboardActions, type DashboardData } from '../data';
import { useNeosiaConnect } from '../neosia-connect';
import { useSipakamaseConnect } from '../sipakamase-connect';
import { AccountWindow } from './AccountWindow';
import { Part, Row } from './parts';

const LETTER: Record<AccountId, string> = { sikola: 'S', neosia: 'N', sipakamase: 'M' };
const NONE = 'none';
const newTab = { target: '_blank', rel: 'noopener noreferrer' } as const;

export interface AccountsProps {
  w: Ext2YouWords;
  data: DashboardData;
  actions: DashboardActions;
  /** The account a link asks to open. */
  asked: AccountId | null;
  /** Counts the presses of "Ubah profil". */
  editing: number;
}

export function Accounts({ w, data, actions, asked, editing }: AccountsProps) {
  const { m, locale } = useI18n();
  const toast = useToast();
  const { prefs, now, today } = data;
  const neosia = useNeosiaConnect(actions);
  const sipakamase = useSipakamaseConnect(actions);
  const [managed, setManaged] = useState<AccountId | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const rows = accountRows({
    sikola: { connected: data.user !== null && data.view.onboarded, expired: data.view.banner?.kind === 'session_expired', other: data.pending !== null },
    neosia: { on: data.neosia.module.enabled, readAt: neosiaStatus(data.neosia.snapshots).lastSeenAt, notice: neosia.notice },
    sipakamase: { on: data.sipakamase.module.enabled, state: data.sipakamase.connection.state, readAt: data.sipakamase.data ? lastReadAt(data.sipakamase.data) : null, notice: sipakamase.notice },
  });
  const canManage = (id: AccountId) => rows.some((r) => r.id === id && r.manage);

  useEffect(() => {
    if (asked !== null && canManage(asked)) setManaged(asked);
    // Only when a link arrives, not when the account changes under it.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [asked]);

  /** "hari ini" or "14 November". */
  const dateOf = (at: UnixSeconds) => (localParts(at, timeZone).dateKey === today ? w.today : new Intl.DateTimeFormat(m.intl, { timeZone, day: 'numeric', month: 'long' }).format(new Date(at * 1000)));

  const refreshSipakamase = async () => {
    setRefreshing(true);
    const result = (await actions.send({ type: 'sipakamase/refresh' }).catch(() => null)) as RefreshResult | null;
    setRefreshing(false);
    if (result?.kind === 'wait') toast.show({ message: w.waitUntil(formatClock(result.retryAt, timeZone, m)) });
  };

  /** Where a button is a plain link: the account's own page, in a new tab. */
  const linkOf = ({ id, act }: AccountRow): string | null => {
    if (act === 'choose') return routeHash('ringkasan');
    if (id === 'sikola') return act === 'signIn' ? sikolaUrl('expired') : null;
    if (id === 'neosia') return null;
    return act === 'open' || act === 'signIn' ? SIPAKAMASE_PAGES.kegiatan : null;
  };
  const press = ({ id }: AccountRow) => {
    if (id === 'sikola') actions.openTab(browser.runtime.getURL('/onboarding.html'));
    else if (id === 'neosia') {
      if (canManage('neosia')) void actions.send({ type: 'neosia/refresh', page: 'all' });
      else neosia.start();
    }
    else if (canManage('sipakamase')) void refreshSipakamase();
    else sipakamase.start();
  };

  return (
    <>
      <Part title={w.accounts} id="set-sikola">
        <ul>
          {rows.map((row) => {
            const name = ACCOUNT_NAMES[row.id];
            const line = w.accountLine[row.line];
            const words = (
              <>
                <span className="you-tile" data-account={row.id} aria-hidden="true">
                  {LETTER[row.id]}
                </span>
                <span className="min-w-0 flex-1">
                  <span className="you-name">{name}</span>
                  <span className="you-hint">{row.readAt === null ? line : w.withDate(line, dateOf(row.readAt))}</span>
                </span>
              </>
            );
            return (
              <li key={row.id} id={row.id === 'sikola' ? undefined : `set-${row.id}`} className="you-account">
                {row.manage ? (
                  <button type="button" className="you-account-main" title={w.manage(name)} aria-haspopup="dialog" onClick={() => setManaged(row.id)}>
                    {words}
                  </button>
                ) : (
                  <div className="you-account-main">{words}</div>
                )}
                {row.act !== 'none' && <AccountButton row={row} w={w} name={name} href={linkOf(row)} busy={(row.id === 'sipakamase' && (refreshing || sipakamase.busy)) || (row.id === 'neosia' && neosia.busy)} onPress={() => press(row)} />}
                {row.pill && (
                  <span className="you-pill">
                    <CheckIcon width={14} height={14} />
                    {w.connected}
                  </span>
                )}
              </li>
            );
          })}
        </ul>
      </Part>

      <Part title={w.look} id="set-tampilan">
        <Row title={w.mode}>{() => <Segments label={w.mode} options={[['light', w.modes.light], ['dark', w.modes.dark], ['system', w.modes.system]]} value={prefs.theme} onChange={(theme) => void actions.setPrefs({ theme })} />}</Row>
        <Row title={w.language}>
          {() => <Segments label={w.language} options={[['id', 'Indonesia'], ['en', 'English'], ['auto', w.auto]]} value={prefs.locale ?? 'auto'} onChange={(v) => void actions.setPrefs({ locale: v === 'auto' ? null : v })} />}
        </Row>
        <Row title={w.dueText}>
          {() => <Segments label={w.dueText} options={[['both', w.dueTexts.clock], ['countdown', w.dueTexts.countdown]]} value={prefs.dueFormat === 'countdown' ? 'countdown' : 'both'} onChange={(dueFormat) => void actions.setPrefs({ dueFormat })} />}
        </Row>
        <Row title={w.motion} hint={w.motionLine}>
          {() => <Segments label={w.motion} options={[['auto', w.motions.auto], ['lite', w.motions.lite]]} value={prefs.animation === 'lite' ? 'lite' : 'auto'} onChange={(animation) => void actions.setPrefs({ animation })} />}
        </Row>
      </Part>

      <Part title={w.about} id="set-tentangKamu">
        <Row title={w.nickname}>{(label) => <Nickname label={label} value={prefs.nickname} covered={prefs.privacyMode} editing={editing} onSave={(nickname) => void actions.setPrefs({ nickname })} />}</Row>
        <Row title={w.year} hint={w.yearLine}>
          {(label) => (
            <Select value={prefs.angkatan === null ? NONE : String(prefs.angkatan)} onValueChange={(v) => void actions.setPrefs({ angkatan: v === NONE ? null : Number(v) })}>
              <SelectTrigger aria-labelledby={label} className="kit-field you-field tabular-nums">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value={NONE}>{w.noYear}</SelectItem>
                {intakeYears(now, timeZone, prefs.angkatan).map((y) => (
                  <SelectItem key={y} value={String(y)}>
                    {y}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          )}
        </Row>
      </Part>

      {neosia.dialog}
      {sipakamase.dialog}
      {managed !== null && <AccountWindow key={managed} account={managed} w={w} locale={locale} data={data} actions={actions} dateOf={dateOf} onClose={() => setManaged(null)} />}
    </>
  );
}

function AccountButton({ row, w, name, href, busy, onPress }: { row: AccountRow; w: Ext2YouWords; name: string; href: string | null; busy: boolean; onPress: () => void }) {
  if (row.act === 'none') return null;
  // Connected already: refreshing is the small thing beside "Terhubung".
  if (row.pill)
    return (
      <button type="button" className="kit-button" data-round="" data-size="small" data-kind="plain" aria-label={w.actOn(w.act[row.act], name)} title={w.act[row.act]} disabled={busy} onClick={onPress}>
        <RefreshIcon width={18} height={18} className={busy ? 'motion-safe:animate-spin' : ''} />
      </button>
    );
  const main = row.act === 'signIn' || row.act === 'choose';
  const look = { className: 'kit-button', 'data-size': 'small', 'data-kind': main ? 'main' : undefined, 'aria-label': w.actOn(w.act[row.act], name) } as const;
  return href === null ? (
    <button type="button" {...look} disabled={busy} onClick={onPress}>
      {w.act[row.act]}
    </button>
  ) : (
    <a href={href} {...look} {...(row.act === 'choose' ? {} : newTab)}>
      {w.act[row.act]}
    </a>
  );
}

/** Saved when it is left. In privacy mode its letters are dots until it is being written in. */
function Nickname({ label, value, covered, editing, onSave }: { label: string; value: string; covered: boolean; editing: number; onSave: (name: string) => void }) {
  const field = useRef<HTMLInputElement>(null);
  const [text, setText] = useState(value);
  const seen = useRef(0);
  useEffect(() => {
    if (editing === seen.current) return;
    seen.current = editing;
    field.current?.focus();
    field.current?.select();
  }, [editing]);
  return (
    <input
      ref={field}
      aria-labelledby={label}
      className="kit-field you-nickname"
      data-covered={covered || undefined}
      maxLength={NICKNAME_MAX}
      autoComplete="off"
      spellCheck={false}
      value={text}
      onChange={(e) => setText(e.target.value)}
      onKeyDown={(e) => e.key === 'Enter' && e.currentTarget.blur()}
      onBlur={() => {
        const next = normalizeNickname(text);
        setText(next);
        if (next !== value) onSave(next);
      }}
    />
  );
}
