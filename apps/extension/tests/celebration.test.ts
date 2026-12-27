// "Terkumpul" in time (view/celebration.ts): what has to be there when, and that nothing jumps.
import { describe, expect, it } from 'vitest';
import * as c from '@sulo/core/view/celebration';
import { bend, FOOT } from '@/components/mascot/pose';
import { DRAWN, poseAt } from '@/components/dashboard/submit/sulo-canvas';

const HEIGHT = 900;
/** 120 frames a second, to the end. */
const frames = Array.from({ length: Math.ceil((c.REST_MS / 1000) * 120) }, (_, i) => (i * 1000) / 120);
const pairs = (from: number) => frames.slice(1).map((b, i) => [frames[i]!, b] as const).filter(([a]) => a >= from);
/** The mascot's tip and eyes from its foot, in drawn pixels. */
const point = (ms: number, x: number, y: number) => (bend(x, y, poseAt(ms))[1] - FOOT.y) * DRAWN;

describe('Terkumpul', () => {
  it('stands exactly as drawn at rest, and stays there', () => {
    for (const ms of [c.REST_MS, c.REST_MS + 700]) {
      expect([c.skyShown(ms), c.tear(ms), 1 - c.windowLeft(ms), 1 - c.world(ms)]).toEqual([1, 1, 1, 1]);
      expect(c.ticketAbove(ms)).toBe(0);
      expect(c.ticketDip(ms)).toBeCloseTo(0, 6);
      expect(c.ticketTilt(ms)).toBeCloseTo(0, 6);
      const s = c.sulo(ms);
      expect([s.y, s.tilt, s.pose.lean, s.pose.wave]).toEqual([expect.closeTo(0, 6), expect.closeTo(0, 6), expect.closeTo(0, 6), expect.closeTo(0, 6)]);
      expect(s.eyes).toMatchObject({ from: 'star', lid: 1 });
      c.STARS.forEach((at, i) => expect(c.star(i, ms)).toMatchObject({ x: expect.closeTo(at.x, 6), y: expect.closeTo(at.y, 6), size: expect.closeTo(at.size, 6), shown: 1 }));
      for (let i = 0; i < c.BURST; i++) expect(c.burst(i, ms)).toBeNull();
    }
  });

  it('lifts the files from their window, lets them crouch, and takes them out through the top before the ticket comes', () => {
    for (let count = 1; count <= c.FLOCK_MAX; count++) {
      const gone = c.filesGone(count);
      expect(gone).toBeLessThan(c.TICKET_MS - 200);
      let across = 0;
      for (let i = 0; i < count; i++) {
        expect([c.fileTaken(i, 0), c.fileTaken(i, 400)]).toEqual([0, 1]);
        const last = c.flyingFile(i, count, gone, HEIGHT);
        expect(last.y + 26 * c.FILE_SCALE * last.size).toBeLessThan(0);
        across += c.flyingFile(i, count, 0, HEIGHT).x;
      }
      expect(across).toBeCloseTo(0, 6);
    }
    const low = c.flyingFile(0, 1, c.LEAP_MS - 40, HEIGHT);
    const high = c.flyingFile(0, 1, c.LEAP_MS + 140, HEIGHT);
    expect(low.stretch).toBeLessThan(-0.12);
    expect(high.stretch).toBeGreaterThan(0.1);
    expect(high.y).toBeLessThan(low.y - 60);
  });

  it('keeps the files beside each other', () => {
    const half = 22 * c.FILE_SCALE;
    for (let count = 2; count <= c.FLOCK_MAX; count++) {
      const flock = Array.from({ length: count }, (_, i) => c.flyingFile(i, count, 700, HEIGHT));
      flock.forEach((a, i) => flock.slice(0, i).forEach((b) => expect(Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y))).toBeGreaterThan(half * 0.72 * (a.size + b.size))));
    }
  });

  it('rushes only while they fly, and always upwards', () => {
    expect(c.world(c.LEAP_MS)).toBe(2);
    for (const [a, b] of pairs(0)) expect(c.world(b)).toBeLessThanOrEqual(c.world(a));
    expect(Math.max(...frames.map(c.speed))).toBeGreaterThan(0.95);
    expect(c.speed(c.TICKET_MS)).toBeLessThan(0.2);
    for (let i = 0; i < c.STREAKS; i++) expect(c.windStreak(i, c.TICKET_MS + 200).strength).toBe(0);
  });

  it('lets the ticket fall and give', () => {
    expect([c.ticketAbove(c.TICKET_MS - 380), c.ticketAbove(c.TICKET_MS)]).toEqual([1, 0]);
    for (const [a, b] of pairs(0)) expect(c.ticketAbove(b)).toBeLessThanOrEqual(c.ticketAbove(a));
    const dip = Math.max(...frames.map(c.ticketDip));
    expect(dip).toBeGreaterThan(12);
    expect(dip).toBeLessThan(24);
  });

  it('hides Sulo until the ticket is there, then its eyes come over the edge and look both ways', () => {
    for (const ms of frames.filter((f) => f <= c.TICKET_MS)) expect(c.sulo(ms).y + point(ms, 566, 90)).toBeGreaterThan(0);
    const peeping = frames.filter((f) => f >= c.TICKET_MS + 300 && f <= c.TICKET_MS + 640);
    for (const ms of peeping) {
      expect(c.sulo(ms).y).toBeGreaterThan(0);
      expect(c.sulo(ms).y + point(ms, 500, 722)).toBeLessThan(0);
    }
    const looks = peeping.map((ms) => c.sulo(ms).eyes.lookX);
    expect(Math.min(...looks)).toBeLessThan(-0.8);
    expect(Math.max(...looks)).toBeGreaterThan(0.8);
  });

  it('comes in front of the ticket only when it is over it, and never sinks into it', () => {
    const first = frames.findIndex((ms) => !c.isBehind(ms));
    expect(c.sulo(frames[first]!).y).toBeLessThanOrEqual(0);
    frames.forEach((ms, i) => expect(c.isBehind(ms)).toBe(i < first));
    expect(c.sulo(c.LAND_MS - 0.001).y).toBeCloseTo(0, 0);
    for (const ms of frames.filter((f) => f >= c.LAND_MS)) expect(c.sulo(ms).y).toBeLessThanOrEqual(c.ticketDip(ms) + 1e-6);
  });

  it('has everything to read where a click jumps to', () => {
    expect([c.tear(c.LAND_MS), c.skyShown(c.LAND_MS), c.ticketAbove(c.LAND_MS), c.world(c.LAND_MS)]).toEqual([1, 1, 0, 0]);
    expect(Array.from({ length: c.BURST }, (_, i) => c.burst(i, c.LAND_MS + 300)).filter(Boolean).length).toBeGreaterThanOrEqual(16);
  });

  it('never jumps between two frames', () => {
    for (const [a, b] of pairs(0)) {
      expect(Math.abs(c.sulo(b).y - c.sulo(a).y)).toBeLessThan(20);
      expect(Math.abs(c.sulo(b).pose.stretch - c.sulo(a).pose.stretch)).toBeLessThan(0.09);
      if (a > c.LAND_MS + 60) c.STARS.forEach((_, i) => expect(Math.hypot(c.star(i, b).x - c.star(i, a).x, c.star(i, b).y - c.star(i, a).y)).toBeLessThan(14));
      const [from, to] = [c.sulo(a).eyes, c.sulo(b).eyes];
      // Another form of eye only behind a lid that is all but closed.
      if (from.from !== to.from) expect(Math.min(from.lid * from.scale, to.lid * to.scale)).toBeLessThan(0.35);
    }
  });
});
