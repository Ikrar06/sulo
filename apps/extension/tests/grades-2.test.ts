// "Nilai" 2.0.0: averages in hundredths, the axis, what stays covered, and the simulation. Made-up data only.

import { describe, expect, it } from 'vitest';
import { gradeWords } from '@sulo/core/i18n/ext2-grades';
import { readTranscript } from '@sulo/core/grades/transcript';
import type { Snapshots } from '@sulo/core/neosia/store';
import { averageOf, axisOf, enrolledTries, gradesPage, repeatable, simulate } from '@sulo/core/view/grades-page';

const row = (code: string, letter: string | null, semester: number | null, more: object = {}) => ({ kode_mata_kuliah: code, nama_mata_kuliah: `KULIAH ${code}`, sks: 3, nilai_huruf: letter, id_semester: semester, is_used: true, is_alih_kredit: false, is_manual: false, ...more });
const kelas = (kode: string, sks = 3, is_batal = false) => ({ is_batal, sks, mata_kuliah: { kode, nama_resmi: `KULIAH ${kode}` } });

function snapshots({ transkrip, ipk = null, kelas_kuliahs = [], term = '20251' }: { transkrip?: object[]; ipk?: number | null; kelas_kuliahs?: object[]; term?: string }): Snapshots {
  const data = {
    ...(transkrip ? { getTranskripMahasiswa: { transkrip } } : {}),
    'mahasiswa/semester': { semesters: [{ id: 47, kode: '20241', jenis: 'GANJIL', tahun_ajaran: '2024/2025' }, { id: 48, kode: '20242', jenis: 'Genap', tahun_ajaran: '2024/2025' }] },
    dashboard: { indeks_prestasi: { ipk, jumlah_sks_dilulusi: null }, masa_studi: { maksimal: 14, sisa: 12 } },
    belanja_krs: { kartu_rencana_studi: { prodi_semester: { semester: { kode: term } }, kelas_kuliahs } },
  };
  return Object.fromEntries(Object.entries(data).map(([endpoint, d]) => [endpoint, { endpoint, v: 2, data: d, changedAt: 1, seenAt: 1, unknownShapeAt: null }])) as unknown as Snapshots;
}

const TWO = [row('A1', 'A', 47), row('A2', 'C', 47), row('B1', 'E', 48, { is_used: false }), row('B2', 'B', 48), row('B3', 'D', 48), row('X', 'A-', null, { is_alih_kredit: true })];

describe('averages', () => {
  it('rounds once, half up, without losing a hundredth on the way', () => {
    // 3,545 exactly: a sum in floating point would fall just under it.
    expect(averageOf([{ sks: 91, letter: 'A' }, { sks: 0, letter: 'E' }, { sks: 91, letter: 'B' }, { sks: 9, letter: 'A' }, { sks: 9, letter: 'B' }])).toBe(350);
    expect(averageOf([{ sks: 109, letter: 'A' }, { sks: 91, letter: 'B' }])).toBe(355);
  });
  it('leaves out letters off the scale and says null without any', () => {
    expect(averageOf([{ sks: 3, letter: 'T' }, { sks: 2, letter: 'B+' }])).toBe(350);
    expect(averageOf([{ sks: 3, letter: null }])).toBeNull();
  });
});

describe('the axis', () => {
  it('has three lines, tight around the values', () => {
    expect(axisOf([342, 348, 354]).lines).toEqual([340, 350, 360]);
    expect(axisOf([400, 400]).lines).toEqual([380, 390, 400]);
    expect(axisOf([0, 390]).lines).toEqual([0, 200, 400]);
    expect(axisOf([]).lines).toEqual([380, 390, 400]);
  });
  it('is written short where every line allows it', () => {
    expect(gradeWords('id').axis([340, 350, 360])).toEqual(['3,4', '3,5', '3,6']);
    expect(gradeWords('en').axis([325, 350, 375])).toEqual(['3.25', '3.50', '3.75']);
  });
});

describe('the page', () => {
  it('gives each semester its own average and the IPK up to it', () => {
    const page = gradesPage(snapshots({ transkrip: TWO, ipk: 2.69 }), true);
    expect(page.semesters.map((s) => [s.n, s.sks, s.ips, s.ipk])).toEqual([[1, 6, 300, 300], [2, 9, 133, 250]]);
    expect(page.semesters[0]!.term).toEqual({ jenis: 'Ganjil', year: '2024/2025' });
    expect(page.semesters[1]!.courses[0]!.notes).toEqual(['notCounted']);
    expect(page.loose.map((c) => [c.name, c.letter, c.notes])).toEqual([['Kuliah X', 'A-', ['transfer']]]);
    expect(page.improvable!.map((c) => [c.letter, c.semester])).toEqual([['D', 2], ['C', 1]]);
    expect(page.left).toEqual({ semesters: 12, now: 3, most: 14 });
  });
  it("shows NEOSIA's own IPK and says when the line ends elsewhere", () => {
    expect(gradesPage(snapshots({ transkrip: TWO, ipk: 2.76 }), true)).toMatchObject({ ipk: 276, differs: false });
    expect(gradesPage(snapshots({ transkrip: TWO, ipk: 2.9 }), true)).toMatchObject({ ipk: 290, differs: true });
    expect(gradesPage(snapshots({ transkrip: TWO }), true)).toMatchObject({ ipk: 275, differs: false });
  });
  it('carries no grade at all while covered, credits stay', () => {
    const page = gradesPage(snapshots({ transkrip: TWO, ipk: 3.9 }), false);
    expect(page).toMatchObject({ ipk: null, differs: false, improvable: null });
    expect([...page.semesters.flatMap((s) => [s.ips, s.ipk, ...s.courses.map((c) => c.letter)]), ...page.loose.map((c) => c.letter)].every((v) => v === null)).toBe(true);
    expect(page.semesters.map((s) => s.sks)).toEqual([6, 9]);
    expect(page.passed).toBe(15);
  });
  it('tells a transcript never read from an empty one', () => {
    expect(gradesPage(snapshots({}), true).at).toBeNull();
    expect(gradesPage(snapshots({ transkrip: [] }), true)).toMatchObject({ at: 1, semesters: [], ipk: null });
  });
});

describe('the simulation', () => {
  const rows = readTranscript({ transkrip: TWO });
  it("starts from this semester's courses without a letter, cancelled ones left out", () => {
    const tries = enrolledTries(snapshots({ transkrip: TWO, kelas_kuliahs: [kelas('N1'), kelas('N2', 2, true), kelas('N1'), kelas('N3', 0)] }));
    expect(tries).toEqual([{ id: 'krs N1', name: 'Kuliah N1', sks: 3, letter: null, replaces: null }]);
    expect(simulate(rows, tries)).toEqual({ now: 275, then: null });
  });
  it('a course taken again stands for its old line, only once a letter is chosen', () => {
    const [again] = enrolledTries(snapshots({ transkrip: TWO, kelas_kuliahs: [kelas('B3')] }));
    expect(again!.replaces).toBe('B3|48');
    expect(simulate(rows, [again!]).then).toBeNull();
    expect(simulate(rows, [{ ...again!, letter: 'A' }]).then).toBe(335 + 0);
  });
  it('leaves out what this same semester was already graded for', () => {
    expect(enrolledTries(snapshots({ transkrip: TWO, term: '20242', kelas_kuliahs: [kelas('B3'), kelas('N1')] })).map((t) => t.id)).toEqual(['krs N1']);
  });
  it('offers C and below to try again, but not twice', () => {
    const offered = repeatable(rows, []);
    expect(offered.map((t) => t.replaces)).toEqual(['B3|48', 'A2|47']);
    expect(repeatable(rows, [offered[0]!]).map((t) => t.replaces)).toEqual(['A2|47']);
  });
});
