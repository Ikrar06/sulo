// How Sulo stands at one moment, and where that moves each point of it. Both the flame and its eyes read
// this, so it imports neither.

export type Ctx = CanvasRenderingContext2D | OffscreenCanvasRenderingContext2D;

/** The frame it is drawn in: 1000 by 1000, its foot at (500, 845), the crest at 90. */
export const FOOT = { x: 500, y: 845 } as const;
export const TALL = 755;
/** From the foot to where the crests begin to lean the most. */
export const H = 725;

export interface Pose {
  stretch: number;
  lean: number;
  tip: number;
  droop: number;
  puff: number;
  wave: number;
  phase: number;
  rise: number;
  /** The side crests: flickering, and up (startled) or down (sad) like ears. */
  flick: number;
  ear: number;
  lid: number;
  /** A straight lid over the open eye, and how it slants. */
  cut: number;
  slant: number;
  /** Which form the eyes have; what is left is the open eye. */
  happy: number;
  wink: number;
  star: number;
  sleep: number;
  spiral: number;
  round: number;
  /** The eyes' size, turn and gaze (-1 to 1). */
  eye: number;
  brow: number;
  lookX: number;
  lookY: number;
  spin: number;
  /** All forms of the eye pressed flat: 1 as drawn, 0 shut. */
  shut: number;
  bright: number;
  alarm: number;
  dim: number;
  blue: number;
  /** What floats around it: stars around a dizzy head, a z, and a burst of embers (seconds since it began, -1 for none). */
  orbit: number;
  z: number;
  burst: number;
  time: number;
}

export const REST: Readonly<Pose> = {
  stretch: 0, lean: 0, tip: 0, droop: 0, puff: 0, wave: 0, phase: 0, rise: 0, flick: 0, ear: 0,
  lid: 1, cut: 0, slant: 0, happy: 0, wink: 0, star: 0, sleep: 0, spiral: 0, round: 0, eye: 1, brow: 0, lookX: 0, lookY: 0, spin: 0, shut: 1,
  bright: 0, alarm: 0, dim: 0, blue: 0, orbit: 0, z: 0, burst: -1, time: 0,
};

export const smooth = (a: number, b: number, x: number): number => {
  const t = Math.min(1, Math.max(0, (x - a) / (b - a)));
  return t * t * (3 - 2 * t);
};
export const mix = (a: number, b: number, t: number): number => a + (b - a) * t;

/** Like Math.abs, but round at 0: there the crests would stop dead and turn. */
const SOFT = 0.01;
const softAbs = (v: number) => Math.hypot(v, SOFT) - SOFT;

/** Where a pose moves a point of the frame. */
export function bend(x: number, y: number, p: Pose): [number, number] {
  const h = Math.max(0, (FOOT.y - y) / H);
  const tall = 1 + p.stretch;
  const top = smooth(0.45, 1, h) ** 2;
  const above = smooth(0.12, 0.9, h);
  const ripple = p.wave * h * Math.sin(2 * Math.PI * (1.15 * h - p.phase));
  const wide = tall ** -0.85 * (1 + p.puff * smooth(0.3, 1, h) - 0.3 * p.rise * above);
  // The two side crests flicker on their own, a little behind the tall one.
  const high = smooth(0.4, 0.74, h);
  const right = smooth(600, 750, x) * high;
  const left = smooth(400, 250, x) * high;
  const flick = right * p.flick * Math.sin(2 * Math.PI * (p.phase * 1.3 - 0.35)) + left * p.flick * Math.sin(2 * Math.PI * (p.phase * 1.1 - 0.6));
  return [
    FOOT.x + (x - FOOT.x) * wide + H * (p.lean * h ** 1.6 + p.tip * top + ripple + p.droop * 0.45 * top + flick - p.ear * 0.04 * (right - left)),
    FOOT.y - (FOOT.y - y) * tall + H * (p.droop * top - p.rise * above * h + softAbs(flick) * 0.4 + (p.droop * 0.16 - p.ear * 0.062) * (right + left)),
  ];
}
