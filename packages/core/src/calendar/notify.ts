// Academic calendar reminders (M5a). Pure: which events notify, on which
// days, under which unique key. The reminder planner (lib/reminders/plan.ts)
// sends them through the same engine as task reminders: keys recorded before
// showing, never twice, quiet hours respected.
//
// - H-7 only for KRS, UKT and UAS.
// - H-1 for KRS, UKT, UTS, UAS, the drop/swap deadline, the withdrawal
//   deadline and grade appeals.
// - Windows that last several days (KRS, UKT, appeals) are also reminded the
//   day before their last day. Exam weeks are not: "UAS ends tomorrow" helps
//   nobody plan.
// - Days off: once for each run of them, the day before; one that was learnt too late for that, on its first day.
// - Month-level estimates and admissions never notify.
// - A reminder is sent only on its own day; one missed while the browser was
//   closed is dropped (a "tomorrow" note after the day has passed is wrong).

import { addDays } from './dates.ts';
import type { CalendarNotifyKind, CalendarNotifySettings } from './notify-settings.ts';
import type { Kegiatan, Libur } from './schema.ts';

export type CalendarStage = 'h7' | 'h1' | 'h1-akhir' | 'h0';

/** What a notice needs about the event; nothing else leaves the calendar file. */
export type CalendarEventLite = Pick<Kegiatan, 'id' | 'judul' | 'mulai' | 'selesai' | 'kategori' | 'perkiraan' | 'audiens'>;

export interface CalendarReminder {
  key: string;
  stage: CalendarStage;
  kind: CalendarNotifyKind;
  event: CalendarEventLite;
  /** Local date the reminder belongs to. */
  day: string;
}

const H7: ReadonlySet<CalendarNotifyKind> = new Set(['krs', 'ukt', 'uas']);
/** Windows whose last day is itself a deadline. */
const END_REMINDED: ReadonlySet<CalendarNotifyKind> = new Set(['krs', 'ukt', 'sanggah', 'pembatalan', 'pengunduran']);

export function notifyKindOf(event: CalendarEventLite): CalendarNotifyKind | null {
  if (event.perkiraan || event.audiens === 'calon_mahasiswa') return null;
  switch (event.kategori) {
    case 'krs':
      return 'krs';
    case 'uts':
      return 'uts';
    case 'uas':
      return 'uas';
    case 'sanggah':
      return 'sanggah';
  }
  if (/pembayaran ukt/i.test(event.judul)) return 'ukt';
  if (/pembatalan|penggantian mata kuliah/i.test(event.judul)) return 'pembatalan';
  if (/pengunduran diri/i.test(event.judul)) return 'pengunduran';
  return null;
}

export const calendarKey = (event: CalendarEventLite, stage: CalendarStage, day: string) => `k:${event.id}:${stage}:${day}`;

/** Every reminder the events can produce, for the kinds turned on. */
export function calendarReminders(events: readonly CalendarEventLite[], settings: CalendarNotifySettings): CalendarReminder[] {
  return events.flatMap((event) => {
    const kind = notifyKindOf(event);
    if (kind === null || !settings[kind]) return [];
    const out: CalendarReminder[] = [];
    const add = (stage: CalendarStage, day: string) => out.push({ key: calendarKey(event, stage, day), stage, kind, event, day });
    if (H7.has(kind)) add('h7', addDays(event.mulai, -7));
    add('h1', addDays(event.mulai, -1));
    if (END_REMINDED.has(kind) && event.selesai !== null && event.selesai > event.mulai) {
      const day = addDays(event.selesai, -1);
      if (day > addDays(event.mulai, -1)) add('h1-akhir', day);
    }
    return out;
  });
}

const isWeekend = (day: string) => [0, 6].includes(new Date(`${day}T00:00:00Z`).getUTCDay());

function daysOf(from: string, to: string): string[] {
  const out: string[] = [];
  for (let day = from; day <= to; day = addDays(day, 1)) out.push(day);
  return out;
}

/** Days off that touch are one run, called by the first. A run of nothing but weekend is left out: nobody gains a day by it. */
export function holidayRuns(holidays: readonly Pick<Libur, 'nama' | 'mulai' | 'selesai'>[]): CalendarEventLite[] {
  const sorted = [...holidays].sort((a, b) => (a.mulai < b.mulai ? -1 : a.mulai > b.mulai ? 1 : 0));
  const runs = sorted.reduce<{ nama: string; mulai: string; selesai: string }[]>((all, { nama, mulai, selesai }) => {
    const last = all.at(-1);
    if (last && mulai <= addDays(last.selesai, 1)) return [...all.slice(0, -1), { ...last, selesai: selesai > last.selesai ? selesai : last.selesai }];
    return [...all, { nama, mulai, selesai }];
  }, []);
  return runs
    .filter((run) => !daysOf(run.mulai, run.selesai).every(isWeekend))
    .map((run) => ({ id: `libur:${run.mulai}`, judul: run.nama, mulai: run.mulai, selesai: run.selesai, kategori: 'libur' as const, perkiraan: false, audiens: 'umum' as const }));
}

/** The one reminder each run of days off may still get. The key holds no name, so correcting that tells nobody twice. */
export function holidayReminders(holidays: readonly Pick<Libur, 'nama' | 'mulai' | 'selesai'>[], settings: CalendarNotifySettings, today: string): CalendarReminder[] {
  if (!settings.libur) return [];
  return holidayRuns(holidays).flatMap((event): CalendarReminder[] => {
    if (event.mulai < today) return [];
    const isToday = event.mulai === today;
    return [{ key: `k:${event.id}`, stage: isToday ? 'h0' : 'h1', kind: 'libur', event, day: isToday ? today : addDays(event.mulai, -1) }];
  });
}
