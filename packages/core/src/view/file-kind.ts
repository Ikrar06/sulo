// What a file is, told from its ending: it decides the picture beside its name (Figma "Ikon/Berkas", one
// color for one kind). The same table as the phone's (native/shared Course.kt). Pure.

export type FileKind = 'pdf' | 'slides' | 'spreadsheet' | 'document' | 'picture' | 'other';

const ENDINGS: Record<Exclude<FileKind, 'other'>, readonly string[]> = {
  pdf: ['pdf'],
  slides: ['ppt', 'pptx', 'pps', 'ppsx', 'odp', 'key'],
  spreadsheet: ['xls', 'xlsx', 'csv', 'ods'],
  document: ['doc', 'docx', 'odt', 'rtf', 'txt'],
  picture: ['jpg', 'jpeg', 'png', 'gif', 'webp', 'heic', 'svg'],
};
const BY_ENDING = new Map(Object.entries(ENDINGS).flatMap(([kind, endings]) => endings.map((e) => [e, kind as FileKind] as const)));

export const fileKindOf = (name: string): FileKind => BY_ENDING.get(/\.([A-Za-z0-9]+)$/.exec(name)?.[1]?.toLowerCase() ?? '') ?? 'other';
