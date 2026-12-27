// Turns the pure timetable of "Terkumpul" (core view/celebration.ts) into Web Animations: each part is
// sampled into keyframes once, and the browser plays them. Nothing here decides when anything happens.

import { ALIVE_MS, BURST, burst, DEEP, FILE_SCALE, fileSpark, filesGone, fileTaken, flyingFile, glint, isBehind, LAND_MS, LEAP_MS, REST_MS, skyShown, SPARKS, star, STARS, STREAKS, sulo, tear, TICKET_MS, ticketAbove, ticketDip, ticketTilt, windowLeft, windStreak, world, type Spark } from '@sulo/core/view/celebration';
import { drawSulo, readySulo } from './sulo-canvas';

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

type Values = Record<string, string | number>;
interface Part {
  target: Element | null;
  at: (ms: number) => Values;
  from: number;
  until: number;
  /** Sampled for every frame also once it only sways: it still hops. */
  fine?: boolean;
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
    { target: one('sulo'), fine: true, from: TICKET_MS, until: REST_MS, at: (ms) => { const s = sulo(ms); return { transform: `translateY(${n(Math.min(s.y, DEEP))}px) rotate(${n(s.tilt)}deg)`, zIndex: isBehind(ms) ? 0 : 2 }; } },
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

const timesOf = (from: number, until: number, fine = false): number[] => {
  const out: number[] = [];
  for (let ms = from; ms < until; ms += fine || ms < ALIVE_MS ? FRAME : SLOW_FRAME) out.push(ms);
  return [...out, until];
};

export interface Playing {
  /** To the landing. */
  skip: () => void;
  stop: () => void;
}

/** Runs the whole of it, or, `still`, stands at once as it ends. */
export function play(stage: Stage, still: boolean): Playing {
  const { root, unit } = stage;
  const canvas = root.querySelector<HTMLCanvasElement>('canvas[data-part="sulo"]')!;
  let body: Animation | null = null;
  const running = parts(stage).flatMap(({ target, at, from, until, only, fine }) => {
    if (!target) return [];
    const show = (ms: number): Values => (only ? { ...at(ms), visibility: 'visible' } : at(ms));
    if (still) return only ? [] : [target.animate([show(REST_MS), show(REST_MS)], { duration: 1, fill: 'both' })];
    const times = timesOf(from, until, fine);
    const animation = target.animate(times.map((ms) => ({ ...show(ms), offset: (ms - from) / (until - from) })), { delay: from, duration: until - from, fill: only ? 'none' : 'both' });
    if (target === canvas) body = animation;
    return [animation];
  });

  // Drawn anew in every frame: the page carries it in every frame, and a body that follows in every third looks broken.
  // Its body is drawn, not a keyframe, so it reads the time of the animation that carries it: a jump to the end takes both along.
  let frame = 0;
  let gone = false;
  const draw = () => {
    if (gone) return;
    const ms = still ? REST_MS : Math.min(REST_MS, Number((body as Animation | null)?.currentTime ?? 0));
    drawSulo(canvas, ms, unit);
    if (ms < REST_MS) frame = requestAnimationFrame(draw);
  };
  void readySulo().then(draw, () => undefined);
  return {
    skip: () => {
      for (const a of running) if (Number(a.currentTime ?? 0) < LAND_MS) a.currentTime = LAND_MS;
    },
    stop: () => {
      gone = true;
      cancelAnimationFrame(frame);
      running.forEach((a) => a.cancel());
    },
  };
}
