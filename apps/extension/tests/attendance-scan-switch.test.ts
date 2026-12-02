import { describe, expect, it } from 'vitest';
import { attendanceScanAllowed } from '@sulo/core/remote/attendance-scan';
import { DEFAULT_REMOTE_CONFIG, remoteConfigSchema } from '@sulo/core/remote/remote-config';

const base = { enabled: true, minIntervalMinutes: 60, message: '', fetchedAt: 1 };

describe('the attendance scanner is off unless the config says on', () => {
  it('on only for an explicit true', () => {
    expect(attendanceScanAllowed({ ...base, mobile: { attendanceScan: { enabled: true } } })).toBe(true);
  });

  it('off by default, before any config was read, and for anything odd', () => {
    expect(attendanceScanAllowed(DEFAULT_REMOTE_CONFIG)).toBe(false);
    for (const mobile of [undefined, null, 'on', [], {}, { attendanceScan: true }, { attendanceScan: {} }, { attendanceScan: { enabled: 'true' } }, { attendanceScan: { enabled: 1 } }, { attendanceScan: { enabled: false } }]) {
      expect(attendanceScanAllowed({ ...base, mobile })).toBe(false);
    }
  });

  it('off while Sulo is switched off as a whole', () => {
    expect(attendanceScanAllowed({ ...base, enabled: false, mobile: { attendanceScan: { enabled: true } } })).toBe(false);
  });

  it('the new section does not make a config invalid for older readers', () => {
    expect(remoteConfigSchema.safeParse({ ...base, mobile: { attendanceScan: { enabled: true } } }).success).toBe(true);
  });
});
