// Nilai, 2.0.0 (with the NEOSIA module only): the IPK and its line, one semester's courses, a simulation,
// MKPK, and what is C or below. Grades are covered until someone asks, on every page at once and again
// with every dashboard that is opened (data.tsx); privacy mode hides the credits too. The IPK is
// NEOSIA's own; the line and the simulation are counted by Sulo, with letter weights that are still to
// be verified (grades/scale.ts). No notification, export, copy, calendar file or bug report ever carries
// anything from this page.

import { useMemo, useState } from 'react';
import { EyeIcon } from '@/components/kit/icons';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { MiddleText } from '@/components/kit/MiddleText';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import { readSemesters, readTranscript, transcriptDiagnostics } from '@sulo/core/grades/transcript';
import { gradeWords, type Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import { sksText } from '@sulo/core/mkpk/progress';
import type { Snapshots } from '@sulo/core/neosia/store';
import { localParts } from '@sulo/core/reminders/zoned';
import { gradesPage, type GradesPage } from '@sulo/core/view/grades-page';
import { Private, usePrivacy } from '@sulo/ui/private';
import { useI18n } from '@sulo/ui/i18n';
import { timeZone } from '../data';
import { Courses, Letter } from '../grades/Courses';
import { Mkpk } from '../grades/Mkpk';
import { Cover, Dots, Semesters } from '../grades/Semesters';
import { Simulation } from '../grades/Simulation';
import { HeaderNote, HeaderTools } from '../header-tools';
import type { PageProps } from '../types';
import '@/components/kit/kit.css';
import '../grades/grades.css';

const LOW_FIRST = 5;

export function NilaiPage({ data, actions, route }: PageProps) {
  const { m, locale } = useI18n();
  const w = gradeWords(locale);
  const masked = usePrivacy();
  const covered = masked || !data.prefs.gradesShown;
  const { snapshots } = data.neosia;
  const page = useMemo(() => gradesPage(snapshots, !covered), [snapshots, covered]);
  const [picked, setPicked] = useState<string | null>(null);

  const today = localParts(data.now, timeZone).dateKey;
  const dateOf = (at: number) => {
    const key = localParts(at, timeZone).dateKey;
    return formatDateKey(key, m.intl, { day: 'numeric', month: 'long', ...(key.slice(0, 4) === today.slice(0, 4) ? {} : { year: 'numeric' }) });
  };
  const update = () => void actions.send({ type: 'neosia/refresh', page: 'khs' });
  const mkpk = <Mkpk data={data} actions={actions} route={route} w={w} />;

  if (page.at === null || (page.semesters.length === 0 && page.loose.length === 0)) {
    const words = page.at === null ? w.none : w.empty;
    return (
      <div className="grades" data-none="">
        <div className="grades-nothing">
          <GlassIcon name="grade" size={64} />
          <h2>{words.title}</h2>
          <p>{words.text}</p>
          <button type="button" className="kit-button" data-kind="main" onClick={update}>
            {page.at === null ? w.none.open : w.update}
          </button>
        </div>
        <div className="grades-side">{mkpk}</div>
      </div>
    );
  }

  const open = page.semesters.find((s) => s.id === picked) ?? page.semesters.at(-1);
  const date = dateOf(page.at);
  const toggle = () => void actions.setPrefs({ gradesShown: !data.prefs.gradesShown });
  const cover = masked ? (
    <Cover title={w.covered.title} text={w.privacy.text} button={w.privacy.off} onShow={() => void actions.setPrefs({ privacyMode: false })} />
  ) : (
    <Cover {...w.covered} button={w.show} onShow={toggle} />
  );

  return (
    <>
      <HeaderNote>{w.note(page.semesters.length, date)}</HeaderNote>
      {!masked && (
        <HeaderTools>
          <button type="button" className="shell-button shell-glass outline-none focus-ring:ring-2 focus-ring:ring-focus" onClick={toggle}>
            <EyeIcon width={18} height={18} />
            {covered ? w.show : w.hide}
          </button>
        </HeaderTools>
      )}
      <div className="grades">
        <div className="min-w-0">
          <Top page={page} covered={covered} target={data.prefs.sksTarget} w={w} />
          {open ? <Semesters semesters={page.semesters} picked={open.id} covered={covered} w={w} cover={cover} onPick={setPicked} /> : covered && cover}
          {page.differs && <p className="grades-source">{w.chartNote}</p>}
          {open && (
            <Courses
              title={w.semester(open.n)}
              term={open.term ? `${open.term.jenis} ${open.term.year}` : undefined}
              aside={page.semesters.length > 5 && !masked ? w.coursesAndSks(open.courses.length, sksText(open.sks, locale)) : w.courses(open.courses.length)}
              courses={open.courses}
              covered={covered}
              w={w}
            />
          )}
          {page.loose.length > 0 && <Courses title={w.loose} aside={w.courses(page.loose.length)} courses={page.loose} covered={covered} w={w} />}
        </div>
        <div className="grades-side">
          <Simulation snapshots={snapshots} covered={covered} date={date} w={w} />
          {mkpk}
          <Improvable list={page.improvable} w={w} />
          <section>
            {page.adviser && (
              <p className="grades-adviser">
                <span>{w.adviser}</span>
                <b>
                  <Private>
                    <MiddleText>{page.adviser}</MiddleText>
                  </Private>
                </b>
              </p>
            )}
            <p className="grades-source">{w.source(date, data.sipakamase.connection.state !== 'off')}</p>
            <button type="button" className="kit-button mt-3" data-size="small" onClick={update}>
              {w.update}
            </button>
          </section>
        </div>
      </div>
      {import.meta.env.MODE === 'development' && <DevTranscript snapshots={snapshots} />}
    </>
  );
}

/** The IPK, and beside it what is no grade: the time left and the credits passed stay in sight while covered. */
function Top({ page, covered, target, w }: { page: GradesPage; covered: boolean; target: number; w: Ext2GradeWords }) {
  const { locale } = useI18n();
  const masked = usePrivacy();
  const { left } = page;
  return (
    <div className="grades-top">
      <div>
        <p>{w.gpa}</p>
        <p className="grades-gpa">{covered ? <Dots n={3} label={w.hidden} /> : page.ipk === null ? '–' : w.grade(page.ipk)}</p>
      </div>
      {left && (
        <div className="grades-left">
          <p>
            {w.left.before} <b>{w.left.value(left.semesters)}</b>
          </p>
          {left.now !== null && left.most !== null && <p className="grades-small">{w.leftMore(left.now, left.most)}</p>}
        </div>
      )}
      <div className="grades-passed">
        <p>
          <Private>{w.passed(sksText(page.passed, locale), target)}</Private>
        </p>
        <div aria-hidden="true">
          <div style={{ width: `${masked ? 0 : Math.min(100, (page.passed / Math.max(1, target)) * 100)}%` }} />
        </div>
      </div>
    </div>
  );
}

function Improvable({ list, w }: { list: GradesPage['improvable']; w: Ext2GradeWords }) {
  const [all, setAll] = useState(false);
  return (
    <section aria-label={w.improvable}>
      <div className="grades-head">
        <h2>{w.improvable}</h2>
        {list !== null && list.length > 0 && <p>{list.length}</p>}
      </div>
      {list === null || list.length === 0 ? (
        <p className="grades-none">{list === null ? w.improvableHidden : w.improvableNone}</p>
      ) : (
        <>
          <ul>
            {(all ? list : list.slice(0, LOW_FIRST)).map((c) => (
              <li key={c.key} title={c.code ?? undefined} className="grades-low">
                <MiddleText className="grades-name min-w-0 flex-1">{w.from(c.name, c.semester)}</MiddleText>
                <Letter letter={c.letter} covered={false} w={w} />
              </li>
            ))}
          </ul>
          {list.length > LOW_FIRST && (
            <button type="button" aria-expanded={all} className="grades-link" onClick={() => setAll(!all)}>
              {all ? w.showLess : w.showMore(list.length - LOW_FIRST)}
            </button>
          )}
          <p className="grades-source">{w.improvableNote}</p>
        </>
      )}
    </section>
  );
}

/** Development builds only: how the stored transcript reads. Counts, never grades. */
function DevTranscript({ snapshots }: { snapshots: Snapshots }) {
  const semesters = readSemesters(snapshots['mahasiswa/semester']?.data);
  const d = transcriptDiagnostics(readTranscript(snapshots.getTranskripMahasiswa?.data), semesters);
  return (
    <p className="grades-source">
      Transcript check (dev build only): {d.stored} rows stored, {d.counted} counted, {d.mapped} mapped to a semester ({semesters.length} semesters stored). Not counted because: not used {d.notUsed}, letter off the scale {d.noLetter}, no credits {d.noCredits}, no semester {d.noSemester}.
    </p>
  );
}
