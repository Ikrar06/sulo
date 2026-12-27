// The whole picture of one moment: Sulo, and what flies around it.

import { drawFlame, type Skins } from './flame';
import { bend, mix, smooth, type Ctx, type Pose } from './pose';
import { loop, SPARK } from './eyes';
import type { Moment } from './life';

/** The part of the frame an unmoving Sulo takes: 85% of the height of its box, as on every screen of 2.0.0. */
export const BOX = { x: 56, y: -1, size: 888 } as const;
/** Room around the box for leaps and stars, as shares of its side. */
export const BLEED = { top: 0.36, side: 0.22, bottom: 0.08 } as const;

const GOLD = ['#FFC765', '#FFB52E'] as const;
const ORANGE = ['#FFAC63', '#FF8A3D'] as const;

function little(c: Ctx, x: number, y: number, r: number, turn: number, alpha: number, [light, deep]: readonly [string, string]) {
  c.save();
  c.globalAlpha *= alpha;
  c.translate(x, y);
  c.rotate(turn);
  c.scale(r / 80, r / 80);
  loop(c, SPARK);
  const g = c.createLinearGradient(-60, -80, 50, 80);
  g.addColorStop(0, light);
  g.addColorStop(1, deep);
  c.fillStyle = g;
  c.fill();
  c.restore();
}

const BURST_S = 1.15;
const BURST = 11;

function around(c: Ctx, p: Pose, front: boolean) {
  const [tx, ty] = bend(540, 200, p);
  if (p.orbit > 0.01) {
    for (let i = 0; i < 3; i++) {
      const a = p.time * 2 + (i * Math.PI * 2) / 3;
      const s = Math.sin(a);
      if (s > 0 === front) little(c, tx - 20 + 265 * Math.cos(a), ty + 20 + 58 * s, 38 + 8 * s, a * 0.7, p.orbit * (front ? 1 : 0.75), GOLD);
    }
  }
  if (p.burst >= 0 && p.burst < BURST_S && !front) {
    for (let i = 0; i < BURST; i++) {
      const u = p.burst / BURST_S;
      const a = ((-172 + i * 16.4) * Math.PI) / 180;
      const far = (300 + ((i * 37) % 5) * 34) * (1 - (1 - u) ** 3);
      little(c, 500 + far * Math.cos(a) * 1.15, 470 + far * Math.sin(a) + 210 * u * u, (i % 3 ? 30 : 42) * smooth(0, 0.15, u), i + u * 3, 1 - smooth(0.6, 1, u), i % 2 ? ORANGE : GOLD);
    }
  }
  if (p.z > 0.01 && front) {
    for (let i = 0; i < 2; i++) {
      const u = (p.time / 4 + i / 2) % 1;
      const r = mix(15, 36, u);
      c.save();
      c.globalAlpha *= p.z * smooth(0, 0.18, u) * (1 - smooth(0.7, 1, u));
      c.translate(tx + 110 + 95 * u + 14 * Math.sin(u * 8), ty + 20 - 250 * u);
      c.rotate(0.12 * Math.sin(u * 7));
      c.beginPath();
      c.moveTo(-r * 0.8, -r);
      c.lineTo(r * 0.8, -r);
      c.lineTo(-r * 0.8, r);
      c.lineTo(r * 0.8, r);
      c.lineWidth = r * 0.46;
      c.lineCap = c.lineJoin = 'round';
      c.strokeStyle = '#F0935A';
      c.stroke();
      c.restore();
    }
  }
}

/** In the frame's own units; `effects` off leaves out what flies around it. */
export function drawScene(c: Ctx, { pose, x, y }: Moment, skins: Skins, effects = true) {
  if (effects) around(c, pose, false);
  c.save();
  c.translate(x, y);
  drawFlame(c, pose, skins);
  c.restore();
  if (effects) around(c, pose, true);
}
