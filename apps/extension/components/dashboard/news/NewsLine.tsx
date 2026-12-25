// One thing that changed: its picture, what happened, which course, and when. A press leads to it.

import { GlassIcon, type GlassName } from '@/components/kit/GlassIcon';
import { MiddleText } from '@/components/kit/MiddleText';
import type { ChangePicture } from '@sulo/core/view/change-kind';
import type { NewsRow } from '@sulo/core/view/news-page';

export const NEWS_PICTURE: Record<ChangePicture, GlassName> = { grade: 'grade', task: 'task', time: 'time', material: 'material', announcement: 'announcement', other: 'reminder' };

export function NewsLine({ row, unreadLabel, onOpen }: { row: NewsRow; unreadLabel: string; onOpen: () => void }) {
  const inside = (
    <>
      <GlassIcon name={NEWS_PICTURE[row.picture]} size={46} />
      <span className="min-w-0 flex-1">
        <span className="news-title">
          <MiddleText>{row.title}</MiddleText>
        </span>
        <span className="news-line" title={row.line}>
          {row.line}
        </span>
      </span>
      <span className="news-when">{row.when}</span>
      <span className="news-dot" data-unread={row.unread || undefined}>
        {row.unread && <span className="sr-only">{unreadLabel}</span>}
      </span>
    </>
  );
  return (
    <li>
      {row.to === null ? (
        <div className="news-row">{inside}</div>
      ) : 'hash' in row.to ? (
        <a href={row.to.hash} className="news-row" onClick={onOpen}>
          {inside}
        </a>
      ) : (
        <button type="button" className="news-row" onClick={onOpen}>
          {inside}
        </button>
      )}
    </li>
  );
}
