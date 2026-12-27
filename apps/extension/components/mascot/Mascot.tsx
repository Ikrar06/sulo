// Sulo on a page. It lives while it is seen; small, or asked for less motion, it stands still.

import { useContext, useEffect, useRef, type CSSProperties } from 'react';
import type { MascotMood } from '@sulo/core/dashboard/mascot-mood';
import { MascotScopeContext } from '@sulo/ui/mascot/context';
import { drawEmbers, isBursting, REACH } from './embers';
import { Life, still as stillMoment, type Moment } from './life';
import { BLEED, BOX, drawScene } from './scene';
import { loadSkins, skinsNow } from './skins';
import type { Skins } from './flame';

export interface MascotProps {
  mood: MascotMood;
  /** Side of its box in px; it is 85% as tall. Leaps and embers go past the box. */
  size: number;
  /** Its eyes follow a mouse that comes near. */
  followCursor?: boolean;
  /** Stands still whatever the settings say. */
  motionless?: boolean;
  /** Stars around it, and the z of a sleeper. */
  effects?: boolean;
  /** Each new number is one cheer, also the one it is mounted with; null for none. */
  cheer?: number | null;
  className?: string;
}

/** Below this it is a still drawing. */
const LIVES_FROM = 32;
const CALM_FRAME_MS = 1000 / 31;
const NEAR_PX = 420;

const lessMotion = () => typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;

/** Fits the canvas to the screen's pixels and draws one moment. */
function paint(canvas: HTMLCanvasElement, size: number, moment: Moment, skins: Skins, effects: boolean) {
  const c = canvas.getContext('2d');
  if (!c) return;
  const dpr = Math.min(3, window.devicePixelRatio || 1);
  const width = Math.round(size * (1 + 2 * BLEED.side) * dpr);
  const height = Math.round(size * (1 + BLEED.top + BLEED.bottom) * dpr);
  if (canvas.width !== width || canvas.height !== height) {
    canvas.width = width;
    canvas.height = height;
  }
  const unit = (size * dpr) / BOX.size;
  c.setTransform(1, 0, 0, 1, 0, 0);
  c.clearRect(0, 0, width, height);
  c.setTransform(unit, 0, 0, unit, size * BLEED.side * dpr - BOX.x * unit, size * BLEED.top * dpr - BOX.y * unit);
  drawScene(c, moment, skins, effects);
}

/** The embers have a wide canvas of their own, there only while they fly. */
function paintEmbers(canvas: HTMLCanvasElement | null, size: number, seconds: number) {
  if (!canvas) return;
  const flying = isBursting(seconds);
  if (!flying && canvas.hidden) return;
  canvas.hidden = !flying;
  const dpr = flying ? Math.min(2, window.devicePixelRatio || 1) : 0;
  const width = Math.round(size * 2 * REACH.side * dpr);
  const height = Math.round(size * (REACH.top + REACH.bottom) * dpr);
  if (canvas.width !== width || canvas.height !== height) {
    canvas.width = width;
    canvas.height = height;
  }
  const c = canvas.getContext('2d');
  if (!c || !flying) return;
  c.setTransform(1, 0, 0, 1, 0, 0);
  c.clearRect(0, 0, width, height);
  c.setTransform(dpr, 0, 0, dpr, size * REACH.side * dpr, size * REACH.top * dpr);
  drawEmbers(c, seconds, size);
}

export function Mascot({ mood, size, followCursor = false, motionless = false, effects = true, cheer = null, className }: MascotProps) {
  const scope = useContext(MascotScopeContext);
  const canvas = useRef<HTMLCanvasElement>(null);
  const embers = useRef<HTMLCanvasElement>(null);
  const life = useRef<Life | null>(null);
  const cheered = useRef<number | null>(null);
  const still = motionless || scope.lite === true || size < LIVES_FROM || lessMotion();

  useEffect(() => {
    const el = canvas.current;
    if (!el || !still) return;
    let gone = false;
    const show = (skins: Skins) => void (gone || paint(el, size, stillMoment(mood), skins, effects));
    const ready = skinsNow();
    if (ready) show(ready);
    else void loadSkins().then(show, () => undefined);
    return () => {
      gone = true;
    };
  }, [still, mood, size, effects]);

  useEffect(() => {
    const el = canvas.current;
    if (!el || still || scope.paused) return;
    const being = (life.current ??= new Life(mood));
    let skins = skinsNow();
    let frame = 0;
    let last = 0;
    let seen = true;
    let gone = false;
    const run = (at: number) => {
      frame = requestAnimationFrame(run);
      if (!skins) return;
      // Calm, half the frames are enough.
      if (!being.lively && at - last < CALM_FRAME_MS) return;
      const dt = last === 0 ? 0 : Math.min(0.05, (at - last) / 1000);
      last = at;
      const moment = being.step(dt);
      paint(el, size, moment, skins, effects);
      paintEmbers(embers.current, size, moment.pose.burst);
    };
    const follow = () => {
      cancelAnimationFrame(frame);
      frame = 0;
      last = 0;
      if (seen && !gone && document.visibilityState !== 'hidden') frame = requestAnimationFrame(run);
    };
    const io = new IntersectionObserver((entries) => {
      seen = entries.at(-1)!.isIntersecting;
      follow();
    });
    io.observe(el);
    document.addEventListener('visibilitychange', follow);
    if (skins) paint(el, size, being.step(0), skins, effects);
    else
      void loadSkins().then(
        (loaded) => {
          if (gone) return;
          skins = loaded;
          paint(el, size, being.step(0), loaded, effects);
        },
        () => undefined,
      );
    follow();
    return () => {
      gone = true;
      cancelAnimationFrame(frame);
      io.disconnect();
      document.removeEventListener('visibilitychange', follow);
    };
    // The expression reaches it below, without starting again.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [still, scope.paused, size, effects]);

  useEffect(() => life.current?.setMood(mood), [mood, still]);
  useEffect(() => {
    if (cheer === null || cheer === cheered.current) return;
    cheered.current = cheer;
    life.current?.cheer();
  }, [cheer, still]);

  useEffect(() => {
    if (!followCursor || still || !matchMedia('(pointer: fine)').matches) return;
    const move = (e: PointerEvent) => {
      const box = canvas.current?.getBoundingClientRect();
      if (!box) return;
      const x = e.clientX - box.x - box.width / 2;
      const y = e.clientY - box.y - box.height / 2;
      const far = Math.hypot(x, y);
      life.current?.look(far > NEAR_PX || far < 1 ? null : { x: (x / far) * Math.min(1, far / 90), y: (y / far) * Math.min(1, far / 90) });
    };
    window.addEventListener('pointermove', move, { passive: true });
    return () => {
      window.removeEventListener('pointermove', move);
      life.current?.look(null);
    };
  }, [followCursor, still]);

  const box: CSSProperties = { position: 'relative', display: 'block', flexShrink: 0, width: size, height: size };
  const drawing: CSSProperties = {
    position: 'absolute',
    top: -size * BLEED.top,
    left: -size * BLEED.side,
    width: size * (1 + 2 * BLEED.side),
    height: size * (1 + BLEED.top + BLEED.bottom),
    maxWidth: 'none',
    pointerEvents: 'none',
  };
  const around: CSSProperties = {
    position: 'absolute',
    top: size * (0.5 - REACH.top),
    left: size * (0.5 - REACH.side),
    width: size * 2 * REACH.side,
    height: size * (REACH.top + REACH.bottom),
    maxWidth: 'none',
    pointerEvents: 'none',
  };
  return (
    <span className={className} style={box} data-mascot={mood} aria-hidden="true">
      {effects && !still && <canvas ref={embers} style={around} hidden />}
      <canvas ref={canvas} style={drawing} />
    </span>
  );
}
