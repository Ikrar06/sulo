// The home-screen widgets (android/.../widget/): "Tugas terdekat", the nearest unfinished tasks, and "Fokus tugas",
// the first of them large. The same tasks and order as Tugas's default list (core filterTasks, pending first by due
// time, undated last), written whenever the app's data changes. The phone works out the time left itself at each
// redraw (WidgetRules.kt), so only the tasks and the words travel: core i18n/widget.ts, and for the focus widget the
// app's own phrases (core i18n time.left / time.late). Android only: elsewhere nothing is sent.

import { Capacitor, registerPlugin } from '@capacitor/core';
import { buildTaskItems, DEFAULT_TASK_FILTER, filterTasks } from '@sulo/core/dashboard/tasks';
import type { Locale, Messages } from '@sulo/core/i18n';
import { widgetWords } from '@sulo/core/i18n/widget';
import type { KeyValueStore } from '@sulo/core/types';
import type { UserData } from '@sulo/core/storage';
import { LOCK_KEY } from './lock-key';

export interface WidgetTask {
  eventId: number;
  title: string;
  course: string;
  /** Unix seconds; null for a task without a due date. */
  dueAt: number | null;
  /** The course's 1..8 color token (its chip on the focus widget). */
  color: number;
}

/** The list widget's words (WidgetRules WidgetWords): "{n}" stands for the number. */
export interface ListWords {
  title: string;
  empty: string;
  signedOut: string;
  overdue: string;
  minutes: string;
  hours: string;
  days: string;
  noDue: string;
}

export interface FocusWords {
  open: string;
  allClear: string;
  locale: Locale;
  /** "late.d.one", "left.h.other"…: the app's phrases with "{n}" for the number (WidgetRules FocusWords.KEYS). */
  phrases: Record<string, string>;
}

interface SuloWidgetPlugin {
  setTasks(payload: { tasks: WidgetTask[]; words: ListWords; focusWords: FocusWords }): Promise<void>;
  clear(): Promise<void>;
}

const SuloWidget = registerPlugin<SuloWidgetPlugin>('SuloWidget');

/** The most rows the list widget has (WidgetRules.MAX_TASKS). */
export const WIDGET_MAX = 5;

/** The list widget's words in `locale`. */
export function listWords(locale: Locale): ListWords {
  const { title, empty, signedOut, overdue, minutes, hours, days, noDue } = widgetWords(locale);
  return { title, empty, signedOut, overdue, minutes, hours, days, noDue };
}

/** The focus widget's words: its button and empty title, and the app's own late / left phrases for one and for many. */
export function focusWords(m: Pick<Messages, 'time'>, locale: Locale): FocusWords {
  const units = { m: m.time.minutes, h: m.time.hours, d: m.time.days } as const;
  const template = (text: string) => text.replace(/\d+/, '{n}');
  const phrases: Record<string, string> = {};
  for (const [unit, amount] of Object.entries(units)) {
    for (const [count, n] of [['one', 1], ['other', 2]] as const) {
      phrases[`late.${unit}.${count}`] = template(m.time.late(amount(n)));
      phrases[`left.${unit}.${count}`] = template(m.time.left(amount(n)));
    }
  }
  const { open, allClear } = widgetWords(locale);
  return { open, allClear, locale, phrases };
}

/** The widgets' tasks: unfinished, nearest due first, at most WIDGET_MAX. `ownLabel` names an added task's course. */
export function widgetTasks(user: Pick<UserData, 'tasks' | 'taskState' | 'courses'> & Partial<Pick<UserData, 'changes' | 'taskGrades'>>, ownLabel = ''): WidgetTask[] {
  return filterTasks(buildTaskItems(user, ownLabel), DEFAULT_TASK_FILTER)
    .slice(0, WIDGET_MAX)
    .map((i) => ({ eventId: i.task.eventId, title: i.task.name, course: i.courseName, dueAt: i.task.dueAt, color: i.courseColor }));
}

export const hasWidget = (): boolean => Capacitor.getPlatform() === 'android';

/** Writes the widgets' tasks; a failure only leaves the widgets as they were. */
export async function sendToWidget(tasks: WidgetTask[], locale: Locale, m: Pick<Messages, 'time'>): Promise<void> {
  if (!hasWidget()) return;
  await SuloWidget.setTasks({ tasks, words: listWords(locale), focusWords: focusWords(m, locale) }).catch(() => undefined);
}

/** Empties both widgets ("Buka Sulo untuk memuat tugas."); a failure only leaves them as they were. */
export async function clearWidget(): Promise<void> {
  sentKey = CLEARED;
  if (!hasWidget()) return;
  await SuloWidget.clear().catch(() => undefined);
}

// What the widgets last received, so an unchanged list is not written again, and the last list asked for, so
// turning the app lock off can put it back without waiting for the next data change. Module state, not storage:
// after a restart the first sync writes it once more, which is harmless.
const CLEARED = 'cleared';
let sentKey = '';
let last: { tasks: WidgetTask[]; locale: Locale; m: Pick<Messages, 'time'> } | null = null;

/**
 * The app's one way to update the widgets: the tasks, unless the app lock is on. With the lock on nothing of the
 * account shows on the home screen, the same as the app itself behind its lock screen.
 */
export async function syncWidget(store: Pick<KeyValueStore, 'get'>, tasks: WidgetTask[], locale: Locale, m: Pick<Messages, 'time'>): Promise<void> {
  if (!hasWidget()) return;
  last = { tasks, locale, m };
  const locked = (await store.get<boolean>(LOCK_KEY).catch(() => null)) === true;
  const key = locked ? CLEARED : `${locale}|${JSON.stringify(tasks)}`;
  if (key === sentKey) return;
  if (locked) await clearWidget();
  else {
    sentKey = key;
    await sendToWidget(tasks, locale, m);
  }
}

/** After the app lock was turned on or off: the widgets follow at once. */
export async function resyncWidget(store: Pick<KeyValueStore, 'get'>): Promise<void> {
  if (last) await syncWidget(store, last.tasks, last.locale, last.m);
  else if ((await store.get<boolean>(LOCK_KEY).catch(() => null)) === true) await clearWidget();
}

/** Tests only: forget what was sent. */
export function resetWidgetState(): void {
  sentKey = '';
  last = null;
}
