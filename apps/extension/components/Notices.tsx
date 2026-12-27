// A message from Sulo, or a new version: one row, the window that says all of it, and the window that stands
// over everything once this version no longer reads SIKOLA. Which one shows: core view/notices.ts.

import { useState, type ReactNode } from 'react';
import { browser } from 'wxt/browser';
import { CloseIcon } from '@/components/kit/icons';
import { AppIcon } from '@/components/kit/Logo';
import { MiddleText } from '@/components/kit/MiddleText';
import { Window, WindowButtons } from '@/components/kit/Window';
import type { Message } from '@/lib/messages';
import { calendarDaysBetween, formatClock } from '@sulo/core/format/time';
import type { Locale, Messages } from '@sulo/core/i18n';
import { noticeWords } from '@sulo/core/i18n/ext2-notices';
import { sikolaUrl } from '@sulo/core/links';
import type { Broadcast } from '@sulo/core/remote/broadcast';
import type { KeyValueStore, UnixSeconds } from '@sulo/core/types';
import { closeMessage, updateLater, type Notices } from '@sulo/core/view/notices';
import { useI18n } from '@sulo/ui/i18n';

/** The coming days by name, later ones by date. */
function dayName(at: UnixSeconds, now: UnixSeconds, timeZone: string, m: Messages): string {
  const days = calendarDaysBetween(now, at, timeZone);
  return new Intl.DateTimeFormat(m.intl, { timeZone, ...(days >= 1 && days <= 6 ? { weekday: 'long' } : { day: 'numeric', month: 'long' }) }).format(new Date(at * 1000));
}

export const messageText = (message: Broadcast, locale: Locale) => ({ title: message.title[locale], line: message.line[locale], body: message.body[locale] });

/** Asks the service worker for the new version. It answers only when there is none: otherwise Sulo restarts. */
export function useUpdate() {
  const [state, setState] = useState<'idle' | 'busy' | 'notYet'>('idle');
  const start = async () => {
    if (state === 'busy') return;
    setState('busy');
    const answer = (await browser.runtime.sendMessage({ type: 'update/apply' } satisfies Message).catch(() => null)) as { coming: boolean } | null;
    if (!answer?.coming) setState('notYet');
  };
  return { state, start };
}

export interface NoticeProps {
  notices: Notices;
  now: UnixSeconds;
  timeZone: string;
  store: KeyValueStore;
}

/** What the row says and does, for the dashboard's row and the popup's line alike. */
export function useNotice({ notices, now, timeZone, store }: NoticeProps) {
  const { m, locale } = useI18n();
  const w = noticeWords(locale);
  const [reading, setReading] = useState<Broadcast | null>(null);
  const update = useUpdate();
  const updateButton = { label: update.state === 'busy' ? w.updating : w.reload, busy: update.state === 'busy', onClick: () => void update.start() };
  const { row, required, ready } = notices;
  const told = required
    ? { title: w.required, line: update.state === 'notYet' ? w.notYet : w.requiredLine, button: { ...updateButton, label: update.state === 'busy' ? w.updating : w.update }, onRead: null, onClose: null }
    : row?.kind === 'update'
      ? {
          title: row.before === null ? w.ready(row.version!) : w.before(dayName(row.before, now, timeZone, m)),
          line: update.state === 'notYet' ? w.notYet : row.before === null ? w.readyLine : w.beforeLine,
          button: { ...updateButton, label: update.state === 'busy' ? w.updating : row.before === null ? w.reload : w.update },
          onRead: null,
          onClose: row.before === null ? () => void updateLater(store, row.version!, now) : null,
        }
      : row
        ? {
            ...messageText(row.message, locale),
            button: { label: w.read, busy: false, onClick: () => setReading(row.message) },
            onRead: () => setReading(row.message),
            onClose: row.closes ? () => void closeMessage(store, row.message.id) : null,
          }
        : null;
  const window = reading && (
    <MessageWindow message={reading} now={now} timeZone={timeZone} canUpdate={ready !== null} closes={notices.row?.kind === 'message' && notices.row.message.id === reading.id && notices.row.closes} store={store} onUpdate={update.start} onClose={() => setReading(null)} />
  );
  return { told, window, w };
}

export function NoticeRow(props: NoticeProps) {
  const { told, window, w } = useNotice(props);
  if (told === null) return window;
  const words = (
    <>
      <AppIcon size={42} />
      <span className="min-w-0 flex-1 text-left">
        <span className="notice-title">
          <MiddleText>{told.title}</MiddleText>
        </span>
        <span className="notice-line" role="status">
          {told.line}
        </span>
      </span>
    </>
  );
  return (
    <section aria-label={w.from} className="notice">
      {told.onRead ? (
        <button type="button" className="notice-main" onClick={told.onRead}>
          {words}
        </button>
      ) : (
        <div className="notice-main">{words}</div>
      )}
      <button type="button" className="kit-button shrink-0" data-size="small" aria-disabled={told.button.busy || undefined} onClick={told.button.onClick}>
        {told.button.label}
      </button>
      {told.onClose && (
        <button type="button" className="notice-close" aria-label={`${w.close}: ${told.title}`} title={w.close} onClick={told.onClose}>
          <CloseIcon width={18} height={18} />
        </button>
      )}
      {window}
    </section>
  );
}

/** All of a message. Its button comes from a fixed list, never from the message. */
export function MessageWindow({ message, now, timeZone, canUpdate, closes, store, onUpdate, onClose }: { message: Broadcast; now: UnixSeconds; timeZone: string; canUpdate: boolean; closes: boolean; store: KeyValueStore; onUpdate: () => Promise<void>; onClose: () => void }) {
  const { m, locale } = useI18n();
  const w = noticeWords(locale);
  const { title, body } = messageText(message, locale);
  const days = calendarDaysBetween(message.start, now, timeZone);
  const when = days === 0 ? formatClock(message.start, timeZone, m) : new Intl.DateTimeFormat(m.intl, { timeZone, day: 'numeric', month: 'long' }).format(new Date(message.start * 1000));
  const main: ReactNode =
    message.action === 'open-sikola' ? (
      <a href={sikolaUrl('connected')} target="_blank" rel="noopener noreferrer" className="kit-button" data-kind="main" data-size="medium">
        {w.openSikola}
      </a>
    ) : message.action === 'open-update' && canUpdate ? (
      <button type="button" className="kit-button" data-kind="main" data-size="medium" onClick={() => void onUpdate()}>
        {w.reload}
      </button>
    ) : null;
  return (
    <Window title={title} text={`${w.from}, ${when}`} onClose={onClose}>
      <div className="mt-4 grid gap-3 text-[15px] leading-[22px]">
        {body
          .split('\n\n')
          .map((part) => part.trim())
          .filter(Boolean)
          .map((part, i) => (
            <p key={i}>{part}</p>
          ))}
      </div>
      <WindowButtons>
        <button
          type="button"
          autoFocus
          className="kit-button"
          data-size="medium"
          onClick={() => {
            if (closes) void closeMessage(store, message.id);
            onClose();
          }}
        >
          {closes ? w.closeMessage : w.close}
        </button>
        {main}
      </WindowButtons>
    </Window>
  );
}

/** Over the whole dashboard. Without "Lihat data terakhir" it cannot be put away. */
export function RequiredWindow({ readOnlyAllowed, onReadOnly }: { readOnlyAllowed: boolean; onReadOnly: () => void }) {
  const w = noticeWords(useI18n().locale);
  const { state, start } = useUpdate();
  return (
    <Window title={w.required} text={w.requiredText} onClose={() => readOnlyAllowed && onReadOnly()}>
      <p role="status" className="mt-3 text-[15px] leading-[22px] empty:hidden">
        {state === 'notYet' ? w.notYet : null}
      </p>
      <WindowButtons>
        {readOnlyAllowed && (
          <button type="button" className="kit-button" data-size="medium" onClick={onReadOnly}>
            {w.lastData}
          </button>
        )}
        <button type="button" autoFocus className="kit-button" data-kind="main" data-size="medium" aria-disabled={state === 'busy' || undefined} onClick={() => void start()}>
          {state === 'busy' ? w.updating : w.update}
        </button>
      </WindowButtons>
    </Window>
  );
}
