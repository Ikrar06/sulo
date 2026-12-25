// The circle that marks a task done (2.0.0). The click shows at once; the saved state follows a
// moment later and takes over, or takes it back after two seconds when saving failed.

import { useEffect, useState } from 'react';
import { CheckIcon } from './icons';

const WAIT_MS = 2000;

export function TaskCheck({ checked, onChange, label }: { checked: boolean; onChange: (checked: boolean) => void; label: string }) {
  const [clicked, setClicked] = useState<boolean | null>(null);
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
        onChange(!on);
      }}
      className="task-check"
    >
      <span className="task-check-circle">{on && <CheckIcon width={16} height={16} />}</span>
    </button>
  );
}
