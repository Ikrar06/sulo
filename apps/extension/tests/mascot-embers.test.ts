import { describe, expect, it } from 'vitest';
import { ember, EMBERS, isBursting, REACH } from '../components/mascot/embers';

const all = (seconds: number) => Array.from({ length: EMBERS }, (_, i) => ember(i, seconds)).filter((e) => e !== null);
const moments = Array.from({ length: 180 }, (_, i) => i / 100);

describe('the embers of a cheer', () => {
  it('are none before it and none once they are burnt out', () => {
    for (const s of [-10, -1, 0, 1.8, 60]) expect(all(s)).toHaveLength(0);
    expect(isBursting(-1)).toBe(false);
    expect(isBursting(0.4)).toBe(true);
    expect(isBursting(1.8)).toBe(false);
  });

  it('fly well past the body, to both sides and up', () => {
    const seen = moments.flatMap(all);
    expect(Math.min(...seen.map((e) => e.x))).toBeLessThan(-0.9);
    expect(Math.max(...seen.map((e) => e.x))).toBeGreaterThan(0.9);
    expect(Math.min(...seen.map((e) => e.y))).toBeLessThan(-0.9);
  });

  it('are never cut by the edge of their drawing', () => {
    for (const e of moments.flatMap(all)) {
      expect(Math.abs(e.x) + e.r).toBeLessThan(REACH.side);
      expect(e.y - e.r).toBeGreaterThan(-REACH.top);
      expect(e.y + e.r).toBeLessThan(REACH.bottom);
    }
  });

  it('go smoothly, without a jump between two frames', () => {
    for (let i = 0; i < EMBERS; i++)
      for (let s = 0; s < 1.8; s += 1 / 60) {
        const [a, b] = [ember(i, s), ember(i, s + 1 / 60)];
        if (a && b) expect(Math.hypot(a.x - b.x, a.y - b.y)).toBeLessThan(0.09);
      }
  });
});
