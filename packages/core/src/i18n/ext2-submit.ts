// Words of handing in from the extension (2.0.0). The Indonesian ones are the phone's own (SubmitTexts.kt),
// so the same moment reads the same everywhere.

import type { WithdrawAnswer } from '../write/withdraw';
import type { Locale } from './index';
import type { HandInProblem } from '../view/hand-in';

export interface Ext2SubmitWords {
  pick: string;
  pickHint: (limits: string) => string;
  /** While files are held over the page. */
  drop: (count: number) => string;
  /** Taking everything back (WithdrawWindow.tsx). */
  withdraw: {
    open: string;
    ask: string;
    askHint: string;
    again: string;
    keep: string;
    now: string;
    busy: string;
    done: string;
    retry: string;
    look: string;
    title: Record<Exclude<WithdrawAnswer, 'withdrawn'>, string>;
    hint: Record<Exclude<WithdrawAnswer, 'withdrawn'>, string>;
  };
  /** Changing what is handed in already. */
  replace: string;
  replaceOf: (name: string) => string;
  remove: string;
  removeHandedIn: (name: string) => string;
  confirmReplace: string;
  confirmRemove: string;
  removeNow: string;
  removing: string;
  makingSureRemoved: string;
  removed: string;
  inPlaceOf: string;
  othersStay: (count: number) => string;
  notRemoved: string;
  notSureRemoved: string;
  /** After a failure: what is handed in is as it was. */
  unchanged: string;
  cutOffChange: string;
  dropFor: (task: string, course: string) => string;
  dropCalm: string;
  dropHere: string;
  dragToTask: string;
  confirm: (count: number) => string;
  /** On SIKOLA already, as a draft: only handing it in is left. */
  confirmDraft: string;
  finishDraft: string;
  checking: string;
  sending: string;
  sendingOf: (at: number, count: number) => string;
  saving: string;
  makingSure: string;
  keeping: string;
  /** Beside a file that is up already. */
  uploaded: string;
  draftKept: string;
  overdue: (late: string) => string;
  stay: string;
  change: string;
  add: string;
  room: (left: number) => string;
  rename: string;
  renameOf: (name: string) => string;
  removeOf: (name: string) => string;
  useName: string;
  nameHint: string;
  nameBad: string;
  nameTaken: string;
  cancel: string;
  close: string;
  send: string;
  sendNow: string;
  later: string;
  saveDraft: string;
  check: string;
  openSikola: string;
  otherFile: string;
  without: (count: number) => string;
  tryAgain: string;
  checkAgain: string;
  /** The lines of the confirmation. */
  /** What stands before the task's name, which stands out. */
  into: string;
  onTime: (left: string) => string;
  late: string;
  fits: string;
  beside: (count: number) => string;
  graded: string;
  locks: string;
  /** The same, where SIKOLA does not say yet whether the lecturer uses drafts. */
  mayLock: string;
  /** "sampai 3 file PDF atau Word, paling besar 10 MB per file" */
  limits: (maxFiles: number | null, kinds: string[], size: string, bySulo: boolean) => string;
  kinds: (kinds: string[]) => string;
  names: (names: string[]) => string;
  filesTogether: (count: number, size: string) => string;
  title: Record<HandInProblem, (count: number) => string>;
  hint: Record<HandInProblem, (o: { count: number; size: string; kinds: string; room: number; bySulo: boolean }) => string>;
  /** An earlier send that never came back. */
  cutOffEarlier: string;
  /** Still a draft after it was handed in: a group where everyone has to. */
  draftWaits: string;
  /** SIKOLA itself did not answer well, so Sulo leaves it alone until then. */
  waits: (when: string) => string;
  waitsAt: (clock: string) => string;
  done: string;
  received: (clock: string) => string;
  next: string;
  see: string;
  finish: string;
}

const MOST_KINDS = 4;
/** "PDF, Word, dan ZIP"; long lists end in "beberapa jenis lain". */
function list(items: string[], and: string, others: string): string {
  const shown = items.length > MOST_KINDS ? [...items.slice(0, MOST_KINDS - 1), others] : items;
  return shown.length < 3 ? shown.join(` ${and} `) : `${shown.slice(0, -1).join(', ')}, ${and} ${shown.at(-1)}`;
}
/** Two names together have to fit the one line there is for them. */
const TWO_NAMES = 26;
const names = (all: string[], and: string, more: (n: number) => string) =>
  all.length < 2 || (all.length === 2 && all.join('').length <= TWO_NAMES) ? all.join(` ${and} `) : `${all[0]} ${and}\u00a0${more(all.length - 1)}`;

const theseId = (count: number) => (count > 1 ? `${count} file ini` : 'File ini');
const id: Ext2SubmitWords = {
  pick: 'Pilih file dan kumpulkan',
  pickHint: (limits) => `Batas dari dosen: ${limits}.`,
  withdraw: {
    open: 'Batalkan pengumpulan',
    ask: 'Batalkan pengumpulan ini?',
    askHint: 'Semua filenya dihapus dari SIKOLA, dan tugas ini jadi belum terkumpul.',
    again: 'Kumpulkan lagi sebelum',
    keep: 'Tidak jadi',
    now: 'Batalkan pengumpulan',
    busy: 'Membatalkan di SIKOLA',
    done: 'Pengumpulan sudah dibatalkan',
    retry: 'Coba lagi',
    look: 'Cek lagi',
    title: { group: 'Batalkan lewat SIKOLA, ya', graded: 'Tugas ini sudah dinilai', closed: 'SIKOLA sudah menguncinya', failed: 'Belum dibatalkan', cut_off: 'Belum pasti dibatalkan' },
    hint: {
      group: 'Tugas ini bisa jadi milik kelompok, dan kumpulan temanmu ikut terhapus.',
      graded: 'Pengumpulan yang sudah dinilai tidak bisa dibatalkan dari Sulo.',
      closed: 'Pengumpulan ini tidak bisa dibatalkan lagi. Hubungi dosenmu kalau perlu.',
      failed: 'Tugasmu masih terkumpul seperti semula.',
      cut_off: 'Koneksinya terputus. Cek dulu apakah tugasmu masih terkumpul.',
    },
  },
  replace: 'Ganti',
  replaceOf: (name) => `Ganti ${name}`,
  remove: 'Hapus',
  removeHandedIn: (name) => `Hapus ${name} dari SIKOLA`,
  confirmReplace: 'Ganti dengan file ini?',
  confirmRemove: 'Hapus file ini dari SIKOLA?',
  removeNow: 'Hapus file',
  removing: 'Menghapus di SIKOLA',
  makingSureRemoved: 'Memastikan sudah terhapus',
  removed: 'File dihapus dari SIKOLA',
  inPlaceOf: 'Menggantikan',
  othersStay: (count) => `${count} file lain tetap terkumpul`,
  notRemoved: 'Belum terhapus',
  notSureRemoved: 'Belum pasti terhapus',
  unchanged: 'File di SIKOLA belum berubah, jadi aman dicoba lagi.',
  cutOffChange: 'Koneksinya terputus. Cek dulu file mana yang ada di SIKOLA.',
  drop: (count) => (count > 1 ? `Lepas ${count} file di sini` : 'Lepas filenya di sini'),
  dropFor: (task, course) => `Untuk ${task}, ${course}`,
  dropCalm: 'Belum langsung terkirim. Kamu periksa dulu.',
  dropHere: 'Lepas di sini',
  dragToTask: 'Seret ke tugasnya',
  confirm: (count) => (count > 1 ? `Kumpulkan ${count} file ini?` : 'Kumpulkan file ini?'),
  confirmDraft: 'Kirim draf ini?',
  finishDraft: 'Kirim draf ini',
  checking: 'Memeriksa tugas',
  sending: 'Mengirim ke SIKOLA',
  sendingOf: (at, count) => `Mengirim file ${at} dari ${count}`,
  saving: 'Menyimpan di SIKOLA',
  makingSure: 'Memastikan sudah terkumpul',
  keeping: 'Menyimpan draf',
  uploaded: 'Sudah diunggah',
  draftKept: 'Tersimpan sebagai draf',
  overdue: (late) => `terlambat ${late}`,
  stay: 'Biarkan halaman ini terbuka sampai selesai, ya.',
  change: 'Ganti',
  add: 'Tambah file',
  room: (left) => `Masih bisa ${left} lagi`,
  rename: 'Ganti nama',
  renameOf: (name) => `Ganti nama ${name}`,
  removeOf: (name) => `Hapus ${name} dari daftar`,
  useName: 'Pakai nama ini',
  nameHint: 'Nama file aslinya tetap sama.',
  nameBad: 'Tanda seperti / : * ? tidak bisa dipakai.',
  nameTaken: 'Nama ini sudah dipakai file lain.',
  cancel: 'Batal',
  close: 'Tutup',
  send: 'Kirim ke SIKOLA',
  sendNow: 'Kirim sekarang',
  later: 'Nanti saja',
  saveDraft: 'Simpan draf dulu',
  check: 'Cek di SIKOLA',
  openSikola: 'Buka di SIKOLA',
  otherFile: 'Pilih file lain',
  without: (count) => (count > 1 ? `Lanjut tanpa ${count} file ini` : 'Lanjut tanpa file ini'),
  tryAgain: 'Coba lagi',
  checkAgain: 'Cek lagi',
  into: 'Masuk ke',
  onTime: (left) => `Tepat waktu, tenggatnya masih ${left} lagi`,
  late: 'Lewat tenggat, bisa tercatat terlambat',
  fits: 'Sesuai batas dari dosen',
  beside: (count) => `Ditambahkan ke ${count} file yang sudah ada`,
  graded: 'Sudah dinilai, nanti menunggu dinilai ulang',
  locks: 'Setelah dikirim, tidak bisa diubah lagi',
  mayLock: 'Pastikan filenya benar, mungkin tidak bisa diubah lagi',
  limits: (maxFiles, kinds, size, bySulo) => {
    const count = maxFiles === null ? 'file' : maxFiles === 1 ? 'satu file' : `sampai ${maxFiles} file`;
    return `${count} ${kinds.length === 0 ? 'jenis apa saja' : list(kinds, 'atau', 'beberapa jenis lain')}, paling besar ${size}${maxFiles === 1 ? '' : ' per file'}${bySulo ? ' lewat Sulo' : ''}`;
  },
  kinds: (kinds) => list(kinds, 'dan', 'beberapa jenis lain'),
  names: (all) => names(all, 'dan', (n) => `${n}\u00a0lagi`),
  filesTogether: (count, size) => `${count} file, ${size}`,
  title: {
    unreadable: (n) => `${theseId(n)} belum bisa dibuka`,
    empty: (n) => `${theseId(n)} kosong`,
    bad_name: (n) => (n > 1 ? `Nama ${n} file perlu diganti` : 'Nama filenya perlu diganti'),
    same_name: () => 'Ada nama file yang sama',
    over_sulo: (n) => `${theseId(n)} terlalu besar`,
    too_big: (n) => `${theseId(n)} terlalu besar`,
    wrong_type: (n) => (n > 1 ? `Jenis ${n} file tidak diterima` : 'Jenis filenya tidak diterima'),
    full: () => 'Tugas ini sudah penuh',
    too_many: () => 'Filenya terlalu banyak',
    exists: () => 'Sudah ada file dengan nama ini',
    gone: () => 'File ini tidak ada lagi di SIKOLA',
    not_saved: () => 'SIKOLA belum menyimpannya',
    closed: () => 'Tugas ini sudah ditutup',
    unsupported: () => 'Tugas ini dikumpulkan di SIKOLA',
    failed: () => 'Belum terkirim',
    cut_off: () => 'Belum pasti terkirim',
    unconfirmed: (n) => (n > 1 ? 'Filenya sudah ada di SIKOLA' : 'File ini sudah ada di SIKOLA'),
    draft: () => 'Masih draf, belum terkirim',
    handed_in: () => 'Tugas ini sudah terkumpul',
  },
  hint: {
    unreadable: () => 'Kalau filenya ada di Drive, unduh dulu, lalu pilih lagi.',
    empty: () => 'Coba buka dulu filenya, atau pilih file lain.',
    bad_name: () => 'Terlalu panjang, atau ada tanda seperti / : * ?',
    same_name: () => 'Ganti namanya dulu, atau lanjut tanpa yang kembar.',
    over_sulo: ({ size }) => `Di atas ${size}, kumpulkan lewat SIKOLA, ya.`,
    too_big: ({ size }) => `Paling besar ${size} untuk tugas ini.`,
    wrong_type: ({ kinds }) => `Tugas ini hanya menerima ${kinds}.`,
    full: () => 'Hapus file lama di SIKOLA kalau mau mengganti.',
    too_many: ({ room, bySulo }) => (bySulo ? `Sekali kirim paling banyak ${room} file. Sisanya bisa menyusul.` : `Tugas ini masih bisa menerima ${room} file.`),
    exists: () => 'Ganti dulu namanya, lalu kirim lagi.',
    gone: () => 'Daftar filenya sudah berubah. Cek dulu di SIKOLA, ya.',
    not_saved: () => 'Cek dulu filenya di SIKOLA, ya.',
    closed: () => 'Filemu belum terkirim. Coba hubungi dosenmu.',
    unsupported: () => 'Ada isian yang belum bisa diisi dari Sulo.',
    failed: () => 'Belum ada yang terkumpul, jadi aman dicoba lagi.',
    cut_off: () => 'Koneksinya terputus. Cek dulu di SIKOLA supaya tidak terkirim dua kali.',
    unconfirmed: () => 'Sulo belum bisa memastikan. Cek di SIKOLA apakah sudah terkumpul.',
    draft: () => 'Belum terkumpul sampai kamu mengirimnya.',
    handed_in: () => 'Yang sudah dikirim tidak bisa diubah lagi.',
  },
  waits: (when) => `SIKOLA sedang sulit dihubungi. Coba lagi ${when}.`,
  waitsAt: (clock) => `pukul ${clock}`,
  draftWaits: 'Mungkin menunggu anggota kelompokmu. Cek di SIKOLA, ya.',
  cutOffEarlier: 'Kiriman tadi terputus. Cek dulu di SIKOLA supaya tidak terkirim dua kali.',
  done: 'Terkumpul',
  received: (clock) => `SIKOLA menerimanya pukul ${clock}`,
  next: 'Berikutnya',
  see: 'Lihat di SIKOLA',
  finish: 'Selesai',
};

const theseEn = (count: number) => (count > 1 ? `These ${count} files` : 'This file');
const be = (count: number) => (count > 1 ? 'are' : 'is');
const en: Ext2SubmitWords = {
  pick: 'Choose files and hand in',
  pickHint: (limits) => `Your lecturer’s limits: ${limits}.`,
  withdraw: {
    open: 'Withdraw submission',
    ask: 'Withdraw this submission?',
    askHint: 'All its files are deleted from SIKOLA, and the task is no longer handed in.',
    again: 'Hand it in again before',
    keep: 'Keep it',
    now: 'Withdraw',
    busy: 'Withdrawing on SIKOLA',
    done: 'Submission withdrawn',
    retry: 'Try again',
    look: 'Check again',
    title: { group: 'Please withdraw it on SIKOLA', graded: 'This task is graded already', closed: 'SIKOLA has locked it', failed: 'Not withdrawn yet', cut_off: 'Not sure it was withdrawn' },
    hint: {
      group: 'This may be a group task, and your group’s files would go too.',
      graded: 'A graded submission cannot be withdrawn from Sulo.',
      closed: 'It can no longer be withdrawn. Ask your lecturer if you need to.',
      failed: 'Your task is still handed in as before.',
      cut_off: 'The connection dropped. Check whether your task is still handed in.',
    },
  },
  replace: 'Replace',
  replaceOf: (name) => `Replace ${name}`,
  remove: 'Remove',
  removeHandedIn: (name) => `Remove ${name} from SIKOLA`,
  confirmReplace: 'Replace it with this file?',
  confirmRemove: 'Remove this file from SIKOLA?',
  removeNow: 'Remove file',
  removing: 'Removing it on SIKOLA',
  makingSureRemoved: 'Confirming with SIKOLA',
  removed: 'File removed from SIKOLA',
  inPlaceOf: 'In place of',
  othersStay: (count) => (count === 1 ? 'Your other file stays handed in' : `Your other ${count} files stay handed in`),
  notRemoved: 'Not removed yet',
  notSureRemoved: 'Not sure it was removed',
  unchanged: 'Your files on SIKOLA have not changed, so it is safe to try again.',
  cutOffChange: 'The connection dropped. Check which files are on SIKOLA first.',
  drop: (count) => (count > 1 ? `Drop ${count} files here` : 'Drop the file here'),
  dropFor: (task, course) => `For ${task}, ${course}`,
  dropCalm: 'Nothing is sent yet. You check it first.',
  dropHere: 'Drop here',
  dragToTask: 'Drag it to its task',
  confirm: (count) => (count > 1 ? `Hand in these ${count} files?` : 'Hand in this file?'),
  confirmDraft: 'Hand in this draft?',
  finishDraft: 'Hand in this draft',
  checking: 'Checking the task',
  sending: 'Sending to SIKOLA',
  sendingOf: (at, count) => `Sending file ${at} of ${count}`,
  saving: 'Saving on SIKOLA',
  makingSure: 'Confirming with SIKOLA',
  keeping: 'Saving the draft',
  uploaded: 'Uploaded',
  draftKept: 'Saved as a draft',
  overdue: (late) => `${late} late`,
  stay: 'Please keep this page open until it is done.',
  change: 'Change',
  add: 'Add a file',
  room: (left) => `Room for ${left} more`,
  rename: 'Rename',
  renameOf: (name) => `Rename ${name}`,
  removeOf: (name) => `Remove ${name} from the list`,
  useName: 'Use this name',
  nameHint: 'The original file keeps its name.',
  nameBad: 'Characters like / : * ? cannot be used.',
  nameTaken: 'Another file already has this name.',
  cancel: 'Cancel',
  close: 'Close',
  send: 'Send to SIKOLA',
  sendNow: 'Send now',
  later: 'Not now',
  saveDraft: 'Save a draft first',
  check: 'Check on SIKOLA',
  openSikola: 'Open on SIKOLA',
  otherFile: 'Choose another file',
  without: (count) => (count > 1 ? `Go on without these ${count} files` : 'Go on without this file'),
  tryAgain: 'Try again',
  checkAgain: 'Check again',
  into: 'For',
  onTime: (left) => `On time, ${left} before the deadline`,
  late: 'Past the deadline, may be marked late',
  fits: 'Within your lecturer’s limits',
  beside: (count) => (count === 1 ? 'Added to the file already there' : `Added to the ${count} files already there`),
  graded: 'Already graded, it will need grading again',
  locks: 'Once sent, it cannot be changed',
  mayLock: 'Make sure the file is right, you may not be able to change it',
  limits: (maxFiles, kinds, size, bySulo) => {
    const kind = kinds.length === 0 ? 'any kind' : list(kinds, 'or', 'a few other kinds');
    const count = maxFiles === null ? 'files' : maxFiles === 1 ? 'one file' : `up to ${maxFiles} files`;
    return `${count}, ${kind}, at most ${size}${maxFiles === 1 ? '' : ' each'}${bySulo ? ' through Sulo' : ''}`;
  },
  kinds: (kinds) => list(kinds, 'and', 'a few other kinds'),
  names: (all) => names(all, 'and', (n) => `${n}\u00a0more`),
  filesTogether: (count, size) => `${count} files, ${size}`,
  title: {
    unreadable: (n) => `${theseEn(n)} cannot be opened`,
    empty: (n) => `${theseEn(n)} ${be(n)} empty`,
    bad_name: (n) => (n > 1 ? `${n} files need another name` : 'The file needs another name'),
    same_name: () => 'Two files have the same name',
    over_sulo: (n) => `${theseEn(n)} ${be(n)} too large`,
    too_big: (n) => `${theseEn(n)} ${be(n)} too large`,
    wrong_type: () => 'This kind of file is not accepted',
    full: () => 'This task is full',
    too_many: () => 'Too many files',
    exists: () => 'A file with this name is already there',
    gone: () => 'This file is no longer on SIKOLA',
    not_saved: () => 'SIKOLA has not saved it',
    closed: () => 'This task is closed',
    unsupported: () => 'This task is handed in on SIKOLA',
    failed: () => 'Not sent yet',
    cut_off: () => 'Not sure it was sent',
    unconfirmed: (n) => (n > 1 ? 'The files are on SIKOLA' : 'The file is on SIKOLA'),
    draft: () => 'Still a draft, not sent yet',
    handed_in: () => 'This task is already handed in',
  },
  hint: {
    unreadable: () => 'If the file is on Drive, download it first, then choose it again.',
    empty: () => 'Try opening the file first, or choose another one.',
    bad_name: () => 'Too long, or it has a character like / : * ?',
    same_name: () => 'Rename one first, or go on without the duplicate.',
    over_sulo: ({ size }) => `Above ${size}, please hand it in on SIKOLA.`,
    too_big: ({ size }) => `At most ${size} for this task.`,
    wrong_type: ({ kinds }) => `This task only takes ${kinds}.`,
    full: () => 'Remove an old file on SIKOLA if you want to replace it.',
    too_many: ({ room, bySulo }) => (bySulo ? `At most ${room} files at a time. The rest can follow.` : room === 1 ? 'This task has room for one more file.' : `This task has room for ${room} more files.`),
    exists: () => 'Rename it first, then send it again.',
    gone: () => 'The list has changed. Please check it on SIKOLA first.',
    not_saved: () => 'Please check the file on SIKOLA first.',
    closed: () => 'Your file was not sent. Try asking your lecturer.',
    unsupported: () => 'It has fields Sulo cannot fill in yet.',
    failed: () => 'Nothing was handed in, so it is safe to try again.',
    cut_off: () => 'The connection dropped. Check on SIKOLA first, so it is not sent twice.',
    unconfirmed: () => 'Sulo cannot confirm it yet. Check on SIKOLA whether it was handed in.',
    draft: () => 'It is not handed in until you send it.',
    handed_in: () => 'What has been sent can no longer be changed.',
  },
  waits: (when) => `SIKOLA is hard to reach right now. Try again ${when}.`,
  waitsAt: (clock) => `at ${clock}`,
  draftWaits: 'It may be waiting for your group. Check on SIKOLA.',
  cutOffEarlier: 'The last upload was cut off. Check on SIKOLA first, so it is not sent twice.',
  done: 'Handed in',
  received: (clock) => `SIKOLA received it at ${clock}`,
  next: 'Up next:',
  see: 'View on SIKOLA',
  finish: 'Done',
};

const WORDS: Record<Locale, Ext2SubmitWords> = { id, en };
export const submitWords = (locale: Locale): Ext2SubmitWords => WORDS[locale];
