// Sulo's logo of 2.0.0: the app icon and SULO (Figma 44:1161 and 44:1174). The icon is the same in
// light and dark; only the word changes, with --wordmark. The flame mascot is not a logo: it greets,
// and stands in empty pages and messages.

import { useId, type ReactNode } from 'react';

/** The icon's share of everything else: icon 10, gap 1.5, word 6. */
const GAP = 0.15;
const WORD = 0.6;
/** Beside a line of text the word is smaller and the line sits under it (Figma 77:4813). */
const LINED = { gap: 8, word: 15 };

/** `height`: the icon's, in px. `line`: a short text under the word, as in the popup. */
export function Logo({ height, line }: { height: number; line?: ReactNode }) {
  const lined = line !== undefined && line !== null;
  const mark = (
    <span role="img" aria-label="Sulo" className="flex shrink-0 items-center" style={{ color: 'var(--wordmark)' }}>
      <Word height={lined ? LINED.word : height * WORD} />
    </span>
  );
  return (
    <span className="flex min-w-0 items-center" style={{ gap: lined ? LINED.gap : height * GAP }}>
      <AppIcon size={height} />
      {lined ? (
        <span className="flex min-w-0 flex-col gap-1">
          {mark}
          {line}
        </span>
      ) : (
        mark
      )}
    </span>
  );
}

/** The app icon as drawn for large sizes. Gradients and shadows are found by id, so each one gets its own. */
export function AppIcon({ size }: { size: number }) {
  const own = useId();
  const id = (part: string) => `${own}${part}`;
  const url = (part: string) => `url(#${id(part)})`;
  return (
    <svg viewBox="0 0 1024 1024" width={size} height={size} fill="none" aria-hidden="true" focusable="false" className="shrink-0">
      <g clipPath={url('round')}>
      <path d="M1024 0H0V1024H1024V0Z" fill={url('fire')}/>
      <path d="M1024 0H0V1024H1024V0Z" fill={url('glow')}/>
      <path d="M1024 0H0V1024H1024V0Z" fill={url('ember')}/>
      <path d="M512 816C721.868 816 892 685.267 892 524C892 362.733 721.868 232 512 232C302.132 232 132 362.733 132 524C132 685.267 302.132 816 512 816Z" fill={url('face')} filter={url('face-shadow')}/>
      <path d="M450 468C450 429.34 418.66 398 380 398C341.34 398 310 429.34 310 468V580C310 618.66 341.34 650 380 650C418.66 650 450 618.66 450 580V468ZM714 468C714 429.34 682.66 398 644 398C605.34 398 574 429.34 574 468V580C574 618.66 605.34 650 644 650C682.66 650 714 618.66 714 580V468Z" fill={url('eyes')} filter={url('eyes-shadow')}/>
      <path d="M380 403C415.899 403 445 432.101 445 468V580C445 615.899 415.899 645 380 645C344.101 645 315 615.899 315 580V468C315 432.101 344.101 403 380 403ZM644 403C679.899 403 709 432.101 709 468V580C709 615.899 679.899 645 644 645C608.101 645 579 615.899 579 580V468C579 432.101 608.101 403 644 403Z" strokeWidth="10" stroke={url('rim')}/>
      </g>
      <defs>
      <filter id={id('face-shadow')} x="0" y="0" width="1024" height="1024" filterUnits="userSpaceOnUse" colorInterpolationFilters="sRGB"><feDropShadow dx="0" dy="20" stdDeviation="24" floodColor="#59050F" floodOpacity="0.4"/></filter>
      <filter id={id('eyes-shadow')} x="0" y="0" width="1024" height="1024" filterUnits="userSpaceOnUse" colorInterpolationFilters="sRGB"><feDropShadow dx="0" dy="12" stdDeviation="12" floodOpacity="0.45"/></filter>
      <linearGradient id={id('eyes')} x1="0" y1="398" x2="0" y2="650" gradientUnits="userSpaceOnUse"><stop stopColor="white" stopOpacity="0.96"/><stop offset="0.5" stopColor="white" stopOpacity="0.8"/><stop offset="1" stopColor="white" stopOpacity="0.55"/></linearGradient>
      <linearGradient id={id('rim')} x1="0" y1="398" x2="0" y2="650" gradientUnits="userSpaceOnUse"><stop stopColor="white"/><stop offset="0.5" stopColor="white" stopOpacity="0.6"/><stop offset="1" stopColor="white" stopOpacity="0.7"/></linearGradient>
      <linearGradient id={id('fire')} x1="800" y1="-20" x2="220" y2="1040" gradientUnits="userSpaceOnUse"><stop stopColor="#FFB414"/><stop offset="0.5" stopColor="#FF6A12"/><stop offset="1" stopColor="#EE1F3A"/></linearGradient>
      <radialGradient id={id('glow')} cx="0" cy="0" r="1" gradientUnits="userSpaceOnUse" gradientTransform="translate(820 80) scale(660)"><stop stopColor="#FFE95A" stopOpacity="0.95"/><stop offset="1" stopColor="#FFE95A" stopOpacity="0"/></radialGradient>
      <radialGradient id={id('ember')} cx="0" cy="0" r="1" gradientUnits="userSpaceOnUse" gradientTransform="translate(60 1000) scale(600)"><stop stopColor="#C8064A" stopOpacity="0.85"/><stop offset="1" stopColor="#C8064A" stopOpacity="0"/></radialGradient>
      <linearGradient id={id('face')} x1="0" y1="300" x2="0" y2="840" gradientUnits="userSpaceOnUse"><stop stopColor="#3A2C48"/><stop offset="1" stopColor="#07060B"/></linearGradient>
      <clipPath id={id('round')}><rect width="1024" height="1024" rx="236" fill="white"/></clipPath>
      </defs>
    </svg>
  );
}

/** SULO as outlines, not letters of a font. */
function Word({ height }: { height: number }) {
  return (
    <svg viewBox="-107.2 -32.2 214.3 64.4" height={height} fill="currentColor" fillRule="evenodd" aria-hidden="true" focusable="false">
      <path d="M-85.34 7.59C-86.59 7.32 -87.85 7.06 -89.23 6.74C-90.62 6.42 -92.13 6.03 -93.77 5.45C-95.41 4.86 -97.18 4.06 -98.91 2.91C-100.63 1.75 -102.31 0.22 -103.63 -1.62C-104.96 -3.45 -105.94 -5.56 -106.49 -7.76C-107.03 -9.97 -107.14 -12.29 -106.82 -14.53C-106.5 -16.78 -105.73 -18.94 -104.66 -20.84C-103.59 -22.74 -102.22 -24.37 -100.73 -25.73C-99.25 -27.09 -97.63 -28.17 -95.99 -29.04C-94.35 -29.91 -92.67 -30.56 -90.95 -31.06C-89.23 -31.55 -87.46 -31.87 -85.68 -32.01C-83.9 -32.16 -82.1 -32.12 -80.32 -31.92C-78.55 -31.7 -76.79 -31.32 -75.09 -30.77C-73.39 -30.21 -71.75 -29.49 -70.19 -28.61C-68.63 -27.74 -67.16 -26.71 -65.8 -25.54C-64.44 -24.37 -63.2 -23.07 -62.1 -21.67C-60.86 -20.04 -60.31 -18 -60.57 -15.97C-60.82 -13.94 -61.87 -12.1 -63.48 -10.84C-65.1 -9.58 -67.14 -9.01 -69.17 -9.25C-71.2 -9.48 -73.05 -10.52 -74.33 -12.12C-74.8 -12.72 -75.33 -13.28 -75.91 -13.77C-76.49 -14.27 -77.13 -14.72 -77.79 -15.09C-78.46 -15.47 -79.16 -15.78 -79.89 -16.01C-80.62 -16.25 -81.37 -16.42 -82.14 -16.5C-82.9 -16.6 -83.67 -16.61 -84.43 -16.55C-85.19 -16.49 -85.95 -16.35 -86.69 -16.14C-87.42 -15.93 -88.14 -15.64 -88.75 -15.32C-89.37 -14.99 -89.89 -14.63 -90.28 -14.27C-90.68 -13.9 -90.96 -13.54 -91.15 -13.22C-91.33 -12.89 -91.42 -12.6 -91.47 -12.32C-91.51 -12.04 -91.49 -11.75 -91.42 -11.48C-91.36 -11.21 -91.24 -10.95 -91.07 -10.72C-90.9 -10.49 -90.67 -10.25 -90.28 -9.99C-89.88 -9.72 -89.32 -9.44 -88.55 -9.16C-87.78 -8.89 -86.82 -8.63 -85.71 -8.37C-84.61 -8.11 -83.37 -7.85 -82.12 -7.59C-80.87 -7.32 -79.61 -7.06 -78.23 -6.74C-76.84 -6.42 -75.33 -6.03 -73.69 -5.45C-72.05 -4.86 -70.28 -4.06 -68.55 -2.91C-66.83 -1.75 -65.15 -0.22 -63.83 1.62C-62.5 3.45 -61.52 5.56 -60.97 7.76C-60.43 9.97 -60.32 12.29 -60.64 14.53C-60.96 16.78 -61.73 18.94 -62.8 20.84C-63.87 22.74 -65.24 24.37 -66.73 25.73C-68.22 27.09 -69.83 28.17 -71.47 29.04C-73.11 29.91 -74.79 30.56 -76.51 31.06C-78.23 31.55 -80 31.87 -81.78 32.01C-83.56 32.16 -85.36 32.12 -87.14 31.92C-88.91 31.7 -90.67 31.32 -92.37 30.77C-94.07 30.21 -95.71 29.49 -97.27 28.61C-98.83 27.74 -100.3 26.71 -101.66 25.54C-103.02 24.37 -104.26 23.07 -105.36 21.67C-106.6 20.04 -107.15 18 -106.89 15.97C-106.64 13.94 -105.59 12.1 -103.98 10.84C-102.36 9.58 -100.32 9.01 -98.29 9.25C-96.26 9.48 -94.41 10.52 -93.13 12.12C-92.66 12.72 -92.13 13.28 -91.55 13.77C-90.97 14.27 -90.33 14.72 -89.67 15.09C-89 15.47 -88.3 15.78 -87.57 16.01C-86.84 16.25 -86.09 16.42 -85.32 16.5C-84.56 16.6 -83.79 16.61 -83.03 16.55C-82.27 16.49 -81.51 16.35 -80.77 16.14C-80.04 15.93 -79.32 15.64 -78.71 15.32C-78.09 14.99 -77.57 14.63 -77.18 14.27C-76.78 13.9 -76.5 13.54 -76.31 13.22C-76.13 12.89 -76.04 12.6 -75.99 12.32C-75.95 12.04 -75.97 11.75 -76.04 11.48C-76.1 11.21 -76.22 10.95 -76.39 10.72C-76.56 10.49 -76.79 10.25 -77.18 9.99C-77.58 9.72 -78.14 9.44 -78.91 9.16C-79.68 8.89 -80.64 8.63 -81.75 8.37C-82.85 8.11 -84.09 7.85 -85.34 7.59Z" />
      <path d="M-56.71 -23C-56.71 -25.42 -55.75 -27.73 -54.05 -29.44C-52.34 -31.14 -50.03 -32.1 -47.62 -32.1C-45.21 -32.1 -42.89 -31.14 -41.19 -29.44C-39.48 -27.73 -38.52 -25.42 -38.52 -23C-38.52 -13.82 -38.52 -4.64 -38.52 4.55C-38.52 7.03 -37.54 9.41 -35.78 11.17C-34.02 12.92 -31.64 13.91 -29.16 13.91C-26.68 13.91 -24.3 12.92 -22.54 11.17C-20.78 9.41 -19.8 7.03 -19.8 4.55C-19.8 -4.64 -19.8 -13.82 -19.8 -23C-19.8 -25.42 -18.84 -27.73 -17.13 -29.44C-15.43 -31.14 -13.11 -32.1 -10.7 -32.1C-8.29 -32.1 -5.98 -31.14 -4.27 -29.44C-2.57 -27.73 -1.61 -25.42 -1.61 -23C-1.61 -13.82 -1.61 -4.64 -1.61 4.55C-1.61 11.85 -4.51 18.86 -9.68 24.03C-14.84 29.2 -21.85 32.1 -29.16 32.1C-36.47 32.1 -43.48 29.2 -48.64 24.03C-53.81 18.86 -56.71 11.85 -56.71 4.55C-56.71 -4.64 -56.71 -13.82 -56.71 -23Z" />
      <path d="M2.14 -23C2.14 -25.42 3.1 -27.73 4.81 -29.44C6.51 -31.14 8.83 -32.1 11.24 -32.1C13.65 -32.1 15.96 -31.14 17.67 -29.44C19.37 -27.73 20.33 -25.42 20.33 -23C20.33 -11.77 20.33 -0.53 20.33 10.7C20.33 11.55 20.67 12.37 21.27 12.97C21.87 13.57 22.69 13.91 23.54 13.91C27.11 13.91 30.68 13.91 34.24 13.91C36.65 13.91 38.97 14.87 40.67 16.57C42.38 18.28 43.34 20.59 43.34 23.01C43.34 25.42 42.38 27.73 40.67 29.44C38.97 31.14 36.65 32.1 34.24 32.1C27.29 32.1 20.33 32.1 13.38 32.1C10.4 32.1 7.54 30.92 5.43 28.81C3.33 26.7 2.14 23.84 2.14 20.87C2.14 6.24 2.14 -8.38 2.14 -23Z" />
      <path d="M42.8 0C42.8 -8.51 46.18 -16.68 52.2 -22.7C58.22 -28.72 66.39 -32.1 74.9 -32.1C83.41 -32.1 91.58 -28.72 97.6 -22.7C103.62 -16.68 107 -8.51 107 0C107 8.51 103.62 16.68 97.6 22.7C91.58 28.72 83.41 32.1 74.9 32.1C66.39 32.1 58.22 28.72 52.2 22.7C46.18 16.68 42.8 8.51 42.8 0ZM60.99 0C60.99 3.69 62.46 7.23 65.06 9.84C67.67 12.44 71.21 13.91 74.9 13.91C78.59 13.91 82.13 12.44 84.74 9.84C87.34 7.23 88.81 3.69 88.81 0C88.81 -3.69 87.34 -7.23 84.74 -9.84C82.13 -12.44 78.59 -13.91 74.9 -13.91C71.21 -13.91 67.67 -12.44 65.06 -9.84C62.46 -7.23 60.99 -3.69 60.99 0Z" />
    </svg>
  );
}
