// What keeps Sulo from being up to date, in the words of 2.0.0: what is wrong, then what it means for
// the data on screen. The phone says the same (native/shared NoticeTexts.kt). The words of 1.2.0 stay
// in id.ts and en.ts for the app that still uses them.

import { calendarDaysBetween, formatClock } from '../format/time';
import type { UnixSeconds } from '../types';
import type { Banner } from '../view/popup-view';
import type { Locale, Messages } from './index';

export type TroubleAct = 'sikola' | 'refresh' | 'report' | 'reminders';

export interface Trouble {
  title: string;
  line: string | null;
  button: { label: string; act: TroubleAct } | null;
}

interface Words {
  stopped: string;
  session: string;
  signIn: string;
  offline: string;
  changed: string;
  copyInfo: string;
  action: string;
  actionLine: string;
  openSikola: string;
  resting: string;
  saver: string;
  old: string;
  refresh: string;
  muted: string;
  mutedLine: string;
  how: string;
  stillThere: string;
  lastFrom: (moment: string) => string;
  today: string;
  yesterday: string;
  at: (day: string, clock: string) => string;
}

const id: Words = {
  stopped: 'Sulo sedang dihentikan',
  session: 'Sesi SIKOLA sudah habis',
  signIn: 'Masuk lagi',
  offline: 'Tidak ada koneksi',
  changed: 'SIKOLA belum bisa dibaca',
  copyInfo: 'Salin info',
  action: 'Perlu diselesaikan di SIKOLA',
  actionLine: 'Setelah itu Sulo lanjut memperbarui.',
  openSikola: 'Buka SIKOLA',
  resting: 'Sulo istirahat sampai besok',
  saver: 'Sulo memperbarui lebih jarang sampai besok',
  old: 'Datamu belum diperbarui',
  refresh: 'Perbarui',
  muted: 'Notifikasi Sulo dimatikan di browser',
  mutedLine: 'Pengingat tenggat tidak bisa muncul.',
  how: 'Lihat caranya',
  stillThere: 'Data terakhir tetap bisa dibuka.',
  lastFrom: (moment) => `Data terakhirmu dari ${moment}.`,
  today: 'hari ini',
  yesterday: 'kemarin',
  at: (day, clock) => `${day} pukul ${clock}`,
};

const en: Words = {
  stopped: 'Sulo is paused',
  session: 'Your SIKOLA session has ended',
  signIn: 'Sign in again',
  offline: 'No connection',
  changed: 'SIKOLA can’t be read right now',
  copyInfo: 'Copy info',
  action: 'SIKOLA needs something from you',
  actionLine: 'Sulo continues updating after that.',
  openSikola: 'Open SIKOLA',
  resting: 'Sulo is resting until tomorrow',
  saver: 'Sulo is updating less often until tomorrow',
  old: 'Your data has not been updated',
  refresh: 'Refresh',
  muted: 'Sulo’s notifications are off in the browser',
  mutedLine: 'Deadline reminders cannot appear.',
  how: 'See how',
  stillThere: 'Your last data is still available.',
  lastFrom: (moment) => `Your last data is from ${moment}.`,
  today: 'today',
  yesterday: 'yesterday',
  at: (day, clock) => `${day} at ${clock}`,
};

const WORDS: Record<Locale, Words> = { id, en };

/** "Data terakhirmu dari hari ini pukul 09.24." */
function lastFrom(at: UnixSeconds | null, now: UnixSeconds, timeZone: string, m: Messages, w: Words): string {
  if (at === null) return w.stillThere;
  const days = calendarDaysBetween(at, now, timeZone);
  const day = days === 0 ? w.today : days === 1 ? w.yesterday : new Intl.DateTimeFormat(m.intl, { timeZone, day: 'numeric', month: 'long' }).format(new Date(at * 1000));
  return w.lastFrom(w.at(day, formatClock(at, timeZone, m)));
}

/** Null for "syncing": the page's own refresh button says that. */
export function troubleOf(banner: Banner, lastSyncAt: UnixSeconds | null, now: UnixSeconds, timeZone: string, locale: Locale, m: Messages): Trouble | null {
  const w = WORDS[locale];
  const last = () => lastFrom(lastSyncAt, now, timeZone, m, w);
  switch (banner.kind) {
    case 'disabled_remotely':
      return { title: w.stopped, line: banner.message || w.stillThere, button: null };
    case 'session_expired':
      return { title: w.session, line: last(), button: { label: w.signIn, act: 'sikola' } };
    case 'offline':
      return { title: w.offline, line: last(), button: null };
    case 'parser_broken':
      return { title: w.changed, line: w.stillThere, button: { label: w.copyInfo, act: 'report' } };
    case 'sikola_action':
      return { title: w.action, line: w.actionLine, button: { label: w.openSikola, act: 'sikola' } };
    case 'limit':
      return { title: w.resting, line: w.stillThere, button: null };
    case 'saver':
      return { title: w.saver, line: null, button: null };
    case 'stale':
      return { title: w.old, line: last(), button: { label: w.refresh, act: 'refresh' } };
    case 'notifications_off':
      return { title: w.muted, line: w.mutedLine, button: { label: w.how, act: 'reminders' } };
    case 'syncing':
      return null;
  }
}
