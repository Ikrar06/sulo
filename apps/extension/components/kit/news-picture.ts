import type { ChangePicture } from '@sulo/core/view/change-kind';
import type { GlassName } from './GlassIcon';

/** The glass icon of each kind of news. */
export const NEWS_PICTURE: Record<ChangePicture, GlassName> = { grade: 'grade', task: 'task', time: 'time', material: 'material', announcement: 'announcement', attendance: 'attendance', calendar: 'calendar', activity: 'activity', sulo: 'about', other: 'reminder' };
