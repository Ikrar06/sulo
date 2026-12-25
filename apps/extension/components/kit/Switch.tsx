// On or off, 52 by 32 (2.0.0). The whole row it stands in is its label.

import './kit.css';

export function Switch({ on, onChange, label }: { on: boolean; onChange: (on: boolean) => void; label: string }) {
  return <button type="button" role="switch" aria-checked={on} aria-label={label} onClick={() => onChange(!on)} className="kit-switch" />;
}
