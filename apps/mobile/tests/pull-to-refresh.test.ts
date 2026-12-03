import { describe, expect, it } from 'vitest';
import { damp, mascotDip, PULL_SHOWN, PULL_THRESHOLD, pullRotation, pullStage, SETTLE_MS } from '../src/shell/PullToRefresh';

describe('pull to update (follows the finger)', () => {
  it('half the finger travel, never upward, never past 96 px', () => {
    expect(damp(-20)).toBe(0);
    expect(damp(0)).toBe(0);
    expect(damp(60)).toBe(30);
    expect(damp(2 * PULL_THRESHOLD)).toBe(PULL_THRESHOLD);
    expect(damp(5000)).toBe(96);
  });
  it('the label: nothing for a small pull, "pull" after it, "let go" from the threshold on', () => {
    expect(pullStage(0)).toBe('rest');
    expect(pullStage(PULL_SHOWN)).toBe('rest');
    expect(pullStage(PULL_SHOWN + 0.5)).toBe('pull');
    expect(pullStage(PULL_THRESHOLD - 0.5)).toBe('pull');
    expect(pullStage(PULL_THRESHOLD)).toBe('ready');
    expect(pullStage(96)).toBe('ready');
  });
  it('a whole pull changes the label only a few times (so React renders only a few times)', () => {
    const stages = Array.from({ length: 400 }, (_, dy) => pullStage(damp(dy)));
    const changes = stages.filter((s, i) => i > 0 && s !== stages[i - 1]).length;
    expect(changes).toBe(2);
  });
  it('updating needs 128 px of finger travel', () => {
    expect(pullStage(damp(127))).toBe('pull');
    expect(pullStage(damp(128))).toBe('ready');
  });
  it('the icon turns with the pull: three quarters of a turn at the threshold', () => {
    expect(pullRotation(0)).toBe(0);
    expect(pullRotation(PULL_THRESHOLD / 2)).toBe(135);
    expect(pullRotation(PULL_THRESHOLD)).toBe(270);
    expect(pullRotation(96)).toBe(405);
    expect(pullRotation(-5)).toBe(0);
  });
  it("Ringkasan's mascot dips with it, 10 px at most", () => {
    expect(mascotDip(0)).toBe(0);
    expect(mascotDip(PULL_THRESHOLD / 2)).toBe(5);
    expect(mascotDip(PULL_THRESHOLD)).toBe(10);
    expect(mascotDip(96)).toBe(10);
    expect(mascotDip(-5)).toBe(0);
  });
  it('the way back is short', () => {
    expect(SETTLE_MS).toBeLessThanOrEqual(220);
  });
});
