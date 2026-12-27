// One line about what keeps Sulo from being up to date: an icon, what is wrong and what it means, and at
// most one thing to do. No box and no color of its own; the last data stays right below it.

import { useI18n } from '@sulo/ui/i18n';
import { AlertIcon, BellOffIcon, KeyIcon, OfflineIcon, PauseIcon } from '@sulo/ui/icons';
import { troubleOf, type TroubleAct } from '@sulo/core/i18n/ext2-trouble';
import type { UnixSeconds } from '@sulo/core/types';
import type { Banner } from '@sulo/core/view/popup-view';
import { ClockIcon } from './icons';

export const TROUBLE_ICON: Record<Exclude<Banner['kind'], 'syncing'>, typeof AlertIcon> = {
  disabled_remotely: PauseIcon,
  session_expired: KeyIcon,
  offline: OfflineIcon,
  parser_broken: AlertIcon,
  sikola_action: AlertIcon,
  limit: PauseIcon,
  saver: ClockIcon,
  stale: ClockIcon,
  notifications_off: BellOffIcon,
};

export function TroubleLine({ banner, lastSyncAt, now, timeZone, onAct }: { banner: Banner; lastSyncAt: UnixSeconds | null; now: UnixSeconds; timeZone: string; onAct: (act: TroubleAct) => void }) {
  const { m, locale } = useI18n();
  const trouble = troubleOf(banner, lastSyncAt, now, timeZone, locale, m);
  if (trouble === null || banner.kind === 'syncing') return null;
  const Icon = TROUBLE_ICON[banner.kind];
  return (
    <div role="status" className="mb-6 flex min-h-9 items-center gap-3">
      <Icon className="size-5 shrink-0 text-muted-foreground" />
      <p className="min-w-0 flex-1 text-[15px] leading-5">
        <span className="font-semibold">{trouble.title}</span>
        {trouble.line && <span className="ml-2.5 text-muted-foreground">{trouble.line}</span>}
      </p>
      {trouble.button && (
        <button type="button" className="kit-button shrink-0" data-size="small" onClick={() => onAct(trouble.button!.act)}>
          {trouble.button.label}
        </button>
      )}
    </div>
  );
}
