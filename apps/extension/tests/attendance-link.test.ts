import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { parseAttendanceLink } from '@sulo/core/sikola/attendance-link';

// The same vectors run in Kotlin (AttendanceLinkTest.kt) and are followed by Swift (SikolaRules.swift).
const { cases } = JSON.parse(readFileSync(new URL('../../../packages/core/src/sikola/attendance-link-vectors.json', import.meta.url), 'utf8')) as { cases: { name: string; in: string; url: string | null }[] };

describe('the attendance link a QR code may open', () => {
  for (const c of cases) {
    it(c.name, () => {
      expect(parseAttendanceLink(c.in)?.url ?? null).toBe(c.url);
    });
  }

  it('keeps the parts, with the code as scanned', () => {
    expect(parseAttendanceLink('https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelas A&sessid=7')).toEqual({ sessid: '7', qrpass: 'kelas A', url: 'https://sikola-v2.unhas.ac.id/mod/attendance/attendance.php?qrpass=kelas%20A&sessid=7' });
  });

  it('there are refusals for every part of the address', () => {
    expect(cases.filter((c) => c.url === null).length).toBeGreaterThan(20);
  });
});
