// Sulo's glass icons (2.0.0, Figma page "Ikon"): small pictures for what a row is about. Files, not
// components: each carries its own gradients, and as an image their ids cannot clash.
// They repeat what the words beside them say, so they are hidden from screen readers.

import activity from '@/assets/glass/kegiatan.svg?url';
import adjust from '@/assets/glass/atur.svg?url';
import about from '@/assets/glass/tentang.svg?url';
import announcement from '@/assets/glass/pengumuman.svg?url';
import attendance from '@/assets/glass/presensi.svg?url';
import calendar from '@/assets/glass/kalender.svg?url';
import feedback from '@/assets/glass/masukan.svg?url';
import fix from '@/assets/glass/perbaiki.svg?url';
import grade from '@/assets/glass/nilai.svg?url';
import help from '@/assets/glass/bantuan.svg?url';
import krs from '@/assets/glass/krs.svg?url';
import lock from '@/assets/glass/kunci.svg?url';
import material from '@/assets/glass/materi.svg?url';
import reminder from '@/assets/glass/pengingat.svg?url';
import send from '@/assets/glass/kirim.svg?url';
import simulation from '@/assets/glass/simulasi.svg?url';
import study from '@/assets/glass/studi.svg?url';
import survey from '@/assets/glass/survei.svg?url';
import task from '@/assets/glass/tugas.svg?url';
import time from '@/assets/glass/waktu.svg?url';

const FILES = { about, activity, adjust, announcement, attendance, calendar, feedback, fix, grade, help, krs, lock, material, reminder, send, simulation, study, survey, task, time } as const;
export type GlassName = keyof typeof FILES;

export function GlassIcon({ name, size = 42, className = '' }: { name: GlassName; size?: number; className?: string }) {
  return <img src={FILES[name]} width={size} height={size} alt="" aria-hidden="true" draggable={false} className={`shrink-0 ${className}`} />;
}
