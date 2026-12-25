// Files held over the page. The browser would open a file dropped anywhere else on it, and the page with
// all that was typed would be gone, so while `on` every drop is taken, and most of them do nothing.

import { useEffect, useRef, useState } from 'react';

const hasFiles = (e: DragEvent) => e.dataTransfer?.types.includes('Files') === true;

export interface FileDrag {
  /** How many are held over the page; 0 when none are. */
  count: number;
  /** What `targetOf` found under them. */
  over: string | null;
}

const NONE: FileDrag = { count: 0, over: null };

/** `targetOf` names the place under the pointer that takes files; `onDrop` gets what was dropped there. */
export function useFileDrag(on: boolean, targetOf: (at: Element) => string | null, onDrop: (target: string, files: File[]) => void): FileDrag {
  const [drag, setDrag] = useState<FileDrag>(NONE);
  const latest = useRef({ targetOf, onDrop });
  latest.current = { targetOf, onDrop };
  useEffect(() => {
    if (!on) return;
    let last = NONE;
    const show = (next: FileDrag) => {
      if (next.count !== last.count || next.over !== last.over) setDrag((last = next));
    };
    const target = (e: DragEvent) => (e.target instanceof Element ? latest.current.targetOf(e.target) : null);
    const move = (e: DragEvent) => {
      if (!hasFiles(e)) return;
      e.preventDefault();
      const over = target(e);
      e.dataTransfer!.dropEffect = over === null ? 'none' : 'copy';
      show({ count: [...e.dataTransfer!.items].filter((i) => i.kind === 'file').length || 1, over });
    };
    // Leaving the window has nothing it goes to.
    const leave = (e: DragEvent) => e.relatedTarget === null && show(NONE);
    const drop = (e: DragEvent) => {
      if (!hasFiles(e)) return;
      e.preventDefault();
      const over = target(e);
      show(NONE);
      // A folder has no bytes of its own; it comes with no type and cannot be read.
      const files = [...e.dataTransfer!.items].flatMap((i) => (i.webkitGetAsEntry()?.isDirectory ? [] : (i.getAsFile() ?? [])));
      if (over !== null && files.length > 0) latest.current.onDrop(over, files);
    };
    const events = [['dragenter', move], ['dragover', move], ['dragleave', leave], ['drop', drop]] as const;
    for (const [name, run] of events) window.addEventListener(name, run);
    return () => {
      for (const [name, run] of events) window.removeEventListener(name, run);
      setDrag(NONE);
    };
  }, [on]);
  return drag;
}
