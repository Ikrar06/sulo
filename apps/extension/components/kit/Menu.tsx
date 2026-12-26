// A menu whose rows have an icon, a title and a line that says what happens (2.0.0).

import type { ReactNode } from 'react';
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from '@sulo/ui/ui/dropdown-menu';
import './kit.css';

export function Menu({ trigger, children, align = 'start', className = '', open, onOpenChange }: { trigger: ReactNode; children: ReactNode; align?: 'start' | 'end'; className?: string; open?: boolean; onOpenChange?: (open: boolean) => void }) {
  return (
    <DropdownMenu open={open} onOpenChange={onOpenChange}>
      <DropdownMenuTrigger asChild>{trigger}</DropdownMenuTrigger>
      <DropdownMenuContent align={align} sideOffset={6} className={`kit-menu ${className}`}>
        {children}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

/** `href`: a plain link that opens a new tab. */
export function MenuRow({ icon, title, hint, onSelect, href }: { icon: ReactNode; title: string; hint?: string; onSelect?: () => void; href?: string }) {
  const inside = (
    <>
      <span className="flex w-[18px] shrink-0 justify-center">{icon}</span>
      <span className="min-w-0">
        <span className="kit-menu-title">{title}</span>
        {hint && <span className="kit-menu-hint">{hint}</span>}
      </span>
    </>
  );
  return href ? (
    <DropdownMenuItem asChild>
      <a href={href} target="_blank" rel="noopener noreferrer">
        {inside}
      </a>
    </DropdownMenuItem>
  ) : (
    <DropdownMenuItem onSelect={onSelect}>{inside}</DropdownMenuItem>
  );
}
