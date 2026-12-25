// A new feature for some people first (2.0.0): config.json's `rollout`, e.g. { "write.submit": 10 }. It stands
// beside the switches and never replaces one: 1.2.0 rejects a switch that is not a boolean, so the percentage has a
// key of its own, and the feature needs both. Which people: a number from 0 to 99, drawn once on the device, kept
// there and never sent. Pure.

export const ROLLOUT_KEY = 'global:rolloutNumber';

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** `random` in [0, 1). */
export const drawRolloutNumber = (random: () => number): number => Math.min(99, Math.floor(random() * 100));

/** The stored number, or null when it has to be drawn. */
export const readRolloutNumber = (raw: unknown): number | null => (typeof raw === 'number' && Number.isInteger(raw) && raw >= 0 && raw <= 99 ? raw : null);

/** Not named: everyone. Named with anything but a whole 0 to 100, or in an unreadable section: nobody. A mistake is never permission. */
export function reached(rollout: unknown, feature: string, number: number): boolean {
  if (rollout === undefined) return true;
  if (!isObject(rollout)) return false;
  if (!Object.hasOwn(rollout, feature)) return true;
  const percent = rollout[feature];
  return typeof percent === 'number' && Number.isInteger(percent) && percent >= 0 && percent <= 100 && number < percent;
}
