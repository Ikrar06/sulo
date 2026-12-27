// What the attendance recap tells between two reads. Pure.

import type { Change } from '../types';
import type { RecapRow } from './types';

/**
 * Courses where meetings were added and none of them brought a point. The first read is the baseline, and so is
 * a course that was not in it. Leave may bring no points either, so this never says "absent".
 */
export function noPoints(before: readonly RecapRow[] | null, after: readonly RecapRow[]): Change[] {
  const was = new Map((before ?? []).map((r) => [r.courseId, r]));
  return after.flatMap((row): Change[] => {
    const old = was.get(row.courseId);
    if (!old || row.points === null || row.taken <= old.taken) return [];
    // The first meeting of the semester comes with no points before it; a course that gives none says nothing.
    const got = old.points?.got ?? (old.taken === 0 ? 0 : null);
    return got !== null && row.points.max > 0 && row.points.got <= got ? [{ kind: 'no_points', courseId: row.courseId, taken: row.taken }] : [];
  });
}
