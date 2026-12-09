// Pengaturan's building blocks: a group card with its 13 px title and an
// optional note, a setting row (label, help, control) and a value row that
// opens a bottom sheet. Rows sit inside the card with inset hairlines.

import { useState, type ReactNode } from 'react';
import { disclosureWords } from '@sulo/core/i18n/disclosure';
import { useI18n } from '@sulo/ui/i18n';
import { Sheet } from '@sulo/ui/mobile/sheet';
import { ChevronRightIcon } from '@sulo/ui/icons';

export function Group({ title, help, more, children }: { title: string; help?: string; more?: string; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const { locale } = useI18n();
  return (
    <section>
      <h2 className="mb-2 text-m13 font-semibold text-muted-foreground">{title}</h2>
      <div className="m-card rounded-card px-4 py-1">{children}</div>
      {help && <p className="mt-2 px-1 text-m12 font-normal text-muted-foreground">{help}</p>}
      {more && (
        <>
          <button type="button" onClick={() => setOpen(true)} className="m-hit mx-1 mt-0.5 rounded text-m12 underline underline-offset-2 outline-none focus-ring:ring-2 focus-ring:ring-focus">
            {disclosureWords(locale).more}
          </button>
          <Sheet open={open} onOpenChange={setOpen} title={title}>
            <p className="text-m15r text-muted-foreground">{more}</p>
          </Sheet>
        </>
      )}
    </section>
  );
}

/** A setting: its label (and help) on the left, its control on the right; an inset hairline between rows. */
export function Row({ label, help, more, dim = false, children }: { label: string; help?: string; more?: string; dim?: boolean; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const { locale } = useI18n();
  return (
    <div className={`flex min-h-12 items-center gap-3 py-2 [&:not(:last-child)]:border-b [&:not(:last-child)]:border-m-line ${dim ? 'opacity-50' : ''}`}>
      <span className="min-w-0 flex-1">
        <span className="block text-m15 font-normal">{label}</span>
        {help && <span className="block text-m12 font-normal text-muted-foreground">{help}</span>}
        {/* The details of a short help line, in a sheet titled with the setting's name. */}
        {more && (
          <button type="button" onClick={() => setOpen(true)} className="m-hit mt-0.5 rounded text-m12 underline underline-offset-2 outline-none focus-ring:ring-2 focus-ring:ring-focus">
            {disclosureWords(locale).more}
          </button>
        )}
      </span>
      {children}
      {more && (
        <Sheet open={open} onOpenChange={setOpen} title={label}>
          <p className="text-m15r text-muted-foreground">{more}</p>
        </Sheet>
      )}
    </div>
  );
}

/** A value on the right that opens a bottom sheet. */
export function ValueRow({ label, help, value, onPress, disabled = false }: { label: string; help?: string; value: string; onPress: () => void; disabled?: boolean }) {
  return (
    <button type="button" disabled={disabled} onClick={onPress} className="m-hit flex min-h-12 w-full items-center gap-3 py-2 text-left outline-none disabled:opacity-50 focus-ring:ring-2 focus-ring:ring-focus [&:not(:last-child)]:border-b [&:not(:last-child)]:border-m-line">
      <span className="min-w-0 flex-1">
        <span className="block text-m15 font-normal">{label}</span>
        {help && <span className="block text-m12 font-normal text-muted-foreground">{help}</span>}
      </span>
      {value && <span className="text-m13 text-muted-foreground tabular-nums">{value}</span>}
      <ChevronRightIcon className="size-4 shrink-0 text-muted-foreground" />
    </button>
  );
}
