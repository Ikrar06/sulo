// What changed, inside the popup: the newest ones, each leading to where it can be read. The whole list,
// with its filters, is "Kabar" on the dashboard.

import { useState } from 'react';
import { GlassIcon } from '@/components/kit/GlassIcon';
import { NEWS_PICTURE } from '@/components/kit/news-picture';
import { formatAgo } from '@sulo/core/format/time';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import { popupWords } from '@sulo/core/i18n/ext2-popup';
import type { ChangeLogEntry, UnixSeconds } from '@sulo/core/types';
import { newsRow, type NewsFacts, type NewsRow } from '@sulo/core/view/news-page';
import { useI18n } from '@sulo/ui/i18n';

const SHOWN = 20;

export interface PopupNewsProps {
  entries: readonly ChangeLogEntry[];
  facts: Omit<NewsFacts, 'm' | 'w'>;
  now: UnixSeconds;
  onOpen: (row: NewsRow) => void;
}

export function PopupNews({ entries, facts, now, onOpen }: PopupNewsProps) {
  const { m, locale } = useI18n();
  const w = newsWords(locale);
  if (entries.length === 0) {
    return (
      <div className="popup-empty">
        <GlassIcon name="reminder" size={56} />
        <h2>{w.none.title}</h2>
        <p>{w.none.text}</p>
      </div>
    );
  }
  return (
    <ul className="popup-news">
      {[...entries]
        .sort((a, b) => b.at - a.at)
        .slice(0, SHOWN)
        .map((entry) => {
          const row = newsRow(entry, { ...facts, m, w });
          const inside = (
            <>
              <GlassIcon name={NEWS_PICTURE[row.picture]} size={42} />
              <span className="min-w-0 flex-1">
                <span className="popup-news-title" data-unread={row.unread || undefined} title={row.title}>
                  {row.title}
                </span>
                <span className="popup-news-line" title={row.line}>
                  {row.line}, {formatAgo(entry.at, now, m)}
                </span>
              </span>
              {row.unread && (
                <span className="popup-news-dot">
                  <span className="sr-only">{w.unread}</span>
                </span>
              )}
            </>
          );
          return (
            <li key={row.id}>
              {row.to === null ? (
                <div className="popup-news-row">{inside}</div>
              ) : (
                <button type="button" className="popup-news-row" onClick={() => onOpen(row)}>
                  {inside}
                </button>
              )}
            </li>
          );
        })}
    </ul>
  );
}

/** Marks everything shown as new read, and takes it back for as long as the list stays open. */
export function MarkRead({ entries, onSeen }: { entries: readonly ChangeLogEntry[]; onSeen: (ids: string[], seen: boolean) => void }) {
  const { locale } = useI18n();
  const w = newsWords(locale);
  const [marked, setMarked] = useState<string[] | null>(null);
  const unread = entries.filter((e) => !e.seen).map((e) => e.id);
  if (marked && unread.length === 0) {
    return (
      <button
        type="button"
        className="kit-button"
        onClick={() => {
          onSeen(marked, false);
          setMarked(null);
        }}
      >
        {popupWords(locale).undo}
      </button>
    );
  }
  return (
    <button
      type="button"
      className="kit-button"
      disabled={unread.length === 0}
      onClick={() => {
        onSeen(unread, true);
        setMarked(unread);
      }}
    >
      {w.markAll}
    </button>
  );
}
