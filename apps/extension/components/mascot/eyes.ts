// Sulo's eyes: holes in the flame, lit from their own outline. Every form is the same 120 points, left,
// over the top, right, under, so any form turns into any other.

import { bend, mix, smooth, type Ctx, type Pose } from './pose';

type P = [number, number];
/** Middle, radii, tilt in degrees, and which side of the face. */
interface Eye { x: number; y: number; rx: number; ry: number; tilt: number; side: -1 | 1 }
const EYES: readonly Eye[] = [
  { x: 404, y: 640, rx: 54, ry: 82, tilt: 4, side: -1 },
  { x: 596, y: 640, rx: 54, ry: 82, tilt: -4, side: 1 },
];
const RX = 54;
const RY = 82;
const POINTS = 120;
const STEPS = 200;

/** Walks along a drawn outline, given in eye radii. */
function curve(q: readonly number[]): P[] {
  const out: P[] = [];
  let x = q[0]!;
  let y = q[1]!;
  for (let i = 2; i < q.length; i += 6) {
    const [ax, ay, bx, by, ex, ey] = q.slice(i, i + 6) as [number, number, number, number, number, number];
    for (let j = 0; j < STEPS; j++) {
      const t = j / STEPS;
      const u = 1 - t;
      out.push([RX * (u * u * u * x + 3 * u * u * t * ax + 3 * u * t * t * bx + t * t * t * ex), RY * (u * u * u * y + 3 * u * u * t * ay + 3 * u * t * t * by + t * t * t * ey)]);
    }
    x = ex;
    y = ey;
  }
  return out;
}

/** Widens a line by a radius, which rounds every tip, and deals the points out evenly between left, top, right and bottom. */
function grown(line: readonly P[], tip: number): P[] {
  const n = line.length;
  const wide: P[] = [];
  line.forEach(([x, y], i) => {
    const next = line[(i + 1) % n]!;
    const last = line[(i + n - 1) % n]!;
    const from = Math.atan2(y - last[1], x - last[0]);
    let turn = Math.atan2(next[1] - y, next[0] - x) - from;
    while (turn > Math.PI) turn -= 2 * Math.PI;
    while (turn < -Math.PI) turn += 2 * Math.PI;
    const parts = Math.max(1, Math.ceil(Math.abs(turn) / 0.05));
    for (let j = 0; j <= parts; j++) {
      const a = from + (turn * j) / parts - Math.PI / 2;
      wide.push([x + tip * Math.cos(a), y + tip * Math.sin(a)]);
    }
  });
  const best = (score: (p: P) => number) => wide.reduce((m, q, i) => (score(q) < score(wide[m]!) ? i : m), 0);
  const middle = (sign: number) => best(([x, y]) => (Math.abs(x) > 1.5 ? 1e6 : sign * y));
  const corners = [best((q) => q[0]), middle(1), best((q) => -q[0]), middle(-1)];
  const points: P[] = [];
  corners.forEach((from, s) => {
    let to = corners[(s + 1) % 4]!;
    if (to <= from) to += wide.length;
    const run = Array.from({ length: to - from + 1 }, (_, i) => wide[(from + i) % wide.length]!);
    const length = [0];
    for (let i = 1; i < run.length; i++) length.push(length[i - 1]! + Math.hypot(run[i]![0] - run[i - 1]![0], run[i]![1] - run[i - 1]![1]));
    for (let i = 0, j = 1; i < POINTS / 4; i++) {
      const at = (length.at(-1)! * i) / (POINTS / 4);
      while (length[j]! < at) j++;
      const f = (at - length[j - 1]!) / (length[j]! - length[j - 1]! || 1);
      points.push([mix(run[j - 1]![0], run[j]![0], f) / RX, mix(run[j - 1]![1], run[j]![1], f) / RY]);
    }
  });
  return points;
}

/** Four points with hollow sides. `hollow`: 1 straight, 0 all the way to the middle. */
function fourPoints(rx: number, ry: number, hollow: number, tip: number): P[] {
  const p: P[] = [[-rx, 0], [0, -ry], [rx, 0], [0, ry]];
  const line = p.flatMap((a, s) => {
    const b = p[(s + 1) % 4]!;
    const m: P = [(a[0] + b[0]) * hollow, (a[1] + b[1]) * hollow];
    return Array.from({ length: STEPS }, (_, j): P => {
      const t = j / STEPS;
      const u = 1 - t;
      return [u * u * a[0] + 2 * u * t * m[0] + t * t * b[0], u * u * a[1] + 2 * u * t * m[1] + t * t * b[1]];
    });
  });
  return grown(line, tip);
}

const OPEN: P[] = Array.from({ length: POINTS }, (_, i) => [-Math.cos((i * Math.PI) / 60), -Math.sin((i * Math.PI) / 60)]);
const HAPPY = grown(curve([-1.2, 0.34, -1.12, -0.36, -0.6, -0.68, 0, -0.68, 0.6, -0.68, 1.12, -0.36, 1.2, 0.34, 0.92, 0.3, 0.62, -0.12, 0, -0.12, -0.62, -0.12, -0.92, 0.3, -1.2, 0.34]), 7);
const SLEEP = grown(curve([-1.16, -0.12, -0.78, 0.13, -0.45, 0.21, 0, 0.21, 0.45, 0.21, 0.78, 0.13, 1.16, -0.12, 0.98, 0.28, 0.55, 0.47, 0, 0.47, -0.55, 0.47, -0.98, 0.28, -1.16, -0.12]), 7);
const STAR = fourPoints(68, 82, 0.27, 12);
/** The little stars it throws, as x and y in turn, 80 to each point. */
export const SPARK: readonly number[] = fourPoints(80, 86, 0.13, 9).flatMap(([x, y]) => [x * RX, y * RY]);

function formsOf(p: Pose, side: number) {
  const happy = Math.min(1, p.happy + (side > 0 ? p.wink : 0));
  return { happy, star: p.star, sleep: p.sleep, open: Math.max(0, 1 - happy - p.star - p.sleep) };
}

/** One eye as x and y in turn. */
export function eyePoints(p: Pose, { x: cx, y: cy, rx, ry, tilt, side }: Eye): number[] {
  const w = formsOf(p, side);
  const size = p.eye * mix(1, 0.17, smooth(0, 0.5, p.spiral));
  const [fx, fy] = bend(cx, cy, p);
  const angle = (((tilt + p.brow * side) * (1 - w.happy - w.star) + tilt * w.happy + p.spin * side * w.star) * Math.PI) / 180;
  const cos = Math.cos(angle);
  const sin = Math.sin(angle);
  const wide = rx * size * (1 + 0.3 * p.round);
  const high = ry * size * (1 + 0.04 * p.round);
  const slope = Math.tan((p.slant * Math.PI) / 180);
  const cut = w.open * Math.min(1, p.cut * 8);
  const out: number[] = [];
  for (let i = 0; i < POINTS; i++) {
    const at = (n: 0 | 1) => w.open * OPEN[i]![n] + w.happy * HAPPY[i]![n] + w.star * STAR[i]![n] + w.sleep * SLEEP[i]![n];
    const x = at(0) * wide;
    let y = at(1) * high;
    // The lid: a slanted line that cuts the top of the open eye, with a soft corner.
    if (cut > 0) {
      const lid = high * (2 * p.cut - 1) - side * x * slope - 0.13 * wide * (1 - 2 * (x / wide) ** 2);
      y = mix(y, (y + lid + Math.sqrt((y - lid) ** 2 + 520)) / 2, cut);
    }
    y *= mix(1, p.lid, w.open);
    out.push(fx + x * cos - y * sin + p.lookX * 30 + side * 6 * (p.star + p.round + p.spiral), fy + (x * sin + y * cos) * p.shut + p.lookY * 22);
  }
  return out;
}

export function loop(c: Ctx, o: readonly number[]) {
  const n = o.length;
  const middle = (i: number): P => [(o[i % n]! + o[(i + 2) % n]!) / 2, (o[(i + 1) % n]! + o[(i + 3) % n]!) / 2];
  c.beginPath();
  c.moveTo(...middle(0));
  for (let i = 2; i <= n; i += 2) c.quadraticCurveTo(o[i % n]!, o[(i + 1) % n]!, ...middle(i));
  c.closePath();
}

const rgba = (r: number, g: number, b: number, a: number) => `rgba(${r},${g},${b},${a.toFixed(4)})`;
const ledge = (a: number) => rgba(255, 208, 164, a);

function hole(c: Ctx, p: Pose, eye: Eye) {
  if (p.spiral > 0.5) return swirl(c, p, eye, smooth(0.5, 1, p.spiral));
  const e = eyePoints(p, eye);
  const xs = e.filter((_, i) => i % 2 === 0);
  const ys = e.filter((_, i) => i % 2 === 1);
  const [x0, x1, y0, y1] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
  let area = 0;
  for (let i = 0; i < e.length; i += 2) {
    const j = (i + 2) % e.length;
    area += (e[i]! * e[j + 1]! - e[j]! * e[i + 1]!) / 2;
  }
  const thick = Math.min(1, Math.abs(area) / (x1 - x0) / 100);
  // The ledge under it catches the light: the same outline, a few times, each a little lower.
  for (let i = 5; i > 0; i--) {
    c.save();
    c.translate(0, i * mix(0.55, 1.9, thick));
    loop(c, e);
    c.fillStyle = ledge(0.13);
    c.fill();
    c.restore();
  }
  loop(c, e);
  const edge = c.createLinearGradient(0, y0, 0, y1);
  edge.addColorStop(0, rgba(255, 196, 140, 0.12));
  edge.addColorStop(0.5, rgba(255, 196, 140, 0.35));
  edge.addColorStop(1, rgba(255, 217, 180, 0.95));
  c.strokeStyle = edge;
  c.lineWidth = 5;
  c.lineJoin = 'round';
  c.stroke();
  c.fillStyle = '#160706';
  c.fill();
  // Its floor glows along the lower lip: rings around a point above it, or below it for a smile, whose lip bends the other way.
  const glow = (alpha: number, middle: number, squeeze: number, from: number, to: number) => {
    if (alpha < 0.01) return;
    c.save();
    loop(c, e);
    c.clip();
    c.translate((x0 + x1) / 2, (y0 + y1) / 2);
    c.scale((x1 - x0) / 2 / squeeze, Math.max(0.01, (y1 - y0) / 2));
    const reach = Math.max(from, to);
    const g = c.createRadialGradient(0, middle, 0, 0, middle, reach);
    for (let i = 0; i <= 16; i++) {
      const s = (i / 16) * reach;
      g.addColorStop(i / 16, rgba(94, 26, 17, alpha * (to > from ? smooth(from, to, s) : 1 - smooth(to, from, s))));
    }
    c.fillStyle = g;
    c.fillRect(-4, -4, 8, 8);
    c.restore();
  };
  const w = formsOf(p, eye.side);
  glow(0.95 * w.open, -0.7, 1, 0.55, 1.65);
  glow(0.95 * w.star, -0.7, 1, 0.35, 1.65);
  glow(0.9 * w.happy, 1.25, 1, 1.75, 1);
  glow(0.9 * w.sleep, -1, 1.25, 1.2, 2);
}

const SWIRL = { r: 68, width: 22, turns: 1.55 };
/** Dizzy: a groove that winds outwards. */
function swirl(c: Ctx, p: Pose, { x, y, side }: Eye, grow: number) {
  const [fx, fy] = bend(x, y, p);
  const r = SWIRL.r * p.eye;
  const width = SWIRL.width * p.eye;
  c.save();
  c.translate(fx + side * 6 + p.lookX * 30, fy + p.lookY * 22);
  c.lineCap = c.lineJoin = 'round';
  const line = (dy: number, w: number, style: string | CanvasGradient) => {
    c.beginPath();
    for (let i = 0; i <= 80; i++) {
      const s = (i / 80) * grow;
      const a = side * (s * Math.PI * 2 * SWIRL.turns + (p.spin * Math.PI) / 180) + (side < 0 ? Math.PI : 0);
      const far = r * (0.02 + 0.98 * s ** 0.92);
      c.lineTo(far * Math.cos(a), far * 1.12 * Math.sin(a) + dy);
    }
    c.lineWidth = w;
    c.strokeStyle = style;
    c.stroke();
  };
  for (let i = 4; i > 0; i--) line(i * 1.5, width + 1, ledge(0.2));
  const g = c.createLinearGradient(0, -r, 0, r * 1.2);
  g.addColorStop(0, '#160706');
  g.addColorStop(0.45, '#1E0907');
  g.addColorStop(1, '#4A130D');
  line(0, width, g);
  c.restore();
}

export function drawEyes(c: Ctx, p: Pose) {
  for (const eye of EYES) hole(c, p, eye);
}
