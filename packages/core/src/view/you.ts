// The profile at the bottom of the extension's sidebar: the nickname, its first letter, and the
// semester or intake year under it.

import type { Ext2Words } from '../i18n/extension-2';

export interface YouInput {
  nickname: string;
  /** Privacy mode hides the nickname, as the greeting does. */
  privacyMode: boolean;
  /** From NEOSIA; null while it is not connected or not known. */
  semester: number | null;
  /** The intake year the user chose. The semester is never counted from it: a leave would make it wrong. */
  angkatan: number | null;
}

export interface You {
  name: string;
  /** Null: no nickname to take a letter from, a person is drawn instead. */
  initial: string | null;
  line: string | null;
}

export function youOf({ nickname, privacyMode, semester, angkatan }: YouInput, w: Ext2Words): You {
  const name = privacyMode ? '' : nickname.trim();
  const first = Array.from(name)[0];
  return {
    name: name || w.nav.kamu,
    initial: first ? first.toLocaleUpperCase() : null,
    line: semester !== null ? w.you.semester(semester) : angkatan !== null ? w.you.intake(angkatan) : null,
  };
}
