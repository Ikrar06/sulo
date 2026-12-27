// The embers a cheer throws off. Sulo is a flame, so it sheds bits of fire: thrown wide, slowed by the air,
// carried up a little, and burnt out by getting smaller. Everything here is in shares of the side of its box.

import { mix, smooth, type Ctx } from './pose';

export const EMBERS = 24;
/** How far around the middle of the box they can be seen. */
export const REACH = { side: 1.32, top: 1.42, bottom: 0.6 } as const;
/** Where they come from: the body, which hides the start. */
const FROM = { x: 0, y: 0.08 } as const;
const COLOURS = [['#FFE08A', '#FFB52E'], ['#FFC765', '#FF8A3D'], ['#FFAC63', '#F2602E']] as const;

export interface Ember {
  x: number;
  y: number;
  r: number;
  /** Behind it, along its way; none once it only floats. */
  tail: number;
  turn: number;
  colour: number;
}

/** The same scatter each time, without looking like a pattern. */
const chance = (i: number, step: number) => (i * step + 0.37) % 1;

function place(i: number, u: number) {
  const angle = ((-202 + ((i + 0.8 * chance(i, 0.618)) * 224) / EMBERS) * Math.PI) / 180;
  const far = (0.62 + 0.6 * chance(i, 0.7549)) * (1 - (1 - u) ** 3.4);
  const sway = 0.045 * u * Math.sin(u * 5 + i * 2.4);
  return { x: FROM.x + Math.cos(angle) * far + sway, y: FROM.y + Math.sin(angle) * far * 0.94 - 0.17 * u * u };
}

/** One ember, `seconds` after the burst began; null before it leaves and once it is burnt out. */
export function ember(i: number, seconds: number): Ember | null {
  const u = (seconds - 0.1 * chance(i, 0.4142)) / (0.95 + 0.6 * chance(i, 0.5698));
  if (u <= 0 || u >= 1) return null;
  const at = place(i, u);
  const next = place(i, Math.min(1, u + 0.01));
  const dx = next.x - at.x;
  const dy = next.y - at.y;
  // Few large ones among many small.
  const full = 0.016 + 0.034 * chance(i, 0.8191) ** 2;
  const r = full * smooth(0, 0.1, u) * (1 - smooth(0.55, 1, u));
  return { ...at, r, tail: Math.min(r * 5.5, Math.hypot(dx, dy) * 5), turn: Math.atan2(dy, dx), colour: i % COLOURS.length };
}

export const isBursting = (seconds: number) => seconds >= 0 && Array.from({ length: EMBERS }, (_, i) => ember(i, seconds)).some(Boolean);

/** With the middle of the box at 0,0 and its side `side` long. */
export function drawEmbers(c: Ctx, seconds: number, side: number) {
  for (let i = 0; i < EMBERS; i++) {
    const e = ember(i, seconds);
    if (!e) continue;
    const r = e.r * side;
    const back = Math.max(r, e.tail * side);
    const [light, deep] = COLOURS[e.colour]!;
    c.save();
    c.translate(e.x * side, e.y * side);
    c.rotate(e.turn);
    c.beginPath();
    c.arc(0, 0, r, -Math.PI / 2, Math.PI / 2);
    // Round while it floats, a drop while it flies.
    const drop = Math.min(1, (back / r - 1) / 1.5);
    const [cx, cy] = [-mix(r, back * 0.7, drop), r * mix(0.552, 0.2, drop)];
    c.bezierCurveTo(-r * 0.552, r, cx, cy, -back, 0);
    c.bezierCurveTo(cx, -cy, -r * 0.552, -r, 0, -r);
    c.closePath();
    const g = c.createLinearGradient(r, 0, -back, 0);
    g.addColorStop(0, light);
    g.addColorStop(1, deep);
    c.fillStyle = g;
    c.fill();
    c.restore();
  }
}

/**
 * Draws them on a wide canvas of their own, which is there only while they fly. `side`: of Sulo's box in the
 * canvas's pixels; `zoom`: how many pixels of the page one of those takes.
 */
export function paintEmbers(canvas: HTMLCanvasElement | null, side: number, seconds: number, zoom = 1) {
  if (!canvas) return;
  const flying = isBursting(seconds);
  if (!flying && canvas.hidden) return;
  canvas.hidden = !flying;
  const scale = flying ? zoom * Math.min(2, window.devicePixelRatio || 1) : 0;
  const width = Math.round(side * 2 * REACH.side * scale);
  const height = Math.round(side * (REACH.top + REACH.bottom) * scale);
  if (canvas.width !== width || canvas.height !== height) {
    canvas.width = width;
    canvas.height = height;
  }
  const c = canvas.getContext('2d');
  if (!c || !flying) return;
  c.setTransform(1, 0, 0, 1, 0, 0);
  c.clearRect(0, 0, width, height);
  c.setTransform(scale, 0, 0, scale, side * REACH.side * scale, side * REACH.top * scale);
  drawEmbers(c, seconds, side);
}

/** Where that canvas goes, the middle of the box at `x`, `y`. */
export const embersPlace = (side: number, x: number, y: number) =>
  ({
    position: 'absolute',
    top: y - side * REACH.top,
    left: x - side * REACH.side,
    width: side * 2 * REACH.side,
    height: side * (REACH.top + REACH.bottom),
    maxWidth: 'none',
    pointerEvents: 'none',
  }) as const;
