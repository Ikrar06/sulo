// The rings and the attendance bar fill once each time the dashboard is opened, not at every visit to the page.

import { useEffect, useState } from 'react';
import { lessMotion } from '@/components/kit/motion';

const filled = new Set<string>();

/** True for the first `what` that is on screen since the dashboard was opened; `ready` once there is something to fill. */
export function useFillOnce(what: 'rings' | 'bar', ready: boolean): boolean {
  const [fills] = useState(() => !filled.has(what) && !lessMotion());
  useEffect(() => {
    if (ready) filled.add(what);
  }, [ready, what]);
  return fills;
}
