// Words around messages from Sulo and new versions in the extension (view/notices.ts). A message brings its own.

import type { Locale } from './index';

export interface Ext2NoticeWords {
  from: string;
  read: string;
  close: string;
  closeMessage: string;
  openSikola: string;
  ready: (version: string) => string;
  readyLine: string;
  reload: string;
  before: (day: string) => string;
  beforeLine: string;
  required: string;
  requiredText: string;
  /** After "Lihat data terakhir". */
  requiredLine: string;
  update: string;
  updating: string;
  notYet: string;
  lastData: string;
}

const id: Ext2NoticeWords = {
  from: 'Dari Sulo',
  read: 'Baca',
  close: 'Tutup',
  closeMessage: 'Tutup pesan ini',
  openSikola: 'Buka SIKOLA',
  ready: (version) => `Sulo ${version} siap dipakai`,
  readyLine: 'Muat ulang sebentar untuk memakainya',
  reload: 'Muat ulang',
  before: (day) => `Perbarui sebelum ${day}`,
  beforeLine: 'Mulai hari itu versi ini berhenti membaca SIKOLA',
  required: 'Sulo perlu diperbarui',
  requiredText: 'Versi ini sudah berhenti membaca SIKOLA. Datamu tetap ada di browser ini.',
  requiredLine: 'Yang tampil di sini data terakhirmu',
  update: 'Perbarui sekarang',
  updating: 'Memperbarui',
  notYet: 'Versi barunya belum sampai di browser ini. Coba lagi nanti.',
  lastData: 'Lihat data terakhir',
};

const en: Ext2NoticeWords = {
  from: 'From Sulo',
  read: 'Read',
  close: 'Close',
  closeMessage: 'Close this message',
  openSikola: 'Open SIKOLA',
  ready: (version) => `Sulo ${version} is ready`,
  readyLine: 'Reload Sulo to start using it',
  reload: 'Reload',
  before: (day) => `Update before ${day}`,
  beforeLine: 'From then on, this version stops reading SIKOLA',
  required: 'Sulo needs an update',
  requiredText: 'This version no longer reads SIKOLA. Your data is still in this browser.',
  requiredLine: 'What you see here is your last data',
  update: 'Update now',
  updating: 'Updating',
  notYet: 'The new version has not reached this browser yet. Try again later.',
  lastData: 'See my last data',
};

const WORDS: Record<Locale, Ext2NoticeWords> = { id, en };
export const noticeWords = (locale: Locale): Ext2NoticeWords => WORDS[locale];
