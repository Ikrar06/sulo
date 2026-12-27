import { describe, expect, it } from 'vitest';
import type { Snapshots } from '@sulo/core/neosia/store';
import { isCutOff } from '@sulo/core/neosia/linked';
import { weeklyClasses } from '@sulo/core/view/class-names';

const snapshots = (nama_resmi: string, nama_singkat: string | null): Snapshots =>
  ({
    belanja_krs: {
      seenAt: 1,
      data: {
        kartu_rencana_studi: {
          kelas_kuliahs: [
            {
              nama: 'A',
              is_batal: false,
              mata_kuliah: { kode: '23D99009002', nama_resmi, nama_singkat },
              jadwal_kuliahs: [{ day_of_week: 1, start_time: '08:00', end_time: '09:40' }],
            },
          ],
        },
      },
    },
  }) as unknown as Snapshots;
const shown = (name: string, short: string | null) => weeklyClasses(snapshots(name, short), [], {}).map((m) => m.displayName);

describe('class names from NEOSIA', () => {
  it('shows the whole name when the short one is only cut off', () => {
    expect(shown('Kerja Lapangan', 'Kerja Lapang')).toEqual(['Kerja Lapangan']);
    expect(shown('Rekayasa Lalu Lintas', 'Rekayasa Lal')).toEqual(['Rekayasa Lalu Lintas']);
  });
  it('keeps a short name of its own', () => {
    expect(isCutOff('PBO', 'Pemrograman Berorientasi Objek')).toBe(false);
    expect(isCutOff('Hidrologi', 'HIDROLOGI')).toBe(false);
    expect(shown('Hidrologi', null)).toEqual(['Hidrologi']);
  });
});
