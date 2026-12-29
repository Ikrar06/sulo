// "Hari ini", 2.0.0: the first page of the dashboard (its file and hash keep the name of 1.2.0, so
// old links work). What shows is decided in core (view/today-lead.ts, view/today-parts.ts) from
// data already stored: opening the page requests nothing.

import { useMemo } from 'react';
import { browser } from 'wxt/browser';
import { currentWeek } from '@sulo/core/calendar/current-week';
import { loadMap } from '@sulo/core/dashboard/load-map';
import { groupOverview, withNext } from '@sulo/core/dashboard/overview';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { buildTaskItems } from '@sulo/core/dashboard/tasks';
import { summarizeSipakamase } from '@sulo/core/mkpk/sipakamase-summary';
import { mkpkProgress } from '@sulo/core/mkpk/progress';
import { dismissInvite, showInvite } from '@sulo/core/neosia/invite';
import { weeklyClasses } from '@sulo/core/view/class-names';
import { holidayRanges } from '@sulo/core/neosia/schedule';
import { completion, sourceStatuses } from '@sulo/core/neosia/sources';
import { krsStatus, krsWindow, neosiaStatus, paymentPaid, profile, showKrsCard, sksQuota, surveyFilled } from '@sulo/core/neosia/view';
import { attendanceSummary } from '@sulo/core/presensi/service';
import { localParts } from '@sulo/core/reminders/zoned';
import { attendanceScanAllowed } from '@sulo/core/remote/attendance-scan';
import { dismissSipakamaseInvite, mkpkCardShown, showSipakamaseInvite } from '@sulo/core/sipakamase/invite';
import type { Task } from '@sulo/core/types';
import { unseenMaterial } from '@sulo/core/view/course-seen';
import { nextTask } from '@sulo/core/view/task-list';
import { greetingOn, parseThemes } from '@sulo/core/remote/theme';
import { greet, krsOpen, namedTask, semesterBreak, todayCard, todayLead } from '@sulo/core/view/today-lead';
import { goodMomentToAsk } from '@sulo/core/view/you-page';
import { importantDates, needsList, studyTiles, type Need } from '@sulo/core/view/today-parts';
import { useDoneUndo } from '@sulo/ui/dashboard/done-undo';
import { NoticeRow } from '../../Notices';
import { FeedbackAskDialog } from '../../FeedbackAskDialog';
import { local, timeZone } from '../data';
import { HeaderHero, HeaderNote } from '../header-tools';
import { useNeosiaConnect } from '../neosia-connect';
import { useSipakamaseConnect } from '../sipakamase-connect';
import { useArrived } from '@/components/kit/motion';
import { Dates } from '../today/Dates';
import { Krs } from '../today/Krs';
import { Lead } from '../today/Lead';
import { TodayLoading } from '../today/Loading';
import { Needs, News } from '../today/Side';
import { Study } from '../today/Study';
import { useFileDrag } from '../submit/useFileDrag';
import { useHandIn } from '../submit/useHandIn';
import { ROWS_MAX, Tasks, type Row } from '../today/Tasks';
import { useToday } from '../today/words';
import type { PageProps } from '../types';
import '../today/today.css';

/** With this many tasks or fewer, the dates of the academic calendar fill the column. */
const FEW_TASKS = 3;

export function RingkasanPage({ d, data, actions }: PageProps) {
  const { w, date, dayAndDate, locale } = useToday();
  const { now, today, calendar, prefs } = data;
  const user = data.user!;
  const { snapshots } = data.neosia;
  const neosiaOn = data.neosia.module.enabled;
  const done = useDoneUndo(actions, d, today, local);

  // Tasks to do, plus the ones just marked done: they stay in place while "Urungkan" shows.
  const items = useMemo(() => buildTaskItems(user, d.tugas.own), [user, d.tugas.own]);
  const rows = useMemo<Row[]>(() => items.filter((i) => i.status === 'pending' || done.lingering.has(i.task.eventId)).map((i) => ({ ...i, dueAt: i.task.dueAt })), [items, done.lingering]);
  const open = useMemo(() => rows.filter((r) => r.status === 'pending').map((r) => r.task), [rows]);
  const days = useMemo(() => loadMap(open, calendar.kegiatan, now, timeZone), [open, calendar, now]);
  const courseOf = useMemo(() => new Map(items.map((i) => [i.task.eventId, i.courseName])), [items]);

  // A file can be dropped right on the task it is for.
  const handIn = useHandIn(data, actions, (sent) => nextTask(items, sent, now));
  const drag = useFileDrag(
    rows.some(handIn.takes),
    (at) => {
      const id = at.closest<HTMLElement>('.today-row[data-task]')?.dataset.task;
      return id !== undefined && rows.some((r) => String(r.task.eventId) === id && handIn.takes(r)) ? id : null;
    },
    (id, files) => handIn.take(rows.find((r) => String(r.task.eventId) === id)!, files),
  );

  // NEOSIA and the academic calendar.
  const meetings = useMemo(() => (neosiaOn ? weeklyClasses(snapshots, user.courses, data.neosia.courseMap) : []), [neosiaOn, snapshots, user.courses, data.neosia.courseMap]);
  const calendarKrs = useMemo(() => calendar.kegiatan.filter((k) => k.kategori === 'krs' && !k.perkiraan && k.audiens !== 'calon_mahasiswa'), [calendar]);
  const window = krsWindow(snapshots, today, calendarKrs);
  const krs = neosiaOn ? { window, status: krsStatus(snapshots) } : null;
  const facts = neosiaOn ? { paid: paymentPaid(snapshots), surveyFilled: surveyFilled(snapshots), status: krsStatus(snapshots) } : null;
  const pause = semesterBreak(calendar.kegiatan, today);
  const season = krsOpen(krs, today) ? 'krs' : pause ? 'break' : 'teaching';
  const greeting = greetingOn(parseThemes(data.input.remoteConfig.themes), today);
  const lead = greet(todayLead({ now, timeZone, meetings, holidays: holidayRanges(calendar), events: calendar.kegiatan, krs, tasks: open, greeted: greeting !== null }), greeting, locale);
  const card = todayCard(lead, { now, timeZone, tasks: open, presensi: prefs.privacyMode ? null : user.presensi, neosia: facts, newMaterial: (id) => unseenMaterial(user.snapshots[String(id)], data.coursesSeen[String(id)], now)?.name ?? null });
  // What the title or the card names is not repeated in the list.
  const named = namedTask(lead, card);
  const groups = useMemo(() => {
    const below = rows.filter((r) => r.task.eventId !== named);
    return withNext(groupOverview(below, now, timeZone), below, now, timeZone, ROWS_MAX);
  }, [rows, named, now]);

  const mkpk = mkpkProgress(snapshots, data.neosia.mkpk);
  const tiles = studyTiles({
    today,
    calendar,
    season,
    neosia: neosiaOn ? { profile: profile(snapshots), quota: sksQuota(snapshots), mkpk, load: prefs.mkpkLoad } : null,
    sksTarget: prefs.sksTarget,
    krsWindow: window,
    // Not told while someone may be looking along, like the card on the sky.
    attendance: prefs.privacyMode ? null : attendanceSummary(user.presensi?.recap?.rows, user.courses),
  });

  // What to take care of, and the two optional sources not connected yet.
  const neosiaConnect = useNeosiaConnect(actions);
  const sipakamaseConnect = useSipakamaseConnect(actions);
  const sip = data.sipakamase;
  const sipakamase = summarizeSipakamase(sip.data, sip.connection);
  const progress = completion(sourceStatuses(snapshots));
  const told = new Set<Need['kind']>();
  if (season === 'krs') told.add('payment').add('survey');
  if (card?.kind === 'survey') told.add('survey');
  const needs = needsList({
    newCourses: data.view.reviewSuggestedCount,
    inviteNeosia: showInvite({ moduleOn: neosiaOn, ...data.neosia.invite, now, today, krsWindows: calendarKrs }),
    neosiaData: neosiaOn ? progress : null,
    paid: facts?.paid ?? null,
    surveyFilled: facts?.surveyFilled ?? null,
    krsNear: showKrsCard(window, today),
    told,
    sipakamase,
    inviteSipakamase: showSipakamaseInvite({ moduleOn: sip.module.enabled, mkpkCardShown: mkpkCardShown({ neosiaOn, applies: mkpk.applies, load: prefs.mkpkLoad }), neosiaSetupDone: progress.complete, dismissedAt: sip.invite.dismissedAt, now }),
  });

  /** "hari ini" or "14 November": when a source was last read. */
  const readOn = (at: number | null) => {
    if (at === null) return null;
    const day = localParts(at, timeZone).dateKey;
    return day === today ? w.needs.today : date(day);
  };
  const neosiaDate = readOn(neosiaStatus(snapshots).lastSeenAt);
  const week = currentWeek(calendar, today).info;
  const note = <HeaderNote>{week.kind === 'week' ? w.week(dayAndDate(today), week.nomor) : dayAndDate(today)}</HeaderNote>;
  const banner = data.view.banner?.kind;

  const loading = data.view.syncing && data.view.lastSyncAt === null && items.length === 0;
  const arrived = useArrived(loading);
  if (loading) {
    return (
      <>
        {note}
        <TodayLoading />
      </>
    );
  }

  const handInOf = (task: Task) => {
    const row = rows.find((r) => r.task.eventId === task.eventId);
    return row && handIn.takes(row) ? () => handIn.pick(row) : null;
  };
  const withTasks = season !== 'krs' || rows.length > 0;
  return (
    <>
      {note}
      <HeaderHero>
        <Lead arrived={arrived} lead={lead} card={card} today={today} now={now} timeZone={timeZone} nameOf={(t: Task) => courseOf.get(t.eventId) ?? ''} scanner={attendanceScanAllowed(data.input.remoteConfig)} handInOf={handInOf} />
      </HeaderHero>
      <NoticeRow notices={data.notices} now={now} timeZone={timeZone} store={local} />
      <div className={`today-columns ${arrived ?? ''}`}>
        <div className="today-column">
          {season === 'krs' && <Krs snapshots={snapshots} dataDate={neosiaDate} />}
          {withTasks && <Tasks d={d} now={now} timeZone={timeZone} today={today} groups={groups} never={items.length === 0} open={open.length} named={named !== null} days={days} done={done} countdown={prefs.dueFormat === 'countdown'} onOpen={actions.openTab} drop={drag.count > 0 ? { takes: handIn.takes, over: drag.over } : null} />}
          {(season !== 'teaching' || open.length <= FEW_TASKS) && <Dates dates={importantDates(calendar, today)} year={calendar.tahun_ajaran} />}
        </div>
        <div className="today-column" data-side="">
          <Study tiles={tiles} neosiaOn={neosiaOn} gradesShown={prefs.gradesShown} />
          <Needs
            needs={needs}
            neosiaDate={neosiaDate}
            sipakamaseDate={readOn(sipakamase.readAt)}
            onChooseCourses={() => actions.openTab(browser.runtime.getURL('/onboarding.html#courses'))}
            onConnectNeosia={neosiaConnect.start}
            onReadNeosia={() => void actions.send({ type: 'neosia/refresh', page: 'all' })}
            onLaterNeosia={() => void dismissInvite(local, now, today)}
            onConnectSipakamase={sipakamaseConnect.start}
            onLaterSipakamase={() => void dismissSipakamaseInvite(local, now)}
          />
          <News updates={data.view.updates} facts={{ tasks: items, followed: activeCourseIds(user.courses), courseNames: data.view.courseNames, now, timeZone }} />
          {!withTasks && <p className="text-[14.5px] leading-[18px] text-muted-foreground">{pause ? w.tasks.noneInBreak : w.tasks.none}</p>}
        </div>
      </div>
      <FeedbackAskDialog store={local} now={now} onboarded={user.onboarding.completedAt != null} problem={data.notices.row !== null || data.notices.required !== null || (banner !== undefined && banner !== 'syncing') || !goodMomentToAsk(lead.kind, open.map((t) => t.dueAt), now)} />
      {handIn.node}
      {neosiaConnect.dialog}
      {sipakamaseConnect.dialog}
    </>
  );
}
