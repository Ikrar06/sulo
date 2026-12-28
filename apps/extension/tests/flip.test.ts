// Where a row lies in its list must not change with scrolling or with a move that is still running:
// in the popup that threw every row out of sight as soon as the list was scrolled (28 Dec 2026).
import { describe, expect, it } from 'vitest';
import { topInside } from '@/lib/ui/flip';

interface Fake {
  offsetTop: number;
  offsetParent: Fake | null;
  scrollTop?: number;
  inside?: Fake[];
  contains?: (other: Fake) => boolean;
  getBoundingClientRect?: () => { top: number };
}
const box = (offsetTop: number, offsetParent: Fake | null, inside: Fake[] = []): Fake => ({
  offsetTop,
  offsetParent,
  inside,
  contains: (other) => inside.includes(other),
});
const top = (row: Fake, list: Fake) => topInside(row as unknown as HTMLElement, list as unknown as HTMLElement);

describe('topInside', () => {
  it('measures from the list when both hang from the same parent', () => {
    const sheet = box(140, null);
    const list = box(10, sheet);
    expect(top(box(90, sheet), list)).toBe(80);
  });

  it('adds up positioned boxes between the row and the list', () => {
    const sheet = box(140, null);
    const group = box(60, sheet);
    const list = box(10, sheet, [group]);
    expect(top(box(24, group), list)).toBe(74);
  });

  it('ends at the list when the list is positioned itself', () => {
    const list = box(10, box(140, null));
    expect(top(box(24, list), list)).toBe(24);
  });

  it('stays the same while the list is scrolled and while the row is on its way', () => {
    const sheet = box(140, null);
    const list = box(10, sheet);
    const row = box(90, sheet);
    const before = top(row, list);
    list.scrollTop = 213;
    row.getBoundingClientRect = () => ({ top: -5000 });
    expect(top(row, list)).toBe(before);
  });
});
