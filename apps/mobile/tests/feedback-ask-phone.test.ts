import { describe, expect, it, vi } from 'vitest';

vi.mock('@capacitor/preferences', () => ({ Preferences: { get: async () => ({ value: null }), set: async () => undefined, remove: async () => undefined, keys: async () => ({ keys: [] }) } }));
vi.mock('@capacitor/local-notifications', () => ({ LocalNotifications: {} }));
vi.mock('@capacitor/core', () => ({ Capacitor: { getPlatform: () => 'web', isNativePlatform: () => false }, registerPlugin: () => ({}) }));

const { phoneOnboarded } = await import('../src/screens/FeedbackAskSheet');

describe('the ask for feedback on the phone: who counts as past the onboarding', () => {
  it('a phone whose own flow is finished, though the extension\'s mark was never written', () => {
    expect(phoneOnboarded(false, 'finished')).toBe(true);
  });
  it('not while the flow is still on a step, or was never saved', () => {
    expect(phoneOnboarded(false, 'reminders')).toBe(false);
    expect(phoneOnboarded(false, undefined)).toBe(false);
  });
  it('the extension\'s mark counts too (the sample account of the web build)', () => {
    expect(phoneOnboarded(true, undefined)).toBe(true);
  });
});
