// "Pindai presensi" (1.2.0): "Kelas sekarang" on Ringkasan and the two buttons on Presensi that open the native scanner (Android's AttendanceActivity, iOS's AttendanceViewController), and what
// Sulo says afterwards. The native screen reads the QR code and shows SIKOLA's own attendance page with the
// session Sulo holds; SIKOLA records, never Sulo. Here: the remote switch (off unless the public config says
// on), a short explanation before the first scan, and a confirmation taken from the course's attendance
// detail read again, never from a guess.
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { Capacitor } from '@capacitor/core';
import { attendanceScanWords } from '@sulo/core/i18n/attendance-scan';
import { linkedMeetings } from '@sulo/core/neosia/linked';
import { holidayRanges } from '@sulo/core/neosia/schedule';
import { classNow } from '@sulo/core/neosia/today';
import { classMeetings } from '@sulo/core/neosia/view';
import { EMPTY_PRESENSI } from '@sulo/core/presensi/types';
import { scanConfirm } from '@sulo/core/presensi/scan-result';
import { attendanceScanAllowed } from '@sulo/core/remote/attendance-scan';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { localParts } from '@sulo/core/reminders/zoned';
import { currentUser, readUser } from '@sulo/core/storage';
import { useI18n } from '@sulo/ui/i18n';
import { Card } from '@sulo/ui/mobile/cards';
import { NumpadIcon, QrIcon } from '@sulo/ui/icons';
import { PillButton } from '@sulo/ui/mobile/controls';
import { afterSheetClosed, Sheet, SheetOptions } from '@sulo/ui/mobile/sheet';
import { useNeosia } from '../neosia/NeosiaProvider';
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

/**
 * The landing site draws the apps' screens once, at build time, with sample data: no effect runs there, so the
 * switch below is never read. Inside this context the scanner counts as on, and `now` (optional) is the minute
 * "Kelas sekarang" is drawn for. The apps never provide it.
 */
export const ScanPreviewContext = createContext<{ now?: number } | null>(null);

/** Whether the scanner is offered here: the phone apps (and the web build, whose stand-in scanner closes at once), the config says on, and not the read-only view. */
export function useScanAllowed(): boolean {
  const { platform, data } = useMobileData();
  const preview = useContext(ScanPreviewContext);
  const [allowed, setAllowed] = useState(false);
  // Read again with the data (the config is re-read at most once a day; a switch turned off reaches the card).
  useEffect(() => {
    let alive = true;
    void readRemoteConfig(platform.store)
      .then((c) => alive && setAllowed((Capacitor.isNativePlatform() || __SULO_WEB_FAKE__) && !isReadOnly() && attendanceScanAllowed(c)))
      .catch(() => undefined);
    return () => {
      alive = false;
    };
  }, [platform, data?.now]);
  return allowed || preview !== null;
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
        // "Presensi langsung" (owner decision 9 Dec 2026): a scanned code goes straight to SIKOLA from the native
        // screen, only while the config opens write.attendance; a code typed by hand always opens SIKOLA's page.
        const direct = cmid === undefined && writeAllowed(await readRemoteConfig(platform.store), 'attendance');
        const result = await SuloSession.attendance(cmid === undefined ? { ...labels, direct } : { ...labels, cmid: String(cmid) });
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

/**
 * The scanner behind its first-use explanation: `start` opens the scanner (or one activity's page with `cmid`),
 * after a short sheet the first time on this phone. `intro` is that sheet; render it once beside the buttons.
 */
export function useScanStart(go: (s: Screen) => void) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  const { platform } = useMobileData();
  const scan = useAttendanceScan(go);
  const [pending, setPending] = useState<{ cmid?: number } | null>(null);

  const start = async (cmid?: number) => {
    const seen = (await platform.store.get<boolean>(SCAN_INTRO_KEY).catch(() => false)) === true;
    if (seen) return void scan.open(cmid);
    setPending({ cmid });
  };
  const proceed = () => {
    const cmid = pending?.cmid;
    void platform.store.set(SCAN_INTRO_KEY, true).catch(() => undefined);
    setPending(null);
    afterSheetClosed(() => void scan.open(cmid));
  };
  const intro = (
    <Sheet open={pending !== null} onOpenChange={(o) => !o && setPending(null)} title={w.introTitle}>
      <ul className="space-y-2 text-m15r text-muted-foreground">
        {w.intro.map((t) => (
          <li key={t}>{t}</li>
        ))}
      </ul>
      <p className="mt-3 text-m12 text-muted-foreground">{w.unofficial}</p>
      <div className="mt-4 flex flex-col gap-2">
        <PillButton full kind="primary" onPress={proceed}>
          {w.introGo}
        </PillButton>
        <PillButton full onPress={() => setPending(null)}>
          {w.introCancel}
        </PillButton>
      </div>
    </Sheet>
  );
  return { start, busy: scan.busy, line: scan.line, intro };
}

/**
 * The two ways in, on one row: the scanner as the one wide button, and "Masukkan kode" as a round icon button
 * beside it (owner, 2 Dec 2026: scanning is the main way, the typed code a small second one). `onCode` absent
 * leaves the scanner alone. `onCard`: the row sits on a card, so the round button takes the inset layer.
 */
function ScanButtons({ label, busy, onScan, onCode, onCard = false }: { label: string; busy: boolean; onScan: () => void; onCode?: () => void; onCard?: boolean }) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  return (
    <div className="flex items-center gap-2">
      <div className="min-w-0 flex-1">
        <PillButton full kind="primary" icon={QrIcon} disabled={busy} onPress={onScan}>
          {label}
        </PillButton>
      </div>
      {onCode && (
        <button type="button" aria-label={w.byCode} title={w.byCode} disabled={busy} onClick={onCode} className={`m-hit m-press inline-flex size-11 shrink-0 items-center justify-center rounded-full ${onCard ? 'bg-m-inset' : 'm-card'} text-foreground outline-none focus-ring:ring-2 focus-ring:ring-focus disabled:opacity-50`}>
          <NumpadIcon className="size-5" />
        </button>
      )}
    </div>
  );
}

/** What SIKOLA answered, under the buttons. */
function ScanLine({ text }: { text: string }) {
  if (!text) return null;
  return (
    <p className="text-m13" role="status">
      {text}
    </p>
  );
}

/**
 * Ringkasan, "Kelas sekarang": the class running now by the NEOSIA schedule, with the scanner one tap away.
 * "Masukkan kode" joins it when that class is linked to a SIKOLA course whose attendance activity is known.
 * Nothing while no class runs: a class off its schedule is scanned from Presensi.
 */
export function ClassNowCard({ go }: { go: (s: Screen) => void }) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  const { data } = useMobileData();
  const neo = useNeosia();
  const allowed = useScanAllowed();
  const preview = useContext(ScanPreviewContext);
  const scan = useScanStart(go);
  const user = data?.user ?? null;
  const meetings = useMemo(() => linkedMeetings(classMeetings(neo.snapshots), user?.courses ?? [], neo.courseMap), [neo.snapshots, neo.courseMap, user?.courses]);
  const holidays = useMemo(() => holidayRanges(data!.calendar), [data]);
  if (!allowed || !neo.enabled) return null;
  const parts = localParts(preview?.now ?? data!.now, timeZone);
  const cls = classNow(meetings, parts.dateKey, parts.minuteOfDay, holidays);
  if (!cls) return scan.intro;
  const cmid = cls.course ? user?.presensi?.recap?.rows.find((r) => r.courseId === cls.course!.id)?.cmid : undefined;
  return (
    <Card className="mb-4" inner="space-y-3">
      <div>
        <p className="text-m12 text-muted-foreground">{w.now}</p>
        <p className="mt-1 line-clamp-2 text-m15 font-semibold">{cls.displayName}</p>
        <p className="mt-1 text-m13 text-muted-foreground tabular-nums">
          {cls.start}–{cls.end}
          {cls.room ? ` · ${cls.room}` : ''}
        </p>
      </div>
      <ScanButtons onCard label={w.scan} busy={scan.busy} onScan={() => void scan.start()} onCode={cmid !== undefined ? () => void scan.start(cmid) : undefined} />
      <ScanLine text={scan.line} />
      {scan.intro}
    </Card>
  );
}

/**
 * Presensi: the two ways in for any class, on or off its schedule. The scanner needs no class (the code names
 * it); "Masukkan kode" asks which class in a sheet (or goes straight to `cmid` on a course's own screen), then opens that activity's page.
 */
export function AttendanceActions({ go, classes, cmid, confirm = '' }: { go: (s: Screen) => void; classes?: readonly { cmid: number; name: string }[]; cmid?: number; confirm?: string }) {
  const { locale } = useI18n();
  const w = attendanceScanWords(locale);
  const allowed = useScanAllowed();
  const scan = useScanStart(go);
  const [picking, setPicking] = useState(false);
  if (!allowed) return null;
  const byCode = cmid !== undefined || (classes !== undefined && classes.length > 0);
  return (
    <div className="space-y-2">
      <ScanButtons label={w.scan} busy={scan.busy} onScan={() => void scan.start()} onCode={byCode ? () => (cmid !== undefined ? void scan.start(cmid) : setPicking(true)) : undefined} />
      <ScanLine text={scan.line || confirm} />
      <Sheet open={picking} onOpenChange={(o) => !o && setPicking(false)} title={w.pickCourse}>
        <SheetOptions
          value={-1}
          options={(classes ?? []).map((c) => ({ value: c.cmid, label: c.name }))}
          onChoose={(chosen) => {
            setPicking(false);
            afterSheetClosed(() => void scan.start(chosen));
          }}
        />
      </Sheet>
      {scan.intro}
    </div>
  );
}
