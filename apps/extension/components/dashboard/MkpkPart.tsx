// The MKPK card on Nilai: its question about the study program's load, the courses taken and on
// offer, and Sipakamase's reminders. Hari ini only shows its number.

import { useEffect } from 'react';
import { MkpkCard } from '@sulo/ui/dashboard/MkpkCard';
import { mkpkProgress } from '@sulo/core/mkpk/progress';
import { mkpkReminders } from '@sulo/core/mkpk/reminders';
import { summarizeSipakamase } from '@sulo/core/mkpk/sipakamase-summary';
import { useSipakamaseConnect } from './sipakamase-connect';
import type { PageProps } from './types';

export function MkpkPart({ data, actions, route }: Pick<PageProps, 'data' | 'actions' | 'route'>) {
  const connect = useSipakamaseConnect(actions);
  const { snapshots, mkpk: transcript } = data.neosia;
  const sip = data.sipakamase;
  useEffect(() => {
    if (route.detail === 'mkpk') document.getElementById('mkpk')?.scrollIntoView({ block: 'center' });
  }, [route.detail]);
  return (
    <>
      <MkpkCard
        snapshots={snapshots}
        transcript={transcript}
        load={data.prefs.mkpkLoad}
        onLoad={(mkpkLoad) => void actions.setPrefs({ mkpkLoad })}
        now={data.now}
        sipakamase={{ summary: summarizeSipakamase(sip.data, sip.connection), reminders: mkpkReminders(sip.data, mkpkProgress(snapshots, transcript)), onConnect: connect.start }}
      />
      {connect.dialog}
    </>
  );
}
