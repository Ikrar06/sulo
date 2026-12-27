// "Kesiapan KRS" on Hari ini while the KRS is open. High-risk data: always with the date NEOSIA was
// last read and where to confirm it (project rule 16). Sulo fills in nothing.

import type { ReactNode } from 'react';
import { CheckIcon } from '@/components/kit/icons';
import { Section } from '@/components/kit/Section';
import { NEOSIA_HOME, NEOSIA_KHS, NEOSIA_KRS } from '@sulo/core/links';
import { advisorName, krsSemester, krsStatus, paymentPaid, sksQuota, surveyFilled } from '@sulo/core/neosia/view';
import type { Snapshots } from '@sulo/core/neosia/store';
import { Private, usePrivacy } from '@sulo/ui/private';
import { useToday } from './words';

/** done: a green check; todo: an orange ring; else a quiet gray circle. */
type State = 'done' | 'todo' | 'open';

export function Krs({ snapshots, dataDate }: { snapshots: Snapshots; dataDate: string | null }) {
  const { w } = useToday();
  const k = w.krs;
  const masked = usePrivacy();
  const paid = paymentPaid(snapshots);
  const filled = surveyFilled(snapshots);
  const quota = sksQuota(snapshots);
  const status = krsStatus(snapshots);
  const advisor = advisorName(snapshots);
  const { tahunAjaran, jenis } = krsSemester(snapshots);
  const semester = tahunAjaran && jenis ? `Semester ${jenis.charAt(0).toUpperCase()}${jenis.slice(1).toLowerCase()} ${tahunAjaran}` : null;
  const taken = quota?.max != null && quota.available !== null ? quota.max - quota.available : 0;

  return (
    <Section title={k.title} aside={dataDate ? k.dataAt(dataDate) : null}>
      <ul className="mt-3">
        <Item state={paid === null ? 'open' : paid ? 'done' : 'todo'} title={paid === null ? k.paidUnknown : paid ? k.paid : k.unpaid} line={semester} check={paid === null ? NEOSIA_HOME : null} />
        <Item state={filled === null ? 'open' : filled ? 'done' : 'todo'} title={k.survey} line={filled ? k.surveyDone : w.card.surveyWhy} value={filled === false ? k.notFilled : null} check={filled === null ? NEOSIA_KHS : null} />
        <Item state={quota?.max == null ? 'open' : 'done'} title={quota?.max == null || masked ? k.quotaUnknown : k.quota(quota.max)} line={quota?.max == null ? null : taken > 0 ? <Private>{w.study.quotaTaken(taken)}</Private> : w.study.quotaNone} check={quota?.max == null ? NEOSIA_KRS : null} />
        <Item state="open" title={k.approval} line={<Private>{status === 'submitted' ? k.approvalWaiting(advisor) : k.approvalAfter(advisor)}</Private>} />
      </ul>
      <p className="mt-2 text-[14.5px] leading-[18px] text-muted-foreground">{k.note}</p>
    </Section>
  );
}

function Item({ state, title, line, value = null, check = null }: { state: State; title: string; line: ReactNode; value?: string | null; /** Not known yet: the NEOSIA page that tells. */ check?: string | null }) {
  const { w } = useToday();
  return (
    <li className="today-row">
      <span className="today-state" data-state={state} role={state === 'open' ? undefined : 'img'} aria-label={state === 'done' ? w.krs.ok : state === 'todo' ? w.krs.todo : undefined}>
        {state === 'done' && <CheckIcon width={16} height={16} />}
      </span>
      <div className="today-row-main">
        <div className="min-w-0 flex-1">
          <p className="truncate text-[16.5px] leading-5 font-semibold tracking-[-0.2px]">{title}</p>
          {line && <p className="mt-0.5 truncate text-[14.5px] leading-[18px] text-muted-foreground">{line}</p>}
        </div>
        {value && (
          <span className="today-row-time" data-tone="soon">
            {value}
          </span>
        )}
        {check && (
          <a href={check} target="_blank" rel="noopener noreferrer" className="shrink-0 rounded text-[15px] leading-[18px] text-blue outline-none hover:underline focus-ring:ring-2 focus-ring:ring-focus">
            {w.krs.check}
          </a>
        )}
      </div>
    </li>
  );
}
