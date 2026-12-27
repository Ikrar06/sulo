// Which updates may notify ("Kabar terbaru" panel). Device-wide, stored in
// the preferences. Everything is still logged; these only gate notifications.

import { z } from 'zod';
import type { Change } from '../types';

export type UpdateCategory = 'materials' | 'deadlines' | 'grades' | 'forum' | 'attendance' | 'campus';
export const UPDATE_CATEGORIES: readonly UpdateCategory[] = ['materials', 'deadlines', 'grades', 'forum', 'attendance', 'campus'];

export type UpdateSettings = Record<UpdateCategory, boolean>;
export const DEFAULT_UPDATES: UpdateSettings = { materials: true, deadlines: true, grades: true, forum: true, attendance: true, campus: true };

export const updateSettingsSchema = z
  // The last two came with 2.0.0: without them, what was chosen for the others stays.
  .object({ materials: z.boolean(), deadlines: z.boolean(), grades: z.boolean(), forum: z.boolean(), attendance: z.boolean().catch(true), campus: z.boolean().catch(true) })
  .catch(DEFAULT_UPDATES);

export function categoryOf(change: Change): UpdateCategory | null {
  switch (change.kind) {
    case 'added':
    case 'shown':
    case 'task_added':
      return 'materials';
    case 'due_changed':
      return 'deadlines';
    case 'grade_feedback':
    case 'neosia_grade':
      return 'grades';
    case 'forum':
      return 'forum';
    case 'no_points':
      return 'attendance';
    case 'calendar_moved':
    case 'schedule_changed':
    case 'activity_status':
      return 'campus';
    default:
      return null;
  }
}
