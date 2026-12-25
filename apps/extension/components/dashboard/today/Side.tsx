// The right column of Hari ini under the study cards: what to take care of, and the newest changes.

import type { ReactNode } from 'react';
import { GlassIcon, type GlassName } from '@/components/kit/GlassIcon';
import { CloseIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { Section, SectionLink } from '@/components/kit/Section';
import { routeHash } from '@sulo/core/dashboard/routes';
import { NEOSIA_HOME } from '@sulo/core/links';
import { describeChange } from '@sulo/core/radar/describe';
import type { ChangeLogEntry } from '@sulo/core/types';
import { changePicture, type ChangePicture } from '@sulo/core/view/change-kind';
import type { Need } from '@sulo/core/view/today-parts';
import { useToday } from './words';

type Target = { href: string; outside?: boolean } | { onClick: () => void };

export interface NeedsProps {
  needs: readonly Need[];
  /** When each source was read, in words ("hari ini", "14 November"); null when unknown. */
  neosiaDate: string | null;
  sipakamaseDate: string | null;
  onConnectNeosia: () => void;
  onLaterNeosia: () => void;
  onConnectSipakamase: () => void;
  onLaterSipakamase: () => void;
}

export function Needs({ needs, neosiaDate, sipakamaseDate, onConnectNeosia, onLaterNeosia, onConnectSipakamase, onLaterSipakamase }: NeedsProps) {
  const { w } = useToday();
  if (needs.length === 0) return null;
  const n = w.needs;
  const neosia = neosiaDate ? n.neosia(neosiaDate) : 'NEOSIA';
  const sipakamase = sipakamaseDate ? n.sipakamase(sipakamaseDate) : 'SIPAKAMASE';
  const row = (need: Need): { icon: GlassName; title: string; line: string; to: Target; onLater?: () => void } => {
    switch (need.kind) {
      case 'connectNeosia':
        return { icon: 'calendar', title: n.connectNeosia, line: n.connectNeosiaWhy, to: { onClick: onConnectNeosia }, onLater: onLaterNeosia };
      case 'neosiaData':
        return { icon: 'study', title: n.data, line: n.dataOf(need.done, need.total), to: { href: routeHash('pengaturan', 'neosia') } };
      case 'payment':
        return { icon: 'krs', title: n.payment, line: neosia, to: { href: NEOSIA_HOME, outside: true } };
      case 'survey':
        return { icon: 'survey', title: n.survey, line: neosia, to: { href: NEOSIA_HOME, outside: true } };
      case 'sipakamaseLogin':
        return { icon: 'lock', title: n.login, line: n.loginWhy, to: { href: routeHash('pengaturan', 'sipakamase') } };
      case 'conversions':
        return { icon: 'activity', title: n.conversions(need.n), line: sipakamase, to: { href: routeHash('nilai', 'mkpk') } };
      case 'claim':
        return { icon: 'grade', title: n.claim(need.n), line: sipakamase, to: { href: routeHash('nilai', 'mkpk') } };
      case 'connectSipakamase':
        return { icon: 'activity', title: n.connectSipakamase, line: n.connectSipakamaseWhy, to: { onClick: onConnectSipakamase }, onLater: onLaterSipakamase };
    }
  };
  return (
    <Section title={n.title}>
      <ul className="mt-2">
        {needs.map((need) => {
          const { icon, title, line, to, onLater } = row(need);
          return (
            <PictureRow key={need.kind} icon={icon} title={title} line={line} to={to}>
              {onLater && (
                <button type="button" aria-label={`${w.needs.later}: ${title}`} title={w.needs.later} onClick={onLater} className="today-later">
                  <CloseIcon width={18} height={18} />
                </button>
              )}
            </PictureRow>
          );
        })}
      </ul>
    </Section>
  );
}

const PICTURE: Record<ChangePicture, GlassName> = { grade: 'grade', task: 'task', material: 'material', announcement: 'announcement', other: 'reminder' };
/** The newest two; the rest is on Kabar. */
const NEWS_MAX = 2;

export function News({ updates, courseNames, timeZone }: { updates: readonly ChangeLogEntry[]; courseNames: Readonly<Record<string, string>>; timeZone: string }) {
  const { w, m } = useToday();
  return (
    <Section title={w.news.title} aside={<SectionLink href={routeHash('kabar')}>{w.tasks.all}</SectionLink>}>
      {updates.length === 0 ? (
        <p className="mt-3 text-[14.5px] leading-[18px] text-muted-foreground">{w.news.empty}</p>
      ) : (
        <ul className="mt-2">
          {updates.slice(0, NEWS_MAX).map(({ id, change }) => (
            <PictureRow
              key={id}
              icon={PICTURE[changePicture(change)]}
              title={describeChange(change, timeZone, m)}
              line={(change.courseId !== null && courseNames[String(change.courseId)]) || (change.kind === 'neosia_grade' ? 'NEOSIA' : 'SIKOLA')}
              to={{ href: routeHash('kabar') }}
            />
          ))}
        </ul>
      )}
    </Section>
  );
}

function PictureRow({ icon, title, line, to, children }: { icon: GlassName; title: string; line: string; to: Target; children?: ReactNode }) {
  const content = (
    <>
      <GlassIcon name={icon} />
      <span className="min-w-0 flex-1 text-left">
        <span className="block text-[16px] leading-5 font-semibold tracking-[-0.2px]">
          <MiddleText>{title}</MiddleText>
        </span>
        <span className="mt-px block truncate text-[14.5px] leading-[18px] text-muted-foreground">{line}</span>
      </span>
    </>
  );
  return (
    <li className="today-picture">
      {'href' in to ? (
        <a href={to.href} {...(to.outside ? { target: '_blank', rel: 'noopener noreferrer' } : {})} className="today-picture-main">
          {content}
        </a>
      ) : (
        <button type="button" onClick={to.onClick} className="today-picture-main">
          {content}
        </button>
      )}
      {children}
    </li>
  );
}
