// NEOSIA and SIPAKAMASE on "Semua siap": the same consent and the same questions of the browser as in
// "Kamu". Connecting opens the account's own page in a new tab; this page stays and shows it.

import { useEffect, useState, type ReactNode } from 'react';
import { browser } from 'wxt/browser';
import { useNeosiaConnect } from '@/components/dashboard/neosia-connect';
import { useSipakamaseConnect } from '@/components/dashboard/sipakamase-connect';
import type { Message } from '@/lib/messages';
import { createWatchedStore } from '@/src/platform/store';
import { NEOSIA_MODULE_KEY, readModuleState } from '@sulo/core/neosia/module';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { sourcesFrom } from '@sulo/core/remote/sources';
import { readSipakamaseModule, SIPAKAMASE_MODULE_KEY } from '@sulo/core/sipakamase/module';
import type { OptionalAccount } from './Ready';

const local = createWatchedStore(browser.storage.local, 'local');

export function useOptionalAccounts(send: (message: Message) => Promise<unknown>): { list: OptionalAccount[]; dialogs: ReactNode } {
  const neosia = useNeosiaConnect({ send });
  const sipakamase = useSipakamaseConnect({ send });
  const [on, setOn] = useState<{ neosia: boolean; sipakamase: boolean; /** Not stopped by the maintainer. */ offered: boolean } | null>(null);
  useEffect(() => {
    const read = async () => {
      const [n, s, config] = await Promise.all([readModuleState(local), readSipakamaseModule(local), readRemoteConfig(local)]);
      setOn({ neosia: n.enabled, sipakamase: s.enabled, offered: sourcesFrom(config).sipakamase.enabled });
    };
    void read();
    return local.watch((changes) => {
      if (NEOSIA_MODULE_KEY in changes || SIPAKAMASE_MODULE_KEY in changes) void read();
    });
  }, []);
  const list: OptionalAccount[] = on === null ? [] : [{ id: 'neosia', connected: on.neosia, notice: neosia.notice, busy: neosia.busy, onConnect: neosia.start }];
  if (on?.offered || on?.sipakamase) list.push({ id: 'sipakamase', connected: on.sipakamase, notice: sipakamase.notice, busy: sipakamase.busy, onConnect: sipakamase.start });
  return { list, dialogs: <>{neosia.dialog}{sipakamase.dialog}</> };
}
