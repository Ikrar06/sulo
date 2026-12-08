// Words for the phone's home-screen widgets ("Tugas terdekat" and "Fokus tugas"), Indonesian and English. The app
// sends them to the widget with its tasks (apps/mobile/src/widget-native.ts), so the widget speaks the app's language.
// "{n}" stands for a number. The focus widget's "late" and "left" phrases are not here: they are the app's own
// (time.late, time.left).

import type { Locale } from './index';

const id = {
  /** The list widget's heading, also its title when nothing is written yet. */
  title: 'Tugas terdekat',
  empty: 'Tidak ada tugas yang menunggu.',
  signedOut: 'Buka Sulo untuk memuat tugas.',
  /** The list's short time left. */
  overdue: 'Terlambat',
  minutes: '{n} mnt',
  hours: '{n} jam',
  days: '{n} hari',
  noDue: 'Tanpa tenggat',
  /** The focus widget's button and its title when nothing is waiting. */
  open: 'Buka',
  allClear: 'Semua beres',
};

export type WidgetWords = typeof id;

const en: WidgetWords = {
  title: 'Upcoming tasks',
  empty: 'No tasks waiting.',
  signedOut: 'Open Sulo to load your tasks.',
  overdue: 'Overdue',
  minutes: '{n} min',
  hours: '{n} h',
  days: '{n} d',
  noDue: 'No due date',
  open: 'Open',
  allClear: 'All clear',
};

export function widgetWords(locale: Locale): WidgetWords {
  return locale === 'en' ? en : id;
}
