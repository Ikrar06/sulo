// Over a task's details while files are held over the page (Figma 109:6935, 109:7488).

import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import { useI18n } from '@sulo/ui/i18n';

export function DropPanel({ item, count, over }: { item: TaskItem; count: number; over: boolean }) {
  const w = submitWords(useI18n().locale);
  return (
    <div className="drop-panel" data-over={over || undefined} role="status">
      <div className="drop-box">
        <Papers />
        <h2>{w.drop(count)}</h2>
        <p className="mt-2 max-w-[440px] text-[17px] leading-6 text-muted-foreground">{w.dropFor(item.task.name, item.courseName)}</p>
        <p className="drop-calm">{w.dropCalm}</p>
      </div>
    </div>
  );
}

/** Two sheets of paper, the front one with a tag. */
const Papers = () => (
  <svg viewBox="0 0 250 222" width="250" height="222" aria-hidden="true" className="drop-papers">
    <g transform="rotate(-14 82 124)">
      <rect x="24" y="38" width="116" height="164" rx="16" className="drop-sheet" />
      <path d="M44 68H120M44 86H120M44 104H102M44 122H84" />
    </g>
    <g transform="rotate(8 166 104)">
      <rect x="104" y="18" width="128" height="172" rx="16" className="drop-sheet" />
      <rect x="124" y="38" width="44" height="26" rx="8" className="drop-tag" />
      <path d="M126 88H210M126 106H210M126 124H174" />
    </g>
  </svg>
);
