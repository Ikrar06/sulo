// Words that are new in the extension's 2.0.0 screens. The words of 1.2.0 stay where they are
// (id.ts, en.ts, dashboard/): the phone still uses them.

import type { MenuEntry } from '../dashboard/ext-menu';
import type { Locale } from './index';

export interface Ext2Words {
  nav: Record<MenuEntry, string>;
  /** Names of pages that share one sidebar entry, on the pills above the sheet. */
  siblings: Partial<Record<string, string>>;
  you: { semester: (n: number) => string; intake: (year: number) => string };
}

const id: Ext2Words = {
  nav: { 'hari-ini': 'Hari ini', tugas: 'Tugas', kalender: 'Kalender', kuliah: 'Kuliah', nilai: 'Nilai', kabar: 'Kabar', kamu: 'Kamu' },
  siblings: { kalender: 'Kalender', jadwal: 'Jadwal kuliah', 'mata-kuliah': 'Mata kuliah', presensi: 'Presensi', pengaturan: 'Pengaturan', bantuan: 'Bantuan', tentang: 'Tentang' },
  you: { semester: (n) => `Semester ${n}`, intake: (year) => `Angkatan ${year}` },
};

const en: Ext2Words = {
  nav: { 'hari-ini': 'Today', tugas: 'Tasks', kalender: 'Calendar', kuliah: 'Courses', nilai: 'Grades', kabar: 'Updates', kamu: 'You' },
  siblings: { kalender: 'Calendar', jadwal: 'Class schedule', 'mata-kuliah': 'Courses', presensi: 'Attendance', pengaturan: 'Settings', bantuan: 'Help', tentang: 'About' },
  you: { semester: (n) => `Semester ${n}`, intake: (year) => `Intake ${year}` },
};

const WORDS: Record<Locale, Ext2Words> = { id, en };

export function ext2Words(locale: Locale): Ext2Words {
  return WORDS[locale];
}
