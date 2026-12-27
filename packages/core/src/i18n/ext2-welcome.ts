// Words of "Selamat datang kembali", 2.0.0 (view/welcome-back.ts); the same as the phone's
// (native/shared WelcomeStore.kt).

import type { WelcomeAct } from '../view/welcome-back';
import type { Locale } from './index';

export interface Ext2WelcomeWords {
  title: string;
  close: string;
  reading: string;
  nothing: string;
  signIn: string;
  unreachable: string;
  stopped: (date: string) => string;
  late: (tasks: number) => string;
  /** Never which grades, only how many. */
  fresh: (tasks: number, grades: number, all: number) => string;
  act: Record<WelcomeAct, string>;
}

const ID: Ext2WelcomeWords = {
  title: 'Selamat datang kembali',
  close: 'Tutup',
  reading: 'Memperbarui',
  nothing: 'Tidak ada yang terlewat.',
  signIn: 'Masuk lagi untuk melihat yang baru.',
  unreachable: 'Yang baru menyusul saat tersambung.',
  stopped: (date) => `Sulo istirahat sejak ${date}.`,
  late: (n) => `${n} tugas terlambat`,
  fresh: (tasks, grades, all) => (tasks > 0 && grades > 0 ? `${tasks} tugas dan ${grades} nilai baru` : tasks > 0 ? `${tasks} tugas baru` : grades > 0 ? `${grades} nilai baru` : `${all} kabar baru`),
  act: { news: 'Lihat kabar', tasks: 'Lihat tugas', start: 'Mulai', signIn: 'Masuk ke SIKOLA', refresh: 'Perbarui' },
};

const s = (n: number, word: string) => `${n} ${word}${n === 1 ? '' : 's'}`;

const EN: Ext2WelcomeWords = {
  title: 'Welcome back',
  close: 'Close',
  reading: 'Updating',
  nothing: 'You haven’t missed anything.',
  signIn: 'Sign in again to see what’s new.',
  unreachable: 'What’s new will show once you’re online.',
  stopped: (date) => `Sulo has been resting since ${date}.`,
  late: (n) => s(n, 'overdue task'),
  fresh: (tasks, grades, all) => (tasks > 0 && grades > 0 ? `${s(tasks, 'new task')} and ${s(grades, 'new grade')}` : tasks > 0 ? s(tasks, 'new task') : grades > 0 ? s(grades, 'new grade') : s(all, 'new update')),
  act: { news: 'See updates', tasks: 'See tasks', start: 'Start', signIn: 'Sign in to SIKOLA', refresh: 'Refresh' },
};

export const welcomeWords = (locale: Locale): Ext2WelcomeWords => (locale === 'en' ? EN : ID);
