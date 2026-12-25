// Words that are new in the extension's 2.0.0 screens. The words of 1.2.0 stay where they are
// (id.ts, en.ts, dashboard/): the phone still uses them.

import type { MenuEntry } from '../dashboard/ext-menu';
import type { Locale } from './index';

export interface Ext2Words {
  nav: Record<MenuEntry, string>;
  /** Names of pages that share one sidebar entry, on the pills above the sheet. */
  siblings: Partial<Record<string, string>>;
  /** The line under a page's title: how many, and how old. `ago` is null before the first sync. */
  note: { news: (n: number, ago: string | null) => string; tasks: (n: number, ago: string | null) => string };
  you: { semester: (n: number) => string; intake: (year: number) => string };
}

/** "12 belum selesai, diperbarui 5 menit lalu"; one part alone starts with a capital. */
const line = (count: string | null, age: string) => (count ? `${count}, ${age}` : age.charAt(0).toUpperCase() + age.slice(1));
const ageId = (ago: string | null) => (ago ? `diperbarui ${ago}` : 'belum pernah diperbarui');
const ageEn = (ago: string | null) => (ago ? `updated ${ago}` : 'not updated yet');

const id: Ext2Words = {
  nav: { 'hari-ini': 'Hari ini', tugas: 'Tugas', kalender: 'Kalender', kuliah: 'Kuliah', nilai: 'Nilai', kabar: 'Kabar', kamu: 'Kamu' },
  siblings: { kalender: 'Kalender', jadwal: 'Jadwal kuliah', 'mata-kuliah': 'Mata kuliah', presensi: 'Presensi', pengaturan: 'Pengaturan', bantuan: 'Bantuan', tentang: 'Tentang' },
  note: { news: (n, ago) => line(n > 0 ? `${n} baru` : null, ageId(ago)), tasks: (n, ago) => line(n > 0 ? `${n} belum selesai` : null, ageId(ago)) },
  you: { semester: (n) => `Semester ${n}`, intake: (year) => `Angkatan ${year}` },
};

const en: Ext2Words = {
  nav: { 'hari-ini': 'Today', tugas: 'Tasks', kalender: 'Calendar', kuliah: 'Courses', nilai: 'Grades', kabar: 'Updates', kamu: 'You' },
  siblings: { kalender: 'Calendar', jadwal: 'Class schedule', 'mata-kuliah': 'Courses', presensi: 'Attendance', pengaturan: 'Settings', bantuan: 'Help', tentang: 'About' },
  note: { news: (n, ago) => line(n > 0 ? `${n} new` : null, ageEn(ago)), tasks: (n, ago) => line(n > 0 ? `${n} to do` : null, ageEn(ago)) },
  you: { semester: (n) => `Semester ${n}`, intake: (year) => `Intake ${year}` },
};

const WORDS: Record<Locale, Ext2Words> = { id, en };

export function ext2Words(locale: Locale): Ext2Words {
  return WORDS[locale];
}
