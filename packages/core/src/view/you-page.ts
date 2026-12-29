// "Kamu" of the extension, 2.0.0: which part a link opens, what each account's row says and offers,
// the kinds of calendar reminders in three groups, and the text of a problem report. Pure.

import type { CalendarNotifyKind, CalendarNotifySettings } from '../calendar/notify-settings';
import type { Route } from '../dashboard/routes';
import type { Ext2YouWords } from '../i18n/ext2-you';
import type { Locale } from '../i18n';
import { localParts } from '../reminders/zoned';
import type { ConnState } from '../sipakamase/connection';
import { browserName, buildBugReport } from '../support/bug-report';
import type { UnixSeconds } from '../types';

export const YOU_TABS = ['akun', 'pengingat', 'kalender', 'kirim', 'privasi'] as const;
export type YouTab = (typeof YOU_TABS)[number];
export type AccountId = 'sikola' | 'neosia' | 'sipakamase';
export const ACCOUNT_NAMES: Record<AccountId, string> = { sikola: 'SIKOLA', neosia: 'NEOSIA', sipakamase: 'SIPAKAMASE' };

export interface YouPlace {
  view: YouTab | 'bantuan' | 'tentang';
  /** A window the link asks for. */
  window: 'neosia' | 'sipakamase' | 'laporan' | null;
  /** A part further down to bring into view (its element's id). */
  part: string | null;
}

/** The sections of 1.2.0 (#pengaturan/<id>), which notifications, the popup and older links still name. */
const PLACE_OF: Readonly<Record<string, Partial<YouPlace>>> = {
  tampilan: { part: 'set-tampilan' },
  tentangKamu: { part: 'set-tentangKamu' },
  neosia: { window: 'neosia' },
  sipakamase: { window: 'sipakamase' },
  laporan: { window: 'laporan' },
  pengingat: { view: 'pengingat' },
  pantau: { view: 'pengingat', part: 'set-pantau' },
  kabar: { view: 'pengingat', part: 'set-kabar' },
  notifikasi: { view: 'pengingat', part: 'set-notifikasi' },
  kalender: { view: 'kalender' },
  kirim: { view: 'kirim' },
  sikola: { view: 'kirim' },
  privasi: { view: 'privasi' },
  data: { view: 'privasi' },
  hapus: { view: 'privasi', part: 'set-hapus' },
};

export function youPlace({ page, detail }: Route): YouPlace {
  const start: YouPlace = { view: 'akun', window: null, part: null };
  if (page === 'bantuan' || page === 'tentang') return { ...start, view: page };
  return { ...start, ...(detail !== null && Object.hasOwn(PLACE_OF, detail) ? PLACE_OF[detail] : {}) };
}

// ---------- Accounts ----------

export type AccountLine = AccountId | 'off' | 'ended' | 'first' | 'empty' | 'other' | 'denied' | 'failed' | 'stopped' | 'changed';
export type AccountAct = 'none' | 'refresh' | 'signIn' | 'connect' | 'retry' | 'open' | 'choose';

export interface AccountRow {
  id: AccountId;
  line: AccountLine;
  /** When its data is from, where that is worth saying. */
  readAt: UnixSeconds | null;
  act: AccountAct;
  /** "Terhubung", with Perbarui as a small button beside it. */
  pill: boolean;
  /** Connected, so its row opens a window. */
  manage: boolean;
}

export interface AccountFacts {
  sikola: { connected: boolean; expired: boolean; other: boolean };
  neosia: { on: boolean; readAt: UnixSeconds | null; notice: 'denied' | 'failed' | null };
  sipakamase: { on: boolean; state: ConnState; readAt: UnixSeconds | null; notice: 'denied' | 'failed' | null };
}

const off = (id: AccountId, notice: 'denied' | 'failed' | null = null): AccountRow => ({ id, line: notice ?? 'off', readAt: null, act: notice ? 'retry' : 'connect', pill: false, manage: false });

export function accountRows({ sikola, neosia, sipakamase }: AccountFacts): AccountRow[] {
  const on = (id: AccountId, row: Partial<AccountRow>): AccountRow => ({ id, line: id, readAt: null, act: 'none', pill: false, manage: true, ...row });
  const sikolaRow = sikola.other
    ? on('sikola', { line: 'other', act: 'choose', manage: false })
    : !sikola.connected
      ? off('sikola')
      : sikola.expired
        ? on('sikola', { line: 'ended', act: 'signIn' })
        : on('sikola', { pill: true });
  const neosiaRow = !neosia.on ? off('neosia', neosia.notice) : neosia.readAt === null ? on('neosia', { line: 'empty', act: 'open' }) : on('neosia', { readAt: neosia.readAt, act: 'refresh', pill: true });
  const sipakamaseRow = (): AccountRow => {
    if (!sipakamase.on) return off('sipakamase', sipakamase.notice);
    switch (sipakamase.state) {
      case 'off':
      case 'needs_login':
        return sipakamase.readAt === null ? on('sipakamase', { line: 'first', act: 'open' }) : on('sipakamase', { line: 'ended', act: 'signIn' });
      case 'paused_remote':
        return on('sipakamase', { line: 'stopped' });
      case 'broken':
        return on('sipakamase', { line: 'changed' });
      default:
        return on('sipakamase', { readAt: sipakamase.readAt, act: 'refresh', pill: true });
    }
  };
  return [sikolaRow, neosiaRow, sipakamaseRow()];
}

// ---------- Fields ----------

/** The newest intake starts in August; a year chosen earlier always stays in the list. */
export function intakeYears(now: UnixSeconds, timeZone: string, chosen: number | null): number[] {
  const [year = 0, month = 0] = localParts(now, timeZone).dateKey.split('-').map(Number);
  const newest = month >= 8 ? year : year - 1;
  const years = Array.from({ length: 12 }, (_, i) => newest - i);
  return chosen === null || years.includes(chosen) ? years : [...years, chosen].sort((a, b) => b - a);
}

/** Every full hour, and the one that is set when it is not one of them. */
export function hoursWith(minute: number): number[] {
  const hours = Array.from({ length: 24 }, (_, h) => h * 60);
  return hours.includes(minute) ? hours : [...hours, minute].sort((a, b) => a - b);
}

/** "22.00", or "22:00" in English, from minutes after midnight. */
export const minuteClock = (minute: number, locale: Locale): string => [Math.floor(minute / 60), minute % 60].map((n) => String(n).padStart(2, '0')).join(locale === 'id' ? '.' : ':');

// ---------- Calendar reminders ----------

export const CALENDAR_GROUPS = { krs: ['krs', 'ukt'], exams: ['uts', 'uas'], limits: ['pembatalan', 'pengunduran', 'sanggah'], daysOff: ['libur'] } as const satisfies Record<string, readonly CalendarNotifyKind[]>;
export type CalendarGroup = keyof typeof CALENDAR_GROUPS;

/** `only`: the kinds that are on, while others of the group are off (chosen one by one in 1.2.0). */
export function calendarGroup(settings: CalendarNotifySettings, group: CalendarGroup): { on: boolean; only: CalendarNotifyKind[] | null } {
  const kinds: readonly CalendarNotifyKind[] = CALENDAR_GROUPS[group];
  const chosen = kinds.filter((k) => settings[k]);
  return { on: chosen.length > 0, only: chosen.length > 0 && chosen.length < kinds.length ? chosen : null };
}

export function setCalendarGroup(settings: CalendarNotifySettings, group: CalendarGroup, on: boolean): CalendarNotifySettings {
  return { ...settings, ...Object.fromEntries(CALENDAR_GROUPS[group].map((k) => [k, on])) };
}

// ---------- A problem report ----------

/** Outcomes of the technical log that say nothing went wrong: answered, or not asked at all. */
const fine = (status: string) => status === 'ok' || status.startsWith('refused:');

/** Four lines anyone can read, then the technical ones. What is shown is exactly what is copied. */
export function problemReport(input: Parameters<typeof buildBugReport>[0] & { ago: string | null; accounts: readonly AccountId[] }, w: Ext2YouWords['reportWindow']): string {
  const errors = input.log.filter((e) => !fine(e.status)).length;
  const technical = buildBugReport(input).split('\n').slice(2);
  return [
    `Sulo ${input.version}, ${browserName(input.userAgent)}`,
    input.ago === null ? w.never : w.updated(input.ago),
    w.connected(input.accounts.map((a) => ACCOUNT_NAMES[a])),
    errors === 0 ? w.noErrors : w.errors(errors),
    '',
    ...technical,
  ].join('\n');
}

// ---------- The ask for feedback ----------

/** Not while something else has the student's attention: a class now or within the hour, or a deadline within three hours. */
export function goodMomentToAsk(lead: string, dues: readonly (UnixSeconds | null)[], now: UnixSeconds): boolean {
  return lead !== 'class' && lead !== 'soon' && !dues.some((due) => due !== null && due > now && due - now <= 3 * 3600);
}
