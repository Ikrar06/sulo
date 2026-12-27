// The right column of Hari ini under the study cards: what to take care of, and the newest changes.

import type { ReactNode } from 'react';
import { GlassIcon, type GlassName } from '@/components/kit/GlassIcon';
import { CloseIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { Section, SectionLink } from '@/components/kit/Section';
import { routeHash } from '@sulo/core/dashboard/routes';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import { NEOSIA_HOME } from '@sulo/core/links';
import type { ChangeLogEntry } from '@sulo/core/types';
import { newsRow, type NewsFacts } from '@sulo/core/view/news-page';
import type { Need } from '@sulo/core/view/today-parts';
import { NEWS_PICTURE } from '@/components/kit/news-picture';
import { useToday } from './words';

type Target = { href: string; outside?: boolean } | { onClick: () => void };

export interface NeedsProps {
  needs: readonly Need[];
  /** When each source was read, in words ("hari ini", "14 November"); null when unknown. */
  neosiaDate: string | null;
  sipakamaseDate: string | null;
  onChooseCourses: () => void;
  onConnectNeosia: () => void;
  onReadNeosia: () => void;
  onLaterNeosia: () => void;
  onConnectSipakamase: () => void;
  onLaterSipakamase: () => void;
}

export function Needs({ needs, neosiaDate, sipakamaseDate, onChooseCourses, onConnectNeosia, onReadNeosia, onLaterNeosia, onConnectSipakamase, onLaterSipakamase }: NeedsProps) {
  const { w } = useToday();
  if (needs.length === 0) return null;
  const n = w.needs;
  const neosia = neosiaDate ? n.neosia(neosiaDate) : 'NEOSIA';
  const sipakamase = sipakamaseDate ? n.sipakamase(sipakamaseDate) : 'SIPAKAMASE';
  const row = (need: Need): { icon: GlassName; title: string; line: string; to: Target; onLater?: () => void } => {
    switch (need.kind) {
      case 'newCourses':
        return { icon: 'material', title: n.newCourses(need.n), line: n.newCoursesWhy, to: { onClick: onChooseCourses } };
      case 'connectNeosia':
        return { icon: 'calendar', title: n.connectNeosia, line: n.connectNeosiaWhy, to: { onClick: onConnectNeosia }, onLater: onLaterNeosia };
      case 'neosiaData':
        return { icon: 'study', title: n.data, line: n.dataOf(need.done, need.total), to: { onClick: onReadNeosia } };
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

/** The newest two not read yet; everything is on Kabar. */
const NEWS_MAX = 2;

export function News({ updates, facts }: { updates: readonly ChangeLogEntry[]; facts: Omit<NewsFacts, 'm' | 'w'> }) {
  const { w, m, locale } = useToday();
  const unread = updates.filter((u) => !u.seen).slice(0, NEWS_MAX);
  if (unread.length === 0) return null;
  return (
    <Section title={w.news.title} aside={<SectionLink href={routeHash('kabar')}>{w.tasks.all}</SectionLink>}>
      <ul className="mt-2">
        {unread.map((entry) => {
          const row = newsRow(entry, { ...facts, m, w: newsWords(locale) });
          return <PictureRow key={row.id} icon={NEWS_PICTURE[row.picture]} title={row.title} line={row.line} to={{ href: routeHash('kabar') }} />;
        })}
      </ul>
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
