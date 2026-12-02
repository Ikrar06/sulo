// Words for the quiet ask for feedback (1.2.0, feedback/ask.ts), Indonesian and English. Full, soft
// sentences: a clipped question reads as arrogant in Indonesian.

import type { Locale } from './index';

const id = {
  label: 'Masukan untuk Sulo',
  text: 'Sulo membantumu? Ceritakan pengalamanmu lewat formulir singkat, supaya Sulo bisa terus diperbaiki.',
  open: 'Kirim masukan',
  store: 'Beri ulasan di Chrome Web Store',
  later: 'Nanti saja',
  never: 'Tidak, terima kasih',
};

export type FeedbackWords = typeof id;

const en: FeedbackWords = {
  label: 'Feedback for Sulo',
  text: 'Is Sulo helping you? Tell us about it in a short form, so Sulo can keep getting better.',
  open: 'Send feedback',
  store: 'Review on the Chrome Web Store',
  later: 'Maybe later',
  never: 'No, thanks',
};

export const feedbackWords = (locale: Locale): FeedbackWords => (locale === 'en' ? en : id);
