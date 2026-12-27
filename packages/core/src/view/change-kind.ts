// Which picture a change gets in the extension's lists of news (2.0.0). Pure.

import { isNewTaskActivity } from '../radar/task-modules';
import type { Change } from '../types';

export type ChangePicture = 'grade' | 'task' | 'time' | 'material' | 'announcement' | 'other';

export function changePicture(change: Change): ChangePicture {
  switch (change.kind) {
    case 'grade_feedback':
    case 'neosia_grade':
      return 'grade';
    case 'task_added':
      return 'task';
    case 'due_changed':
      return 'time';
    case 'added':
    case 'shown':
      return isNewTaskActivity(change) ? 'task' : 'material';
    case 'removed':
    case 'renamed':
    case 'hidden':
      return 'material';
    case 'forum':
      return 'announcement';
    case 'other_notification':
      return 'other';
  }
}
