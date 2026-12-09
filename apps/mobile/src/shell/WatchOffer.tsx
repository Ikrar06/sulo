// Once, under "Masuk lagi" when the SIKOLA session ended while "Pantau tugas
// baru" was off: one plain line offering to turn it on, since only watching
// keeps the session alive (hard rule 7 for the phone). Either answer ends the
// offer for good; nothing is sent to SIKOLA here, and the switch stays in
// Pengaturan as before.

import { useEffect, useState } from 'react';
import { mobileWords } from '@sulo/core/i18n/mobile';
import { useI18n } from '@sulo/ui/i18n';
import { PillButton } from '@sulo/ui/mobile/controls';
import { useMobileData } from './data';
import { readKeepAlive } from '../public-data';
import { DEFAULT_WATCH, offersWatchAfterExpiry, readWatch, updateWatch, type WatchState } from '../watch';
import { applyWatchPlan } from '../watch-native';

export function WatchOffer({ expired }: { expired: boolean }) {
  const { locale } = useI18n();
  const k = mobileWords(locale).watch;
  const { platform } = useMobileData();
  const [watch, setWatch] = useState<WatchState | null>(null);
  const [remoteEnabled, setRemoteEnabled] = useState(false);
  const [turnedOn, setTurnedOn] = useState(false);

  useEffect(() => {
    if (!expired) return;
    let live = true;
    void Promise.all([readWatch(platform), readKeepAlive(platform)])
      .then(([w, remote]) => {
        if (!live) return;
        setWatch(w);
        setRemoteEnabled(remote.enabled);
      })
      .catch(() => undefined);
    return () => {
      live = false;
    };
  }, [expired, platform]);

  const answer = async (on: boolean) => {
    try {
      setWatch(await updateWatch(platform, { expiredOfferAnswered: true, ...(on ? { enabled: true } : {}) }));
      if (on) {
        setTurnedOn(true);
        await applyWatchPlan(platform);
      }
    } catch {
      // The switch in Pengaturan still works; the offer simply stays until the next try.
      setWatch((w) => w ?? DEFAULT_WATCH);
    }
  };

  if (turnedOn && expired) {
    return (
      <p role="status" className="mb-3 px-1 text-m13 text-muted-foreground">
        {k.expiredOfferDone(k.title)}
      </p>
    );
  }
  if (watch === null || !offersWatchAfterExpiry(watch, remoteEnabled, expired)) return null;
  return (
    <div className="mb-3 flex flex-col gap-2 px-1">
      <p className="text-m13 text-muted-foreground">{k.expiredOffer(k.title)}</p>
      <div className="flex gap-2">
        <PillButton small kind="primary" onPress={() => void answer(true)}>
          {k.expiredOfferYes}
        </PillButton>
        <PillButton small onPress={() => void answer(false)}>
          {k.expiredOfferNo}
        </PillButton>
      </div>
    </div>
  );
}
