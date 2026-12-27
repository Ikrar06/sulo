import { splitForBox, splitForMiddle } from '@sulo/core/view/middle';

/** One line that keeps the end of a long name: the beginning is cut by CSS, the last letters stay. Its parent needs min-w-0. `box`: a place of a dozen letters. */
export function MiddleText({ children, box = false, className = '' }: { children: string; box?: boolean; className?: string }) {
  const { head, tail } = (box ? splitForBox : splitForMiddle)(children);
  if (!tail) return <span className={`block truncate ${className}`}>{head}</span>;
  return (
    <span className={`flex min-w-0 ${className}`} title={children}>
      <span className="truncate whitespace-pre">{head}</span>
      <span className="shrink-0 whitespace-pre">{tail}</span>
    </span>
  );
}
