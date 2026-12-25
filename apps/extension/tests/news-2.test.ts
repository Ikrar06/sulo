import { describe, expect, it } from 'vitest';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { messagesFor } from '@sulo/core/i18n';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import type { Change, ChangeLogEntry } from '@sulo/core/types';
import { newsGroup, newsRow, newsSections, withSeen, type NewsFacts } from '@sulo/core/view/news-page';

const TZ = 'Asia/Makassar';
const at = (day: string, clock = '12:00') => Date.parse(`${day}T${clock}:00+08:00`) / 1000;
/** Wednesday. */
const now = at('2026-11-18', '13:48');
const URL_ = 'https://sikola-v2.unhas.ac.id/mod/assign/view.php?id=41';
const task = (more: object = {}) => ({ task: { eventId: 9, cmId: 41, name: 'Kuis pekan 4' }, gradeRead: null, ...more }) as unknown as TaskItem;
const facts = (more: Partial<NewsFacts> = {}): NewsFacts => ({ tasks: [], followed: new Set([7]), courseNames: { 7: 'Mekanika Fluida' }, now, timeZone: TZ, m: messagesFor('id'), w: newsWords('id'), ...more });
const entry = (change: object, when = now, seen = false): ChangeLogEntry => ({ id: `${when}`, at: when, change: change as Change, seen, notify: true, opens: 0 });
const item = (kind: string, more: object = {}) => ({ kind, courseId: 7, cmId: 5, module: 'resource', name: 'Modul 6', url: null, since: 0, ...more });
const note = (kind: string, subject: string, contexturl: string | null = null) => ({ kind, courseId: 7, notification: { subject, contexturl } });
const row = (change: object, more: Partial<NewsFacts> = {}) => newsRow(entry(change), facts(more));

describe('what a change says', () => {
  it('names the thing and what happened to it', () => {
    expect(row(item('added'))).toMatchObject({ title: 'Modul 6 baru diunggah', line: 'Mekanika Fluida', picture: 'material' });
    expect(row(item('added', { module: 'quiz', name: 'Kuis pekan 5' }))).toMatchObject({ title: 'Tugas baru: kuis pekan 5', picture: 'task' });
    expect(row(item('hidden')).title).toBe('Modul 6 disembunyikan dosen');
    expect(row({ ...item('renamed'), from: 'Modul 6', to: 'Modul 6B' })).toMatchObject({ title: 'Modul 6 berganti nama', line: 'Mekanika Fluida, jadi Modul 6B' });
    expect(row(item('added', { name: ' ' })).title).toBe('Materi baru diunggah');
  });
  it('says which way a deadline went, and to when', () => {
    const due = (from: number | null, to: number | null) => row({ kind: 'due_changed', courseId: 7, eventId: 1, cmId: null, name: 'Logbook pekan 3', from, to, url: '' });
    const [early, late] = [at('2026-11-20'), at('2026-11-24', '23:59')];
    expect(due(early, late)).toMatchObject({ title: 'Tenggat logbook pekan 3 diundur', line: 'Mekanika Fluida, jadi Selasa 23.59', picture: 'time' });
    expect(due(late, early).title).toBe('Tenggat logbook pekan 3 dimajukan');
    expect(due(null, early).title).toBe('Tenggat logbook pekan 3 ditetapkan');
    expect(due(early, null)).toMatchObject({ title: 'Tenggat logbook pekan 3 dihapus', line: 'Mekanika Fluida' });
  });
  it('keeps names with other capitals as they are', () => {
    expect(row({ kind: 'task_added', courseId: 7, eventId: 1, cmId: null, name: 'UTS', dueAt: at('2026-11-19', '08:00'), url: '' })).toMatchObject({ title: 'Tugas baru: UTS', line: 'Mekanika Fluida, tenggat besok 08.00' });
  });
  it('calls it a grade only once one was read, and never writes its number', () => {
    const graded = note('grade_feedback', 'x 95', URL_);
    expect(row(graded).title).toBe('Nilai atau komentar baru');
    expect(row(graded, { tasks: [task()] }).title).toBe('Nilai atau komentar baru: kuis pekan 4');
    const read = row(graded, { tasks: [task({ gradeRead: { kind: 'graded', text: '95' } })] });
    expect(read.title).toBe('Nilai kuis pekan 4 keluar');
    expect(JSON.stringify(read)).not.toContain('95');
    expect(row({ kind: 'neosia_grade', courseId: null, key: 'k', name: 'Statistika' })).toMatchObject({ title: 'Nilai akhir Statistika keluar', line: 'Dari NEOSIA', to: { hash: '#nilai' } });
  });
});

describe('where it leads', () => {
  it('to the task, then the course, then SIKOLA', () => {
    expect(row(note('grade_feedback', 's', URL_), { tasks: [task()] }).to).toEqual({ hash: '#tugas/9' });
    expect(row(note('grade_feedback', 's', URL_)).to).toEqual({ url: URL_ });
    expect(row(item('added', { url: 'https://sikola-v2.unhas.ac.id/x' })).to).toEqual({ hash: '#mata-kuliah/7' });
    expect(row(item('added', { url: 'https://sikola-v2.unhas.ac.id/x' }), { followed: new Set() }).to).toEqual({ url: 'https://sikola-v2.unhas.ac.id/x' });
    expect(row(note('forum', 'Kelas pindah', URL_), { tasks: [task()] }).to).toEqual({ url: URL_ });
  });
  it('nowhere for what is gone', () => {
    expect(row(item('removed')).to).toBeNull();
    expect(row(item('hidden')).to).toBeNull();
    expect(row(note('other_notification', 's')).to).toBeNull();
  });
});

describe('the headings', () => {
  it('follow the local day and the week from Monday', () => {
    const group = (day: string, clock?: string) => newsGroup(at(day, clock), now, TZ);
    expect(group('2026-11-19')).toBe('today');
    expect(group('2026-11-18', '00:01')).toBe('today');
    expect(group('2026-11-17', '23:59')).toBe('yesterday');
    expect(group('2026-11-16')).toBe('thisWeek');
    expect(group('2026-11-15')).toBe('lastWeek');
    expect(group('2026-11-09')).toBe('lastWeek');
    expect(group('2026-11-08')).toBe('older');
    // On a Monday the day before is yesterday, not last week.
    expect(newsGroup(at('2026-11-15'), at('2026-11-16'), TZ)).toBe('yesterday');
  });
  it('write the time their way', () => {
    const when = (day: string) => newsRow(entry(item('added'), at(day, '11:20')), facts()).when;
    expect(when('2026-11-17')).toBe('11.20');
    expect(when('2026-11-12')).toBe('Kamis');
    expect(when('2026-11-02')).toBe('2 November');
  });
  it('hold the newest first, and only what the filters let through', () => {
    const log = [entry(item('added'), at('2026-11-10')), entry(note('forum', 'a'), now), entry(item('added', { courseId: 8 }), at('2026-11-18', '08:00'))];
    expect(newsSections(log, { kind: null, courseId: null }, facts()).map((s) => [s.key, s.rows.length])).toEqual([['today', 2], ['lastWeek', 1]]);
    expect(newsSections(log, { kind: 'materials', courseId: '7' }, facts()).map((s) => s.key)).toEqual(['lastWeek']);
    expect(newsSections(log, { kind: 'grades', courseId: null }, facts())).toEqual([]);
  });
});

it('marks only the ones asked for, and takes it back', () => {
  const log = [entry(item('added'), 1), entry(item('added'), 2, true), entry(item('added'), 3)];
  const read = withSeen(log, new Set(['1']), true);
  expect(read.map((e) => e.seen)).toEqual([true, true, false]);
  expect(withSeen(read, new Set(['1']), false)).toEqual(log);
});
