// Pengaturan, "Di SIKOLA" (owner decision, 9 Dec 2026): the user's own
// choices for writes that land on SIKOLA. A row shows only while the
// maintainer has its feature on (moodle/write-calls.ts); both are off until
// the user turns them on.

import { useEffect, useState } from 'react';
import { sikolaWriteWords } from '@sulo/core/i18n/sikola-write';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import type { RemoteConfig } from '@sulo/core/types';
import { useI18n } from '@sulo/ui/i18n';
import { Toggle } from '@sulo/ui/mobile/controls';
import { useMobileData } from '../shell/data';
import { Group, Row } from './settings-rows';

export function SikolaWriteSettings() {
  const { locale } = useI18n();
  const s = sikolaWriteWords(locale);
  const { data, actions, platform } = useMobileData();
  const [config, setConfig] = useState<RemoteConfig | null>(null);

  useEffect(() => {
    void readRemoteConfig(platform.store).then(setConfig).catch(() => setConfig(null));
  }, [platform]);

  if (!config || !data) return null;
  const completion = writeAllowed(config, 'completion');
  const calendar = writeAllowed(config, 'calendar');
  if (!completion && !calendar) return null;
  return (
    <Group title={s.title}>
      {completion && (
        <Row label={s.completion} help={s.completionHelp} more={s.completionMore}>
          <Toggle checked={data.prefs.doneToSikola} label={s.completion} onChange={(v) => void actions.setPrefs({ doneToSikola: v })} />
        </Row>
      )}
      {calendar && (
        <Row label={s.calendar} help={s.calendarHelp} more={s.calendarMore}>
          <Toggle checked={data.prefs.ownToSikolaCalendar} label={s.calendar} onChange={(v) => void actions.setPrefs({ ownToSikolaCalendar: v })} />
        </Row>
      )}
    </Group>
  );
}
