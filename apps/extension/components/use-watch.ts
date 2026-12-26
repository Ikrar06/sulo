// "Pantau tugas baru" as stored, and whether the maintainer stopped it. The choice is written by the
// service worker (message watch/set), which also moves the alarm. `defaultOn`: the first use turns it
// on where nobody has chosen yet, and shows the switch right there.

import { useEffect, useState } from 'react';
import { browser } from 'wxt/browser';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { EXTENSION_WATCH_KEY, readExtensionWatch, watchInForce } from '@sulo/core/watch/extension';
import { createWatchedStore } from '@/src/platform/store';

const local = createWatchedStore(browser.storage.local, 'local');

/** The choice as stored, and whether the maintainer has stopped it. Null until it is read. */
export function useWatch(defaultOn = false): { chosen: boolean; stopped: boolean; set: (enabled: boolean) => void } | null {
  const [state, setState] = useState<{ chosen: boolean; stopped: boolean } | null>(null);

  useEffect(() => {
    const read = async () => {
      const stored = await readExtensionWatch(local);
      if (defaultOn && stored.changedAt === null) {
        await browser.runtime.sendMessage({ type: 'watch/set', enabled: true });
        return;
      }
      const force = watchInForce(stored, await readRemoteConfig(local));
      setState({ chosen: force.chosen, stopped: force.stoppedRemotely });
    };
    void read();
    return local.watch((changes) => {
      if (EXTENSION_WATCH_KEY in changes || 'global:remoteConfig' in changes) void read();
    });
  }, [defaultOn]);

  return state && { ...state, set: (enabled) => void browser.runtime.sendMessage({ type: 'watch/set', enabled }) };
}
