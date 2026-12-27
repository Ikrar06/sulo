import { describe, expect, it } from 'vitest';
import { firstPageOf, MENU, menuEntryOf, visibleMenu } from '@sulo/core/dashboard/ext-menu';
import { NEOSIA_PAGES, PAGES } from '@sulo/core/dashboard/routes';
import { isDarkSky, SKY_MOODS, skyMood } from '@sulo/core/dashboard/sky-mood';
import { ext2Words } from '@sulo/core/i18n';
import { splitForBox, splitForMiddle } from '@sulo/core/view/middle';
import { youOf } from '@sulo/core/view/you';

const TZ = 'Asia/Makassar';
const at = (hour: number, minute = 0) => Date.UTC(2026, 10, 16, hour - 8, minute) / 1000;

describe('sky', () => {
  it('changes at the hours of the greeting', () => {
    expect(skyMood(at(3, 59), TZ, false)).toBe('night');
    expect(skyMood(at(4), TZ, false)).toBe('morning');
    expect(skyMood(at(10, 59), TZ, false)).toBe('morning');
    expect(skyMood(at(11), TZ, false)).toBe('noon');
    expect(skyMood(at(15), TZ, false)).toBe('afternoon');
    expect(skyMood(at(17, 59), TZ, false)).toBe('afternoon');
    expect(skyMood(at(18), TZ, false)).toBe('night');
  });
  it('dims the same hour in dark mode, and has one night for both', () => {
    expect(skyMood(at(8), TZ, true)).toBe('morning-dark');
    expect(skyMood(at(12), TZ, true)).toBe('noon-dark');
    expect(skyMood(at(16), TZ, true)).toBe('afternoon-dark');
    expect(skyMood(at(20), TZ, true)).toBe(skyMood(at(20), TZ, false));
  });
  it('follows the local clock, not UTC', () => {
    expect(skyMood(at(12), 'America/New_York', false)).toBe('night');
  });
  it('takes light words on every dark sky, the night in light mode included', () => {
    expect(SKY_MOODS.filter(isDarkSky)).toEqual(['night', 'morning-dark', 'noon-dark', 'afternoon-dark']);
  });
});

describe('menu', () => {
  it('gives every page of 1.2.0 an entry, so no old link is lost', () => {
    for (const page of PAGES) expect([...MENU, 'kamu']).toContain(menuEntryOf(page));
    expect(menuEntryOf('presensi')).toBe('kuliah');
    expect(menuEntryOf('jadwal')).toBe('kalender');
    expect(menuEntryOf('tentang')).toBe('kamu');
  });
  it('opens an entry on its first page', () => {
    expect(firstPageOf('hari-ini')).toBe('ringkasan');
    expect(firstPageOf('kamu')).toBe('pengaturan');
  });
  it('leaves out what needs NEOSIA while it is off', () => {
    expect(visibleMenu(NEOSIA_PAGES)).toEqual(['hari-ini', 'tugas', 'kalender', 'kuliah', 'kabar']);
    expect(visibleMenu()).toEqual([...MENU]);
  });
});

describe('profile', () => {
  const w = ext2Words('id');
  const base = { nickname: ' ikrar ', privacyMode: false, semester: 5, angkatan: 2024 };
  it('names the semester from NEOSIA first, then the intake year, then nothing', () => {
    expect(youOf(base, w)).toEqual({ name: 'ikrar', initial: 'I', line: 'Semester 5' });
    expect(youOf({ ...base, semester: null }, w).line).toBe('Angkatan 2024');
    expect(youOf({ ...base, semester: null, angkatan: null }, w).line).toBeNull();
  });
  it('has a place without a nickname, and hides it in privacy mode', () => {
    expect(youOf({ ...base, nickname: '' }, w)).toMatchObject({ name: 'Kamu', initial: null });
    expect(youOf({ ...base, privacyMode: true }, w)).toMatchObject({ name: 'Kamu', initial: null });
  });
});

describe('a long name', () => {
  it('keeps its end', () => {
    expect(splitForMiddle('Laporan praktikum kelompok 3.pdf')).toEqual({ head: 'Laporan praktikum ', tail: 'kelompok 3.pdf' });
    expect(splitForMiddle('Perencanaan-infrastruktur-berkelanjutan')).toEqual({ head: 'Perencanaan-infrastruktur-berk', tail: 'elanjutan' });
    // Never more end than beginning: a narrow row would show "M… Aliran Terbuka".
    expect(splitForMiddle('Modul 6 Aliran Terbuka')).toEqual({ head: 'Modul 6 Aliran ', tail: 'Terbuka' });
    expect(splitForMiddle('Bab 1 Pendahuluan')).toEqual({ head: 'Bab 1 Pendahuluan', tail: '' });
    expect(splitForMiddle('Kuis pekan 5')).toEqual({ head: 'Kuis pekan 5', tail: '' });
  });
  it('puts both parts together again, emoji and spaces included', () => {
    for (const t of ['Tugas akhir semester ganjil 🔥🔥🔥🔥🔥🔥🔥🔥🔥', 'Laporan hasil survei   12345678']) {
      const { head, tail } = splitForMiddle(t);
      expect(head + tail).toBe(t);
      expect(tail).not.toMatch(/^\s/);
    }
  });
});

describe('the line under a title', () => {
  it('says how many and how old, and starts with a capital alone', () => {
    expect(ext2Words('id').note.tasks(12, '5 menit lalu')).toBe('12 belum selesai, diperbarui 5 menit lalu');
    expect(ext2Words('id').note.news(0, '5 menit lalu')).toBe('Diperbarui 5 menit lalu');
    expect(ext2Words('en').note.news(3, null)).toBe('3 new, not updated yet');
  });
});

describe('a name in a narrow box', () => {
  it('keeps its beginning, and a short mark at the end that tells two apart', () => {
    expect(splitForBox('Laporan praktikum kelompok 3')).toEqual({ head: 'Laporan praktikum kelompok', tail: ' 3' });
    expect(splitForBox('Tugas besar B')).toEqual({ head: 'Tugas besar', tail: ' B' });
    expect(splitForBox('Refleksi etika profesi')).toEqual({ head: 'Refleksi etika profesi', tail: '' });
    expect(splitForBox('Kuis 4')).toEqual({ head: 'Kuis 4', tail: '' });
  });
});
