// After "Pindai presensi" (1.2.0): what Sulo may say once SIKOLA's page was closed. Not a guess from where the
// page went (SIKOLA lands on the same page when nothing was recorded): the course's attendance detail is read
// again, and this looks for a session of today that now carries a status. Pure.

import { localParts } from '../reminders/zoned';
import type { UnixSeconds } from '../types';
import type { AttendanceStatus, SessionRow } from './types';

export type ScanConfirm =
  /** A session of today has a status in SIKOLA's own list. */
  | { kind: 'recorded'; status: Exclude<AttendanceStatus, 'unknown'>; timeText: string }
  /** No session of today shows a status yet (a closed session, an expired code, or SIKOLA not showing it yet). */
  | { kind: 'not_seen' };

/** The session of today nearest to now that has a status; "not_seen" when there is none. */
export function scanConfirm(sessions: readonly SessionRow[] | null | undefined, now: UnixSeconds, timeZone: string): ScanConfirm {
  const today = localParts(now, timeZone).dateKey;
  const marked = (sessions ?? [])
    .filter((s): s is SessionRow & { at: UnixSeconds } => s.at !== null && s.status !== 'unknown' && localParts(s.at, timeZone).dateKey === today)
    .sort((a, b) => Math.abs(a.at - now) - Math.abs(b.at - now))[0];
  return marked ? { kind: 'recorded', status: marked.status as Exclude<AttendanceStatus, 'unknown'>, timeText: marked.timeText } : { kind: 'not_seen' };
}
