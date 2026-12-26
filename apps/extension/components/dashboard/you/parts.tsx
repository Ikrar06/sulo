// Rows of "Kamu": a name, a quiet line under it, and what it is set to at the right.

import { useId, type ReactNode } from 'react';
import { ChevronRightIcon } from '@/components/kit/icons';
import { Switch } from '@/components/kit/Switch';
import { hoursWith, minuteClock } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@sulo/ui/ui/select';

const newTab = { target: '_blank', rel: 'noopener noreferrer' } as const;

/** `id`: where an older link lands ("set-kabar"). */
export function Part({ title, note, id, children }: { title: string; note?: string; id?: string; children: ReactNode }) {
  return (
    <section aria-label={title} id={id} className="you-part">
      <h2>{title}</h2>
      {note && <p className="you-note">{note}</p>}
      {children}
    </section>
  );
}

function Words({ title, hint, id }: { title: ReactNode; hint?: ReactNode; id?: string }) {
  return (
    <span className="min-w-0 flex-1">
      <span id={id} className="you-title">
        {title}
      </span>
      {hint && <span className="you-hint">{hint}</span>}
    </span>
  );
}

/** `children` is told the id of the row's name, to be labelled by it. */
export function Row({ title, hint, id, quiet = false, children }: { title: string; hint?: ReactNode; id?: string; quiet?: boolean; children?: (labelId: string) => ReactNode }) {
  const labelId = useId();
  return (
    <div id={id} className="you-row" data-quiet={quiet || undefined}>
      <Words title={title} hint={hint} id={labelId} />
      {children?.(labelId)}
    </div>
  );
}

export function SwitchRow({ title, hint, id, on, disabled = false, onChange }: { title: string; hint?: string; id?: string; on: boolean; disabled?: boolean; onChange: (on: boolean) => void }) {
  return (
    <Row title={title} hint={hint} id={id} quiet={disabled}>
      {() => <Switch on={on} label={title} disabled={disabled} onChange={onChange} />}
    </Row>
  );
}

/** A row that leads somewhere: another page, a new tab, or a window. */
export function LinkRow({ icon, title, hint, href, outside = false, current = false, tone, id, onClick }: { icon?: ReactNode; title: string; hint?: string; href?: string; outside?: boolean; current?: boolean; tone?: 'danger'; id?: string; onClick?: () => void }) {
  const inside = (
    <>
      {icon && <span className="you-link-icon">{icon}</span>}
      <Words title={title} hint={hint} />
      <ChevronRightIcon width={17} height={17} className="shrink-0" />
    </>
  );
  return href === undefined ? (
    <button type="button" id={id} className="you-link" data-tone={tone} onClick={onClick}>
      {inside}
    </button>
  ) : (
    <a href={href} id={id} className="you-link" aria-current={current ? 'page' : undefined} onClick={onClick} {...(outside ? newTab : {})}>
      {inside}
    </a>
  );
}

export function HourSelect({ value, labelledBy, disabled = false, onChange }: { value: number; labelledBy: string; disabled?: boolean; onChange: (minute: number) => void }) {
  const { locale } = useI18n();
  return (
    <Select value={String(value)} disabled={disabled} onValueChange={(v) => onChange(Number(v))}>
      <SelectTrigger aria-labelledby={labelledBy} className="kit-field you-field tabular-nums">
        <SelectValue />
      </SelectTrigger>
      <SelectContent>
        {hoursWith(value).map((h) => (
          <SelectItem key={h} value={String(h)} className="tabular-nums">
            {minuteClock(h, locale)}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}
