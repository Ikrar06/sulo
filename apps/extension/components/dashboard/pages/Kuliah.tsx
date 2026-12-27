// "Kuliah" (2.0.0): the courses of this semester with their attendance, and beside them what is in one of
// them. It answers to both old addresses, #mata-kuliah and #presensi, with or without a course.
//
// Attendance is read as before: opening the page asks for the recap when the copy is older than 24
// hours, a course's meetings only once that course is looked at, and Perbarui asks again (a cooldown
// of two minutes). Everything else here comes from what the checks have stored.

import type { MaterialOutcome } from '@sulo/core/materials/file';
import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react';
import { useI18n } from '@sulo/ui/i18n';
import { useDoneUndo } from '@sulo/ui/dashboard/done-undo';
import { presensiNote } from '@sulo/ui/dashboard/PresensiParts';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { ChevronLeftIcon, CloseIcon, EditIcon, ExternalIcon, MoreIcon, PlusIcon } from '@/components/kit/icons';
import { Menu, MenuRow } from '@/components/kit/Menu';
import { Bone } from '@/components/kit/Bone';
import { useArrived } from '@/components/kit/motion';
import { isCourseActive } from '@sulo/core/courses/active-score';
import { assignCourseColors } from '@sulo/core/courses/colors';
import { courseAlias } from '@sulo/core/courses/display-name';
import { applyCourseEdit, type CourseEdit } from '@sulo/core/courses/row';
import { routeHash } from '@sulo/core/dashboard/routes';
import { buildTaskItems } from '@sulo/core/dashboard/tasks';
import { formatAgo, localDateKey } from '@sulo/core/format/time';
import { courseWords } from '@sulo/core/i18n/ext2-courses';
import { gradeWords } from '@sulo/core/i18n/ext2-grades';
import { taskWords } from '@sulo/core/i18n/ext2-tasks';
import { SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import type { LinkedMeeting } from '@sulo/core/neosia/linked';
import { weeklyClasses } from '@sulo/core/view/class-names';
import { attendanceCmids, type PresensiOutcome } from '@sulo/core/presensi/service';
import { EMPTY_PRESENSI } from '@sulo/core/presensi/types';
import { ATTENDANCE_PATH } from '@sulo/core/presensi/urls';
import type { CourseId, CourseRecord } from '@sulo/core/types';
import { unseenMaterial } from '@sulo/core/view/course-seen';
import { courseGrades, courseLists, courseTasks, creditsOf, materialsOf, nextMeeting, pickedCourse } from '@sulo/core/view/course-page';
import { CourseList, OtherCourses, type CourseRowData } from '../courses/CourseList';
import { ListLoading, PanelLoading } from '../courses/Loading';
import { NeosiaLinks } from '../courses/NeosiaLinks';
import { AttendancePart, Grades, Materials, Tasks } from '../courses/Parts';
import { Settings } from '../courses/Settings';
import { local, timeZone } from '../data';
import { HeaderNote } from '../header-tools';
import type { PageProps } from '../types';
import '@/components/kit/kit.css';
import '../courses/courses.css';

/** A build-time constant, so production drops it. */
const DevAttendance = import.meta.env.MODE === 'production' ? null : lazy(() => import('../DevAttendance'));

/** A course only passed on the way to another one sends nothing. */
const LOOK_MS = 700;

const clock = (hhmm: string, locale: 'id' | 'en') => (locale === 'id' ? hhmm.replace(':', '.') : hhmm);

export function KuliahPage({ d, data, actions, route, refreshMore }: PageProps) {
  const { m, locale } = useI18n();
  const w = courseWords(locale);
  const t = taskWords(locale);
  const { now, prefs } = data;
  const user = data.user!;
  const masked = prefs.privacyMode;
  const presensi = user.presensi ?? EMPTY_PRESENSI;

  // ---------- The list ----------
  const [othersOpen, setOthersOpen] = useState(false);
  const [staying, setStaying] = useState<ReadonlySet<CourseId>>(new Set());
  const { followed, others, unfollowed } = useMemo(() => courseLists(user.courses, staying), [user.courses, staying]);
  const active = useMemo(() => user.courses.filter(isCourseActive), [user.courses]);
  const colors = useMemo(() => assignCourseColors(active), [active]);
  const meetings = useMemo(() => (data.neosia.module.enabled ? weeklyClasses(data.neosia.snapshots, user.courses, data.neosia.courseMap) : []), [data.neosia, user.courses]);
  const recap = useMemo(() => new Map((presensi.recap?.rows ?? []).map((r) => [r.courseId, r])), [presensi.recap]);
  const weekdayOf = (meeting: LinkedMeeting) => new Intl.DateTimeFormat(m.intl, { weekday: 'long', timeZone: 'UTC' }).format(Date.UTC(2023, 0, 1 + meeting.weekday));
  const nextOf = (id: CourseId) => nextMeeting(meetings.filter((x) => x.course?.id === id), now, timeZone);
  const rows: CourseRowData[] = followed.map((course) => {
    const next = nextOf(course.id);
    return {
      course,
      color: colors.get(course.id) ?? null,
      line: next ? w.meeting(weekdayOf(next), clock(next.start, locale), null, next.room) : (course.parsed.code ?? ''),
      fresh: unseenMaterial(user.snapshots[String(course.id)], data.coursesSeen[String(course.id)], now) !== null,
      percent: masked ? null : (recap.get(course.id)?.percent ?? null),
    };
  });

  const loading = data.view.syncing && user.courses.length === 0;
  const arrived = useArrived(loading);
  const linked = user.courses.some((c) => String(c.id) === route.detail);
  const picked = pickedCourse(user.courses, followed, route.detail);
  const pickedId = picked?.id ?? null;
  const pickedFollowed = picked !== null && isCourseActive(picked);

  const edit = (id: CourseId, change: CourseEdit) => {
    if (change.kind === 'monitor' && othersOpen) setStaying((s) => new Set(s).add(id));
    // The panel stays with this course wherever its row goes.
    if (!linked && id === pickedId && matchMedia('(min-width: 1100px)').matches) location.replace(routeHash('mata-kuliah', id));
    void actions.updateUser('courses', (list) => applyCourseEdit(list, id, change));
  };

  useEffect(() => {
    if (linked) document.getElementById(`course-${route.detail}`)?.scrollIntoView({ block: 'nearest' });
    // Only for the course the page was opened with.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  // Where a course takes the list's place, it starts at its top, and the list comes back where it was.
  const listTop = useRef(0);
  useEffect(() => {
    if (matchMedia('(min-width: 1100px)').matches) return;
    if (linked) {
      listTop.current = window.scrollY;
      window.scrollTo({ top: 0 });
    } else window.scrollTo({ top: listTop.current });
  }, [linked]);

  // ---------- Attendance ----------
  const [asking, setAsking] = useState(0);
  /** What came of the last question; one about a course is only said there. */
  const [note, setNote] = useState<{ courseId: CourseId | null; text: string }>({ courseId: null, text: '' });
  const has = useRef({ recap: false, detail: false });
  const cmid = pickedId === null ? undefined : (recap.get(pickedId)?.cmid ?? attendanceCmids(user.snapshots).get(pickedId));
  const read = cmid === undefined ? undefined : presensi.details[String(cmid)];
  has.current = { recap: presensi.recap !== null, detail: read !== undefined };
  const ask = async (target: 'recap' | 'detail', courseId: CourseId | null, force: boolean) => {
    setAsking((n) => n + 1);
    const outcome = (await actions.send({ type: 'presensi/refresh', target, courseId: courseId ?? undefined, force })) as PresensiOutcome | null;
    setAsking((n) => n - 1);
    // A course without attendance, or one no longer followed, is no failure.
    const silent = target === 'detail' && (outcome?.status === 'no_attendance' || outcome?.status === 'not_monitored');
    setNote({ courseId, text: silent ? '' : presensiNote(outcome, target, force, has.current[target], d.presensi) });
  };
  // Once per opening of the page; the first course waits for it, so there is never more than one at a time.
  const opening = useRef<Promise<void> | null>(null);
  useEffect(() => {
    opening.current ??= ask('recap', null, false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  const looked = useRef(new Set<CourseId>());
  useEffect(() => {
    if (pickedId === null || !pickedFollowed || looked.current.has(pickedId)) return;
    let live = true;
    const timer = setTimeout(() => {
      void opening.current?.then(() => {
        if (!live) return;
        looked.current.add(pickedId);
        opening.current = ask('detail', pickedId, false);
      });
    }, LOOK_MS);
    return () => {
      live = false;
      clearTimeout(timer);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pickedId, pickedFollowed]);
  // Looked at just as long: what is new in it is no longer news. Beside the list only what shows counts.
  const hasNews = pickedId !== null && rows.some((r) => r.course.id === pickedId && r.fresh);
  useEffect(() => {
    if (!hasNews || pickedId === null || (!linked && !matchMedia('(min-width: 1100px)').matches)) return;
    const timer = setTimeout(() => void actions.courseSeen(pickedId), LOOK_MS);
    return () => clearTimeout(timer);
  }, [hasNews, pickedId, linked, actions]);
  if (refreshMore)
    refreshMore.current = async () => {
      await ask('recap', null, true);
      if (pickedId !== null && pickedFollowed) await ask('detail', pickedId, true);
    };
  useEffect(
    () => () => {
      if (refreshMore) refreshMore.current = null;
    },
    [refreshMore],
  );

  // ---------- One course ----------
  const items = useMemo(() => buildTaskItems(user, d.tugas.own), [user, d.tugas.own]);
  const done = useDoneUndo(actions, d, data.today, local);
  const openTasks = items.filter((i) => i.status === 'pending').length;
  const field = useRef<HTMLInputElement>(null);
  const toRename = useRef(false);

  const detail = (course: CourseRecord) => {
    const name = courseAlias(course);
    const mine = meetings.filter((x) => x.course?.id === course.id);
    const next = nextOf(course.id);
    const lecturers = masked ? [] : [...new Set(mine.flatMap((x) => x.lecturers))];
    const row = recap.get(course.id);
    const attendanceUrl = cmid === undefined ? null : `${SIKOLA_ORIGIN}${ATTENDANCE_PATH}?id=${cmid}`;
    const todayKey = localDateKey(now, timeZone);
    const classToday = mine.some((x) => x.weekday === new Date(`${todayKey}T00:00:00Z`).getUTCDay());
    const recorded = read?.sessions.find((s) => s.at !== null && localDateKey(s.at, timeZone) === todayKey);
    // Only a list read today can say that nothing was recorded yet.
    const todayLine = !classToday ? null : recorded ? w.status[recorded.status] : read && localDateKey(read.fetchedAt, timeZone) === todayKey ? w.status.notYet : '';
    const refused = user.radar.courseAccess?.[String(course.id)]?.failures ?? 0;
    return (
      <article className="course-detail" key={course.id} aria-label={name}>
        <a href={routeHash('mata-kuliah')} className="courses-back kit-button mb-4 self-start" data-size="small">
          <ChevronLeftIcon width={18} height={18} />
          {w.back}
        </a>
        <div className="flex flex-wrap items-start justify-between gap-x-5 gap-y-3">
          <div className="min-w-0 flex-1 basis-64">
            <h2 className="course-title">{name}</h2>
            <p className="mt-1 text-[16px] leading-5 text-muted-foreground">{next ? w.meeting(weekdayOf(next), clock(next.start, locale), clock(next.end, locale), next.room) : course.parsed.code}</p>
            {lecturers.length > 0 && <p className="mt-1 text-[15px] leading-[19px] text-muted-foreground">{w.lecturers(lecturers)}</p>}
          </div>
          <div className="flex shrink-0 gap-2">
            <a href={`${SIKOLA_ORIGIN}/course/view.php?id=${course.id}`} target="_blank" rel="noopener noreferrer" className="kit-button" data-size="medium">
              <ExternalIcon width={18} height={18} />
              {w.openOnSikola}
            </a>
            <Menu
              align="end"
              onOpenChange={(open) => {
                // The menu gives the focus back to its button first; then the field may have it.
                if (open || !toRename.current) return;
                toRename.current = false;
                setTimeout(() => field.current?.focus(), 50);
              }}
              trigger={
                <button type="button" className="kit-button" data-round="" data-size="medium" aria-label={w.more} title={w.more}>
                  <MoreIcon width={20} height={20} />
                </button>
              }
            >
              {attendanceUrl && <MenuRow icon={<ExternalIcon width={18} height={18} />} title={w.openAttendance} hint={w.openAttendanceHint} href={attendanceUrl} />}
              <MenuRow icon={<EditIcon width={18} height={18} />} title={w.rename} onSelect={() => (toRename.current = true)} />
              {pickedFollowed ? (
                <MenuRow icon={<CloseIcon width={18} height={18} />} title={w.unfollow} hint={w.othersHint} onSelect={() => edit(course.id, { kind: 'monitor', value: false })} />
              ) : (
                <MenuRow icon={<PlusIcon width={18} height={18} />} title={w.follow} hint={w.followHint} onSelect={() => edit(course.id, { kind: 'monitor', value: true })} />
              )}
            </Menu>
          </div>
        </div>
        {refused > 0 && (
          <p className="mt-4 text-[14px] leading-[19px] text-muted-foreground">
            <span className="font-semibold text-foreground">{d.mataKuliah.accessTitle}.</span> {d.mataKuliah.accessBody(refused)}
          </p>
        )}
        <div className="course-columns">
          {pickedFollowed && (
            <div>
              <Materials
                key={course.id}
                items={materialsOf(user.snapshots[String(course.id)], now)}
                w={w}
                onDownload={async (item) => {
                  const found = (await actions.send({ type: 'material/file', cmid: item.cmId })) as MaterialOutcome | null;
                  if (found?.status === 'ok' || found?.status === 'unknown') actions.openTab(found.status === 'ok' ? found.url : item.url);
                  return found?.status ?? 'failed';
                }}
              />
              <Tasks
                tasks={courseTasks(items, course.id)}
                now={now}
                m={m}
                w={w}
                t={t}
                checkLabel={(task, finished) => `${finished ? t.markUndone : t.markDone}: ${task}`}
                onDone={(item, on) => (on ? done.mark(item.task.eventId, openTasks === 1) : done.unmark(item.task.eventId))}
              />
              <Grades items={courseGrades(items, course.id)} shown={prefs.gradesShown && !masked} onShow={masked ? null : (gradesShown) => void actions.setPrefs({ gradesShown })} m={m} w={w} g={gradeWords(locale)} />
            </div>
          )}
          <div>
            {pickedFollowed && (
              <AttendancePart
                sessions={read?.sessions ?? null}
                taken={row?.taken ?? null}
                percent={row && row.percent !== null ? row.percent.toLocaleString(m.intl, { maximumFractionDigits: 0 }) : null}
                url={attendanceUrl}
                today={todayLine}
                loading={asking > 0}
                masked={masked}
                ago={read ? formatAgo(read.fetchedAt, now, m) : null}
                note={note.courseId === null || note.courseId === course.id ? note.text : ''}
                now={now}
                m={m}
                locale={locale}
                w={w}
              />
            )}
            <Settings course={course} color={colors.get(course.id) ?? null} followed={pickedFollowed} field={field} onEdit={(change) => edit(course.id, change)} w={w} />
          </div>
        </div>
      </article>
    );
  };

  const none = !loading && active.length === 0;
  const openOthers = (open: boolean) => {
    setOthersOpen(open);
    if (!open) setStaying(new Set());
  };
  return (
    <>
      <HeaderNote>{loading ? <Bone sky w={160} h={12} mt={6} /> : active.length === 0 ? w.noCourses : w.count(active.length, creditsOf(active, meetings))}</HeaderNote>
      <div className="courses" data-picked={linked || undefined} data-none={(none && !picked) || undefined} aria-busy={loading || undefined}>
        <div className={`courses-list ${arrived ?? ''}`}>
          {loading ? (
            <ListLoading />
          ) : (
            <>
              {none && (
                <div className="courses-none">
                  <GlassIcon name="material" size={104} />
                  <h2 className="mt-4 text-[26px] leading-8 tracking-[-0.8px]">{w.noneTitle}</h2>
                  <p className="mt-2 text-[15.5px] leading-[22px] text-muted-foreground">{others.length > 0 ? w.noneChoose : w.noneYet}</p>
                  {others.length > 0 && !othersOpen && (
                    <button type="button" className="kit-button mt-5" data-kind="main" onClick={() => openOthers(true)}>
                      {w.choose}
                    </button>
                  )}
                </div>
              )}
              {rows.length > 0 && <CourseList rows={rows} selected={pickedId} w={w} />}
              <OtherCourses courses={others} unfollowed={unfollowed} isFollowed={isCourseActive} selected={pickedId} open={othersOpen} onOpen={openOthers} onFollow={(id, value) => edit(id, { kind: 'monitor', value })} w={w} />
              <NeosiaLinks meetings={meetings} courses={user.courses} w={w} />
              {DevAttendance && (
                <Suspense fallback={null}>
                  <DevAttendance user={user} />
                </Suspense>
              )}
            </>
          )}
        </div>
        {loading ? (
          <div className="courses-panel">
            <PanelLoading />
          </div>
        ) : picked ? (
          <div className={`courses-panel ${arrived ?? ''}`}>{detail(picked)}</div>
        ) : null}
      </div>
    </>
  );
}
