import { initialsOf } from '@sulo/core/view/course-page';

/** A course's folded sheet with its initials; `color` 1 to 8, null for a course that is not followed. */
export function Tile({ name, color }: { name: string; color: number | null }) {
  return (
    <span aria-hidden="true" className="course-tile" data-color={color ?? 'none'}>
      {initialsOf(name)}
    </span>
  );
}
