// "Tugas" (2.0.0): the list, and beside it the details of one task. Opening the page reads every
// followed course's grade report not read in the last hour (tasks/grade-sweep.ts, owner's exception of
// 27 Nov 2026); a grade's number is covered until someone asks (prefs.gradesShown, off by default).

import { useEffect, useMemo, useRef, useState } from 'react';
import { useI18n } from '@sulo/ui/i18n';
import { useToast } from '@sulo/ui/ui/toast';
import { useDoneUndo } from '@sulo/ui/dashboard/done-undo';
import type { TaskSubmitActions } from '@sulo/ui/dashboard/task-submit';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';
import { Bone } from '@/components/kit/Bone';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { CloseIcon, PlusIcon, SearchIcon } from '@/components/kit/icons';
import { useArrived } from '@/components/kit/motion';
import { Segments } from '@/components/kit/Segments';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { courseAlias } from '@sulo/core/courses/display-name';
import { buildTaskItems, type TaskItem } from '@sulo/core/dashboard/tasks';
import { formatAgo } from '@sulo/core/format/time';
import { ext2Words } from '@sulo/core/i18n';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import type { CourseGradeOutcome, TaskGradeOutcome } from '@sulo/core/tasks/grade-service';
import type { SweepResult } from '@sulo/core/tasks/grade-sweep';
import { showsGradeCard } from '@sulo/core/tasks/grade-view';
import { addStep, removeStep, setCustomDue, setNote, setSnooze, toggleStep, type TaskStateMap } from '@sulo/core/tasks/local-state';
import { addOwnTask, isOwnTask, removeOwnTask, updateOwnTask } from '@sulo/core/tasks/own';
import type { CourseId, UnixSeconds } from '@sulo/core/types';
import { firstPick, taskList, type ListFilter } from '@sulo/core/view/task-list';
import type { PrepareResult, SubmitResult } from '@sulo/core/write/submit';
import { clearSubmitInterrupted, isSubmittableModule, MESSAGE_FILE_MAX_BYTES, submitInterrupted } from '@sulo/core/write/submit-current';
import { local, timeZone } from '../data';
import { HeaderNote, HeaderTools } from '../header-tools';
import { ListLoading, PanelLoading } from '../tasks/Loading';
import { OwnTaskDialog, PersonalDueDialog } from '../tasks/TaskDialogs';
import { TaskList } from '../tasks/TaskList';
import { TaskPanel, type PanelActions } from '../tasks/TaskPanel';
import { useTaskWords } from '../tasks/words';
import type { PageProps } from '../types';
import '@/components/kit/kit.css';
import '../tasks/tasks.css';

/** The picked file as base64, for the runtime message (it carries JSON only). */
const fileBase64 = (file: File): Promise<string> =>
  new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).replace(/^data:[^,]*,/, ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });

const NO_ANSWER = { status: 'failed', reason: 'NO_ANSWER' } as const;

type Dialog = { kind: 'own'; id: number | null } | { kind: 'due'; id: number };

export function TugasPage({ d, data, actions, route }: PageProps) {
  const { m, locale } = useI18n();
  const { w } = useTaskWords();
  const toast = useToast();
  const t = d.tugas;
  const { now, prefs } = data;
  const user = data.user!;
  const items = useMemo(() => buildTaskItems(user, t.own), [user, t.own]);
  const [filter, setFilter] = useState<ListFilter>('open');
  const [courseId, setCourseId] = useState<CourseId | null>(null);
  const [query, setQuery] = useState('');
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const search = useRef<HTMLInputElement>(null);
  const done = useDoneUndo(actions, d, data.today, local);
  const state = (change: (map: TaskStateMap) => TaskStateMap) => void actions.updateUser('taskState', (map) => change(map) as typeof map);

  const loading = data.view.syncing && data.view.lastSyncAt === null && items.length === 0;
  const arrived = useArrived(loading);
  const { groups, shows } = taskList({ items, filter, courseId, query, lingering: done.lingering, now, timeZone });
  const open = items.filter((i) => i.status === 'pending').length;
  const searching = query.trim() !== '';

  // #tugas/<eventId>, from a row, a notification or another page: that task, whatever the list shows.
  const linked = route.detail !== null ? (items.find((i) => String(i.task.eventId) === route.detail) ?? null) : null;
  const picked = linked ?? firstPick(groups);
  useEffect(() => {
    if (linked) document.getElementById(`task-${linked.task.eventId}`)?.scrollIntoView({ block: 'nearest' });
    // Only for the task the page was opened with: a row someone pressed is in sight already.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  // Where the details take the list's place, they start at their top, and the list comes back where it was.
  const listTop = useRef(0);
  const inPlace = linked !== null;
  useEffect(() => {
    if (matchMedia('(min-width: 1100px)').matches) return;
    if (inPlace) {
      listTop.current = window.scrollY;
      window.scrollTo({ top: 0 });
    } else window.scrollTo({ top: listTop.current });
  }, [inPlace]);

  const courses = useMemo(() => {
    const active = activeCourseIds(user.courses);
    return user.courses.filter((c) => active.has(c.id)).sort((a, b) => courseAlias(a).localeCompare(courseAlias(b), 'id'));
  }, [user.courses]);

  // ---------- Grades ----------
  // What the check on opening marks done is said once.
  const [swept, setSwept] = useState(0);
  useEffect(() => {
    let live = true;
    void actions.send({ type: 'grades/sweep' }).then((r) => {
      if (live) setSwept((r as SweepResult | null)?.markedDone ?? 0);
    });
    return () => {
      live = false;
    };
    // Once per opening of the page.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  /** "Cek nilai kuliah ini": busy while its page loads, then one line. */
  const [courseRead, setCourseRead] = useState<{ courseId: CourseId; line: string | null } | null>(null);
  const reading = courseRead !== null && courseRead.courseId === courseId ? courseRead : null;
  const readCourse = async (id: CourseId) => {
    setCourseRead({ courseId: id, line: null });
    const o = ((await actions.send({ type: 'course/grades', courseId: id, again: true })) as CourseGradeOutcome | null) ?? NO_ANSWER;
    const why = o.status === 'failed' ? o.reason : null;
    const line =
      o.status === 'ok'
        ? t.courseGradesResult(o.graded, o.markedDone.length)
        : o.status === 'cooldown'
          ? t.gradeWait
          : why === 'REPORT_UNREADABLE'
            ? t.gradeReportUnreadable
            : why === 'SESSION_EXPIRED' || why === 'login_required'
              ? t.gradeExpired
              : t.gradeFailed;
    setCourseRead((now) => (now?.courseId === id ? { courseId: id, line } : now));
  };
  const finished = filter === 'finished' && !searching;
  const anyGrade = groups.some((g) => g.items.some((i) => i.gradeRead !== null));

  // ---------- Handing in ----------
  // Only while the maintainer has the submit switch on (owner decision 9 Dec 2026).
  const [submitOn, setSubmitOn] = useState(false);
  useEffect(() => {
    void readRemoteConfig(local)
      .then((c) => setSubmitOn(c !== null && writeAllowed(c, 'submit')))
      .catch(() => setSubmitOn(false));
  }, []);
  const submitActions: TaskSubmitActions = {
    prepare: async (cmid) => ((await actions.send({ type: 'task/submitPrepare', cmid })) as PrepareResult | null) ?? { kind: 'failed', why: 'no_answer' },
    send: async (cmid, file) => {
      const base64 = await fileBase64(file).catch(() => null);
      if (base64 === null) return { kind: 'failed', why: 'read_file' };
      return ((await actions.send({ type: 'task/submitFile', cmid, file: { name: file.name, type: file.type, base64 } })) as SubmitResult | null) ?? { kind: 'failed', why: 'no_answer' };
    },
    maxBytes: MESSAGE_FILE_MAX_BYTES,
    interrupted: (cmid) => submitInterrupted(local, cmid),
    dismissInterrupted: (cmid) => clearSubmitInterrupted(local, cmid),
  };

  // ---------- One task ----------
  const mark = (item: TaskItem, on: boolean) => {
    // The panel stays with the task just marked, instead of going on to the next one by itself.
    if (picked?.task.eventId === item.task.eventId && linked === null && matchMedia('(min-width: 1100px)').matches) location.replace(`#tugas/${item.task.eventId}`);
    if (on) done.mark(item.task.eventId, open === 1);
    else done.unmark(item.task.eventId);
  };
  const snooze = (item: TaskItem, until: UnixSeconds | null) => state((map) => setSnooze(map, item.task.eventId, until));
  const edit = (item: TaskItem) => setDialog({ kind: 'own', id: item.task.eventId });
  const panelActions = (item: TaskItem): PanelActions => {
    const { task } = item;
    const id = task.eventId;
    return {
      onDone: (on) => mark(item, on),
      onSnooze: (until) => snooze(item, until),
      onPersonalDue: () => setDialog({ kind: 'due', id }),
      onEdit: () => edit(item),
      onAddStep: (text) => state((map) => addStep(map, id, text, crypto.randomUUID())),
      onToggleStep: (step) => state((map) => toggleStep(map, id, step)),
      onRemoveStep: (step) => state((map) => removeStep(map, id, step)),
      onNote: (note) => state((map) => setNote(map, id, note)),
      onShowGrades: (gradesShown) => void actions.setPrefs({ gradesShown }),
      onGrade: showsGradeCard(task, item.status === 'done', now) ? async (cmid, again) => ((await actions.send({ type: 'task/grade', cmid, again })) as TaskGradeOutcome | null) ?? NO_ANSWER : null,
      onSubmit: submitOn && !isOwnTask(task) && task.cmId !== null && isSubmittableModule(task.module) ? submitActions : null,
    };
  };

  const ago = data.view.lastSyncAt ? formatAgo(data.view.lastSyncAt, now, m) : null;
  const closeDialog = () => setDialog(null);
  const editing = dialog?.kind === 'own' && dialog.id !== null ? (user.ownTasks.find((o) => o.id === dialog.id) ?? null) : null;
  const dueOf = dialog?.kind === 'due' ? items.find((i) => i.task.eventId === dialog.id) : undefined;

  return (
    <>
      <HeaderTools>
        <button type="button" className="kit-button" data-kind="main" data-size="medium" onClick={() => setDialog({ kind: 'own', id: null })}>
          <PlusIcon width={18} height={18} />
          {w.addTask}
        </button>
      </HeaderTools>
      <HeaderNote>{loading ? <Bone sky w={196} h={12} mt={6} /> : items.length === 0 ? w.noTasks : ext2Words(locale).note.tasks(open, ago)}</HeaderNote>

      <div className="tasks" data-picked={linked !== null || undefined} aria-busy={loading || undefined}>
        <div className="tasks-list">
          <div className="tasks-search">
            <SearchIcon width={18} height={18} />
            <input ref={search} type="search" placeholder={w.search} aria-label={w.search} value={query} onChange={(e) => setQuery(e.target.value)} />
            {query !== '' && (
              <button
                type="button"
                aria-label={w.clearSearch}
                title={w.clearSearch}
                className="tasks-step-remove absolute top-1.5 right-4"
                onClick={() => {
                  setQuery('');
                  search.current?.focus();
                }}
              >
                <CloseIcon width={16} height={16} />
              </button>
            )}
          </div>
          <div className="mt-3 flex items-center justify-between gap-2.5">
            <Segments label={w.filterLabel} quiet={searching} value={filter} onChange={setFilter} options={(['open', 'finished', 'all'] as const).map((key) => [key, w.filters[key]] as const)} />
            <Select value={courseId === null ? 'all' : String(courseId)} onValueChange={(v) => setCourseId(v === 'all' ? null : (Number(v) as CourseId))}>
              <SelectTrigger className={`tasks-course ${searching ? 'opacity-55' : ''}`} aria-label={w.course}>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="all">{w.allCourses}</SelectItem>
                {courses.map((c) => (
                  <SelectItem key={c.id} value={String(c.id)}>
                    {courseAlias(c)}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          {finished && (anyGrade || courseId !== null) && (
            <div className="mt-3 flex flex-wrap gap-2">
              {anyGrade && (
                <button type="button" className="kit-button" data-size="small" onClick={() => void actions.setPrefs({ gradesShown: !prefs.gradesShown })}>
                  {prefs.gradesShown ? w.gradesHide : w.gradesShow}
                </button>
              )}
              {/* One page for all the tasks of the course. */}
              {courseId !== null && (
                <button type="button" className="kit-button" data-size="small" disabled={reading !== null && reading.line === null} onClick={() => void readCourse(courseId)}>
                  {w.courseGrades}
                </button>
              )}
            </div>
          )}
          <p role="status" className="mt-3 text-[14px] leading-[18px] text-muted-foreground empty:hidden">
            {finished && reading ? (reading.line ?? t.gradeLoading) : swept > 0 ? t.gradesSwept(swept) : null}
          </p>

          <div className={arrived}>
          {loading ? (
            <ListLoading />
          ) : shows === 'list' ? (
            <TaskList
              // Another filter is another list: its rows do not glide from where they were in the last one.
              key={`${filter} ${courseId ?? ''} ${query}`}
              groups={groups}
              selected={picked?.task.eventId ?? null}
              now={now}
              countdown={prefs.dueFormat === 'countdown'}
              reminders={prefs.reminders}
              grades={prefs}
              collapsing={done.collapsing}
              onDone={mark}
              onSnooze={snooze}
              onEdit={edit}
            />
          ) : shows === 'nothing_here' ? (
            <p className="mt-10 text-center text-[15px] text-muted-foreground">{courseId !== null ? w.nothingInCourse : w.nothingHere[filter]}</p>
          ) : null}
          </div>
        </div>

        {loading ? (
          <div className="tasks-panel">
            <PanelLoading />
          </div>
        ) : picked ? (
          <div className={`tasks-panel ${arrived ?? ''}`}>
            <TaskPanel key={picked.task.eventId} item={picked} d={d} now={now} countdown={prefs.dueFormat === 'countdown'} reminders={prefs.reminders} gradesShown={prefs.gradesShown} actions={panelActions(picked)} />
          </div>
        ) : null}

        {!loading && (shows === 'none_yet' || shows === 'all_clear' || shows === 'no_match') && (
          <div className={`tasks-empty ${arrived ?? ''}`} data-beside={linked !== null || undefined}>
            {shows === 'none_yet' ? <GlassIcon name="task" size={104} /> : shows === 'no_match' ? <SearchIcon width={46} height={46} /> : <SuloMascot mood={done.justCleared ? 'celebrate' : 'happy'} size={104} followCursor effects />}
            <h2 className="mt-4 text-[26px] leading-8 tracking-[-0.8px]">{w.empty[shows].title}</h2>
            <p className="mt-2 max-w-[360px] text-[15.5px] leading-[22px] text-muted-foreground">{w.empty[shows].text}</p>
            {shows === 'no_match' && (
              <button type="button" className="kit-button mt-5" onClick={() => setQuery('')}>
                {w.clearSearch}
              </button>
            )}
          </div>
        )}
      </div>

      {dialog?.kind === 'own' && (
        <OwnTaskDialog
          editing={editing}
          courses={user.courses}
          cancelLabel={d.common.cancel}
          saveLabel={t.ownSave}
          onClose={closeDialog}
          onSave={(input) => {
            void actions.updateUser('ownTasks', (list) => (editing ? updateOwnTask(list, editing.id, input) : addOwnTask(list, input, now)));
            // A snooze belongs to the deadline it was chosen for.
            if (editing && editing.dueAt !== input.dueAt) state((map) => setSnooze(map, editing.id, null));
            closeDialog();
            if (!editing) toast.show({ message: w.added });
          }}
          onRemove={() => {
            if (!editing) return;
            // The task, then its steps and note.
            void actions
              .updateUser('ownTasks', (list) => removeOwnTask(list, editing.id))
              .then(() => state((map) => Object.fromEntries(Object.entries(map).filter(([key]) => key !== String(editing.id)))));
            closeDialog();
            if (linked) location.replace('#tugas');
            toast.show({ message: w.removed });
          }}
        />
      )}
      {dueOf && (
        <PersonalDueDialog
          at={dueOf.personalDue ? dueOf.task.dueAt : null}
          cancelLabel={d.common.cancel}
          onClose={closeDialog}
          onSave={(at) => {
            state((map) => setSnooze(setCustomDue(map, dueOf.task.eventId, at), dueOf.task.eventId, null));
            closeDialog();
          }}
        />
      )}
    </>
  );
}
