// Tester and development builds: how attendance looks in storage (counts and ids, no names).

import type { UserData } from '@sulo/core/storage';
import { activeCourseIds } from '@sulo/core/courses/active-score';
import { diagnose } from '@sulo/core/presensi/service';
import { EMPTY_PRESENSI } from '@sulo/core/presensi/types';

export default function DevAttendance({ user }: { user: UserData }) {
  const g = diagnose(user.snapshots, user.presensi ?? EMPTY_PRESENSI, activeCourseIds(user.courses));
  const line = (k: string, v: unknown) => (
    <p>
      <span className="text-muted-foreground">{k}: </span>
      {typeof v === 'string' ? v : JSON.stringify(v)}
    </p>
  );
  return (
    <details className="mt-7 text-[12px] tabular-nums">
      <summary className="cursor-pointer text-muted-foreground">Diagnosis presensi (build penguji)</summary>
      <div className="mt-2 space-y-1">
        {line('mata kuliah dengan snapshot struktur', `${g.coursesWithSnapshot} (dipantau ${g.followedWithSnapshot} dari ${g.followed})`)}
        {line('modul attendance di snapshot', `${g.attendanceModules} (bisa dibuka ${g.attendanceVisible})`)}
        {line('modul per modname', g.modulesByName)}
        {line('cmid presensi yang diketahui', g.knownCmids)}
        {line('rekap', g.recapFetched ? `${g.recapRows} baris dipantau, ${g.followedWithNumbers} dengan sesi tercatat` : 'belum diambil')}
        {line('dipantau tapi tidak ada di rekap (course id)', g.followedNotInRecap)}
        {line('hasil terakhir', g.lastOutcome ?? '-')}
      </div>
    </details>
  );
}
