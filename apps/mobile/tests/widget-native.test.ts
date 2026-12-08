import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { CourseRecord } from '@sulo/core/storage';
import type { Task } from '@sulo/core/types';

// The widget's rows go to SuloWidget on Android only (widget-native.ts).
const sent: unknown[] = [];
const platform = { name: 'android' };
vi.mock('@capacitor/core', () => ({
  Capacitor: { isNativePlatform: () => platform.name !== 'web', getPlatform: () => platform.name },
  registerPlugin: () => ({ setTasks: async (p: unknown) => void sent.push(p), clear: async () => void sent.push('clear') }),
}));

const { clearWidget, focusWords, listWords, resetWidgetState, resyncWidget, sendToWidget, syncWidget, widgetTasks, WIDGET_MAX } = await import('../src/widget-native');
const { messagesFor } = await import('@sulo/core/i18n');
const { widgetWords } = await import('@sulo/core/i18n/widget');

const NOW = 1_800_000_000;
const course = { id: 7, alias: null, parsed: { name: 'MEKANIKA FLUIDA' }, color: null, activePin: true, activeScore: 0 } as unknown as CourseRecord;
const task = (eventId: number, dueAt: number | null, extra: Partial<Task> = {}): Task => ({
  eventId, cmId: null, courseId: 7, name: `Tugas ${eventId}`, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt: NOW, lastSeenAt: NOW, missingSince: null, ...extra,
});

describe('widgetTasks', () => {
  it('lists unfinished tasks nearest first, undated last, at most WIDGET_MAX', () => {
    const tasks = [task(1, null), task(2, NOW + 7200), task(3, NOW - 60), task(4, NOW + 86_400 * 3), task(5, NOW + 60), task(6, NOW + 600), task(7, NOW + 900)];
    const rows = widgetTasks({ tasks, taskState: {}, courses: [course] });
    expect(rows.map((r) => r.eventId)).toEqual([3, 5, 6, 7, 2]);
    expect(rows).toHaveLength(WIDGET_MAX);
    expect(rows[0]).toEqual({ eventId: 3, title: 'Tugas 3', course: 'Mekanika Fluida', dueAt: NOW - 60, color: expect.any(Number) });
  });

  it('leaves out tasks marked done, handed in, or of a course not followed', () => {
    const tasks = [task(1, NOW + 60), task(2, NOW + 120, { missingSince: NOW }), task(3, NOW + 180, { courseId: 99 }), task(4, NOW + 240)];
    const taskState = { 4: { eventId: 4, doneManually: true, snoozedUntil: null, steps: [], note: '' } };
    expect(widgetTasks({ tasks, taskState, courses: [course] }).map((r) => r.eventId)).toEqual([1]);
  });
});

describe('sendToWidget', () => {
  beforeEach(() => {
    sent.length = 0;
  });

  it('sends the rows with the words of the app language on Android', async () => {
    platform.name = 'android';
    await sendToWidget([], 'en', messagesFor('en'));
    expect(sent).toEqual([{ tasks: [], words: listWords('en'), focusWords: focusWords(messagesFor('en'), 'en') }]);
    expect(listWords('en').title).toBe('Upcoming tasks');
  });

  it('sends nothing on the iPhone or in the web preview', async () => {
    platform.name = 'ios';
    await sendToWidget([], 'id', messagesFor('id'));
    platform.name = 'web';
    await sendToWidget([], 'id', messagesFor('id'));
    expect(sent).toHaveLength(0);
  });
});

describe('widget words', () => {
  it('every count word has its number, in both languages', () => {
    for (const locale of ['id', 'en'] as const) for (const k of ['minutes', 'hours', 'days'] as const) expect(widgetWords(locale)[k]).toContain('{n}');
  });

  it('Indonesian and English have the same words', () => {
    expect(Object.keys(widgetWords('en')).sort()).toEqual(Object.keys(widgetWords('id')).sort());
  });
});

describe('focusWords', () => {
  it('uses the app phrases for late and left, one and many', () => {
    const en = focusWords(messagesFor('en'), 'en');
    expect(en.phrases['late.d.one']).toBe('{n} day late');
    expect(en.phrases['late.d.other']).toBe('{n} days late');
    expect(en.phrases['left.h.other']).toBe('{n} hours left');
    expect(en.open).toBe('Open');
    const id = focusWords(messagesFor('id'), 'id');
    expect(id.phrases['late.d.other']).toBe('terlambat {n} hari');
    expect(id.phrases['left.m.one']).toBe('{n} menit lagi');
    expect(id.open).toBe('Buka');
    expect(Object.keys(id.phrases)).toHaveLength(12);
    expect(id.locale).toBe('id');
  });
});

describe('syncWidget and the app lock', () => {
  const store = (locked: boolean) => ({ get: async <T,>(key: string) => (key === 'mobile:lockEnabled' ? (locked as T) : undefined) });
  const rows = [{ eventId: 1, title: 'Tugas 1', course: 'Mekanika Fluida', dueAt: NOW + 60, color: 1 }];
  const en = messagesFor('en');

  beforeEach(() => {
    sent.length = 0;
    platform.name = 'android';
    resetWidgetState();
  });

  it('writes the tasks once, and not again while nothing changed', async () => {
    await syncWidget(store(false), rows, 'en', en);
    await syncWidget(store(false), rows, 'en', en);
    expect(sent).toHaveLength(1);
    expect((sent[0] as { tasks: unknown }).tasks).toEqual(rows);
  });

  it('empties the widgets while the app lock is on, and puts the tasks back once it is off', async () => {
    await syncWidget(store(true), rows, 'en', en);
    expect(sent).toEqual(['clear']);
    await resyncWidget(store(false));
    expect(sent).toHaveLength(2);
    expect((sent[1] as { tasks: unknown }).tasks).toEqual(rows);
  });

  it('turning the lock on empties widgets that showed tasks', async () => {
    await syncWidget(store(false), rows, 'en', en);
    await resyncWidget(store(true));
    expect(sent.at(-1)).toBe('clear');
  });

  it('after a clear (another account), the next list is written again even if it is the same', async () => {
    await syncWidget(store(false), rows, 'en', en);
    await clearWidget();
    await syncWidget(store(false), rows, 'en', en);
    expect(sent).toHaveLength(3);
    expect(sent[1]).toBe('clear');
  });

  it('after an account switch, turning the lock off brings back nothing of the previous account', async () => {
    await syncWidget(store(true), rows, 'en', en);
    await clearWidget();
    sent.length = 0;
    await resyncWidget(store(false));
    expect(sent).toEqual([]);
  });

  it('a write that started unlocked cannot land after the lock was turned on', async () => {
    let locked = false;
    const live = { get: async <T,>(key: string) => (key === 'mobile:lockEnabled' ? (locked as T) : undefined) };
    const first = syncWidget(live, rows, 'en', en);
    locked = true;
    const second = resyncWidget(live);
    await Promise.all([first, second]);
    expect(sent.at(-1)).toBe('clear');
  });

  it('a lock that cannot be read counts as locked', async () => {
    const broken = { get: async () => Promise.reject(new Error('store')) };
    await syncWidget(broken, rows, 'en', en);
    expect(sent).toEqual(['clear']);
  });

  it('does nothing off Android', async () => {
    platform.name = 'ios';
    await syncWidget(store(false), rows, 'en', en);
    await clearWidget();
    expect(sent).toHaveLength(0);
  });
});
