// The first use, 2.0.0: what the page says about the reading, the courses it offers, and that no step
// ever asks for a password (SIKOLA's own page does that).
import { createElement, type ReactNode } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { Connect, Reading, type ConnectPhase } from '@/components/onboarding/Connect';
import { Courses } from '@/components/onboarding/Courses';
import { messagesFor } from '@sulo/core/i18n';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import type { CourseRecord, SyncOutcome } from '@sulo/core/types';
import { courseChoice, failedReason, readingParts, readyLine } from '@sulo/core/view/setup-page';
import { samplePopup } from '@sulo/core/view/setup-sample';
import { I18nProvider } from '@sulo/ui/i18n';

const TZ = 'Asia/Makassar';
const NOW = Date.UTC(2026, 8, 22, 4) / 1000;
const ok = (stage: 'tasks' | 'courses' | 'attendance') => ({ stage, result: 'ok' as const });
const stands = (...args: Parameters<typeof readingParts>) => readingParts(...args).map((p) => p.stands);
const html = (node: ReactNode, locale: 'id' | 'en' = 'id') => renderToStaticMarkup(createElement(I18nProvider, { locale, children: node }));

const course = (id: number, name: string, over: Partial<CourseRecord> = {}): CourseRecord => ({
  id,
  fullname: name,
  shortname: name,
  startdate: 0,
  enddate: 0,
  parsed: { name, classLetter: null, program: null, code: null, matched: false },
  inProgress: true,
  past: false,
  activeScore: 8,
  activeReasons: ['inprogress'],
  activePin: null,
  alias: null,
  color: null,
  ...over,
});

describe('readingParts', () => {
  it('follows the stages as they end', () => {
    expect(stands([], 'running')).toEqual(['now', 'later', 'later']);
    expect(stands([ok('tasks')], 'running')).toEqual(['done', 'now', 'later']);
    expect(stands([ok('tasks'), ok('courses'), ok('attendance')], 'running')).toEqual(['done', 'done', 'done']);
  });
  it('marks where it failed, and only there', () => {
    expect(stands([], 'failed')).toEqual(['failed', 'later', 'later']);
    expect(stands([ok('tasks'), { stage: 'courses', result: 'failed' }], 'failed')).toEqual(['done', 'failed', 'later']);
  });
  it("calls nothing failed when Sulo's own limits stopped it", () => {
    expect(stands([ok('tasks'), { stage: 'courses', result: 'failed' }], 'resting')).toEqual(['done', 'waits', 'waits']);
  });
});

describe('failedReason', () => {
  it.each([
    [null, 'busy'],
    [{ status: 'offline' }, 'offline'],
    [{ status: 'parser_broken' }, 'unreadable'],
    [{ status: 'sikola_action_needed' }, 'action'],
    [{ status: 'server_error' }, 'sikola'],
    [{ status: 'skipped', reason: 'BUSY' }, 'busy'],
    [{ status: 'skipped', reason: 'DISABLED_REMOTELY' }, 'stopped'],
  ])('%j is %s', (outcome, reason) => {
    expect(failedReason(outcome as SyncOutcome | null)).toBe(reason);
  });
});

describe('courseChoice', () => {
  const list = [course(1, 'Statistika'), course(2, 'Etika Profesi'), course(3, 'Kalkulus', { inProgress: false, past: true, activeScore: 0 })];
  it('puts earlier semesters apart, by name', () => {
    const { now, older, olderCount, searchable } = courseChoice(list, '');
    expect([now.map((c) => c.id), older.map((c) => c.id), olderCount, searchable]).toEqual([[2, 1], [3], 1, false]);
  });
  it('a tick never moves a course', () => {
    const ticked = list.map((c) => ({ ...c, activePin: c.id === 3 }));
    expect(courseChoice(ticked, '').now.map((c) => c.id)).toEqual([2, 1]);
    expect(courseChoice(ticked, '').older.map((c) => c.id)).toEqual([3]);
  });
  it('searches both, and the count stays', () => {
    const { now, older, olderCount } = courseChoice(list, ' KALK ');
    expect([now.length, older.length, olderCount]).toEqual([0, 1, 1]);
  });
});

describe('readyLine', () => {
  const m = messagesFor('id');
  const w = setupWords('id').ready;
  const view = (dueAt: (number | null)[], pendingCount = dueAt.length) => ({ pendingCount, groups: [{ rows: dueAt.map((d) => ({ dueAt: d })) }] }) as unknown as Parameters<typeof readyLine>[0];
  it('says how many and the nearest one ahead', () => {
    expect(readyLine(view([NOW - 60, NOW + 3600]), NOW, TZ, m, w)).toContain('2 tugas');
    expect(readyLine(view([NOW - 60, NOW + 3600]), NOW, TZ, m, w)).toContain('13.00');
  });
  it('names no deadline that has passed or is not set', () => {
    expect(readyLine(view([NOW - 60, null]), NOW, TZ, m, w)).toBe(w.open(2));
    expect(readyLine(view([], 0), NOW, TZ, m, w)).toBe(w.nothing);
  });
});

describe('samplePopup', () => {
  it.each(['morning', 'noon', 'afternoon', 'night', 'noon-dark'] as const)('at %s a class is on and tasks are ahead', (mood) => {
    const { view, now, context } = samplePopup(NOW, mood, TZ, messagesFor('id'));
    expect(view.pendingCount).toBeGreaterThan(3);
    expect(view.groups.flatMap((g) => g.rows).some((r) => r.dueAt! > now)).toBe(true);
    expect(context.meetings).toHaveLength(1);
  });
});

describe('the steps', () => {
  const noop = () => {};
  const phases: ConnectPhase[] = ['checking', 'need_login', 'waiting', 'connected'];
  it.each(['id', 'en'] as const)('no field and no sign-in words while connecting (%s)', (locale) => {
    for (const phase of phases) {
      const page = html(createElement(Connect, { phase, switching: false, onOpen: noop, onWhy: noop }), locale);
      expect(page).not.toMatch(/<input|<textarea|username|nama pengguna/i);
    }
  });
  const reading = { stages: [], counts: { tasks: 0, courses: 0 }, timeZone: TZ, onAgain: noop, onOpen: noop, failed: null, until: null, rest: null };
  const disabled = / disabled=""/;
  it('a short pause keeps "Lanjutkan" off until it is over', () => {
    expect(html(createElement(Reading, { ...reading, rest: { kind: 'short', until: Date.now() / 1000 + 600 } }))).toMatch(disabled);
    expect(html(createElement(Reading, { ...reading, rest: { kind: 'short', until: Date.now() / 1000 - 5 } }))).not.toMatch(disabled);
  });
  it('after a failure it says when, and waits with it', () => {
    const at = Math.floor(Date.now() / 1000) + 600;
    const waiting = html(createElement(Reading, { ...reading, failed: 'offline', until: at }));
    expect(waiting).toMatch(disabled);
    expect(waiting).toContain('Bisa dicoba lagi');
    expect(html(createElement(Reading, { ...reading, failed: 'busy' }))).not.toMatch(disabled);
  });
  it("the day's limit offers no button at all", () => {
    expect(html(createElement(Reading, { ...reading, rest: { kind: 'day' } }))).not.toContain('<button');
  });
  it('going on needs at least one course', () => {
    const list = [course(1, 'Statistika')];
    const page = (courses: CourseRecord[]) => html(createElement(Courses, { courses, saving: false, onToggle: noop, onNext: noop }));
    expect(page(list)).not.toMatch(disabled);
    expect(page(list.map((c) => ({ ...c, activePin: false })))).toMatch(disabled);
  });
});
