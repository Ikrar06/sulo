// The pictures of a notification: Sulo as it feels about it, under the sky of the hour, and for one
// deadline or a grade a wide card. Drawn here from what comes with the extension, in the service worker;
// nothing is fetched from outside. A Mac shows no wide pictures, so there it has only the small one.

import afternoon from '@/assets/sky/popup-afternoon.webp';
import morning from '@/assets/sky/popup-morning.webp';
import night from '@/assets/sky/popup-night.webp';
import noon from '@/assets/sky/popup-noon.webp';
import instrumentSans from '@/assets/fonts/instrument-sans/instrument-sans-latin-500-700.woff2';
import { drawFlame, type Skins } from '@/components/mascot/flame';
import { still } from '@/components/mascot/life';
import { FOOT, TALL } from '@/components/mascot/pose';
import { loadSkins } from '@/components/mascot/skins';
import { isDarkSky, skyMood } from '@sulo/core/dashboard/sky-mood';
import type { MascotMood } from '@sulo/core/dashboard/mascot-mood';
import type { UnixSeconds } from '@sulo/core/types';
import type { NoticeLook } from '@sulo/core/view/notice-text';

/** A notification has its own light, so its skies are never the dimmed ones. */
const SKIES = { morning, noon, afternoon, night };
type Sky = keyof typeof SKIES;
const skyAt = (at: UnixSeconds, timeZone: string) => skyMood(at, timeZone, false) as Sky;

const ICON = 192;
const CARD = { width: 720, height: 360 } as const;
const INK = { day: '#0F2547', night: '#F1F5FE' } as const;
const FONT = 'Sulo Sans';

type Pen = OffscreenCanvasRenderingContext2D;

async function pictureOf(width: number, height: number, draw: (c: Pen) => void): Promise<string> {
  const canvas = new OffscreenCanvas(width, height);
  draw(canvas.getContext('2d')!);
  const blob = await canvas.convertToBlob({ type: 'image/png' });
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let text = '';
  for (let i = 0; i < bytes.length; i += 0x8000) text += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return `data:image/png;base64,${btoa(text)}`;
}

const loadSky = async (sky: Sky) => createImageBitmap(await (await fetch(SKIES[sky])).blob());

/** Fills the picture from the sky's lower middle, where its clouds are. */
function fill(c: Pen, sky: ImageBitmap, width: number, height: number) {
  const scale = Math.max(width / sky.width, height / sky.height);
  const w = width / scale;
  const h = height / scale;
  c.drawImage(sky, (sky.width - w) / 2, sky.height - h, w, h, 0, 0, width, height);
}

/** Sulo, `tall` pixels when it stands straight, its foot at a point. */
function stand(c: Pen, mood: MascotMood, skins: Skins, x: number, y: number, tall: number) {
  const scale = tall / TALL;
  c.save();
  c.translate(x - FOOT.x * scale, y - FOOT.y * scale);
  c.scale(scale, scale);
  drawFlame(c, still(mood).pose, skins);
  c.restore();
}

let font: Promise<void> | null = null;
function loadFont(): Promise<void> {
  font ??= (async () => {
    const face = new FontFace(FONT, await (await fetch(instrumentSans)).arrayBuffer(), { weight: '500 700' });
    (globalThis as unknown as { fonts: FontFaceSet }).fonts.add(await face.load());
  })().catch(() => {
    // The system's own letters then.
    font = null;
  });
  return font;
}

/** `wide`: this system shows a wide picture under the words. */
export async function noticePictures({ mood, card }: NoticeLook, now: UnixSeconds, timeZone: string, wide: boolean): Promise<{ icon: string; card: string | null }> {
  const [skins, sky] = await Promise.all([loadSkins(), loadSky(skyAt(now, timeZone))]);
  const icon = await pictureOf(ICON, ICON, (c) => {
    c.beginPath();
    c.roundRect(0, 0, ICON, ICON, ICON * 0.225);
    c.clip();
    fill(c, sky, ICON, ICON);
    stand(c, mood, skins, ICON / 2, ICON * 1.03, ICON * 0.97);
  });
  if (!wide || card === null) return { icon, card: null };

  const { width, height } = CARD;
  if (card === 'glad') {
    const day = await loadSky('noon');
    return { icon, card: await pictureOf(width, height, (c) => (fill(c, day, width, height), stand(c, 'happy', skins, width / 2, height * 0.93, height * 0.8))) };
  }
  const at = skyAt(card.at, timeZone);
  const [behind] = await Promise.all([loadSky(at), loadFont()]);
  return {
    icon,
    card: await pictureOf(width, height, (c) => {
      fill(c, behind, width, height);
      stand(c, mood, skins, width * 0.78, height * 0.92, height * 0.76);
      c.fillStyle = isDarkSky(at) ? INK.night : INK.day;
      c.textBaseline = 'alphabetic';
      c.font = `700 116px "${FONT}", system-ui, sans-serif`;
      c.letterSpacing = '-5px';
      c.fillText(card.clock, 40, height - 92);
      c.font = `600 34px "${FONT}", system-ui, sans-serif`;
      c.letterSpacing = '-0.5px';
      c.fillText(card.day, 45, height - 42, width * 0.5);
    }),
  };
}
