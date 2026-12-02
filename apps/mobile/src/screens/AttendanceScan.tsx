// "Pindai presensi" (1.2.0): the card that opens the native scanner (Android's AttendanceActivity), and what
// Sulo says afterwards. The native screen reads the QR code and shows SIKOLA's own attendance page with the
// session Sulo holds; SIKOLA records, never Sulo. Here: the remote switch (off unless the public config says
// on), a short explanation before the first scan, and a confirmation taken from the course's attendance
// detail read again, never from a guess.
import { useCallback, useEffect, useState } from 'react';
import { Capacitor } from '@capacitor/core';
import { attendanceScanWords } from '@sulo/core/i18n/attendance-scan';
import { EMPTY_PRESENSI } from '@sulo/core/presensi/types';
import { scanConfirm } from '@sulo/core/presensi/scan-result';
import { attendanceScanAllowed } from '@sulo/core/remote/attendance-scan';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { currentUser, readUser } from '@sulo/core/storage';
import { useI18n } from '@sulo/ui/i18n';
import { Card } from '@sulo/ui/mobile/cards';
import { PillButton } from '@sulo/ui/mobile/controls';
import { isReadOnly } from '../read-only';
import { SuloSession } from '../session';
import { timeZone, useMobileData } from '../shell/data';
import type { Screen } from '../shell/nav';
import { refreshPresensi } from '../sync';

/** The explanation was read once on this phone. */
export const SCAN_INTRO_KEY = 'mobile:attendanceScanIntro';

/**
 * What was said after the last scan, kept in memory for a minute: the scan may start on Ringkasan and end on the
 * course's attendance screen, which is built anew and would otherwise open without the answer.
 */
let lastConfirm: { courseId: number; text: string; at: number } | null = null;
const CONFIRM_SHOWN_SEC = 60;
export function scanConfirmFor(courseId: number | null, now: number): string {
  return lastConfirm !== null && courseId === lastConfirm.courseId && now - lastConfirm.at <= CONFIRM_SHOWN_SEC ? lastConfirm.text : '';
}

/** Whether the scanner is offered here: Android (and the web build, whose stand-in scanner closes at once), the config says on, and not the read-only view. */
export function useScanAllowed(): boolean {
  const { platform, data } = useMobileData();
  const [allowed, setAllowed] = useState(false);
  // Read again with the data (the config is re-read at most once a day; a switch turned off reaches the card).
  useEffect(() => {
    let alive = true;
    void readRemoteConfig(platform.store)
      .then((c) => alive && setAllowed((Capacitor.getPlatform() === 'android' || __SULO_WEB_FAKE__) && !isReadOnly() && attendanceScanAllowed(c)))
      .catch(() => undefined);
    return () => {
      alive = false;
    };
  }, [platform, data?.now]);
  return allowed;
}

/** Opens the scanner (or one activity's attendance page with `cmid`), then says what SIKOLA holds. */
export function useAttendanceScan(go: (s: Screen) => void) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  const { platform } = useMobileData();
  const [busy, setBusy] = useState(false);
  const [line, setLine] = useState('');

  const open = useCallback(
    async (cmid?: number) => {
      if (busy) return;
      setBusy(true);
      setLine('');
      try {
        const labels = { close: w.close, offline: w.offline, scanTitle: w.scanTitle, hint: w.hint, notSikola: w.notSikola, torchOn: w.torchOn, torchOff: w.torchOff, opening: w.opening };
        const result = await SuloSession.attendance(cmid === undefined ? labels : { ...labels, cmid: String(cmid) });
        if (result.status === 'cancelled') return;
        if (result.status !== 'visited') return setLine(result.status === 'login_required' ? w.loginRequired : result.status === 'no_camera' ? w.noCamera : w.busy);
        // Which course SIKOLA landed on, from the activity ids the recap already knows.
        const userId = await currentUser(platform.store);
        const landed = Number(result.cmid);
        const presensi = userId === null ? EMPTY_PRESENSI : ((await readUser(platform.store, userId, 'presensi')) ?? EMPTY_PRESENSI);
        const row = presensi.recap?.rows.find((r) => r.cmid === landed);
        if (userId === null || !row) return setLine(w.visited);
        setLine(w.checking);
        // The student's own action: one read of that course's attendance detail, within the usual limits.
        await refreshPresensi(platform, 'detail', row.courseId, true).catch(() => null);
        const after = (await readUser(platform.store, userId, 'presensi')) ?? EMPTY_PRESENSI;
        const confirm = scanConfirm(after.details[String(row.cmid)]?.sessions, platform.clock.now(), timeZone);
        const said = confirm.kind === 'recorded' ? w.recorded(w.status[confirm.status], confirm.timeText) : w.notSeen;
        lastConfirm = { courseId: row.courseId, text: said, at: platform.clock.now() };
        setLine(said);
        go({ name: 'presensi', detail: String(row.courseId) });
      } catch {
        setLine(w.busy);
      } finally {
        setBusy(false);
      }
    },
    [busy, go, platform, w],
  );
  return { open, busy, line };
}

/** Ringkasan and Presensi: scan, or pick the class to type its code. Hidden while the switch is off. */
export function AttendanceScanCard({ go, onPick }: { go: (s: Screen) => void; onPick?: () => void }) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  const { platform } = useMobileData();
  const allowed = useScanAllowed();
  const scan = useAttendanceScan(go);
  const [intro, setIntro] = useState(false);
  if (!allowed) return null;

  const start = async () => {
    const seen = (await platform.store.get<boolean>(SCAN_INTRO_KEY).catch(() => false)) === true;
    if (seen) return void scan.open();
    setIntro(true);
  };
  const proceed = () => {
    setIntro(false);
    void platform.store.set(SCAN_INTRO_KEY, true).catch(() => undefined);
    void scan.open();
  };

  return (
    <Card className="mb-4" inner="space-y-3">
      <p className="text-m15 font-semibold">{intro ? w.introTitle : w.card}</p>
      {intro ? (
        <>
          <ul className="space-y-2 text-m13 text-muted-foreground">
            {w.intro.map((t) => (
              <li key={t}>{t}</li>
            ))}
          </ul>
          <p className="text-m12 text-muted-foreground">{w.unofficial}</p>
          <div className="flex flex-wrap gap-2">
            <PillButton kind="primary" small onPress={proceed}>
              {w.introGo}
            </PillButton>
            <PillButton small onPress={() => setIntro(false)}>
              {w.introCancel}
            </PillButton>
          </div>
        </>
      ) : (
        <>
          <p className="text-m13 text-muted-foreground">{w.cardBody}</p>
          <div className="flex flex-wrap gap-2">
            <PillButton kind="primary" small disabled={scan.busy} onPress={() => void start()}>
              {w.scan}
            </PillButton>
            {onPick && (
              <PillButton small disabled={scan.busy} onPress={onPick}>
                {w.byCode}
              </PillButton>
            )}
          </div>
          {scan.line && (
            <p className="text-m13" role="status">
              {scan.line}
            </p>
          )}
        </>
      )}
    </Card>
  );
}
