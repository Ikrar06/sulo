// The one small window of 2.0.0 (Figma 48:1901): a title, a line, and buttons at the lower right. It
// lives only while it is open, so what is inside starts fresh. What it shows may change in place, as
// when a question follows ("Hapus tugas ini?"). Without `text`, the page puts its own description inside.

import type { ReactNode } from 'react';
import { AlertDialog, AlertDialogContent, AlertDialogDescription, AlertDialogTitle } from '@sulo/ui/ui/alert-dialog';
import './kit.css';

export function Window({ title, text, onClose, children, className = '' }: { title: string; text?: ReactNode; onClose: () => void; children: ReactNode; className?: string }) {
  return (
    <AlertDialog open onOpenChange={(open) => !open && onClose()}>
      <AlertDialogContent className={`max-h-[calc(100dvh-32px)] max-w-[480px] overflow-y-auto p-[30px] ${className}`}>
        <AlertDialogTitle className="text-[25px] leading-[30px] tracking-[-0.8px]">{title}</AlertDialogTitle>
        {text !== undefined && <AlertDialogDescription className="mt-2 text-[15px] leading-[22px] text-muted-foreground">{text}</AlertDialogDescription>}
        {children}
      </AlertDialogContent>
    </AlertDialog>
  );
}

/** The buttons of a window; `start` stands alone at the left. */
export function WindowButtons({ start, children }: { start?: ReactNode; children: ReactNode }) {
  return (
    <div className="mt-6 flex flex-wrap items-center justify-end gap-2.5">
      {start && <span className="mr-auto">{start}</span>}
      {children}
    </div>
  );
}

/** "Hapus?" and its like: leaving is the first button and has the focus. */
export function QuestionButtons({ cancel, confirm, busy = false, onCancel, onConfirm }: { cancel: string; confirm: string; busy?: boolean; onCancel: () => void; onConfirm: () => void }) {
  return (
    <WindowButtons>
      <button type="button" autoFocus className="kit-button" data-size="medium" disabled={busy} onClick={onCancel}>
        {cancel}
      </button>
      <button type="button" className="kit-button" data-kind="danger" data-size="medium" disabled={busy} onClick={onConfirm}>
        {confirm}
      </button>
    </WindowButtons>
  );
}
