// A name too long for its place loses its middle, not its end: what tells two names apart is
// often at the end ("... kelompok 3.pdf"). The end is kept whole and the beginning gives way,
// which CSS can do on its own (components/kit/MiddleText.tsx).

/** Letters of the end that always stay visible. */
export const TAIL = 9;
/** So many more may join them where that keeps a word whole. */
const WHOLE = 6;
/** Or so few stay, where that does. */
const SHORT = 5;

/** Short names stay in one piece. Never cuts an emoji in half; a space at the cut stays with the beginning. */
export function splitForMiddle(text: string, tail = TAIL): { head: string; tail: string } {
  const chars = Array.from(text);
  if (chars.length <= tail * 2) return { head: text, tail: '' };
  const start = chars.length - tail;
  const wordAt = (i: number) => /\s/.test(chars[i - 1]!);
  let cut = start;
  // An end longer than the beginning would leave a narrow row with "M… Aliran Terbuka".
  const furthest = Math.max(start - WHOLE + 1, Math.ceil(chars.length * 0.55));
  for (let i = start; i >= furthest; i--) if (wordAt(i)) {
    cut = i;
    break;
  }
  // No word begins there: the next one, unless it is too short to tell anything.
  if (!wordAt(cut)) for (let i = start + 1; i <= chars.length - SHORT; i++) if (wordAt(i)) {
    cut = i;
    break;
  }
  while (cut < chars.length && /\s/.test(chars[cut]!)) cut++;
  return { head: chars.slice(0, cut).join(''), tail: chars.slice(cut).join('') };
}

/**
 * For a box of a dozen letters: what the name is about stays readable, and of the end only a short mark that
 * tells two of them apart ("Laporan prak… 3", "Kuis… B").
 */
export function splitForBox(text: string): { head: string; tail: string } {
  const mark = /^(.{10,}\S)\s+(\S{1,3})$/u.exec(text.trim());
  return mark ? { head: mark[1]!, tail: ` ${mark[2]!}` } : { head: text, tail: '' };
}
