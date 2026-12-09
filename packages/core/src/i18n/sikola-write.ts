// The words of the writes to SIKOLA (owner decision, 9 Dec 2026), the same in
// the extension and the phone. Each choice says plainly what lands on SIKOLA
// and who can see it.

import type { Locale } from './index';

const id = {
  title: 'Di SIKOLA',
  completion: 'Centang juga di SIKOLA',
  completionHelp: 'Ikut dicentang di SIKOLA. Dosen bisa melihat centangnya.',
  completionMore: 'Hanya untuk aktivitas yang memakai centang manual. Aktivitas yang selesai otomatis tidak disentuh, dan membatalkan tanda selesai di Sulo ikut membatalkan centangnya.',
  calendar: 'Tugas sendiri ke kalender SIKOLA',
  calendarHelp: 'Tugas sendiri yang bertenggat ikut masuk kalendermu di SIKOLA.',
  calendarMore: 'Hanya kamu yang bisa melihatnya. Berlaku untuk tugas yang kamu tambahkan atau ubah setelah ini dinyalakan. Menghapus tugas di Sulo ikut menghapusnya dari kalender SIKOLA.',
  submit: 'Kumpulkan',
  submitHelp: 'Unggah satu file ke tugas ini lewat formulir SIKOLA.',
  submitPick: 'Pilih file',
  submitReading: 'Membaca formulir tugas…',
  submitConfirm: (file: string, size: string) => `${file} (${size}) akan ditambahkan di samping file yang sudah ada.`,
  submitNote: 'Di sebagian tugas, menyimpan sudah berarti terkumpul. Kalau di SIKOLA ada tombol "Kirim untuk dinilai", tekan sendiri setelah ini.',
  submitGraded: 'Tugas ini sudah dinilai. Nilaimu tetap ada, tapi SIKOLA menandainya belum dinilai lagi sampai dosen memeriksanya.',
  submitLate: 'Tenggatnya sudah lewat, jadi kiriman ini bisa tercatat terlambat.',
  submitCutOff: 'Kiriman file ke tugas ini tadi terputus sebelum selesai, jadi belum pasti sampai. Cek di SIKOLA untuk memastikan.',
  submitDismiss: 'Tutup',
  submitSend: 'Kirim ke SIKOLA',
  submitSending: 'Mengirim…',
  submitDone: 'Terkirim. Filenya sudah ada di tugasmu di SIKOLA.',
  submitExists: 'Sudah ada file dengan nama ini di tugasmu. Ganti nama filenya, lalu coba lagi.',
  submitTooBig: 'File ini terlalu besar untuk tugas ini.',
  submitWrongType: 'Tugas ini tidak menerima jenis file ini.',
  submitTooMany: 'Tugas ini sudah penuh. Hapus file lama di SIKOLA dulu kalau mau mengganti.',
  submitEmpty: 'File ini kosong.',
  submitNotSaved: 'SIKOLA belum menyimpannya. Buka SIKOLA untuk memastikan.',
  submitClosed: 'Tugas ini sudah tidak menerima kiriman.',
  submitUnsupported: 'Formulir tugas ini belum bisa diisi dari Sulo. Kumpulkan lewat SIKOLA, ya.',
  submitFailed: 'Belum terkirim. Coba lagi sebentar, atau kumpulkan lewat SIKOLA.',
};

const en: typeof id = {
  title: 'On SIKOLA',
  completion: 'Tick it on SIKOLA too',
  completionHelp: 'Also ticked on SIKOLA, where lecturers can see it.',
  completionMore: 'Only for activities with a manual tick. Activities that complete on their own are left alone, and unmarking a task in Sulo unticks it again.',
  calendar: 'Own tasks in the SIKOLA calendar',
  calendarHelp: 'Your own tasks with a due time go into your SIKOLA calendar.',
  calendarMore: 'Only you can see them. This covers tasks you add or edit after turning it on. Deleting a task in Sulo removes it from the SIKOLA calendar too.',
  submit: 'Hand in',
  submitHelp: "Upload one file to this assignment through SIKOLA's form.",
  submitPick: 'Choose file',
  submitReading: 'Reading the assignment form…',
  submitConfirm: (file: string, size: string) => `${file} (${size}) will be added next to the files already there.`,
  submitNote: 'On some assignments, saving already hands it in. If SIKOLA shows a "Submit for grading" button, press it yourself afterwards.',
  submitGraded: 'This assignment is already graded. Your grade stays, but SIKOLA marks it as not graded again until your lecturer looks at it.',
  submitLate: 'The due time has passed, so this may be marked late.',
  submitCutOff: 'Sending a file to this assignment was cut off before it finished, so it may not have arrived. Check on SIKOLA to be sure.',
  submitDismiss: 'Dismiss',
  submitSend: 'Send to SIKOLA',
  submitSending: 'Sending…',
  submitDone: 'Sent. The file is in your submission on SIKOLA.',
  submitExists: 'Your submission already has a file with this name. Rename it and try again.',
  submitTooBig: 'This file is too large for this assignment.',
  submitWrongType: "This assignment doesn't accept this kind of file.",
  submitTooMany: 'This submission is full. Remove an old file on SIKOLA first if you want to replace it.',
  submitEmpty: 'This file is empty.',
  submitNotSaved: "SIKOLA didn't save it. Open SIKOLA to check.",
  submitClosed: 'This assignment no longer takes submissions.',
  submitUnsupported: "This assignment's form can't be filled from Sulo yet. Hand it in on SIKOLA.",
  submitFailed: "Not sent yet. Try again in a moment, or hand it in on SIKOLA.",
};

export type SikolaWriteWords = typeof id;
export const sikolaWriteWords = (locale: Locale): SikolaWriteWords => (locale === 'en' ? en : id);
