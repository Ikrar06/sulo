// "Terkumpul" as places in time (2.0.0), the same telling as on the phones: the files come loose from
// their window, crouch, and shoot up through the clouds. For a moment there is only a glint. Then the
// ticket falls out of the sky and tears open, and from behind it Sulo peeps out, looks about, jumps up
// and lands on it, stars bursting out, and after a while it comes to rest.
//
// Every function takes the milliseconds since the start and answers for that moment alone, in drawn
// pixels. The page samples them into keyframes; where less motion is asked for it stands at REST_MS.
// Pure: no DOM.

/** The files take off. */
export const LEAP_MS = 600;
/** The ticket is there, and with it everything that has to be read. */
export const TICKET_MS = 1500;
/** Sulo lands on it; a click or Escape jumps here. */
export const LAND_MS = 2720;
/** Everything has arrived; from here on it only lives. */
export const ALIVE_MS = LAND_MS + 3000;
/** One round of looking about. On the phone there are six; at a desk one is enough. */
const ROUND_MS = 9000;
/** It has come to rest, exactly as drawn, and nothing moves any more. */
export const REST_MS = ALIVE_MS + ROUND_MS + 4000;

const DROP_MS = 370;

// ---------- Curves ----------

const clamp = (v: number, from: number, to: number) => Math.min(to, Math.max(from, v));
const part = (at: number, from: number, length: number) => clamp((at - from) / length, 0, 1);
const easeOut = (t: number) => 1 - (1 - t) ** 3;
const easeInOut = (t: number) => (t < 0.5 ? 4 * t ** 3 : 1 - 4 * (1 - t) ** 3);
function smooth(from: number, to: number, at: number): number {
  const t = clamp((at - from) / (to - from), 0, 1);
  return t * t * (3 - 2 * t);
}
/** Arrives with a little too much and settles. */
function overshoot(t: number, past: number): number {
  const back = t - 1;
  return 1 + (past + 1) * back ** 3 + past * back ** 2;
}
/** Up and down again, as something thrown: 0, 1, 0. */
const arc = (t: number) => 4 * t * (1 - t);
/** Once up and down around `middle`. */
function bump(at: number, middle: number, length: number): number {
  const t = 1 - (2 * Math.abs(at - middle)) / length;
  return t <= 0 ? 0 : t * t * (3 - 2 * t);
}
/** 1 between the two, with a soft beginning and end. */
const during = (at: number, from: number, until: number, soft: number) => smooth(from, from + soft, at) * (1 - smooth(until, until + soft, at));
const wave = (turns: number) => Math.sin(2 * Math.PI * turns);
/** From rest at `from` to `to`; less damping swings past further. */
function spring(seconds: number, from: number, to: number, hz: number, damping: number): number {
  if (seconds <= 0) return from;
  const w = 2 * Math.PI * hz;
  const d = w * Math.sqrt(1 - damping * damping);
  return to + (from - to) * Math.exp(-damping * w * seconds) * (Math.cos(d * seconds) + ((damping * w) / d) * Math.sin(d * seconds));
}
/** The same number for the same star every time: a throw of the dice would differ between two frames. */
function chance(i: number, salt: number): number {
  const x = Math.sin(i * 12.9898 + salt * 78.233) * 43_758.5453;
  return x - Math.floor(x);
}

// ---------- The sky and the ticket ----------

/** The sky over the page, 0 to 1. */
export const skyShown = (ms: number) => easeOut(part(ms, 0, 260));
/** What is left of the window the files came from, 1 to 0. */
export const windowLeft = (ms: number) => 1 - easeOut(part(ms, 0, 300));

function rush(ms: number): number {
  // Off quickly, and a long time slowing down.
  const t = part(ms, LEAP_MS, 1060) ** 0.8;
  return t ** 3 * (t * (6 * t - 15) + 10);
}
/** How far the world still has to come down, in heights of a picture: two at first, none once the ticket is there. */
export const world = (ms: number) => 2 * (1 - rush(ms));
/** How fast it rushes by, 0 to 1. */
export const speed = (ms: number) => clamp(((rush(ms + 8) - rush(ms - 8)) / 16) * 587, 0, 1);

/** Down and back through its place, smaller each time. */
const give = (ms: number) => (ms <= 0 ? 0 : 1.75 * Math.exp((-7 * ms) / 1000) * wave((3 * ms) / 1000));
/** How far above its place the ticket still is: 1 is out of sight, 0 is there. Fastest at the end. */
export const ticketAbove = (ms: number) => 1 - part(ms, TICKET_MS - DROP_MS, DROP_MS) ** 2;
/** How far it gives when it is caught, and each time Sulo comes down on it. */
export const ticketDip = (ms: number) => 18 * give(ms - TICKET_MS) + 15 * give(ms - LAND_MS) + 7 * give(ms - LAND_MS - HOP_END);
/** Degrees. */
export const ticketTilt = (ms: number) => -5 * ticketAbove(ms) + 1.3 * give(ms - TICKET_MS) - 0.8 * give(ms - LAND_MS);
/** The bites, the dashed line between them, and the tick beside the file, 0 to 1. */
export const tear = (ms: number) => easeOut(part(ms, TICKET_MS + 40, 280));

// ---------- The files ----------

export type StarTone = 'gold' | 'orange' | 'white';
/** A flat star: its middle, size, degrees, and how much of it shows. */
export interface Spark {
  x: number;
  y: number;
  size: number;
  turn: number;
  shown: number;
}
export const toneOf = (i: number): StarTone => (i % 4 === 1 ? 'white' : i % 4 === 2 ? 'orange' : 'gold');

/** A file on its way: its middle, from the middle and the top of the window. */
export interface Flier {
  x: number;
  y: number;
  size: number;
  tilt: number;
  stretch: number;
}

/** The most files seen flying; the ticket says how many there were. */
export const FLOCK_MAX = 8;
/** A file alone grows this many times as large as in its window. */
export const FILE_SCALE = 2.7;
const GONE_MS = 1170;
const CROUCH_MS = 390;
const AWAY_MS = 930;
const OVER = 110;

/** From the one that flies ahead: across, down, how large, and how much later. */
type Seat = readonly [x: number, y: number, size: number, lag: number];
const V: readonly Seat[] = [
  [0, -28, 0.84, 0],
  [-94, 40, 0.68, 35],
  [94, 40, 0.68, 45],
  [-138, 128, 0.52, 75],
  [138, 128, 0.52, 85],
];
const SIXTH: Seat = [0, 92, 0.56, 95];
const SEATS: readonly (readonly Seat[])[] = [
  [[0, 0, 1, 0]],
  [
    [-56, -18, 0.84, 0],
    [56, 22, 0.8, 30],
  ],
  V.slice(0, 3),
  [
    [0, -62, 0.8, 0],
    [-88, 24, 0.7, 35],
    [88, 24, 0.7, 45],
    [0, 110, 0.62, 75],
  ],
  V,
  [...V, SIXTH],
  [...V, [-50, 112, 0.52, 95], [50, 112, 0.52, 105]],
  [...V, SIXTH, [-56, 180, 0.46, 105], [56, 180, 0.46, 110]],
];
const seats = (count: number) => SEATS[clamp(count, 1, FLOCK_MAX) - 1]!;

/** All of them are out of sight. */
export const filesGone = (count: number) => GONE_MS + seats(count).at(-1)![3];
/** How far file `i` has come from its line in the window to its place in the air, 0 to 1. */
export const fileTaken = (i: number, ms: number) => easeInOut(part(ms, 22 * i, 400 - 22 * i));

const crouch = (ms: number) => smooth(CROUCH_MS, LEAP_MS - 50, ms) * (1 - smooth(LEAP_MS - 20, LEAP_MS + 50, ms));
/** Down for the push, then it hovers while the world rushes by, and is gone through the top. */
function up(ms: number, height: number): number {
  const stand = height * 0.56;
  const hover = height * 0.41;
  return stand + 30 * crouch(ms) - (stand - hover) * easeOut(part(ms, LEAP_MS, 300)) - (hover + OVER) * part(ms, AWAY_MS, GONE_MS - AWAY_MS) ** 2;
}

/** File `i` of `count` in a window `height` high. */
export function flyingFile(i: number, count: number, ms: number, height: number): Flier {
  const [x, y, size, lag] = seats(count)[i]!;
  const at = ms - lag;
  const shaken = smooth(LEAP_MS, LEAP_MS + 60, at);
  // It rocks as it comes loose, leans back for the push, and straightens into the wind.
  const rocks = -9 * Math.sin(at / 75) * part(at, 0, 200) * (1 - smooth(CROUCH_MS, CROUCH_MS + 120, at));
  const flies = smooth(LEAP_MS, LEAP_MS + 120, at) * (6 + 2.5 * Math.sin(at / 41));
  return {
    x: x + shaken * (2.2 * Math.sin(ms / 13 + i) + 1.3 * Math.sin(ms / 7.3 + 2 * i)),
    // Those behind have further to go.
    y: up(at, height) + y - Math.max(0, y) * part(at, AWAY_MS, GONE_MS - AWAY_MS),
    size,
    tilt: (x > 0 ? -1 : 1) * (rocks - 13 * crouch(at) + flies),
    stretch: -0.2 * crouch(at) + (at < LEAP_MS ? 0 : spring((at - LEAP_MS) / 1000, 0, 0.1, 3.4, 0.32)) + 0.18 * smooth(AWAY_MS, GONE_MS, at),
  };
}

/** Stars shaken loose from the files, which the world takes down with it. */
export const SPARKS = 18;
export function fileSpark(i: number, ms: number, height: number): Spark | null {
  const born = LEAP_MS + 10 + 27 * i;
  const age = (ms - born) / 640;
  if (age <= 0 || age >= 1) return null;
  const side = i % 2 === 0 ? 1 : -1;
  return {
    x: side * (10 + 34 * chance(i, 1) + 95 * age * (0.4 + chance(i, 2))),
    y: up(born, height) + 40 + 560 * age * (0.45 + age),
    size: (17 + 19 * chance(i, 3)) * (1 - 0.5 * age) * part(age, 0, 0.12),
    turn: side * 320 * age,
    shown: 1 - part(age, 0.65, 0.35),
  };
}

/** A line of wind, in shares of the window: its middle, its top, its length, and how strong. */
export interface Streak {
  x: number;
  y: number;
  length: number;
  strength: number;
}
/** It runs past faster than the sky behind it, and is only there while there is speed. */
export const STREAKS = 24;
export function windStreak(i: number, ms: number): Streak {
  const v = speed(ms);
  const near = 1.1 + 1.2 * chance(i, 5);
  return {
    // Spread evenly, then moved a little, so that no two run over each other.
    x: (i + 0.15 + 0.7 * chance(i, 8)) / STREAKS,
    y: ((chance(i, 7) * 1.5 + (2 - world(ms)) * near) % 1.5) - 0.4,
    length: (0.06 + 0.32 * v) * (0.5 + 0.6 * chance(i, 6)),
    strength: v < 0.02 ? 0 : v * (0.35 + 0.65 * chance(i, 9)),
  };
}

/** What is left where the files went out of sight, 0 to 1 and back, and its turn. */
export const glint = (ms: number) => ({ shown: Math.max(0, Math.sin(Math.PI * part(ms, GONE_MS - 60, 330))), turn: 110 * part(ms, GONE_MS - 60, 330) });

// ---------- Sulo ----------

const PEEP_MS = TICKET_MS + 120;
const DUCK_MS = LAND_MS - 560;
const JUMP_MS = LAND_MS - 430;
const LEFT_MS = PEEP_MS + 130;
const RIGHT_MS = PEEP_MS + 320;
/** How far its foot is under the ticket's edge: out of sight, peeping, and ducked for the push. */
export const DEEP = 230;
const PEEP = 12;
const DUCK = 54;
const JUMP = 56;
const HOP_START = 460;
const HOP_END = 900;
const ROUND_HOP = 5900;
const ROUND_HOP_MS = 460;
/** The star eyes give way to its own at ALIVE_MS, and at the very end they come back. */
const SLEEP_MS = REST_MS - 4000;
const UP = 0.05;
const SQUASH_S = 0.066;

/** The pose of the mascot, in the terms of packages/ui/src/mascot/warp.ts. */
export interface SuloPose {
  stretch: number;
  lean: number;
  tip: number;
  droop: number;
  puff: number;
  wave: number;
  phase: number;
  rise: number;
}
export type SuloEye = 'open' | 'wide' | 'happy' | 'star';
export interface SuloEyes {
  from: SuloEye;
  to: SuloEye;
  /** From one form to the other, 0 to 1. */
  change: number;
  /** 1 open, 0 shut. */
  lid: number;
  /** -1 to 1 of how far they can travel; y goes down. */
  lookX: number;
  lookY: number;
  /** Degrees; the two turn against each other. */
  spin: number;
  scale: number;
}
/** Where its foot is, from the middle of the ticket's edge, and how it stands and looks. */
export interface SuloMoment {
  y: number;
  tilt: number;
  pose: SuloPose;
  eyes: SuloEyes;
}

const roundStart = (ms: number) => (ms < ALIVE_MS ? ALIVE_MS : ALIVE_MS + ROUND_MS * Math.floor((ms - ALIVE_MS) / ROUND_MS));
const roundHop = (ms: number) => (ms < SLEEP_MS ? part(ms, roundStart(ms) + ROUND_HOP, ROUND_HOP_MS) : 0);
const awake = (ms: number) => 1 - smooth(SLEEP_MS, REST_MS - 200, ms);

export function sulo(ms: number): SuloMoment {
  const jump = part(ms, JUMP_MS, LAND_MS - JUMP_MS);
  const y =
    ms >= LAND_MS
      ? ticketDip(ms) - 46 * arc(part(ms, LAND_MS + HOP_START, HOP_END - HOP_START)) - 24 * arc(roundHop(ms))
      : ms >= JUMP_MS
        ? // Thrown up well over its place, and down on it.
          (1 - jump) * (DUCK - 4 * JUMP * jump)
        : DEEP + (PEEP - DEEP) * spring((ms - PEEP_MS) / 1000, 0, 1, 3, 0.72) + (DUCK - PEEP) * smooth(DUCK_MS, JUMP_MS - 20, ms);
  return { y, tilt: 7 * arc(jump) * (1 - jump) - 5 * wave(part(ms, LAND_MS + HOP_START, HOP_END - HOP_START)), pose: poseAt(ms), eyes: eyesAt(ms) };
}

/** While it is true the ticket is in front of Sulo. When it changes, Sulo is wholly above the edge, so nobody sees it. */
export const isBehind = (ms: number) => ms < JUMP_MS || (sulo(ms).y > 0 && ms < LAND_MS);

/** A hop's own shape: low before it, tall on the way, low again as it comes down. */
function hop(ms: number, from: number, length: number, size: number): number {
  const after = (ms - from - length) / 1000;
  return size * (arc(part(ms, from, length)) * 0.08 - 0.13 * bump(ms, from - 60, 110) + (after <= 0 ? 0 : -0.24 * Math.exp(-8 * after) * wave(2.6 * after)));
}

function poseAt(ms: number): SuloPose {
  const t = (ms - LAND_MS) / 1000;
  const s = ms / 1000;
  const life = (t < 0 ? 0.5 : smooth(0.8, 1.6, t)) * awake(ms);
  const lean = 0.62 * wave(s / 4.3) + 0.38 * Math.sin((2 * Math.PI * s) / 6.7 + 1.3);
  const tip = 0.85 * wave((s - 0.9) / 4.3) + 0.5 * Math.sin((2 * Math.PI * s) / 2.9 + 0.7) + 0.32 * Math.sin((2 * Math.PI * s) / 1.7 + 2.1);
  // Drawn out by the jump, flat in a few frames when it hits.
  const drawn = smooth(JUMP_MS - 20, JUMP_MS + 80, ms);
  const ducked = smooth(DUCK_MS, JUMP_MS - 40, ms) * (1 - drawn);
  const stretch = t < 0 ? UP + 0.1 * drawn - 0.2 * ducked : t < SQUASH_S ? 0.15 - 0.36 * (1 - (1 - t / SQUASH_S) ** 1.4) : spring(t - SQUASH_S, -0.21, UP, 2.7, 0.42);
  const whip = t < 0 ? 0 : Math.exp(-2.6 * t);
  const after = Math.max(0, t);
  const glance = during(ms, LEFT_MS, RIGHT_MS, 110) - during(ms, RIGHT_MS + 20, DUCK_MS, 110);
  // On the way up the wind holds the tip down, on the way down it draws it up.
  const wind = t < 0 ? drawn * (0.06 - 0.13 * part(ms, JUMP_MS, LAND_MS - JUMP_MS)) : -0.07 * Math.exp(-14 * t);
  return {
    stretch: stretch + hop(ms, LAND_MS + HOP_START, HOP_END - HOP_START, 1) + hop(ms, roundStart(ms) + ROUND_HOP, ROUND_HOP_MS, 0.7) * awake(ms),
    // It leans the way it looks.
    lean: 0.034 * lean * life - 0.03 * glance + 0.05 * whip * wave(1.25 * after),
    // The tip is always the last to arrive: it follows the body to the side and swings. Pressed down it would fold.
    tip: 0.042 * tip * life + 0.075 * whip * wave(1.25 * after - 0.16) * smooth(0, 0.16, after),
    droop: -0.025 + wind + 0.07 * whip * wave(1.9 * after) + 0.01 * wave(s / 5.1) * life,
    puff: 0,
    // A ripple that climbs through the crests all the time.
    wave: 0.027 * life,
    phase: s / 1.9,
    rise: 0.028 * (0.5 - 0.5 * wave(s / 3.4)) * life,
  };
}

/** How the two star eyes lean apart where they stand still. */
const STAR_TILT = 8;
const EYES: SuloEyes = { from: 'open', to: 'open', change: 0, lid: 1, lookX: 0, lookY: 0, spin: 0, scale: 1 };

function eyesAt(ms: number): SuloEyes {
  const t = ms - LAND_MS;
  if (t < 40) {
    // Left, right, and then wide open for the jump.
    return {
      ...EYES,
      to: 'wide',
      change: smooth(JUMP_MS - 60, JUMP_MS + 60, ms),
      lid: (1 - 0.95 * smooth(LAND_MS - 10, LAND_MS + 40, ms)) * (1 - 0.9 * bump(ms, (LEFT_MS + RIGHT_MS) / 2 + 105, 100)),
      lookX: 0.9 * (during(ms, RIGHT_MS + 20, DUCK_MS, 90) - during(ms, LEFT_MS, RIGHT_MS, 90)),
      lookY: -0.7 * smooth(DUCK_MS, JUMP_MS, ms) + 1.6 * smooth(0.45, 0.8, part(ms, JUMP_MS, LAND_MS - JUMP_MS)),
    };
  }
  if (ms < ALIVE_MS) {
    // They pop open already turning, and swell as they go.
    const turning = (t - 40) / 1000;
    return { ...EYES, from: 'star', to: 'star', lid: 1 - 0.95 * smooth(ALIVE_MS - 74, ALIVE_MS, ms), spin: 300 * turning, scale: (0.25 + 0.75 * overshoot(part(t, 40, 320), 2.2)) * (1.05 - 0.05 * wave(turning / 0.64)) };
  }
  if (ms >= SLEEP_MS) return { ...EYES, from: 'star', to: 'star', lid: 0.05 + 0.95 * smooth(SLEEP_MS, SLEEP_MS + 120, ms), spin: STAR_TILT };
  // Its own eyes: down at the ticket, up at the stars, at you, and a hop.
  const at = ms - roundStart(ms);
  const blinks = [2150, 4650, 4860, 8200].reduce((sum, middle) => sum + bump(at, middle, 165), 0);
  const opening = 0.05 + 0.95 * smooth(0, 90, ms - ALIVE_MS);
  const closing = 1 - 0.95 * smooth(SLEEP_MS - 74, SLEEP_MS, ms);
  return {
    ...EYES,
    to: 'happy',
    change: during(at, 5500, 7500, 240),
    lid: clamp(opening * (1 - 0.95 * blinks) * closing, 0.05, 1),
    lookX: -0.75 * during(at, 2350, 3350, 150) + 0.75 * during(at, 3500, 4600, 150),
    lookY: during(at, 450, 2100, 150) - 0.9 * during(at, 2350, 4600, 150),
  };
}

// ---------- Stars around it ----------

/** The middle of the body, from the middle of the ticket's edge. */
const HEART = -98;

/** The six that stay: middle and size, from the middle of the ticket's edge. */
export const STARS: readonly { x: number; y: number; size: number; tone: StarTone }[] = [
  { x: -127.6, y: -139.9, size: 22, tone: 'gold' },
  { x: -79.6, y: -193.9, size: 14, tone: 'white' },
  { x: 126.4, y: -177.9, size: 26, tone: 'orange' },
  { x: 154.4, y: -93.9, size: 14, tone: 'white' },
  { x: -145.6, y: -63.9, size: 12, tone: 'orange' },
  { x: 94.4, y: -219.9, size: 12, tone: 'gold' },
];

/** Out of the body to its place, and then it floats and glitters there. */
export function star(i: number, ms: number): Spark {
  const { x, y, size } = STARS[i]!;
  const out = part(ms, LAND_MS + 50 + 35 * i, 480);
  const way = overshoot(out, 1.6);
  const s = ms / 1000 + i * 1.7;
  const life = part(ms, LAND_MS + 700, 900) * awake(ms);
  return {
    x: x * way + 2.5 * wave(s / 5.3) * life,
    // Up in a bow rather than straight.
    y: HEART + (y - HEART) * way - 26 * arc(out) + 5 * wave(s / (2.7 + 0.35 * i)) * life,
    size: size * way * (1 + 0.16 * wave(s / (1.9 + 0.3 * i)) * life),
    turn: (i % 2 === 0 ? 1 : -1) * (180 * (easeOut(out) - 1) + 14 * wave(s / 3.9) * life),
    shown: part(out, 0, 0.2),
  };
}

/** The burst at the landing: large stars near, small ones flung further; out fast, then falling a little as they go. */
export const BURST = 26;
export function burst(i: number, ms: number): Spark | null {
  const far = i % 2 === 1;
  const t = (ms - LAND_MS - 20 - 14 * i) / (1050 + 300 * chance(i, 11));
  if (t <= 0 || t >= 1) return null;
  const angle = (2 * Math.PI * i) / BURST + 0.4 * (chance(i, 12) - 0.5);
  const way = (far ? 178 + 46 * chance(i, 13) : 118 + 30 * chance(i, 13)) * easeOut(part(t, 0, 0.62));
  const fall = part(t, 0.5, 0.5);
  return {
    x: way * Math.cos(angle),
    y: HEART + way * 0.9 * Math.sin(angle) + 34 * fall * fall,
    size: (far ? 15 + 9 * chance(i, 14) : 27 + 12 * chance(i, 14)) * overshoot(part(t, 0, 0.25), 1.7) * (1 - 0.5 * fall),
    turn: (far ? -1 : 1) * 200 * t,
    shown: 1 - part(t, 0.68, 0.32),
  };
}
