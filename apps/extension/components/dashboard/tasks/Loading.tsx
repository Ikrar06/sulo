// Tugas while the very first check runs: the page's own shape, with nothing invented in it.

import { Bone } from '@/components/kit/Bone';

const GROUPS = [[96], [90, 154], [66, 108, 128, 110]];

export function ListLoading() {
  return (
    <div aria-hidden="true">
      {GROUPS.map((rows, i) => (
        <div key={i} className="tasks-group">
          <Bone w={64} h={14} mt={4} />
          <div className="mt-2">
            {rows.map((width) => (
              <div key={width} className="tasks-row">
                <Bone w={26} h={26} radius={13} />
                <span className="grid flex-1 gap-2">
                  <Bone w={width} h={13} />
                  <Bone w={100} h={10} />
                </span>
                <Bone w={42} h={11} />
              </div>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}

export function PanelLoading() {
  return (
    <div className="tasks-detail" aria-hidden="true">
      <Bone w="78%" h={24} radius={12} mt={6} />
      <Bone w={122} h={12} mt={16} />
      <div className="tasks-figures">
        {[130, 120, 155].map((width) => (
          <span key={width} className="grid gap-2">
            <Bone w={60} h={10} />
            <Bone w={width} h={16} />
          </span>
        ))}
      </div>
      <div className="tasks-actions">
        <Bone w={200} h={48} radius={24} />
        <Bone w={200} h={48} radius={24} />
        <Bone w={48} h={48} radius={24} />
      </div>
      <div className="tasks-columns" data-two="">
        <div>
          <Bone w={90} h={13} />
          <Bone w="100%" h={56} radius={20} />
        </div>
        <div>
          <Bone w={80} h={13} />
          <Bone w={150} h={12} />
          <Bone w={120} h={12} />
          <Bone w="100%" h={84} radius={18} />
        </div>
      </div>
    </div>
  );
}
