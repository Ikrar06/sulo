import { useId, useState } from 'react';
import { disclosureWords } from '@sulo/core/i18n/disclosure';
import { useI18n } from '../i18n';

/**
 * A setting's help in the extension: one short line, and with `more` a
 * "Selengkapnya" toggle that unfolds the details in place (the dashboard has
 * room; the phone uses a sheet instead, apps/mobile settings-rows.tsx Row).
 */
export function HelpMore({ text, more, className = '' }: { text: string; more?: string; className?: string }) {
  const { locale } = useI18n();
  const w = disclosureWords(locale);
  const [open, setOpen] = useState(false);
  const id = useId();
  return (
    <div className={`max-w-[68ch] text-[12px] leading-normal text-muted-foreground ${className}`}>
      <p>{text}</p>
      {more && (
        <>
          {open && (
            <p id={id} className="mt-1">
              {more}
            </p>
          )}
          <button
            type="button"
            aria-expanded={open}
            aria-controls={open ? id : undefined}
            onClick={() => setOpen((v) => !v)}
            className="mt-0.5 rounded text-foreground underline underline-offset-2 outline-none focus-ring:ring-2 focus-ring:ring-focus"
          >
            {open ? w.less : w.more}
          </button>
        </>
      )}
    </div>
  );
}
