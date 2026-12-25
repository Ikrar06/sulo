// Kabar while the very first check runs: the page's own shape, with nothing invented in it.

import { Bone } from '@/components/kit/Bone';

/** Heading, then each row's title and line; the first group is the unread one. */
const GROUPS: readonly { head: number; rows: readonly (readonly [number, number])[] }[] = [
  { head: 53, rows: [[176, 146], [192, 120], [173, 109]] },
  { head: 66, rows: [[218, 262], [207, 245], [197, 115]] },
  { head: 79, rows: [[156, 109]] },
];

export function NewsLoading() {
  return (
    <div aria-hidden="true">
      {GROUPS.map(({ head, rows }, i) => (
        <div key={head} className="news-group">
          <Bone w={head} h={12} mt={4} />
          <div className="mt-1">
            {rows.map(([title, line]) => (
              <div key={title} className="news-row">
                <Bone w={46} h={42} radius={13} />
                <span className="grid flex-1 gap-2">
                  <Bone w={title} h={12} />
                  <Bone w={line} h={10} />
                </span>
                <Bone w={32} h={10} />
                {i === 0 ? <Bone w={10} h={10} radius={5} /> : <span className="w-2.5" />}
              </div>
            ))}
          </div>
        </div>
      ))}
    </div>
  );
}
