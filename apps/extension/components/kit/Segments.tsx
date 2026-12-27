// One choice out of two or three, all in sight (2.0.0). Arrow keys move it, as in any radio group.

import { useLayoutEffect, useRef, type KeyboardEvent } from 'react';
import './kit.css';
import { lessMotion } from './motion';

export function Segments<K extends string>({ label, options, value, onChange, quiet = false }: { label: string; options: readonly (readonly [K, string])[]; value: K; onChange: (value: K) => void; /** It has no say just now, a search for one. */ quiet?: boolean }) {
  const group = useRef<HTMLDivElement>(null);
  // The pill comes over from where it was: it is drawn by the choice itself, so it stays right at any width.
  const last = useRef(value);
  useLayoutEffect(() => {
    if (last.current === value) return;
    const buttons = group.current!.querySelectorAll('button');
    const [from, to] = [last.current, value].map((v) => buttons[options.findIndex(([key]) => key === v)]);
    last.current = value;
    if (!from || !to || lessMotion()) return;
    const start = { left: `${from.offsetLeft - to.offsetLeft}px`, right: `${to.offsetLeft + to.offsetWidth - from.offsetLeft - from.offsetWidth}px` };
    to.animate([start, { left: '0px', right: '0px' }], { duration: 220, easing: 'cubic-bezier(0.2, 0.8, 0.2, 1)', pseudoElement: '::before' });
  }, [value, options]);
  const move = (e: KeyboardEvent) => {
    const step = e.key === 'ArrowRight' || e.key === 'ArrowDown' ? 1 : e.key === 'ArrowLeft' || e.key === 'ArrowUp' ? -1 : 0;
    if (step === 0) return;
    e.preventDefault();
    const next = (options.findIndex(([key]) => key === value) + step + options.length) % options.length;
    onChange(options[next]![0]);
    group.current?.querySelectorAll('button')[next]?.focus();
  };
  return (
    <div ref={group} role="radiogroup" aria-label={label} className="kit-segments" data-quiet={quiet || undefined} onKeyDown={move}>
      {options.map(([key, name]) => (
        <button key={key} type="button" role="radio" aria-checked={key === value} tabIndex={key === value ? 0 : -1} onClick={() => onChange(key)} className="kit-segment">
          {name}
        </button>
      ))}
    </div>
  );
}
