// The parts of the extension's "Hari ini" below its sky (2.0.0): which study cards, what to take
// care of, the dates that matter and the note over the task list. Pure.

import { currentWeek } from '../calendar/current-week';
import { daysBetween } from '../calendar/dates';
import type { CalendarFile, Kegiatan } from '../calendar/schema';
import { upcomingList } from '../calendar/upcoming';
import type { LoadDay } from '../dashboard/load-map';
import { calendarDaysBetween, formatClock, formatDueClock, formatRemaining, formatShortDate } from '../format/time';
import type { Messages } from '../i18n';
import type { MkpkLoadChoice } from '../mkpk/load';
import type { MkpkProgress } from '../mkpk/progress';
import type { SipakamaseSummary } from '../mkpk/sipakamase-summary';
import type { KrsWindow, Profile } from '../neosia/view';
import type { UnixSeconds } from '../types';

// ---------- Tasks ----------

/** From this many tasks a day is full: tinted, and named over the list. */
export const FULL_DAY = 3;
/** Up to this many tasks a day shows dots; more is a number. */
export const DOTS_MAX = 3;

/** The fullest of the days, or null when none is full. The earlier one wins. */
export function fullestDay(days: readonly LoadDay[]): LoadDay | null {
  return days.reduce<LoadDay | null>((best, day) => (day.tasks.length >= FULL_DAY && day.tasks.length > (best?.tasks.length ?? 0) ? day : best), null);
}

const capital = (s: string) => s.charAt(0).toLocaleUpperCase() + s.slice(1);

/** A task's time at the right of its row: "Terlambat 2 hari", "Hari ini 17.00", "Besok 23.59", "Rabu", "27 Nov". */
export function dueLabel(dueAt: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages): string {
  if (dueAt < now) return capital(formatRemaining(dueAt, now, timeZone, m));
  const days = calendarDaysBetween(now, dueAt, timeZone);
  if (days <= 1) return capital(formatDueClock(dueAt, now, timeZone, m));
  if (days < 7) return new Intl.DateTimeFormat(m.intl, { timeZone, weekday: 'long' }).format(new Date(dueAt * 1000));
  return formatShortDate(dueAt, timeZone, m);
}

/** The same with its hour always, inside a sentence: "hari ini 17.00", "Rabu 23.59", "27 Nov 09.00". */
export function dueInSentence(dueAt: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages): string {
  return calendarDaysBetween(now, dueAt, timeZone) < 7 ? formatDueClock(dueAt, now, timeZone, m) : `${formatShortDate(dueAt, timeZone, m)} ${formatClock(dueAt, timeZone, m)}`;
}

/** The same on its own, as a title. */
export const dueWithClock = (dueAt: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages): string => capital(dueInSentence(dueAt, now, timeZone, m));

// ---------- Studies ----------

export type StudyTile =
  | { kind: 'gpa'; ipk: number | null; passed: number | null; target: number }
  | { kind: 'mkpk'; passed: number; scale: 20 | 10 | null }
  | { kind: 'attendance'; average: number; lowest: { name: string; percent: number } | null }
  | { kind: 'exam'; exam: 'uts' | 'uas'; /** 0 while it runs. */ daysLeft: number; start: string; end: string; week: { n: number; of: number } | null }
  | { kind: 'quota'; max: number; taken: number }
  | { kind: 'krsOpens'; daysLeft: number; start: string; end: string }
  | { kind: 'studyLeft'; left: number; max: number; semester: number | null };

export interface TilesInput {
  today: string;
  calendar: CalendarFile;
  /** krs: it is open; break: between semesters; else teaching weeks. */
  season: 'krs' | 'break' | 'teaching';
  /** Null while NEOSIA is off. */
  neosia: { profile: Profile | null; quota: { max: number | null; available: number | null } | null; mkpk: MkpkProgress; load: MkpkLoadChoice | null } | null;
  sksTarget: number;
  krsWindow: KrsWindow | null;
  attendance: { average: number; lowest: { name: string; percent: number } | null } | null;
}

/** The nearest exam week that is not over. */
export function nextExam(calendar: CalendarFile, today: string): Extract<StudyTile, { kind: 'exam' }> | null {
  const item = upcomingList(calendar, today, { kategori: ['uts', 'uas'] })[0];
  if (!item || item.kegiatan.selesai === null) return null;
  const { info } = currentWeek(calendar, today);
  return {
    kind: 'exam',
    exam: item.kegiatan.kategori as 'uts' | 'uas',
    daysLeft: item.hariLagi,
    start: item.kegiatan.mulai,
    end: item.kegiatan.selesai,
    week: info.kind === 'week' ? { n: info.nomor, of: info.total } : null,
  };
}

/** At most four cards; what Sulo does not know is left out, never shown as empty. */
export function studyTiles({ today, calendar, season, neosia, sksTarget, krsWindow, attendance }: TilesInput): StudyTile[] {
  const p = neosia?.profile ?? null;
  const mk = neosia?.mkpk;
  const gpa: StudyTile | null = p && (p.ipk !== null || p.sksPassed !== null) ? { kind: 'gpa', ipk: p.ipk, passed: p.sksPassed, target: sksTarget } : null;
  const mkpk: StudyTile | null = mk?.applies && mk.transcriptAt !== null && neosia!.load !== 'none' ? { kind: 'mkpk', passed: mk.passedSks, scale: neosia!.load } : null;
  const present: StudyTile | null = attendance ? { kind: 'attendance', ...attendance } : null;
  const q = neosia?.quota;
  const quota: StudyTile | null = q && q.max !== null ? { kind: 'quota', max: q.max, taken: q.available === null ? 0 : Math.max(0, q.max - q.available) } : null;
  const opens: StudyTile | null = krsWindow && today < krsWindow.start ? { kind: 'krsOpens', daysLeft: daysBetween(today, krsWindow.start), start: krsWindow.start, end: krsWindow.end } : null;
  const study = p?.masaStudi;
  const left: StudyTile | null = study && study.sisa !== null && study.maksimal !== null && study.maksimal > 0 ? { kind: 'studyLeft', left: study.sisa, max: study.maksimal, semester: p!.semester } : null;
  const order = season === 'teaching' ? [gpa, mkpk, present, nextExam(calendar, today), left] : season === 'krs' ? [gpa, mkpk, quota, left, present] : [gpa, mkpk, opens, left, present];
  return order.filter((t): t is StudyTile => t !== null).slice(0, 4);
}

// ---------- To take care of ----------

export type Need =
  /** On SIKOLA since the courses were chosen. */
  | { kind: 'newCourses'; n: number }
  | { kind: 'connectNeosia' }
  | { kind: 'neosiaData'; done: number; total: number }
  | { kind: 'payment' }
  | { kind: 'survey' }
  | { kind: 'sipakamaseLogin' }
  | { kind: 'conversions'; n: number }
  | { kind: 'claim'; n: number }
  | { kind: 'connectSipakamase' };

export interface NeedsInput {
  newCourses: number;
  inviteNeosia: boolean;
  neosiaData: { done: number; total: number; complete: boolean } | null;
  /** False answers only; null (unknown) is not something to do. */
  paid: boolean | null;
  surveyFilled: boolean | null;
  /** Payment matters from two weeks before the KRS opens. */
  krsNear: boolean;
  /** Said already by the glass card or the KRS list. */
  told: ReadonlySet<Need['kind']>;
  sipakamase: Pick<SipakamaseSummary, 'connected' | 'state' | 'unconvertedActivities' | 'notInNeosia'>;
  inviteSipakamase: boolean;
}

export const NEEDS_MAX = 3;

export function needsList(i: NeedsInput): Need[] {
  const out: Need[] = [];
  if (i.newCourses > 0) out.push({ kind: 'newCourses', n: i.newCourses });
  if (i.inviteNeosia) out.push({ kind: 'connectNeosia' });
  if (i.neosiaData && !i.neosiaData.complete) out.push({ kind: 'neosiaData', done: i.neosiaData.done, total: i.neosiaData.total });
  if (i.krsNear && i.paid === false) out.push({ kind: 'payment' });
  if (i.surveyFilled === false) out.push({ kind: 'survey' });
  if (i.sipakamase.connected) {
    if (i.sipakamase.state === 'needs_login') out.push({ kind: 'sipakamaseLogin' });
    if (i.sipakamase.unconvertedActivities > 0) out.push({ kind: 'conversions', n: i.sipakamase.unconvertedActivities });
    if (i.sipakamase.notInNeosia.length > 0) out.push({ kind: 'claim', n: i.sipakamase.notInNeosia.length });
  }
  if (i.inviteSipakamase) out.push({ kind: 'connectSipakamase' });
  return out.filter((n) => !i.told.has(n.kind)).slice(0, NEEDS_MAX);
}

// ---------- Dates ----------

export interface ImportantDate {
  id: string;
  title: string;
  date: string;
  daysLeft: number;
  /** What happens on that day; null for something that takes one day. */
  edge: 'opens' | 'closes' | null;
}

/** The next dates of the academic calendar: when something begins, or ends once it runs. */
export function importantDates(calendar: CalendarFile, today: string, max = 3): ImportantDate[] {
  const row = (k: Kegiatan, running: boolean): ImportantDate | null => {
    const date = running ? k.selesai : k.mulai;
    if (date === null) return null;
    const edge = k.selesai === k.mulai ? null : running ? ('closes' as const) : ('opens' as const);
    return { id: k.id, title: k.judul, date, daysLeft: daysBetween(today, date), edge };
  };
  return upcomingList(calendar, today)
    .filter((i) => !(i.kegiatan.kategori === 'libur' && i.status === 'berlangsung'))
    .map((i) => row(i.kegiatan, i.status === 'berlangsung'))
    .filter((d): d is ImportantDate => d !== null)
    .sort((a, b) => a.date.localeCompare(b.date) || a.title.localeCompare(b.title))
    .slice(0, max);
}
