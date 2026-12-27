// Which dates that matter to students moved between two revisions of the academic calendar. Pure.

import type { Change } from '../types';
import { notifyKindOf } from './notify.ts';
import type { CalendarFile, Kegiatan } from './schema.ts';

const last = (e: Kegiatan) => e.selesai ?? e.mulai;

/** Only within one academic year, and only what is not over on either date. */
export function movedDates(before: CalendarFile, after: CalendarFile, today: string): Change[] {
  if (before.tahun_ajaran !== after.tahun_ajaran) return [];
  const was = new Map(before.kegiatan.map((e) => [e.id, e]));
  return after.kegiatan.flatMap((e): Change[] => {
    const old = was.get(e.id);
    if (!old || notifyKindOf(e) === null || (old.mulai === e.mulai && old.selesai === e.selesai)) return [];
    if (last(old) < today && last(e) < today) return [];
    return [{ kind: 'calendar_moved', courseId: null, key: e.id, name: e.judul, start: e.mulai, end: e.selesai }];
  });
}
