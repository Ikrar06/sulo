import { describe, expect, it } from 'vitest';
import { messagesFor } from '@sulo/core/i18n';
import { troubleOf } from '@sulo/core/i18n/ext2-trouble';
import type { Banner } from '@sulo/core/view/popup-view';

const TZ = 'Asia/Makassar';
const at = (hour: number, minute = 0, day = 16) => Date.UTC(2026, 10, day, hour - 8, minute) / 1000;
const NOW = at(13, 48);
const say = (banner: Banner, last: number | null = null, locale: 'id' | 'en' = 'id') => troubleOf(banner, last, NOW, TZ, locale, messagesFor(locale));

describe('what keeps Sulo from being up to date', () => {
  it('says from when the data on screen is', () => {
    const ended: Banner = { kind: 'session_expired', lastSyncAt: null };
    expect(say(ended, at(9, 24))).toEqual({ title: 'Sesi SIKOLA sudah habis', line: 'Data terakhirmu dari hari ini pukul 09.24.', button: { label: 'Masuk lagi', act: 'sikola' } });
    expect(say(ended, at(21, 10, 15))?.line).toBe('Data terakhirmu dari kemarin pukul 21.10.');
    expect(say(ended, at(8, 0, 9))?.line).toBe('Data terakhirmu dari 9 November pukul 08.00.');
    expect(say(ended)?.line).toBe('Data terakhir tetap bisa dibuka.');
    expect(say(ended, at(9, 24), 'en')?.line).toBe('Your last data is from today at 09:24.');
  });
  it('passes on why Sulo was stopped, and leaves a running check to the refresh button', () => {
    expect(say({ kind: 'disabled_remotely', message: 'SIKOLA sedang dirawat.' })?.line).toBe('SIKOLA sedang dirawat.');
    expect(say({ kind: 'disabled_remotely', message: '' })?.line).toBe('Data terakhir tetap bisa dibuka.');
    expect(say({ kind: 'syncing' })).toBeNull();
  });
});
