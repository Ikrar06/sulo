// Sulo on the ticket of "Terkumpul": the timetable says how it stands and looks (core view/celebration.ts),
// here that becomes a pose of the flame, drawn on the canvas that play.ts moves.

import { HEART, LAND_MS, REST_MS, sulo, type SuloEye } from '@sulo/core/view/celebration';
import { embersPlace, paintEmbers } from '@/components/mascot/embers';
import { drawFlame } from '@/components/mascot/flame';
import { FOOT, REST, smooth, TALL, type Pose } from '@/components/mascot/pose';
import { BOX } from '@/components/mascot/scene';
import { loadSkins, skinsNow } from '@/components/mascot/skins';

/** The canvas in the ticket's pixels, and where the foot stands in it; the same numbers are in submit.css. */
const ROOM = { width: 300, height: 290, foot: { x: 150, y: 280 } } as const;
/** As tall on the ticket as the timetable was made for: 512 units of 0.36. */
export const DRAWN = (512 * 0.36) / TALL;
/** Its eyes travel less in the flame than they did in a face, and here the look has to be seen. */
const GAZE = 1.7;

export function poseAt(ms: number): Pose {
  const { pose, eyes } = sulo(ms);
  const amount = (form: SuloEye) => (eyes.from === form ? 1 - eyes.change : 0) + (eyes.to === form ? eyes.change : 0);
  const [star, happy, wide] = [amount('star'), amount('happy'), amount('wide')];
  // Startled ears for the jump, glad ones after it, and folded back while it hides.
  const landed = smooth(LAND_MS, LAND_MS + 300, ms);
  return {
    ...REST,
    ...pose,
    flick: pose.wave,
    ear: 1.1 * wide * (1 - landed) + 0.45 * landed,
    bright: landed,
    star,
    happy,
    round: 0.8 * wide * (1 - landed),
    eye: eyes.scale,
    shut: eyes.lid,
    spin: ms >= REST_MS ? eyes.spin : eyes.spin % 360,
    lookX: eyes.lookX * GAZE,
    lookY: eyes.lookY * (happy > 0.5 ? 0.6 : 1),
  };
}

/** The side of its box on the ticket. The embers start from the body, a little under the middle of that. */
const SIDE = BOX.size * DRAWN;
export const EMBERS_PLACE = embersPlace(SIDE, 0, HEART - 0.08 * SIDE);
/** Thrown off as it comes up again from the landing: flat, it would not hide where they start. */
const THROWN_MS = LAND_MS + 80;
export const drawLanding = (canvas: HTMLCanvasElement | null, ms: number, unit: number) => paintEmbers(canvas, SIDE, (ms - THROWN_MS) / 1000, unit);

export const readySulo = loadSkins;

/** `unit`: how many pixels of the page one of the ticket's takes. */
export function drawSulo(canvas: HTMLCanvasElement, ms: number, unit: number) {
  const c = canvas.getContext('2d');
  const skins = skinsNow();
  if (!c || !skins) return;
  const scale = unit * Math.min(3, window.devicePixelRatio || 1);
  const width = Math.round(ROOM.width * scale);
  const height = Math.round(ROOM.height * scale);
  if (canvas.width !== width || canvas.height !== height) {
    canvas.width = width;
    canvas.height = height;
  }
  c.setTransform(1, 0, 0, 1, 0, 0);
  c.clearRect(0, 0, width, height);
  const k = DRAWN * scale;
  c.setTransform(k, 0, 0, k, ROOM.foot.x * scale - FOOT.x * k, ROOM.foot.y * scale - FOOT.y * k);
  drawFlame(c, poseAt(ms), skins);
}
