// Words for "Pindai presensi" on the phone (1.2.0), Indonesian and English. The scanner opens SIKOLA's own
// attendance page; SIKOLA records, never Sulo, and the words say so.

import type { Locale } from './index';
import type { AttendanceStatus } from '../presensi/types';

const id = {
  scan: 'Pindai presensi',
  byCode: 'Masukkan kode',
  now: 'Kelas sekarang',
  // First use, before the camera permission is asked: three short lines.
  introTitle: 'Pindai presensi lewat Sulo',
  intro: [
    'Halaman presensi SIKOLA terbuka dengan akunmu, tanpa masuk lagi.',
    'Yang mencatat kehadiran tetap SIKOLA. Sulo tidak menyimpan kodenya.',
    'Pakai hanya di kelas yang sedang kamu hadiri.',
  ],
  unofficial: 'Sulo tidak resmi dan tidak berafiliasi dengan Universitas Hasanuddin.',
  introGo: 'Lanjut',
  introCancel: 'Batal',
  // The native screen's own words.
  scanTitle: 'Pindai presensi',
  hint: 'Arahkan kamera ke kode QR presensi',
  notSikola: 'Ini bukan kode presensi SIKOLA',
  torchOn: 'Nyalakan senter',
  torchOff: 'Matikan senter',
  opening: 'Membuka halaman presensi SIKOLA',
  close: 'Tutup',
  offline: 'Tidak ada koneksi. Sambungkan internet, lalu pindai lagi.',
  // After the screen closed.
  checking: 'Memeriksa rincian presensi di SIKOLA',
  recorded: (status: string, time: string) => `Tercatat ${status} di SIKOLA untuk pertemuan hari ini${time ? ` (${time})` : ''}.`,
  notSeen: 'Kehadiranmu belum terlihat tercatat di SIKOLA. Kalau kodenya sudah berganti, pindai lagi.',
  visited: 'Halaman presensi SIKOLA sudah dibuka. Lihat hasilnya di Presensi.',
  loginRequired: 'Sesi SIKOLA-mu sudah berakhir. Masuk lagi ke SIKOLA, lalu pindai ulang.',
  noCamera: 'Sulo perlu izin kamera untuk memindai. Kamu bisa mengizinkannya di pengaturan HP, atau pakai "Masukkan kode".',
  busy: 'Sulo sedang memperbarui data. Coba pindai lagi sebentar lagi.',
  again: 'Pindai lagi',
  pickCourse: 'Pilih kelasnya',
  status: { present: 'hadir', late: 'terlambat', excused: 'izin', absent: 'alpa' } as Record<Exclude<AttendanceStatus, 'unknown'>, string>,
};

export type AttendanceScanWords = typeof id;

const en: AttendanceScanWords = {
  scan: 'Scan attendance',
  byCode: 'Enter a code',
  now: 'Class now',
  introTitle: 'Scan attendance with Sulo',
  intro: [
    'SIKOLA\'s attendance page opens with your account, no second sign-in.',
    'SIKOLA records your attendance. Sulo does not keep the code.',
    'Use it only in a class you are attending.',
  ],
  unofficial: 'Sulo is unofficial and not affiliated with Universitas Hasanuddin.',
  introGo: 'Continue',
  introCancel: 'Cancel',
  scanTitle: 'Scan attendance',
  hint: 'Point the camera at the attendance QR code',
  notSikola: 'This is not a SIKOLA attendance code',
  torchOn: 'Turn on the light',
  torchOff: 'Turn off the light',
  opening: 'Opening SIKOLA\'s attendance page',
  close: 'Close',
  offline: 'No connection. Connect to the internet, then scan again.',
  checking: 'Checking the attendance details in SIKOLA',
  recorded: (status, time) => `Recorded as ${status} in SIKOLA for today's session${time ? ` (${time})` : ''}.`,
  notSeen: 'Your attendance does not show as recorded in SIKOLA yet. If the code has changed, scan again.',
  visited: 'SIKOLA\'s attendance page was opened. See the result in Attendance.',
  loginRequired: 'Your SIKOLA session has ended. Sign in to SIKOLA again, then scan once more.',
  noCamera: 'Sulo needs the camera to scan. You can allow it in the phone\'s settings, or use "Enter a code".',
  busy: 'Sulo is updating its data. Please scan again in a moment.',
  again: 'Scan again',
  pickCourse: 'Choose the class',
  status: { present: 'present', late: 'late', excused: 'excused', absent: 'absent' },
};

export const attendanceScanWords = (locale: Locale): AttendanceScanWords => (locale === 'en' ? en : id);
