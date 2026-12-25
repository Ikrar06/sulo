// The campus's dates and the student's own classes, into a calendar app. Every subscription is a plain
// link that opens a new tab, where Google, Microsoft or Apple asks first; the timetable is a file made here.

import { useState } from 'react';
import { CalendarIcon, ChevronDownIcon, DownloadIcon, ExternalIcon, PlusIcon } from '@/components/kit/icons';
import { Menu, MenuRow } from '@/components/kit/Menu';
import { FEED_IDS, feedUrl } from '@sulo/core/calendar/feeds';
import type { CalendarFile } from '@sulo/core/calendar/schema';
import { appleUrl, googleSubscribeUrl, outlookSubscribeUrl } from '@sulo/core/calendar/subscribe-links';
import { routeHash } from '@sulo/core/dashboard/routes';
import { useToast } from '@sulo/ui/ui/toast';
import { useCalendar } from './context';

const COPIED_MS = 3000;

export function Install({ calendar, classes }: { calendar: CalendarFile; /** Whether there is a timetable to save. */ classes: boolean }) {
  const { w, saveSchedule } = useCalendar();
  const toast = useToast();
  const [unavailable, setUnavailable] = useState(false);
  const copy = async (url: string) => {
    await navigator.clipboard.writeText(url);
    toast.show({ message: w.copied, duration: COPIED_MS });
  };
  return (
    <div className="cal-install">
      <h2>{w.install}</h2>
      <p className="cal-quiet">{w.installHint}</p>
      <ul className="mt-3 grid gap-1">
        {FEED_IDS.map((id) => {
          const url = feedUrl(id);
          const feed = w.feeds[id];
          return (
            <li key={id} className="flex min-h-14 items-center gap-3">
              <span className="min-w-0 flex-1">
                <span className="cal-name">{feed.name}</span>
                <span className="cal-line">{feed.hint}</span>
              </span>
              <Menu
                align="end"
                trigger={
                  <button type="button" className="kit-button" data-size="small" aria-label={`${w.installOne}: ${feed.name}`}>
                    <PlusIcon width={16} height={16} />
                    {w.installOne}
                  </button>
                }
              >
                <MenuRow icon={<CalendarIcon width={18} height={18} />} title={w.google} href={googleSubscribeUrl(url)} />
                <MenuRow icon={<ExternalIcon width={18} height={18} />} title={w.outlook} href={outlookSubscribeUrl(url, `Sulo ${feed.name}`)} />
                <MenuRow icon={<ExternalIcon width={18} height={18} />} title={w.other} href={appleUrl(url)} />
                <MenuRow icon={<PlusIcon width={18} height={18} />} title={w.copy} onSelect={() => void copy(url)} />
              </Menu>
            </li>
          );
        })}
      </ul>
      {classes && (
        <>
          <h2 className="mt-6">{w.myClasses}</h2>
          <p className="cal-quiet">{w.myClassesHint}</p>
          <button type="button" className="kit-button mt-3 w-full" data-size="medium" onClick={() => setUnavailable(!saveSchedule())}>
            <DownloadIcon width={18} height={18} />
            {w.download}
          </button>
          {unavailable && (
            <p role="status" className="cal-quiet mt-2">
              {w.addClassUnavailable}
            </p>
          )}
          <details className="cal-more mt-2">
            <summary>
              {w.howTo}
              <ChevronDownIcon width={14} height={14} />
            </summary>
            <ol>
              {w.steps.map((step) => (
                <li key={step}>{step}</li>
              ))}
            </ol>
          </details>
        </>
      )}
      <p className="cal-quiet mt-4 text-[13.5px]">
        {w.official(calendar.sumber.sk.replace(/^Keputusan Rektor\b/, 'SK Rektor'), calendar.revisi)}{' '}
        <a href={calendar.sumber.pdf_url} target="_blank" rel="noopener noreferrer" className="cal-link">
          {w.officialAction}
        </a>
        .
      </p>
      <p className="cal-quiet mt-2 text-[13.5px]">
        <a href={routeHash('pengaturan', 'kalender')} className="cal-link">
          {w.reminders}
        </a>
      </p>
    </div>
  );
}
