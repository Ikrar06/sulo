// Turns the pure timetable of "Terkumpul" (core view/celebration.ts) into Web Animations: each part is
// sampled into keyframes once, and the browser plays them. Nothing here decides when anything happens.

import { ALIVE_MS, BURST, burst, DEEP, FILE_SCALE, fileSpark, filesGone, fileTaken, flyingFile, glint, isBehind, LAND_MS, LEAP_MS, REST_MS, skyShown, SPARKS, star, STARS, STREAKS, sulo, tear, TICKET_MS, ticketAbove, ticketDip, ticketTilt, windowLeft, windStreak, world, type Spark, type SuloEyes } from '@sulo/core/view/celebration';
import { EYE, eyeOutline } from '@sulo/ui/mascot/eyes';
import { EYE_CENTERS, GLANCE, mapOutline, outlineToPath, type Outline, type Pt } from '@sulo/ui/mascot/shape';
import { bodyPaths, eyesTransform } from '@sulo/ui/mascot/warp';

export interface Stage {
  root: HTMLElement;
  /** Pixels for one drawn pixel of the ticket. */
  unit: number;
  height: number;
  width: number;
  files: number;
  from: { panel: DOMRect; icons: DOMRect[] } | null;
}

const FRAME = 1000 / 60;
/** Once everything has arrived it only sways, and the browser fills in between. */
const SLOW_FRAME = 1000 / 24;

const n = (v: number) => Math.round(v * 1000) / 1000;

/** The eyes in the frame's own units, as one path: their form, how far shut, turned and where they look. */
function eyesPath(eyes: SuloEyes): string {
  return EYE_CENTERS.map((center, i) => {
    const side = i === 0 ? -1 : 1;
    const from = eyeOutline(EYE[eyes.from], side);
    const form = eyes.change === 0 || eyes.from === eyes.to ? from : between(from, eyeOutline(EYE[eyes.to], side), eyes.change);
    // A star turns around its own middle, which is higher up than an eye's.
    const middle = eyes.from === 'star' ? EYE.star.dy : 0;
    const angle = (eyes.spin * -side * Math.PI) / 180;
    const cos = Math.cos(angle);
    const sin = Math.sin(angle);
    return outlineToPath(
      mapOutline(form, (p) => {
        const x = p.x * eyes.scale;
        const y = (p.y - middle) * eyes.scale;
        return { x: center.x + x * cos - y * sin + eyes.lookX * GLANCE.x, y: center.y + middle + (x * sin + y * cos) * eyes.lid + eyes.lookY * GLANCE.y };
      }),
    );
  }).join('');
}
function between(a: Outline, b: Outline, t: number): Outline {
  const mix = (p: Pt, q: Pt): Pt => ({ x: p.x + (q.x - p.x) * t, y: p.y + (q.y - p.y) * t });
  return { start: mix(a.start, b.start), segs: a.segs.map((s, i) => [mix(s[0], b.segs[i]![0]), mix(s[1], b.segs[i]![1]), mix(s[2], b.segs[i]![2])] as const) };
}

type Values = Record<string, string | number>;
interface Part {
  target: Element | null;
  at: (ms: number) => Values;
  from: number;
  until: number;
  /** Not drawn before and after. */
  only?: boolean;
}

function parts({ root, unit, height, width, files, from }: Stage): Part[] {
  const one = (name: string) => root.querySelector(`[data-part="${name}"]`);
  const all = (name: string) => [...root.querySelectorAll(`[data-part="${name}"]`)];
  const spark = (s: Spark | null, scale: number): Values => ({
    transform: s ? `translate(${n(s.x * scale)}px, ${n(s.y * scale)}px) rotate(${n(s.turn)}deg) scale(${n((s.size * scale) / 2)})` : 'scale(0)',
    opacity: s ? n(s.shown) : 0,
  });
  const count = files;
  const list: Part[] = [
    { target: one('sky'), from: 0, until: 260, at: (ms) => ({ opacity: n(skyShown(ms)) }) },
    { target: one('window'), from: 0, until: 300, at: (ms) => ({ opacity: n(windowLeft(ms)), transform: `translateY(${n((from?.panel.height ?? 0) * 0.6 * (1 - windowLeft(ms)))}px)` }) },
    { target: one('world'), from: LEAP_MS, until: TICKET_MS + 200, at: (ms) => ({ transform: `translateY(${n(-100 * world(ms))}%)` }) },
    { target: one('fall'), from: TICKET_MS - 400, until: TICKET_MS, at: (ms) => ({ transform: `translateY(${n((-ticketAbove(ms) * height) / unit)}px)` }) },
    { target: one('paper'), from: TICKET_MS - 400, until: ALIVE_MS, at: (ms) => ({ transform: `translateY(${n(ticketDip(ms))}px) rotate(${n(ticketTilt(ms))}deg)`, '--tear': n(tear(ms)) }) },
    { target: one('glint'), from: 1080, until: 1560, only: true, at: (ms) => ({ transform: `rotate(${n(glint(ms).turn)}deg) scale(${n(32 * glint(ms).shown)})` }) },
    { target: one('sulo'), from: TICKET_MS, until: REST_MS, at: (ms) => { const s = sulo(ms); return { transform: `translateY(${n(Math.min(s.y, DEEP))}px) rotate(${n(s.tilt)}deg)`, zIndex: isBehind(ms) ? 0 : 2 }; } },
    { target: one('eyes'), from: TICKET_MS, until: REST_MS, at: (ms) => ({ transform: eyesTransform(sulo(ms).pose) }) },
    { target: one('eyes-shape'), from: TICKET_MS, until: REST_MS, at: (ms) => ({ d: `path("${eyesPath(sulo(ms).eyes)}")` }) },
    ...(['back', 'front', 'face'] as const).map((layer): Part => ({ target: one(layer), from: TICKET_MS, until: REST_MS, at: (ms) => ({ d: `path("${bodyPaths(sulo(ms).pose)[layer]}")` }) })),
    ...all('star').slice(0, STARS.length).map((target, i): Part => ({ target, from: LAND_MS, until: REST_MS, at: (ms) => spark(star(i, ms), 1) })),
    ...all('burst').slice(0, BURST).map((target, i): Part => ({ target, from: LAND_MS, until: LAND_MS + 1800, only: true, at: (ms) => spark(burst(i, ms), 1) })),
    ...all('spark').slice(0, SPARKS).map((target, i): Part => ({ target, from: LEAP_MS, until: LEAP_MS + 1200, only: true, at: (ms) => spark(fileSpark(i, ms, height / unit), unit) })),
    ...all('wind').slice(0, STREAKS).map((target, i): Part => ({
      target,
      from: LEAP_MS,
      until: TICKET_MS + 260,
      only: true,
      at: (ms) => {
        const s = windStreak(i, ms);
        return { transform: `translate(${n(s.x * width)}px, ${n(s.y * height)}px) scale(${n(0.5 + s.strength)}, ${n((s.length * height) / 100)})`, opacity: n(0.85 * s.strength) };
      },
    })),
    ...all('file').map((target, i): Part => {
      const icon = from?.icons[i];
      return {
        target,
        from: 0,
        until: filesGone(count),
        only: true,
        at: (ms) => {
          const f = flyingFile(i, count, ms, height / unit);
          const there = { x: width / 2 + f.x * unit, y: f.y * unit };
          const taken = icon ? fileTaken(i, ms) : 1;
          const x = icon ? icon.x + icon.width / 2 + (there.x - icon.x - icon.width / 2) * taken : there.x;
          const y = icon ? icon.y + icon.height / 2 + (there.y - icon.y - icon.height / 2) * taken : there.y;
          const size = 1 + (FILE_SCALE * f.size * unit - 1) * taken;
          return { transform: `translate(${n(x)}px, ${n(y)}px) rotate(${n(f.tilt * taken)}deg) scale(${n(size * (1 - 0.4 * f.stretch))}, ${n(size * (1 + f.stretch))})` };
        },
      };
    }),
  ];
  return list;
}

const timesOf = (from: number, until: number): number[] => {
  const out: number[] = [];
  for (let ms = from; ms < until; ms += ms < ALIVE_MS ? FRAME : SLOW_FRAME) out.push(ms);
  return [...out, until];
};

export interface Playing {
  /** To the landing. */
  skip: () => void;
  stop: () => void;
}

/** Runs the whole of it, or, `still`, stands at once as it ends. */
export function play(stage: Stage, still: boolean): Playing {
  const running = parts(stage).flatMap(({ target, at, from, until, only }) => {
    if (!target) return [];
    const show = (ms: number): Values => (only ? { ...at(ms), visibility: 'visible' } : at(ms));
    if (still) return only ? [] : [target.animate([show(REST_MS), show(REST_MS)], { duration: 1, fill: 'both' })];
    const times = timesOf(from, until);
    return [target.animate(times.map((ms) => ({ ...show(ms), offset: (ms - from) / (until - from) })), { delay: from, duration: until - from, fill: only ? 'none' : 'both' })];
  });
  return {
    skip: () => {
      for (const a of running) if (Number(a.currentTime ?? 0) < LAND_MS) a.currentTime = LAND_MS;
    },
    stop: () => running.forEach((a) => a.cancel()),
  };
}
