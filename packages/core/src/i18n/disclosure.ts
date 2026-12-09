// The word under a short help line that opens the rest of it (owner decision,
// 9 Dec 2026: help under a setting is one short sentence; the reasons and
// details sit behind "Selengkapnya"). The same on the phone and in the extension.

import type { Locale } from './index';

const id = { more: 'Selengkapnya', less: 'Sembunyikan' };
const en: typeof id = { more: 'Read more', less: 'Show less' };

export const disclosureWords = (locale: Locale): typeof id => (locale === 'en' ? en : id);
