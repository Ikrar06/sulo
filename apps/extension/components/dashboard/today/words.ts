import { useI18n } from '@sulo/ui/i18n';
import { formatDateKey } from '@sulo/core/calendar/countdown';
import { todayWords } from '@sulo/core/i18n/ext2-today';

/** The page's words, and dates and clock times written in its language. */
export function useToday() {
  const { m, locale } = useI18n();
  return {
    m,
    locale,
    w: todayWords(locale),
    /** "12 Februari". */
    date: (key: string) => formatDateKey(key, m.intl, { day: 'numeric', month: 'long' }),
    /** "Jumat, 12 Februari". */
    dayAndDate: (key: string) => formatDateKey(key, m.intl, { weekday: 'long', day: 'numeric', month: 'long' }),
    weekday: (key: string) => formatDateKey(key, m.intl, { weekday: 'long' }),
    /** "13.00" from "13:00". */
    clock: (hhmm: string) => (locale === 'id' ? hhmm.replace(':', '.') : hhmm),
    number: (n: number) => n.toLocaleString(m.intl, { maximumFractionDigits: 1 }),
  };
}
export type Today = ReturnType<typeof useToday>;
