// Every pair of words and ground in the 2.0.0 theme (assets/theme.css), light and dark: at least 4.5 to 1.
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

const css = readFileSync(new URL('../assets/theme.css', import.meta.url), 'utf8');
const lum = (hex: string) =>
  [1, 3, 5]
    .map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
    .reduce((sum, c, i) => sum + c * [0.2126, 0.7152, 0.0722][i]!, 0);
const ratio = (a: string, b: string) => {
  const [hi, lo] = [lum(a), lum(b)].sort((x, y) => y - x) as [number, number];
  return (hi + 0.05) / (lo + 0.05);
};
/** A token's [light, dark]; follows one var(). */
function token(name: string): [string, string] {
  const value = new RegExp(`--${name}: ([^;]+);`).exec(css)?.[1];
  if (!value) throw new Error(`no token --${name}`);
  const through = /^var\(--([\w-]+)\)$/.exec(value);
  if (through) return token(through[1]!);
  const pair = /^light-dark\((#\w{6}), (#\w{6})\)$/.exec(value);
  if (pair) return [pair[1]!, pair[2]!];
  if (/^#\w{6}$/.test(value)) return [value, value];
  throw new Error(`--${name} is not a plain color: ${value}`);
}

const GROUNDS = ['bg', 'surface', 'surface-raised', 'sheet', 'sheet-inset'];
const PAIRS: [string, string][] = [
  ...['text', 'muted', 'urgency-overdue', 'urgency-soon', 'danger'].flatMap((t) => GROUNDS.map((g): [string, string] => [t, g])),
  ...['text', 'muted', 'urgency-overdue', 'urgency-soon'].map((t): [string, string] => [t, 'row-on']),
  ...['bg', 'surface', 'sheet'].map((g): [string, string] => ['blue', g]),
  ['text', 'orange-tint'],
  ['muted', 'orange-tint'],
  ['green', 'bg'],
  ['blue-tint-text', 'blue-tint'],
  ['green-tint-text', 'green-tint'],
  ['nav-on-text', 'nav-on'],
  ['primary-foreground', 'primary'],
];

describe('contrast of the 2.0.0 theme', () => {
  it.each(PAIRS)('%s on %s', (words, ground) => {
    const [w, g] = [token(words), token(ground)];
    for (const i of [0, 1] as const) expect(ratio(w[i], g[i]), i === 0 ? 'light' : 'dark').toBeGreaterThanOrEqual(4.5);
  });
});
