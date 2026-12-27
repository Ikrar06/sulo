// A part of a page on the sheet (2.0.0): its title, and at the right one quiet line or a link.

import type { ReactNode } from 'react';

export function Section({ title, aside, children, className = '' }: { title: string; aside?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section aria-label={title} className={className}>
      <div className="flex min-h-6 items-baseline justify-between gap-4">
        <h2 className="shrink-0 text-[19px] leading-6 tracking-[-0.4px]">{title}</h2>
        {aside && <div className="min-w-0 truncate text-right text-[15px] leading-[18px] text-muted-foreground">{aside}</div>}
      </div>
      {children}
    </section>
  );
}

export function SectionLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a href={href} className="rounded outline-none hover:text-foreground focus-ring:ring-2 focus-ring:ring-focus">
      {children}
    </a>
  );
}
