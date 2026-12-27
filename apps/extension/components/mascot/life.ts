// How Sulo lives: what each of its thirteen expressions sets, and the springs, leaps and blinks between
// them. Time goes in, a pose comes out; nothing here draws or knows of a page.

import type { MascotMood } from '@sulo/core/dashboard/mascot-mood';
import { mix, REST, smooth, type Pose } from './pose';

/** Motion on top of a pose: ripples a second, breath (depth; seconds each), shaking in pixels, rocking. */
interface Beat {
  hz: number;
  breath: number;
  every: number;
  shake: number;
  rock: number;
}
interface Spec extends Partial<Pose>, Partial<Beat> {
  /** Leaps on entering it, 1 for a full one. */
  hops?: readonly number[];
  stars?: boolean;
  /** Looks around on its own; sweeps left and right; blinks often; how fast the spirals turn. */
  glance?: boolean;
  scan?: boolean;
  often?: boolean;
  turn?: number;
}

export const LOOKS: Record<MascotMood, Spec> = {
  neutral: { wave: 0.018, hz: 0.42, flick: 0.014, breath: 0.022, every: 3.8, glance: true },
  happy: { wave: 0.026, hz: 0.95, flick: 0.024, breath: 0.026, every: 1.9, happy: 1, bright: 0.8, stretch: 0.02, puff: 0.05, hops: [1] },
  proud: { wave: 0.012, hz: 0.4, flick: 0.01, breath: 0.026, every: 4.6, happy: 1, bright: 0.45, stretch: 0.085, puff: -0.05, lean: -0.014, ear: 0.35, lookY: -0.75 },
  wink: { wave: 0.02, hz: 0.6, flick: 0.018, breath: 0.022, every: 3.4, wink: 1, bright: 0.35, lean: 0.045, stretch: 0.015, ear: 0.25, hops: [0.3] },
  celebrate: { wave: 0.03, hz: 1.2, flick: 0.03, breath: 0.026, every: 1.6, star: 1, bright: 1, stretch: 0.045, puff: 0.05, ear: 0.6, hops: [1, 0.5], stars: true },
  busy: { wave: 0.03, hz: 1.9, flick: 0.03, breath: 0.016, every: 1.7, bright: 0.3, lean: 0.085, tip: 0.03, stretch: -0.015, cut: 0.1, slant: 5, eye: 0.94, scan: true, lookY: 0.1 },
  keen: { wave: 0.016, hz: 0.9, flick: 0.014, breath: 0.018, every: 2.6, alarm: 0.3, stretch: 0.05, puff: -0.01, ear: 0.9, cut: 0.17, slant: 9, eye: 1.04, lookY: 0.15, often: true },
  worried: { wave: 0.016, hz: 1.9, flick: 0.02, breath: 0.012, every: 1, alarm: 1, eye: 0.74, shake: 4, stretch: -0.03, brow: 9, lookY: -0.2 },
  surprised: { wave: 0.014, hz: 1.1, flick: 0.012, breath: 0.014, every: 2.2, bright: 0.35, stretch: 0.075, puff: 0.02, ear: 1.15, round: 1, eye: 1.06, lookY: -0.3, hops: [0.55] },
  sad: { wave: 0.008, hz: 0.22, flick: 0.004, breath: 0.022, every: 5.2, blue: 0.85, stretch: -0.055, puff: -0.04, droop: 0.1, ear: -0.55, cut: 0.24, slant: -16, eye: 1.05, lookY: 0.7 },
  stale: { wave: 0.012, hz: 0.2, flick: 0.006, breath: 0.034, every: 5.6, dim: 0.9, lid: 0.24, brow: 9, droop: 0.11, stretch: -0.07, puff: -0.05, lookY: 0.6 },
  sleepy: { wave: 0.008, hz: 0.16, flick: 0.003, breath: 0.046, every: 5.8, dim: 0.5, sleep: 1, stretch: -0.09, puff: 0.02, droop: 0.085, ear: -0.35, lookY: 0.35, z: 1 },
  dizzy: { wave: 0.034, hz: 0.8, flick: 0.02, breath: 0.018, every: 3, dim: 0.35, spiral: 1, stretch: -0.03, droop: 0.03, ear: -0.35, rock: 0.055, orbit: 1, turn: 150 },
};

const BEAT: Beat = { hz: 0.4, breath: 0.02, every: 4, shake: 0, rock: 0 };
const EASED = ['wave', 'flick', 'lid', 'cut', 'slant', 'happy', 'wink', 'star', 'sleep', 'spiral', 'round', 'eye', 'brow', 'lookX', 'lookY', 'bright', 'alarm', 'dim', 'blue', 'orbit', 'z', 'hz', 'breath', 'shake', 'rock'] as const;
/** The body is a firm spring; the tips are loose ones, so they arrive late and swing past. [hz, damping] */
const SPRUNG = { stretch: [3.3, 0.62], lean: [2.6, 0.5], puff: [3, 0.6], tip: [1.5, 0.4], droop: [1.7, 0.42], ear: [2.1, 0.4] } as const;
type Sprung = keyof typeof SPRUNG;
const SPRUNG_KEYS = Object.keys(SPRUNG) as Sprung[];

type State = Pose & Beat;
const goalOf = (mood: MascotMood): State & Spec => ({ ...REST, ...BEAT, ...LOOKS[mood] });

const CROUCH_S = 0.16;
const airTime = (size: number) => 0.46 * Math.sqrt(size);
const LEAP_PX = 125;
const BLINK_S = 0.2;
const BLINKS = [3.1, 4.6, 0.35] as const;
/** How long a cheer keeps the star eyes. */
export const CHEER_S = 2.75;

export interface Moment {
  pose: Pose;
  /** Where the whole body is, in the frame's pixels. */
  x: number;
  y: number;
}

/** An expression that stands still: for small sizes, less motion, and pictures. */
export function still(mood: MascotMood): Moment {
  return { pose: { ...goalOf(mood), wave: 0, flick: 0, time: 1.35 }, x: 0, y: 0 };
}

export class Life {
  private now: State;
  private goal: State & Spec;
  private speed: Record<Sprung, number> = { stretch: 0, lean: 0, puff: 0, tip: 0, droop: 0, ear: 0 };
  private t = 0;
  private phase = 0;
  private breath = 0;
  private turn = 0;
  private hops: { at: number; size: number }[] = [];
  private burst = -9;
  private blinkAt = 2;
  private blinks = 0;
  private mood: MascotMood;
  private cheerUntil: number | null = null;
  /** Until when it moves fast enough to need every frame. */
  private livelyUntil = 0;
  private gaze = { x: 0, y: 0 };
  private gazeGoal = { x: 0, y: 0 };

  constructor(mood: MascotMood) {
    this.mood = mood;
    this.goal = goalOf(mood);
    this.now = { ...this.goal };
  }

  setMood(mood: MascotMood) {
    if (mood === this.mood) return;
    this.mood = mood;
    // A cheer finishes first and then goes to the new one.
    if (this.cheerUntil === null) this.enter(mood);
  }

  /** Star eyes, two leaps and a burst of embers, and back to its own expression. */
  cheer() {
    this.cheerUntil = this.t + CHEER_S;
    this.enter('celebrate');
  }

  look(at: { x: number; y: number } | null) {
    this.gazeGoal = at ?? { x: 0, y: 0 };
  }

  /** Moving fast, or something flies around it: every frame counts. */
  get lively(): boolean {
    return this.t < this.livelyUntil;
  }

  private enter(mood: MascotMood) {
    this.goal = goalOf(mood);
    let at = this.t;
    this.hops = (this.goal.hops ?? []).map((size) => {
      const hop = { at, size };
      at += CROUCH_S + airTime(size) + 0.1;
      return hop;
    });
    if (this.goal.stars) this.burst = this.t + 0.2;
    this.livelyUntil = at + 1.6;
  }

  private spring(dt: number) {
    const steps = Math.max(1, Math.ceil(dt / 0.008));
    const s = dt / steps;
    for (const k of SPRUNG_KEYS) {
      const [hz, damping] = SPRUNG[k];
      const w = 2 * Math.PI * hz;
      for (let i = 0; i < steps; i++) {
        this.speed[k] += (w * w * (this.goal[k] - this.now[k]) - 2 * damping * w * this.speed[k]) * s;
        this.now[k] += this.speed[k] * s;
      }
    }
  }

  step(dt: number): Moment {
    this.t += dt;
    if (this.cheerUntil !== null && this.t >= this.cheerUntil) {
      this.cheerUntil = null;
      this.enter(this.mood);
    }
    const { t, now, goal } = this;
    const ease = 1 - Math.exp(-dt * 11);
    for (const k of EASED) now[k] += (goal[k] - now[k]) * ease;
    this.spring(dt);
    this.gaze = { x: mix(this.gaze.x, this.gazeGoal.x, ease), y: mix(this.gaze.y, this.gazeGoal.y, ease) };
    this.phase += dt * now.hz;
    this.breath += dt / goal.every;
    this.turn += dt * (goal.turn ?? 0);
    if (t > this.blinkAt + BLINK_S) {
      this.blinks += 1;
      this.blinkAt = t + BLINKS[this.blinks % BLINKS.length]! * (goal.often ? 0.55 : 1);
    }

    const p: Pose = { ...now, phase: this.phase, time: t, spin: this.turn, burst: t - this.burst };
    const b = Math.sin(2 * Math.PI * this.breath);
    p.rise = now.breath * b;
    p.tip += 0.022 * Math.sin(Math.PI * this.phase);
    // Cheering, the stars only sway; dizzy, the groove goes round and round.
    if (now.star > 0.01) p.spin = 9 * Math.sin(t * 3.2);
    p.lean += now.rock * Math.sin(t * 2.4);
    p.tip += now.rock * 0.8 * Math.sin(t * 2.4 - 1);
    if (goal.scan) p.lookX += 0.85 * Math.sin(t * 2.6);
    if (goal.glance && this.gazeGoal.x === 0 && this.gazeGoal.y === 0) {
      const at = t % 9;
      p.lookX += 0.7 * (smooth(3.4, 3.6, at) - smooth(4.6, 4.8, at)) - 0.6 * (smooth(7, 7.2, at) - smooth(7.9, 8.1, at));
    }
    p.lookX += this.gaze.x;
    p.lookY += this.gaze.y;
    if (goal.happy) p.lookY += 0.16 * b;
    const blink = t - this.blinkAt;
    if (blink >= 0 && blink < BLINK_S) p.lid *= 1 - 0.94 * Math.sin((Math.PI * blink) / BLINK_S);
    return { pose: p, x: now.shake * Math.sin(t * 47), y: this.leap(p) };
  }

  /** Crouch, leap, land, settle: the tip always arrives late. Changes the pose, returns the height. */
  private leap(p: Pose): number {
    let y = 0;
    this.hops.forEach(({ at, size }, i) => {
      const h = this.t - at;
      const air = airTime(size);
      const next = this.hops[i + 1];
      if (h < 0 || h >= 1.5 || (next && this.t >= next.at)) return;
      if (h < CROUCH_S) p.stretch -= 0.15 * size * smooth(0, CROUCH_S, h);
      else if (h < CROUCH_S + air) {
        const u = (h - CROUCH_S) / air;
        y = -LEAP_PX * size * 4 * u * (1 - u);
        p.stretch += size * mix(-0.15, 0.13, smooth(0, 0.22, u)) * (1 - smooth(0.6, 1, u) * 0.4);
        p.droop += 0.06 * size * Math.sin(Math.PI * 2 * u - Math.PI * 0.6);
      } else {
        const u = h - CROUCH_S - air;
        const d = size * Math.exp(-6.5 * u);
        p.stretch -= 0.17 * d * Math.cos(17 * u);
        p.tip += 0.05 * d * Math.sin(15 * u);
        p.droop += 0.09 * d * Math.cos(13 * u - 0.7);
      }
    });
    return y;
  }
}
