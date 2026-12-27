// The circle that marks a task done (2.0.0). The click shows at once; the saved state follows a
// moment later and takes over, or takes it back after two seconds when saving failed.

import { useEffect, useState } from 'react';
import { CheckIcon } from './icons';
import './kit.css';

const WAIT_MS = 2000;

export function TaskCheck({ checked, onChange, label, large = false }: { checked: boolean; onChange: (checked: boolean) => void; label: string; large?: boolean }) {
  const [clicked, setClicked] = useState<boolean | null>(null);
  // Only a circle ticked here and now moves, never one that was done when the page opened.
  const [ticked, setTicked] = useState(false);
  useEffect(() => setClicked(null), [checked]);
  useEffect(() => {
    if (clicked === null) return;
    const timer = window.setTimeout(() => setClicked(null), WAIT_MS);
    return () => window.clearTimeout(timer);
  }, [clicked]);
  const on = clicked ?? checked;
  return (
    <button
      type="button"
      role="checkbox"
      aria-checked={on}
      aria-label={label}
      onClick={() => {
        setClicked(!on);
        setTicked(!on);
        onChange(!on);
      }}
      data-large={large || undefined}
      className="task-check"
    >
      <span className={`task-check-circle ${on && ticked ? 'kit-ticked' : ''}`}>{on && <CheckIcon width={16} height={16} />}</span>
    </button>
  );
}
