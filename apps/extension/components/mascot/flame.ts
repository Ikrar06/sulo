// Sulo of 2.0.0: one flame with three crests, drawn on a canvas. The outline is a path that bends with a
// pose; the colours are a small picture (skins/) bent the same way. Works on a page and in the service
// worker alike. The drawing it was read from: scripts/mascot/flame.js.

import { drawEyes } from './eyes';
import { bend, FOOT, H, type Ctx, type Pose } from './pose';

export type Skins = Record<Shade, CanvasImageSource>;
export const SHADES = ['normal', 'bright', 'alarm', 'dim', 'blue'] as const;
export type Shade = (typeof SHADES)[number];

/** Closed outline: a start, then cubic segments of six numbers. */
const OUTLINE: readonly number[] = [
  566, 96, 567.9, 98.3, 568.9, 101.2, 569.6, 104.1, 573.7, 122.9, 568.4, 142.4,
  567.4, 161.6, 566, 189.8, 568.4, 218.2, 575.4, 245.5, 581.9, 271, 591.7, 295.9,
  605.7, 318.3, 612.2, 328.7, 619.4, 339, 629.5, 345.8, 633.1, 348.3, 637.1, 350.2,
  641.4, 350.6, 644.5, 350.9, 647.7, 350.4, 650.5, 349.3, 656.4, 346.9, 661.2, 342.3,
  665.4, 337.5, 682.5, 318.4, 695.8, 296, 715.1, 279.2, 725.3, 270.3, 736.8, 262.5,
  749.7, 258.3, 755.3, 256.5, 761.2, 255.3, 767, 256.1, 769.9, 256.5, 772.7, 257.5,
  775.1, 259.2, 777.4, 260.9, 779.2, 263.3, 780.4, 265.9, 783.9, 273.5, 783.8, 282.3,
  783.7, 290.7, 783.4, 325.6, 781.2, 360.7, 786.6, 395.2, 793.5, 440, 808.1, 483.2,
  815.8, 527.8, 820.9, 557.4, 823.1, 587.7, 819.6, 617.6, 816.7, 642.1, 810, 666.3,
  799.2, 688.6, 788.3, 710.9, 773.5, 731.1, 756, 748.7, 736, 768.7, 712.6, 785.2,
  687.5, 798.4, 658.1, 813.8, 626.4, 824.7, 594, 831.8, 559.1, 839.5, 523.4, 842.7,
  487.7, 841.7, 452.1, 840.8, 416.5, 835.6, 382.2, 825.9, 351.6, 817.2, 321.9, 804.9,
  294.7, 788.3, 271.2, 773.9, 249.5, 756.3, 231.6, 735.3, 215.9, 717, 203.2, 696.2,
  194.3, 673.8, 185, 650.1, 180.1, 624.8, 179, 599.3, 177.5, 566.2, 182.4, 533.1,
  189.6, 500.8, 199.1, 458, 212.3, 415.8, 216.2, 372.2, 219, 341.6, 214.3, 310.6,
  216.6, 280, 217, 274.4, 217.8, 268.6, 220.8, 263.8, 222.2, 261.5, 224.1, 259.6,
  226.4, 258.3, 229.1, 256.7, 232.4, 256, 235.5, 255.9, 242.9, 255.5, 250.1, 257.8,
  256.8, 260.7, 271.2, 267.1, 283.7, 277.2, 294.7, 288.5, 310.5, 304.9, 321.3, 325.6,
  337.6, 341.6, 340.3, 344.2, 343.3, 346.7, 346.9, 347.7, 348.5, 348.2, 350.2, 348.3,
  351.8, 347.9, 354, 347.4, 356, 346.2, 357.6, 344.7, 363.1, 339.7, 366.2, 332.6,
  369.1, 325.8, 383, 293, 390.7, 257.8, 406.1, 225.6, 419, 198.6, 435.9, 173.4,
  456.1, 151.3, 473.2, 132.7, 492.5, 116, 514.5, 103.7, 525.2, 97.6, 536.6, 92.1,
  548.9, 90.9, 552.8, 90.5, 556.8, 90.5, 560.4, 92, 562.6, 92.8, 564.5, 94.2,
  566, 96,
];

function outline(c: Ctx, p: Pose) {
  const at = (i: number) => bend(OUTLINE[i]!, OUTLINE[i + 1]!, p);
  c.beginPath();
  c.moveTo(...at(0));
  for (let i = 2; i < OUTLINE.length; i += 6) c.bezierCurveTo(...at(i), ...at(i + 2), ...at(i + 4));
  c.closePath();
}

/** The square of the frame a skin covers, and the skin's own pixels. */
export const SKIN = { x: 40, y: 20, size: 920, pixels: 288 } as const;

let pot: OffscreenCanvas | null = null;
/** Moods melt into each other before the skin is laid: laying two would show every band twice. */
function mixed(p: Pose, skins: Skins): CanvasImageSource {
  const on = (['bright', 'alarm', 'dim', 'blue'] as const).filter((m) => p[m] > 0.004);
  if (on.length === 0) return skins.normal;
  pot ??= new OffscreenCanvas(SKIN.pixels, SKIN.pixels);
  const g = pot.getContext('2d')!;
  g.globalAlpha = 1;
  g.drawImage(skins.normal, 0, 0);
  for (const m of on) {
    g.globalAlpha = Math.min(1, p[m]);
    g.drawImage(skins[m], 0, 0);
  }
  return pot;
}

const LEFT_EDGE = SKIN.x;
const RIGHT_EDGE = SKIN.x + SKIN.size;
const WHOLE = [LEFT_EDGE, RIGHT_EDGE];
const COLUMNS = [LEFT_EDGE, 250, 300, 350, 400, 600, 650, 700, 750, RIGHT_EDGE];
const ROWS = 30;

/** Lays the skin over the bent body in cells, each slanted to meet its neighbours; only the side crests need columns. */
function lay(c: Ctx, p: Pose, skin: CanvasImageSource) {
  const free = Math.abs(p.flick) + Math.abs(p.ear) > 0.002;
  const u = SKIN.pixels / SKIN.size;
  const over = 1.5;
  c.imageSmoothingEnabled = true;
  c.imageSmoothingQuality = 'high';
  for (let i = 0; i < ROWS; i++) {
    const y0 = SKIN.y + (i * SKIN.size) / ROWS;
    const y1 = y0 + SKIN.size / ROWS;
    const columns = free && y0 < FOOT.y - 0.36 * H ? COLUMNS : WHOLE;
    for (let j = 0; j + 1 < columns.length; j++) {
      const x0 = columns[j]!;
      const x1 = columns[j + 1]!;
      const a = bend(x0, y0, p);
      const b = bend(x1, y0, p);
      const d = bend(x0, y1, p);
      const sw = (x1 - x0) * u;
      const sh = (y1 - y0) * u;
      const sx = (x0 - SKIN.x) * u;
      const sy = (y0 - SKIN.y) * u;
      const l = Math.min(over, sx);
      const t = Math.min(over, sy);
      const r = Math.min(over, SKIN.pixels - sx - sw);
      const m = Math.min(over, SKIN.pixels - sy - sh);
      c.save();
      c.transform((b[0] - a[0]) / sw, (b[1] - a[1]) / sw, (d[0] - a[0]) / sh, (d[1] - a[1]) / sh, a[0], a[1]);
      c.drawImage(skin, sx - l, sy - t, sw + l + r, sh + t + m, -l, -t, sw + l + r, sh + t + m);
      c.restore();
    }
  }
}

/** The body and its eyes, in the frame's own units. */
export function drawFlame(c: Ctx, p: Pose, skins: Skins) {
  c.save();
  outline(c, p);
  c.save();
  c.clip();
  lay(c, p, mixed(p, skins));
  c.restore();
  drawEyes(c, p);
  c.restore();
}
