// The calendar while the very first check runs. The days themselves are known without asking anyone, so
// only what stands on them is waited for.

import { Bone } from '@/components/kit/Bone';

const rows = (widths: readonly number[]) =>
  widths.map((width) => (
    <div key={width} className="cal-row">
      <span className="flex flex-1 items-center gap-3">
        <Bone w={12} h={12} radius={6} />
        <Bone w={42} h={12} />
        <span className="grid flex-1 gap-2">
          <Bone w={width} h={13} />
          <Bone w={width + 40} h={10} />
        </span>
      </span>
    </div>
  ));

export function PanelLoading() {
  return (
    <div aria-hidden="true">
      <Bone w={150} h={14} mt={4} />
      <div className="mt-3">{rows([112, 96, 120])}</div>
      <Bone w={84} h={14} mt={30} />
      <div className="mt-3">{rows([104, 128])}</div>
    </div>
  );
}

export function ListLoading() {
  return (
    <div aria-hidden="true">
      {[[142, 128, 163], [94, 153], [121]].map((widths) => (
        <div key={widths[0]} className="cal-list-day">
          <h3>
            <Bone w={30} h={20} mt={8} />
            <Bone w={48} h={10} mt={8} />
          </h3>
          <div className="flex-1">{rows(widths)}</div>
        </div>
      ))}
    </div>
  );
}
