// The first use, 2.0.0: what the page says about the reading, the courses it offers, and that no step
// ever asks for a password (SIKOLA's own page does that).
import { createElement, type ReactNode } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { Connect, Reading, type ConnectPhase } from '@/components/onboarding/Connect';
import { Courses } from '@/components/onboarding/Courses';
import { Look, Name, Remind } from '@/components/onboarding/Questions';
import { Ready, type OptionalAccount } from '@/components/onboarding/Ready';
import { messagesFor } from '@sulo/core/i18n';
import { setupWords } from '@sulo/core/i18n/ext2-setup';
import { DEFAULT_REMINDERS } from '@sulo/core/reminders/settings';
import type { CourseRecord, SyncOutcome } from '@sulo/core/types';
import { barStands, besideQuestion, courseChoice, failedReason, readingParts, readyLine, savedQuestion } from '@sulo/core/view/setup-page';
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
  const bar = barStands('connect', false);
  const phases: ConnectPhase[] = ['checking', 'need_login', 'waiting', 'connected'];
  it.each(['id', 'en'] as const)('no field and no sign-in words while connecting (%s)', (locale) => {
    for (const phase of phases) {
      const page = html(createElement(Connect, { bar, phase, switching: false, onOpen: noop, onWhy: noop }), locale);
      expect(page).not.toMatch(/<input|<textarea|username|nama pengguna/i);
    }
  });
  const reading = { bar, stages: [], counts: { tasks: 0, courses: 0 }, timeZone: TZ, onAgain: noop, onOpen: noop, failed: null, until: null, rest: null };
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
    const page = (courses: CourseRecord[]) => html(createElement(Courses, { bar, courses, saving: false, onToggle: noop, onNext: noop }));
    expect(page(list)).not.toMatch(disabled);
    expect(page(list.map((c) => ({ ...c, activePin: false })))).toMatch(disabled);
  });

  it('shows earlier semesters at once where this one has nothing', () => {
    const old = { ...course(1, 'Statistika'), inProgress: false, activeScore: 0, activePin: null } as unknown as CourseRecord;
    expect(html(createElement(Courses, { bar, courses: [old], saving: false, onToggle: noop, onNext: noop }))).toContain('role="checkbox"');
  });

  it('a name can be left out', () => {
    const page = html(createElement(Name, { bar, nickname: '', year: null, now: NOW, timeZone: TZ, onBack: noop, onNext: noop, onSave: noop }));
    expect(page).not.toMatch(disabled);
    expect(page).toContain('Lewati');
  });
  it('the look that is on is the one that is chosen', () => {
    const page = html(createElement(Look, { bar, mood: 'noon-dark', theme: 'dark', dueFormat: 'both', onTheme: noop, onLocale: noop, onDueFormat: noop, onBack: noop, onNext: noop }));
    expect(page.match(/<input[^>]*>/g)!.map((i) => i.includes('checked'))).toEqual([false, true, false]);
  });
  it('the sample reminder counts the shortest time that is chosen, in both languages', () => {
    const page = (stages: (typeof DEFAULT_REMINDERS)['stages'], locale: 'id' | 'en') => html(createElement(Remind, { bar, reminders: { ...DEFAULT_REMINDERS, stages }, onStages: noop, onBack: noop, onNext: noop }), locale);
    expect(page([4320, 180], 'id')).toContain('3 jam lagi');
    expect(page([1440], 'id')).toContain('1 hari lagi');
    expect(page([60], 'en')).toContain('1 hour left');
  });
  it('the other two accounts are optional, and say why one did not connect', () => {
    const account = (over: Partial<OptionalAccount>): OptionalAccount => ({ id: 'neosia', connected: false, notice: null, busy: false, onConnect: noop, ...over });
    const page = (a: OptionalAccount) => html(createElement(Ready, { mood: 'noon', name: 'Ikrar', line: '', accounts: [a], onOpen: noop }));
    expect(page(account({}))).toContain('Opsional');
    expect(page(account({ notice: 'denied' }))).toContain('Izinnya belum diberikan');
    expect(page(account({ connected: true }))).not.toContain('Hubungkan');
  });
});

describe('the questions', () => {
  it('follow the courses one by one and lead back to them', () => {
    expect(besideQuestion('courses', 1, false)).toBe('name');
    expect(besideQuestion('name', 1, false)).toBe('look');
    expect(besideQuestion('look', 1, false)).toBe('remind');
    expect(besideQuestion('remind', 1, false)).toBe('done');
    expect(besideQuestion('name', -1, false)).toBe('courses');
    expect(besideQuestion('courses', -1, false)).toBe('courses');
  });
  it('after changing accounts only the name is asked', () => {
    expect(besideQuestion('name', 1, true)).toBe('done');
    expect(barStands('name', true)).toEqual({ at: 3, of: 3 });
    expect(barStands('remind', false)).toEqual({ at: 5, of: 5 });
  });
  it('only a question is gone on with', () => {
    expect(savedQuestion('look')).toBe('look');
    expect(savedQuestion('courses')).toBeNull();
    expect(savedQuestion(null)).toBeNull();
  });
});

describe('an account without courses', () => {
  it('goes on instead of asking to choose one', () => {
    const page = html(createElement(Courses, { bar: barStands('courses', false), courses: [], saving: false, onToggle: () => undefined, onNext: () => undefined }));
    expect(page).toContain(setupWords('id').courses.empty.title);
    expect(page).not.toContain(setupWords('id').courses.none);
    expect(page).not.toContain('disabled');
  });
});
