// The site is written SIPAKAMASE everywhere in 2.0.0, as it writes itself. Words from before that, shared
// with the phone app of 1.x, still say "Sipakamase"; the extension shows them through here. Pure.

export function siteNames<T>(words: T): T {
  if (typeof words === 'string') return words.replaceAll('Sipakamase', 'SIPAKAMASE') as T;
  if (typeof words === 'function') return ((...args: unknown[]) => siteNames((words as (...a: unknown[]) => unknown)(...args))) as T;
  if (Array.isArray(words)) return words.map(siteNames) as T;
  if (words !== null && typeof words === 'object') return Object.fromEntries(Object.entries(words).map(([key, value]) => [key, siteNames(value)])) as T;
  return words;
}
