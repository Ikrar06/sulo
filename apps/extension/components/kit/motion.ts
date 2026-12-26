// The few moves of 2.0.0 that CSS alone cannot tell apart (docs: "Gerak"). Each one answers a press or
// marks something that has arrived; none of them runs where less motion is asked for.

import { useRef } from 'react';

/** Asked for by the device, or by "Gerakan" in "Kamu" (lib/ui/theme.ts). */
export const lessMotion = (): boolean => typeof matchMedia !== 'function' || matchMedia('(prefers-reduced-motion: reduce)').matches || document.documentElement.dataset.motion === 'less';

/** The class for what takes the place of a skeleton: it fades in, and only where a skeleton was seen before it. */
export function useArrived(loading: boolean): string | undefined {
  const waited = useRef(false);
  if (loading) waited.current = true;
  return !loading && waited.current ? 'kit-arrived' : undefined;
}
