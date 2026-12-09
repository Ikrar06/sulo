// The words of the writes to SIKOLA (owner decision, 9 Dec 2026), the same in
// the extension and the phone. Each choice says plainly what lands on SIKOLA
// and who can see it.

import type { Locale } from './index';

const id = {
  title: 'Di SIKOLA',
  completion: 'Centang juga di SIKOLA',
  completionHelp: 'Tugas yang kamu tandai selesai di Sulo ikut dicentang di SIKOLA, kalau aktivitasnya memakai centang manual. Dosen bisa melihat centang ini.',
  calendar: 'Masukkan tugas sendiri ke kalender SIKOLA',
  calendarHelp: 'Mulai sekarang, tugas yang kamu tambahkan atau ubah sendiri dan punya tenggat ikut masuk kalender pribadi SIKOLA. Hanya kamu yang bisa melihatnya.',
};

const en: typeof id = {
  title: 'On SIKOLA',
  completion: 'Tick it on SIKOLA too',
  completionHelp: 'A task you mark done in Sulo is also ticked on SIKOLA when the activity uses a manual tick. Lecturers can see this tick.',
  calendar: 'Add your own tasks to the SIKOLA calendar',
  calendarHelp: 'From now on, tasks you add or edit yourself that have a due time also go into your private SIKOLA calendar. Only you can see them.',
};

export type SikolaWriteWords = typeof id;
export const sikolaWriteWords = (locale: Locale): SikolaWriteWords => (locale === 'en' ? en : id);
