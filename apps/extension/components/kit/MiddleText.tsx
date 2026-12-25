import { splitForMiddle } from '@sulo/core/view/middle';

/** One line that keeps the end of a long name: the beginning is cut by CSS, the last letters stay. Its parent needs min-w-0. */
export function MiddleText({ children, className = '' }: { children: string; className?: string }) {
  const { head, tail } = splitForMiddle(children);
  if (!tail) return <span className={`block truncate ${className}`}>{head}</span>;
  return (
    <span className={`flex min-w-0 ${className}`} title={children}>
      <span className="truncate whitespace-pre">{head}</span>
      <span className="shrink-0 whitespace-pre">{tail}</span>
    </span>
  );
}
