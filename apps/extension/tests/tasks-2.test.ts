import { describe, expect, it } from 'vitest';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { messagesFor } from '@sulo/core/i18n';
import { taskWords } from '@sulo/core/i18n/ext2-tasks';
import { planReminders } from '@sulo/core/reminders/plan';
import { DEFAULT_REMINDERS, type ReminderSettings } from '@sulo/core/reminders/settings';
import type { Task } from '@sulo/core/types';
import { dueGroup, firstPick, taskList, type ListInput } from '@sulo/core/view/task-list';
import { nextReminder, snoozeOptions } from '@sulo/core/view/task-reminder';
import { finishedDue, rowDue, spanLabel, taskFigures } from '@sulo/core/view/task-words';

const TZ = 'Asia/Makassar';
/** Monday 16 November 2026 unless told otherwise. */
const at = (hour: number, minute = 0, day = 16, month = 11) => Date.UTC(2026, month - 1, day, hour - 8, minute) / 1000;
const NOW = at(13, 48);
const task = (eventId: number, dueAt: number | null, over: Partial<Task> = {}): Task => ({ eventId, cmId: eventId, courseId: 7, name: `Tugas ${eventId}`, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt: 0, lastSeenAt: 0, missingSince: null, ...over });
const item = (eventId: number, dueAt: number | null, over: Partial<TaskItem> = {}): TaskItem => ({
  task: task(eventId, dueAt),
  status: 'pending',
  personalDue: false,
  state: { eventId, doneManually: false, snoozedUntil: null, steps: [], note: '' },
  courseName: 'Mekanika Fluida',
  courseColor: 1,
  graded: false,
  gradeRead: null,
  ...over,
});
const list = (items: TaskItem[], over: Partial<ListInput> = {}) => taskList({ items, filter: 'open', courseId: null, query: '', lingering: new Set(), now: NOW, timeZone: TZ, ...over });
const shape = (r: ReturnType<typeof taskList>) => r.groups.map((g) => [g.key, g.items.map((i) => i.task.eventId)]);

const open = [item(1, at(9)), item(2, at(17)), item(3, at(9, 0, 17)), item(4, at(23, 59, 22)), item(5, at(9, 0, 23)), item(6, at(9, 0, 30)), item(7, null)];
const finished = [
  item(11, at(9, 0, 1), { status: 'done' }),
  item(12, at(9, 0, 3), { status: 'done' }),
  item(13, at(9, 0, 2), { status: 'submitted' }),
  item(14, at(9, 0, 1, 9), { status: 'past' }),
  item(15, at(9, 0, 4), { status: 'done', graded: true }),
];
const elsewhere = item(16, at(9, 0, 18), { status: 'inactive', courseName: 'Lama' });

describe('the groups of Tugas', () => {
  it('goes by local days, the next seven being this week', () => {
    expect(dueGroup(NOW, NOW, TZ)).toBe('today');
    expect(dueGroup(NOW - 1, NOW, TZ)).toBe('overdue');
    expect(shape(list(open))).toEqual([['overdue', [1]], ['today', [2]], ['week', [3, 4]], ['nextWeek', [5]], ['later', [6]], ['undated', [7]]]);
  });
  it('tells finished tasks apart by how Sulo knows it, newest first', () => {
    expect(shape(list([...open, ...finished, elsewhere], { filter: 'finished' }))).toEqual([['graded', [15]], ['marked', [12, 11]], ['submitted', [13]], ['past', [14]]]);
  });
  it('shows a course that is not followed under all only', () => {
    expect(shape(list([open[1]!, finished[0]!, elsewhere], { filter: 'all' }))).toEqual([['today', [2]], ['marked', [11]], ['unfollowed', [16]]]);
    expect(list([elsewhere]).shows).toBe('all_clear');
  });
  it('keeps a task just ticked in its place', () => {
    const ticked = item(2, at(17), { status: 'done' });
    expect(shape(list([ticked], { lingering: new Set([2]) }))).toEqual([['today', [2]]]);
    expect(list([ticked]).shows).toBe('all_clear');
  });
  it('finds a course by what SIKOLA calls it too', () => {
    const fullNames = new Map([[7, 'MEKANIKA FLUIDA DASAR']]);
    expect(list([open[1]!], { query: 'dasar' }).shows).toBe('no_match');
    const found = list([open[1]!], { query: 'dasar', fullNames });
    expect(found.groups[0]!.items[0]).toBe(open[1]);
  });
  it('writes the time of a finished task as a day, never as how late it is', () => {
    const words = (due: number) => finishedDue(due, NOW, TZ, messagesFor('id'), taskWords('id'));
    expect([at(9), at(9, 0, 15), at(9, 0, 13), at(9, 0, 10), at(9, 0, 9), at(9, 0, 20)].map(words)).toEqual(['09.00', 'Kemarin', 'Jumat', 'Selasa', '9 Nov', '20 Nov']);
  });
  it('searches every task whatever the filter and the course say, finished ones last', () => {
    const items = [...open, ...finished, elsewhere];
    expect(shape(list(items, { query: 'tugas 1', courseId: 99 as never }))).toEqual([['overdue', [1]], ['graded', [15]], ['marked', [12, 11]], ['submitted', [13]], ['past', [14]], ['unfollowed', [16]]]);
    expect(list(items, { query: 'zzz' }).shows).toBe('no_match');
  });
  it('says why there is nothing', () => {
    expect(list([]).shows).toBe('none_yet');
    expect(list(open, { filter: 'finished' }).shows).toBe('nothing_here');
    expect(list(open, { courseId: 99 as never }).shows).toBe('nothing_here');
  });
  it('opens with the nearest task that can still be met', () => {
    expect(firstPick(list(open).groups)?.task.eventId).toBe(2);
    expect(firstPick(list([open[0]!]).groups)?.task.eventId).toBe(1);
    expect(firstPick([])).toBeNull();
  });
});

describe('the words of a task', () => {
  const m = messagesFor('id');
  const w = taskWords('id');
  const due = (dueAt: number | null) => rowDue(dueAt, NOW, TZ, m, w);
  it('leaves out of a row what its heading already says', () => {
    expect([due(at(9, 0, 14)), due(at(11)), due(at(17)), due(at(9, 0, 17)), due(at(9, 0, 18)), due(at(9, 0, 24)), due(at(9, 0, 30)), due(null)]).toEqual(['2 hari', '2 jam', '17.00', 'Besok', 'Rabu', 'Selasa 24', '30 Nov', '']);
  });
  it('rounds a span down, but never to nothing', () => {
    expect([spanLabel(20, m), spanLabel(52 * 60, m), spanLabel(6 * 3600 + 52 * 60, m), spanLabel(3 * 3600, m), spanLabel(2 * 86_400 + 7200, m)]).toEqual(['1 menit', '52 menit', '6 jam 52 menit', '3 jam', '2 hari']);
  });
  const figures = (i: TaskItem) => taskFigures(i, NOW, TZ, m, w);
  it('gives the three figures, and the whole date when it is not today', () => {
    expect(figures(open[1]!)).toEqual({ rows: [['left', '3 jam 12 menit'], ['due', 'Hari ini, 17.00'], ['status', 'Belum terkumpul']], line: null });
    expect(figures(item(3, at(16, 0, 18)))).toEqual({ rows: [['left', '2 hari'], ['due', 'Rabu, 16.00'], ['status', 'Belum terkumpul']], line: 'Rabu, 18 November pukul 16.00' });
    expect(figures(open[0]!).rows[0]).toEqual(['late', '4 jam 48 menit']);
    expect(figures(open[6]!).rows).toEqual([['due', 'Belum ada'], ['status', 'Belum terkumpul']]);
  });
  it('does not say how late a finished task is', () => {
    expect(figures(finished[0]!)).toEqual({ rows: [['due', '1 November'], ['status', 'Selesai']], line: null });
    expect(figures(finished[4]!).rows[1]).toEqual(['status', 'Sudah dinilai']);
  });
  it('has the same words in English', () => {
    const e = messagesFor('en');
    expect(rowDue(at(9, 0, 24), NOW, TZ, e, taskWords('en'))).toBe('Tuesday 24');
  });
});

describe('the next reminder', () => {
  const by = (over: Partial<ReminderSettings> = {}): ReminderSettings => ({ ...DEFAULT_REMINDERS, morning: { enabled: false, atMin: 420 }, ...over });
  it('is the next stage, moved past the quiet hours unless it is the last one', () => {
    expect(nextReminder(at(20, 40), null, NOW, by(), TZ)).toEqual({ at: at(17, 40), stage: 180 });
    expect(nextReminder(at(23, 0, 18), null, NOW, by(), TZ)).toEqual({ at: at(6, 0, 18), stage: 1440 });
    expect(nextReminder(at(2, 0, 17), null, NOW, by(), TZ)).toEqual({ at: at(23), stage: 180 });
  });
  it('is the time it was put off to, and nothing before that', () => {
    expect(nextReminder(at(20, 40), at(18), NOW, by(), TZ)).toEqual({ at: at(18), stage: null });
  });
  it('is nothing when all have passed, or while reminders are off', () => {
    expect(nextReminder(at(15), null, NOW, by(), TZ)).toBeNull();
    expect(nextReminder(at(9, 0, 20), null, NOW, by({ enabled: false }), TZ)).toBeNull();
  });
  it('agrees with the planner that sends them', () => {
    const settings = [by(), by({ quiet: { enabled: false, startMin: 0, endMin: 0 } }), by({ lastStageDuringQuiet: false, stages: [360, 60] }), by({ quiet: { enabled: true, startMin: 60, endMin: 420 } })];
    let compared = 0;
    for (const s of settings)
      for (let h = 1; h < 110; h += 3)
        for (const snooze of [null, 1, 9, 17]) {
          const t = task(1, NOW + h * 3600);
          const until = snooze === null ? null : NOW + snooze * 3600;
          const plan = planReminders({
            now: NOW, timeZone: TZ, tasks: [t], taskState: { 1: { eventId: 1, doneManually: false, snoozedUntil: until, steps: [], note: '' } }, activeCourseIds: new Set([7 as never]),
            settings: s, sent: {}, lastCycleAt: NOW, session: { state: 'OK' as never, expiredAt: null },
          });
          const planned = plan.nextAt !== null && plan.nextAt < t.dueAt! ? plan.nextAt : null;
          expect(nextReminder(t.dueAt!, until, NOW, s, TZ)?.at ?? null, `${h} ${snooze}`).toBe(planned);
          compared += 1;
        }
    expect(compared).toBeGreaterThan(500);
  });
  it('can only be put off to a time that still comes before the deadline', () => {
    const kinds = (dueAt: number, s = by()) => snoozeOptions(dueAt, NOW, s, TZ).map((o) => o.kind);
    expect(kinds(at(15))).toEqual(['hour']);
    expect(kinds(at(20, 40))).toEqual(['hour', 'hours3']);
    expect(kinds(at(9, 0, 17))).toEqual(['hour', 'hours3', 'morning']);
    expect(kinds(at(9, 0, 17), by({ enabled: false }))).toEqual([]);
  });
});
