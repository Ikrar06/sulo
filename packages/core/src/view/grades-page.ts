// "Nilai" in 2.0.0: the semesters with the line of the IPK over them, and a simulation that is never kept.
// The same rules as the phone's (native/shared GradeMath.kt, StudyStore.kt). Averages are whole hundredths
// (354 is 3,54), so nothing is lost to rounding on the way. While covered no grade, nor anything made
// from one, leaves this file. Pure; no words of its own.

import { toDisplayCase } from '../courses/display-name';
import { gradeWeight } from '../grades/scale';
import { findSemester, improvable, passedSks, readSemesters, readTranscript, semesterOrder, type SemesterInfo, type TranscriptRow } from '../grades/transcript';
import type { Projected } from '../neosia/project';
import type { Snapshots } from '../neosia/store';
import { advisorName, dataOf, profile } from '../neosia/view';
import type { UnixSeconds } from '../types';

// ---------- Averages and the axis ----------

/** A grade average in hundredths. Null without credits that count. */
export function averageOf(rows: readonly { sks: number; letter: string | null }[]): number | null {
  let points = 0;
  let credits = 0;
  for (const { sks, letter } of rows) {
    const weight = gradeWeight(letter);
    if (weight === null || sks <= 0) continue;
    points += weight * 4 * sks;
    credits += sks;
  }
  return credits > 0 ? Math.round((points * 25) / credits) : null;
}

export interface GradeAxis {
  low: number;
  high: number;
  /** From the lowest line to the highest. */
  lines: [number, number, number];
}

const STEPS = [10, 20, 25, 50, 100, 200];
const HIGHEST = 400;

/** Three lines, tight around the values, so a change of 0,05 can still be seen. */
export function axisOf(values: readonly number[]): GradeAxis {
  const at = (low: number, step: number): GradeAxis => ({ low, high: low + 2 * step, lines: [low, low + step, low + 2 * step] });
  if (values.length === 0) return at(HIGHEST - 2 * STEPS[0]!, STEPS[0]!);
  const [min, max] = [Math.min(...values), Math.max(...values)];
  for (const step of STEPS) {
    const low = Math.min(Math.floor(min / step) * step, HIGHEST - 2 * step);
    if (low + 2 * step >= max) return at(low, step);
  }
  return at(0, 200);
}

// ---------- The page ----------

export type CourseNote = 'notCounted' | 'transfer' | 'manual';

export interface CourseGrade {
  key: string;
  code: string | null;
  name: string;
  sks: number;
  /** Null: none yet, or covered. */
  letter: string | null;
  notes: CourseNote[];
}

export interface GradedSemester {
  id: string;
  /** Its place in the order of study, from 1. */
  n: number;
  /** "Genap" and "2024/2025"; null when NEOSIA has not named it. */
  term: { jenis: string; year: string } | null;
  sks: number;
  courses: CourseGrade[];
  /** That semester alone, and everything up to it. Null while covered. */
  ips: number | null;
  ipk: number | null;
}

export interface GradesPage {
  /** When the transcript was read; null when it never was. */
  at: UnixSeconds | null;
  semesters: GradedSemester[];
  /** Lines that belong to no semester. */
  loose: CourseGrade[];
  /** NEOSIA's own IPK, else Sulo's count. Null while covered. */
  ipk: number | null;
  /** The line ends somewhere else than NEOSIA's own IPK. */
  differs: boolean;
  passed: number;
  left: { semesters: number; now: number | null; most: number | null } | null;
  adviser: string | null;
  /** C and below with the number of its semester, lowest first. Null while covered: being on it says what the letter was. */
  improvable: (CourseGrade & { semester: number | null })[] | null;
}

const capitalize = (s: string) => s.charAt(0).toUpperCase() + s.slice(1).toLowerCase();

function courseOf(row: TranscriptRow, shown: boolean): CourseGrade {
  const notes: CourseNote[] = [...(row.used ? [] : ['notCounted' as const]), ...(row.transfer ? ['transfer' as const] : []), ...(row.manual ? ['manual' as const] : [])];
  return { key: row.key, code: row.code, name: toDisplayCase(row.name), sks: row.sks, letter: shown ? row.letter : null, notes };
}

const sumSks = (rows: readonly { sks: number }[]) => rows.reduce((n, r) => n + r.sks, 0);
const semesterIds = (rows: readonly TranscriptRow[]) => semesterOrder(rows.flatMap((r) => (r.semester === null ? [] : [r.semester])));

/** C and below that NEOSIA counts, lowest first. A list, never advice. */
export const lowRows = (rows: readonly TranscriptRow[]): TranscriptRow[] => improvable(rows, true).sort((a, b) => gradeWeight(a.letter)! - gradeWeight(b.letter)!);

export function gradesPage(snapshots: Snapshots, shown: boolean): GradesPage {
  const rows = readTranscript(snapshots.getTranskripMahasiswa?.data);
  const infos = readSemesters(snapshots['mahasiswa/semester']?.data);
  const order = semesterIds(rows);
  const counted = rows.filter((r) => r.used);
  const own = averageOf(counted);
  const p = profile(snapshots);
  const official = p?.ipk != null ? Math.round(p.ipk * 100) : null;
  const study = p?.masaStudi ?? null;
  return {
    at: snapshots.getTranskripMahasiswa?.seenAt ?? null,
    semesters: order.map((id, i) => {
      const its = rows.filter((r) => r.semester === id);
      const upTo = new Set(order.slice(0, i + 1));
      const info = findSemester(infos, id);
      return {
        id,
        n: i + 1,
        term: info?.jenis && info.tahunAjaran ? { jenis: capitalize(info.jenis), year: info.tahunAjaran } : null,
        sks: sumSks(its),
        courses: its.map((r) => courseOf(r, shown)),
        ips: shown ? averageOf(its) : null,
        ipk: shown ? averageOf(counted.filter((r) => r.semester !== null && upTo.has(r.semester))) : null,
      };
    }),
    loose: rows.filter((r) => r.semester === null).map((r) => courseOf(r, shown)),
    ipk: shown ? (official ?? own) : null,
    differs: shown && own !== null && official !== null && Math.abs(own - official) > 1,
    passed: p?.sksPassed ?? passedSks(rows),
    left: study?.sisa != null ? { semesters: study.sisa, now: p?.semester ?? null, most: study.maksimal } : null,
    adviser: advisorName(snapshots),
    improvable: shown ? lowRows(rows).map((r) => ({ ...courseOf(r, true), semester: r.semester === null ? null : order.indexOf(r.semester) + 1 })) : null,
  };
}

// ---------- The simulation ----------

export interface Try {
  id: string;
  name: string;
  sks: number;
  letter: string | null;
  /** The transcript line it would stand for: that one stops counting once a letter is chosen here. */
  replaces: string | null;
}

type Obj = { [key: string]: Projected };
const obj = (v: Projected | undefined): Obj | null => (v && typeof v === 'object' && !Array.isArray(v) ? (v as Obj) : null);
const text = (v: Projected | undefined): string | null => (typeof v === 'string' && v.trim() !== '' ? v.trim() : typeof v === 'number' ? String(v) : null);
const yes = (v: Projected | undefined) => v === true || v === 1 || v === '1' || v === 'true';

/** The newest counted line of a course, by its code. */
const lineOf = (rows: readonly TranscriptRow[], code: string | null): TranscriptRow | undefined => {
  const same = rows.filter((r) => r.used && code !== null && r.code === code);
  const last = semesterIds(same).at(-1);
  return same.find((r) => r.semester === last) ?? same[0];
};

/** This semester's courses from the KRS, without the ones it has already been graded for. */
export function enrolledTries(snapshots: Snapshots): Try[] {
  const krs = obj(obj(dataOf(snapshots, 'belanja_krs') as Projected)?.kartu_rencana_studi);
  const term = text(obj(obj(krs?.prodi_semester)?.semester)?.kode);
  const rows = readTranscript(snapshots.getTranskripMahasiswa?.data);
  const infos: SemesterInfo[] = readSemesters(snapshots['mahasiswa/semester']?.data);
  const out = new Map<string, Try>();
  for (const item of Array.isArray(krs?.kelas_kuliahs) ? krs.kelas_kuliahs : []) {
    const kelas = obj(item);
    const course = obj(kelas?.mata_kuliah);
    const code = text(course?.kode);
    const name = text(course?.nama_resmi) ?? text(course?.nama_singkat) ?? code;
    const sks = Number(text(kelas?.sks)?.replace(',', '.') ?? 0);
    if (!kelas || name === null || yes(kelas.is_batal) || !(sks > 0)) continue;
    const before = lineOf(rows, code);
    if (before && before.letter !== null && term !== null && findSemester(infos, before.semester)?.kode === term) continue;
    const id = `krs ${code ?? name}`;
    if (!out.has(id)) out.set(id, { id, name: toDisplayCase(name), sks, letter: null, replaces: before?.key ?? null });
  }
  return [...out.values()];
}

/** The IPK now by Sulo's own count, and with the chosen letters; `then` is null until one is chosen. */
export function simulate(rows: readonly TranscriptRow[], tries: readonly Try[]): { now: number | null; then: number | null } {
  const counted = rows.filter((r) => r.used);
  const chosen = tries.filter((t) => t.letter !== null);
  const replaced = new Set(chosen.map((t) => t.replaces));
  return { now: averageOf(counted), then: chosen.length === 0 ? null : averageOf([...counted.filter((r) => !replaced.has(r.key)), ...chosen]) };
}

/** Courses that could be tried a second time: C and below, not in the simulation yet. */
export function repeatable(rows: readonly TranscriptRow[], tries: readonly Try[]): Try[] {
  const there = new Set(tries.map((t) => t.replaces));
  return lowRows(rows)
    .filter((r) => !there.has(r.key))
    .map((r) => ({ id: `again ${r.key}`, name: toDisplayCase(r.name), sks: r.sks, letter: null, replaces: r.key }));
}
