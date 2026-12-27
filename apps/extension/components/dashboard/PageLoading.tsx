// A page whose code is still being fetched from the package: its own shape in bones, as on the phone,
// never a word. The parts are the ones each page also shows while its very first data is read.

import type { ReactNode } from 'react';
import { Bone } from '@/components/kit/Bone';
import type { MenuEntry } from '@sulo/core/dashboard/ext-menu';
import { ListLoading as CourseListLoading, PanelLoading as CoursePanelLoading } from './courses/Loading';
import { ListLoading as DaysLoading, PanelLoading as DayLoading } from './calendar/Loading';
import { HeaderNote } from './header-tools';
import { NewsLoading } from './news/Loading';
import { ListLoading as TaskListLoading, PanelLoading as TaskPanelLoading } from './tasks/Loading';
import { TodayLoading } from './today/Loading';
import './calendar/calendar.css';
import './courses/courses.css';
import './grades/grades.css';
import './news/news.css';
import './tasks/tasks.css';
import './today/today.css';
import './you/you.css';

const times = (n: number) => Array.from({ length: n }, (_, i) => i);

/** `opened`: one task or one course is asked for, which fills a narrow window alone. `week`: the calendar opens on a week. */
export function PageLoading({ entry, opened, week }: { entry: MenuEntry; opened: boolean; week: boolean }) {
  if (entry === 'hari-ini') return <TodayLoading />;
  return (
    <div className="page-loading" aria-busy="true">
      <HeaderNote>
        <Bone sky w={170} h={12} mt={6} />
      </HeaderNote>
      {shape(entry, opened, week)}
    </div>
  );
}

function shape(entry: Exclude<MenuEntry, 'hari-ini'>, opened: boolean, week: boolean): ReactNode {
  switch (entry) {
    case 'tugas':
      return (
        <div className="tasks" data-picked={opened || undefined}>
          <div className="tasks-list">
            <Bone w="100%" h={48} radius={24} />
            <div className="mt-3 flex items-center justify-between gap-2.5">
              <Bone w={246} h={42} radius={21} />
              <Bone w={142} h={42} radius={18} />
            </div>
            <TaskListLoading />
          </div>
          <div className="tasks-panel">
            <TaskPanelLoading />
          </div>
        </div>
      );
    case 'kuliah':
      return (
        <div className="courses" data-picked={opened || undefined}>
          <div className="courses-list">
            <CourseListLoading />
          </div>
          <div className="courses-panel">
            <CoursePanelLoading />
          </div>
        </div>
      );
    case 'kabar':
      return (
        <div className="news">
          <div className="news-main">
            <div className="news-bar">
              <div className="news-kinds">
                {[72, 60, 136, 172, 120].map((width) => (
                  <Bone key={width} w={width} h={36} radius={18} />
                ))}
              </div>
            </div>
            <NewsLoading />
          </div>
          <div className="news-side">
            <Bone w={128} h={14} mt={4} />
            <div className="mt-4">{switches([150, 128, 84, 112])}</div>
          </div>
        </div>
      );
    case 'kalender':
      return <CalendarLoading week={week} />;
    case 'nilai':
      return <GradesLoading />;
    case 'kamu':
      return (
        <div className="you">
          <div className="you-tabs">
            {[142, 90, 84, 118, 122].map((width) => (
              <Bone key={width} w={width} h={34} radius={17} mt={4} />
            ))}
          </div>
          <div className="you-main">
            <Bone w={132} h={14} mt={4} />
            <div className="mt-2">
              {[78, 74, 112].map((width) => (
                <div key={width} className="you-account">
                  <Bone w={42} h={42} radius={15} />
                  <span className="grid flex-1 gap-2">
                    <Bone w={width} h={13} />
                    <Bone w={width + 70} h={10} />
                  </span>
                  <Bone w={96} h={38} radius={19} />
                </div>
              ))}
            </div>
            <Bone w={74} h={14} mt={30} />
            <div className="mt-2">{switches([48, 62, 116, 74])}</div>
          </div>
          <div className="you-side">
            <div>
              <Bone w={70} h={14} mt={4} />
              <Bone w="100%" h={44} radius={22} mt={12} />
              {[190, 220, 206].map((width) => (
                <div key={width} className="flex min-h-[52px] items-center">
                  <Bone w={width} h={12} />
                </div>
              ))}
            </div>
          </div>
        </div>
      );
  }
}

const switches = (widths: readonly number[]) =>
  widths.map((width) => (
    <div key={width} className="flex min-h-[60px] items-center justify-between gap-4">
      <Bone w={width} h={13} />
      <Bone w={52} h={32} radius={16} />
    </div>
  ));

/** The days are drawn as empty places; which month it is, the page says itself in a moment. */
function CalendarLoading({ week }: { week: boolean }) {
  return (
    <div className="cal" data-view={week ? 'week' : 'month'}>
      <div className="cal-main">
        <div className="cal-bar">
          <Bone w={42} h={42} radius={21} />
          <Bone w={42} h={42} radius={21} />
          <Bone w={84} h={42} radius={21} />
          <Bone w={150} h={16} />
        </div>
        {week ? (
          <>
            {/* Narrow windows list the days (calendar/Week.tsx). */}
            <div className="min-[1240px]:hidden">
              <DaysLoading />
            </div>
            <div className="hidden min-[1240px]:block">
              <div className="ml-14 grid grid-cols-7 gap-2">
                {times(7).map((i) => (
                  <Bone key={i} w="60%" h={14} mt={6} />
                ))}
                {times(7).map((i) => (
                  <Bone key={i} w="100%" h={22} radius={8} mt={8} />
                ))}
              </div>
              {times(9).map((i) => (
                <div key={i} className="mt-[42px] flex items-center gap-4">
                  <Bone w={40} h={10} />
                  <span className="h-px flex-1 bg-border" />
                </div>
              ))}
            </div>
          </>
        ) : (
          <div className="grid grid-cols-7 gap-2">
            {times(7).map((i) => (
              <Bone key={i} w="60%" h={12} />
            ))}
            {times(35).map((i) => (
              <Bone key={i} w="100%" h={84} radius={16} mt={i < 7 ? 6 : 0} />
            ))}
          </div>
        )}
      </div>
      {!week && (
        <div className="cal-side">
          <DayLoading />
        </div>
      )}
    </div>
  );
}

function GradesLoading() {
  return (
    <div className="grades">
      <div className="min-w-0">
        <div className="grades-top">
          <div>
            <Bone w={30} h={12} />
            <Bone w={136} h={48} radius={16} mt={16} />
          </div>
          <Bone w={190} h={14} />
          <Bone w={200} h={14} />
        </div>
        <Bone w="100%" h={286} radius={24} mt={24} />
        <div className="mt-4 grid grid-cols-4 gap-3">
          {times(4).map((i) => (
            <Bone key={i} w="100%" h={82} radius={20} />
          ))}
        </div>
      </div>
      <div className="grades-side">
        <div>
          <Bone w={112} h={14} mt={4} />
          <div className="mt-3">
            {[132, 156, 118, 140].map((width) => (
              <div key={width} className="grades-try">
                <span className="flex-1">
                  <Bone w={width} h={12} />
                </span>
                <Bone w={76} h={40} radius={18} />
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
