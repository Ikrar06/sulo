import { describe, expect, it } from 'vitest';
import { scanConfirm } from '@sulo/core/presensi/scan-result';
import type { SessionRow } from '@sulo/core/presensi/types';

const TZ = 'Asia/Makassar';
const NOW = Date.UTC(2026, 11, 2, 0, 30) / 1000; // 2 Dec 2026, 08.30 WITA
const H = 3600;
const row = (at: number | null, status: SessionRow['status'], timeText = '08.00 - 09.40'): SessionRow => ({ dateText: '', timeText, at, description: '', status, statusText: '', points: null, remarks: '' });

describe('what Sulo says after a scan', () => {
  it('a session of today with a status is recorded, with the status SIKOLA holds', () => {
    expect(scanConfirm([row(NOW - 7 * 24 * H, 'present'), row(NOW - H / 2, 'present')], NOW, TZ)).toEqual({ kind: 'recorded', status: 'present', timeText: '08.00 - 09.40' });
    expect(scanConfirm([row(NOW - H / 2, 'late')], NOW, TZ)).toMatchObject({ kind: 'recorded', status: 'late' });
  });

  it('nothing of today with a status: not seen, never "recorded"', () => {
    expect(scanConfirm([row(NOW - 7 * 24 * H, 'present')], NOW, TZ)).toEqual({ kind: 'not_seen' });
    expect(scanConfirm([row(NOW - H / 2, 'unknown')], NOW, TZ)).toEqual({ kind: 'not_seen' });
    expect(scanConfirm([row(null, 'present')], NOW, TZ)).toEqual({ kind: 'not_seen' });
    expect(scanConfirm(null, NOW, TZ)).toEqual({ kind: 'not_seen' });
    expect(scanConfirm([], NOW, TZ)).toEqual({ kind: 'not_seen' });
  });

  it('two sessions today: the one nearest to now speaks', () => {
    expect(scanConfirm([row(NOW - H / 2, 'present', '08.00 - 09.40'), row(NOW + 5 * H, 'absent', '13.00 - 14.40')], NOW, TZ)).toMatchObject({ timeText: '08.00 - 09.40' });
  });

  it('yesterday evening is not today, by the local date', () => {
    expect(scanConfirm([row(NOW - 9 * H, 'present')], NOW, TZ)).toEqual({ kind: 'not_seen' });
  });
});
