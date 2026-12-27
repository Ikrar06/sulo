// "Kabar" (2.0.0): everything that changed, newest first, and beside it what may also come as a
// notification. Opening the page reads nothing off: a row is read once it is pressed, or with "Tandai dibaca".

import { useEffect, useMemo, useRef, useState } from 'react';
import { useI18n } from '@sulo/ui/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { useToast } from '@sulo/ui/ui/toast';
import { Bone } from '@/components/kit/Bone';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { CheckIcon } from '@/components/kit/icons';
import { useArrived } from '@/components/kit/motion';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { buildTaskItems } from '@sulo/core/dashboard/tasks';
import { formatAgo } from '@sulo/core/format/time';
import { ext2Words } from '@sulo/core/i18n';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import type { UpdateCategory } from '@sulo/core/radar/settings';
import { newsSections, withSeen, type NewsRow } from '@sulo/core/view/news-page';
import { MessageWindow, messageText } from '../../Notices';
import { local, timeZone } from '../data';
import { HeaderNote, HeaderTools } from '../header-tools';
import { NewsLine } from '../news/NewsLine';
import { NewsLoading } from '../news/Loading';
import { Notices } from '../news/Notices';
import type { PageProps } from '../types';
import '@/components/kit/kit.css';
import '../news/news.css';

/** In the order of the row above the list. */
const KINDS: readonly UpdateCategory[] = ['grades', 'deadlines', 'materials', 'forum', 'attendance', 'campus'];
const UNDO_MS = 6000;

export function KabarPage({ data, actions, route }: PageProps) {
  const { m, locale } = useI18n();
  const w = newsWords(locale);
  const toast = useToast();
  const { now, user, view, prefs } = data;
  const entries = view.updates;
  // #kabar/<courseId> (from a notification) opens filtered to that course.
  const [courseId, setCourseId] = useState<string | null>(route.detail);
  useEffect(() => {
    if (route.detail) setCourseId(route.detail);
  }, [route.detail]);
  const [kind, setKind] = useState<UpdateCategory | null>(null);

  const loading = view.syncing && view.lastSyncAt === null && entries.length === 0;
  const arrived = useArrived(loading);
  const facts = useMemo(
    () => ({ tasks: user ? buildTaskItems(user) : [], followed: activeCourseIds(user?.courses ?? []), courseNames: view.courseNames, now, timeZone, m, w }),
    [user, view.courseNames, now, m, w],
  );
  const { closed } = data.notices;
  const sections = useMemo(() => newsSections(entries, { kind, courseId }, facts, closed.map((b) => ({ id: b.id, at: b.start, ...messageText(b, locale) }))), [entries, kind, courseId, facts, closed, locale]);
  const [reading, setReading] = useState<string | null>(null);
  const message = closed.find((b) => b.id === reading);
  const courses = useMemo(() => {
    const ids = new Set(entries.flatMap((e) => (e.change.courseId === null ? [] : [String(e.change.courseId)])));
    if (courseId !== null) ids.add(courseId);
    return [...ids].map((id) => ({ id, name: view.courseNames[id] ?? 'SIKOLA' })).sort((a, b) => a.name.localeCompare(b.name, 'id'));
  }, [entries, courseId, view.courseNames]);

  /** What "Urungkan" makes unread again. One opened in the meantime stays read. */
  const marked = useRef<Set<string>>(new Set());
  const setSeen = (ids: ReadonlySet<string>, seen: boolean) => actions.updateUser('changes', (log) => withSeen(log, ids, seen));
  const markAll = () => {
    const ids = new Set(entries.filter((e) => !e.seen).map((e) => e.id));
    marked.current = ids;
    void setSeen(ids, true);
    toast.show({ message: w.marked, duration: UNDO_MS, action: { label: w.undo, onClick: () => void setSeen(marked.current, false) } });
  };
  const open = (row: NewsRow) => {
    if (row.to && 'message' in row.to) return setReading(row.to.message);
    marked.current.delete(row.id);
    // One after the other: both write the same list. SIKOLA hears of what was really opened (note/opened).
    void setSeen(new Set([row.id]), true).then(() => actions.send({ type: 'note/opened', entryId: row.id }));
    if (row.to && 'url' in row.to) actions.openTab(row.to.url);
  };

  const ago = view.lastSyncAt ? formatAgo(view.lastSyncAt, now, m) : null;
  return (
    <>
      {view.updatesUnseen > 0 && (
        <HeaderTools>
          <button type="button" className="shell-button shell-glass outline-none focus-ring:ring-2 focus-ring:ring-focus" onClick={markAll}>
            <CheckIcon width={18} height={18} />
            {w.markAll}
          </button>
        </HeaderTools>
      )}
      <HeaderNote>{loading ? <Bone sky w={110} h={12} mt={6} /> : ext2Words(locale).note.news(view.updatesUnseen, ago)}</HeaderNote>

      {message && <MessageWindow message={message} now={now} timeZone={timeZone} canUpdate={false} closes={false} store={local} onUpdate={async () => undefined} onClose={() => setReading(null)} />}

      <div className="news" aria-busy={loading || undefined}>
        <div className="news-main">
          {(loading || entries.length > 0) && (
            <div className="news-bar">
              <div role="group" aria-label={w.kindLabel} className="news-kinds">
                {[null, ...KINDS].map((key) => (
                  <button key={key ?? 'all'} type="button" aria-pressed={kind === key} onClick={() => setKind(key)}>
                    {key === null ? w.all : w.kinds[key]}
                  </button>
                ))}
              </div>
              {/* With one course there is nothing to choose. */}
              {(courses.length > 1 || courseId !== null) && (
                <Select value={courseId ?? 'all'} onValueChange={(v) => setCourseId(v === 'all' ? null : v)}>
                  <SelectTrigger className="news-course" aria-label={w.course}>
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="all">{w.allCourses}</SelectItem>
                    {courses.map((c) => (
                      <SelectItem key={c.id} value={c.id}>
                        {c.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            </div>
          )}
          <div className={arrived}>
            {loading ? (
              <NewsLoading />
            ) : entries.length === 0 && closed.length === 0 ? (
              <div className="news-empty">
                <GlassIcon name="announcement" size={104} />
                <h2>{w.none.title}</h2>
                <p>{w.none.text}</p>
              </div>
            ) : sections.length === 0 ? (
              <div className="news-empty">
                <h2>{w.noMatchTitle}</h2>
                <p role="status">{w.noMatch(kind, courseId === null ? null : (view.courseNames[courseId] ?? null))}</p>
                <button
                  type="button"
                  className="kit-button mt-5"
                  onClick={() => {
                    setKind(null);
                    setCourseId(null);
                  }}
                >
                  {w.clear}
                </button>
              </div>
            ) : (
              sections.map(({ key, rows }) => (
                <section key={key} aria-label={w.groups[key]} className="news-group">
                  <h2>{w.groups[key]}</h2>
                  <ul>
                    {rows.map((row) => (
                      <NewsLine key={row.id} row={row} unreadLabel={w.unread} onOpen={() => open(row)} />
                    ))}
                  </ul>
                </section>
              ))
            )}
          </div>
        </div>
        <Notices w={w} locale={locale} updates={prefs.updates} quiet={prefs.reminders.quiet} onUpdates={(updates) => void actions.setPrefs({ updates })} onQuiet={(quiet) => void actions.setPrefs({ reminders: { ...prefs.reminders, quiet } })} />
      </div>
    </>
  );
}
