// A name too long for its place loses its middle, not its end: what tells two names apart is
// often at the end ("... kelompok 3.pdf"). The end is kept whole and the beginning gives way,
// which CSS can do on its own (components/kit/MiddleText.tsx).

/** Letters of the end that always stay visible. */
export const TAIL = 9;
/** So many more may join them where that keeps a word whole. */
const WHOLE = 6;

/** Short names stay in one piece. Never cuts an emoji in half; a space at the cut stays with the beginning. */
export function splitForMiddle(text: string, tail = TAIL): { head: string; tail: string } {
  const chars = Array.from(text);
  if (chars.length <= tail * 2) return { head: text, tail: '' };
  let cut = chars.length - tail;
  for (let i = cut; i > cut - WHOLE; i--) if (/\s/.test(chars[i - 1]!)) {
    cut = i;
    break;
  }
  while (cut < chars.length && /\s/.test(chars[cut]!)) cut++;
  return { head: chars.slice(0, cut).join(''), tail: chars.slice(cut).join('') };
}
