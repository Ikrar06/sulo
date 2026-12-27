// Kuliah while the very first check runs: the page's own shape, with nothing invented in it.

import { Bone } from '@/components/kit/Bone';

export function ListLoading() {
  return (
    <div aria-hidden="true">
      <Bone w={104} h={14} mt={4} />
      <div className="mt-2">
        {[150, 118, 170, 132, 156].map((width) => (
          <div key={width} className="courses-row">
            <Bone w={42} h={42} radius={15} />
            <span className="grid flex-1 gap-2">
              <Bone w={width} h={13} />
              <Bone w={128} h={10} />
            </span>
            <Bone w={44} h={44} radius={22} />
          </div>
        ))}
      </div>
    </div>
  );
}

export function PanelLoading() {
  return (
    <div className="course-detail" aria-hidden="true">
      <Bone w="62%" h={24} radius={12} mt={6} />
      <Bone w={230} h={12} mt={14} />
      <Bone w={190} h={11} mt={10} />
      <div className="course-columns">
        <div>
          <Bone w={70} h={13} />
          {[150, 170, 140].map((width) => (
            <span key={width} className="flex items-center gap-3">
              <Bone w={36} h={42} radius={9} />
              <Bone w={width} h={12} />
            </span>
          ))}
        </div>
        <div>
          <Bone w={110} h={13} />
          <Bone w="100%" h={24} radius={8} />
          <Bone w="70%" h={11} />
        </div>
      </div>
    </div>
  );
}
