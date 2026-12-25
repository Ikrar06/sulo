// "Terkumpul" (2.0.0, Figma 111:7261, and the phone's telling of it): the files leave their window for the
// sky, and SIKOLA's receipt comes back down with Sulo on it. The one place in the dashboard that makes a
// show of anything, and only once SIKOLA itself says "submitted". One click or Escape goes to its end.

import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { FileIcon, FileStack } from '@/components/kit/FileIcon';
import { ClockIcon, DoneIcon, ExternalIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import { lessMotion } from '@/components/kit/motion';
import { isDarkSky, type SkyMood } from '@sulo/core/dashboard/sky-mood';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { formatClock } from '@sulo/core/format/time';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import type { UnixSeconds } from '@sulo/core/types';
import { BURST, FLOCK_MAX, LAND_MS, REST_MS, SPARKS, STARS, STREAKS, sulo, toneOf } from '@sulo/core/view/celebration';
import { endingOf, kindOf, sizeLabel } from '@sulo/core/view/hand-in';
import { momentLabel, spanLabel } from '@sulo/core/view/task-words';
import { useI18n } from '@sulo/ui/i18n';
import { GRADIENTS, VIEW_BOX } from '@sulo/ui/mascot/shape';
import { bodyPaths } from '@sulo/ui/mascot/warp';
import { timeZone } from '../data';
import { useTaskWords } from '../tasks/words';
import { climbOf } from './climb';
import type { Sent } from './HandInWindow';
import { play, type Playing } from './play';

const STAR = 'M0 -1C.2 -.44 .44 -.2 1 0C.44 .2 .2 .44 0 1C-.2 .44 -.44 .2 -1 0C-.44 -.2 -.2 -.44 0 -1Z';
const Star = ({ part, tone }: { part: string; tone: string }) => (
  <svg className="handed-star" data-part={part} data-tone={tone} viewBox="-1 -1 2 2" width="2" height="2" aria-hidden="true">
    <path d={STAR} />
  </svg>
);
const times = (count: number) => Array.from({ length: count }, (_, i) => i);
const [BACK, FRONT] = GRADIENTS;
/** The room it is drawn for; a smaller window draws all of it smaller. */
const DRAWN = { width: 560, height: 720 };

export interface HandedInProps {
  sent: Sent;
  /** The sky of the hour it was sent in; it stays, also when the hour turns. */
  mood: SkyMood;
  url: string;
  next: TaskItem | null;
  now: UnixSeconds;
  onClose: () => void;
}

export default function HandedIn({ sent, mood, url, next, now, onClose }: HandedInProps) {
  const { m, locale } = useI18n();
  const w = submitWords(locale);
  const { w: tasks } = useTaskWords();
  const root = useRef<HTMLDialogElement>(null);
  const finish = useRef<HTMLButtonElement>(null);
  const playing = useRef<Playing | null>(null);
  const [unit] = useState(() => Math.min(1.25, Math.max(0.6, Math.min(innerHeight / DRAWN.height, innerWidth / DRAWN.width))));
  const [still] = useState(lessMotion);
  const [landed, setLanded] = useState(still);
  const { files, from } = sent;
  const flying = still ? 0 : Math.min(files.length, FLOCK_MAX);

  useLayoutEffect(() => {
    const stage = root.current!;
    stage.showModal();
    playing.current = play({ root: stage, unit, height: innerHeight, width: innerWidth, files: flying || 1, from }, still);
    const timer = window.setTimeout(() => setLanded(true), LAND_MS);
    return () => {
      window.clearTimeout(timer);
      playing.current?.stop();
      stage.close();
    };
    // Once for each receipt.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);
  useEffect(() => {
    if (landed) finish.current?.focus({ preventScroll: true });
  }, [landed]);
  const skip = () => {
    playing.current?.skip();
    setLanded(true);
  };

  const bytes = files.reduce((sum, f) => sum + f.file.size, 0);
  const size = sizeLabel(bytes, m.intl);
  const one = files.length === 1;
  const body = bodyPaths(sulo(REST_MS).pose);
  return (
    <dialog
      ref={root}
      className="handed"
      data-theme={isDarkSky(mood) ? 'dark' : undefined}
      aria-labelledby="handed-title"
      onKeyDown={(e) => {
        if (e.key !== 'Escape') return;
        // Kept from the browser, which would close it at the first press.
        e.preventDefault();
        if (landed) onClose();
        else skip();
      }}
      // Told a moment later, so it may be about a dialog that is open again.
      onClose={() => !root.current?.open && onClose()}
    >
      {from && <span className="handed-window" data-part="window" style={{ left: from.panel.x, top: from.panel.y, width: from.panel.width, height: from.panel.height }} />}
      <div className="handed-sky" data-part="sky" aria-hidden="true">
        <div className="handed-world" data-part="world">
          {climbOf(mood).map((src) => (
            <img key={src} src={src} alt="" draggable={false} />
          ))}
        </div>
        {!still && times(STREAKS).map((i) => <span key={i} className="handed-wind" data-part="wind" />)}
        <span className="handed-glint">
          <Star part="glint" tone="white" />
        </span>
      </div>

      <div className="handed-stage" style={{ zoom: unit }}>
        <div className="handed-fall" data-part="fall">
          <span className="handed-heart" aria-hidden="true">
            {times(STARS.length).map((i) => (
              <Star key={i} part="star" tone={STARS[i]!.tone} />
            ))}
            {!still && times(BURST).map((i) => <Star key={i} part="burst" tone={toneOf(i)} />)}
          </span>
          <svg className="handed-sulo" data-part="sulo" viewBox={`${VIEW_BOX.x} ${VIEW_BOX.y} ${VIEW_BOX.width} ${VIEW_BOX.height}`} aria-hidden="true">
            <defs>
              {[BACK!, FRONT!].map((g, i) => (
                <linearGradient key={i} id={`handed-g${i}`} x1={g.x1} y1={g.y1} x2={g.x2} y2={g.y2} gradientUnits="userSpaceOnUse">
                  {g.stops.map((s) => (
                    <stop key={s.offset} offset={s.offset} stopColor={s.color} />
                  ))}
                </linearGradient>
              ))}
            </defs>
            <path data-part="back" d={body.back} fill="url(#handed-g0)" />
            <path data-part="front" d={body.front} fill="url(#handed-g1)" />
            <path data-part="face" className="handed-face" d={body.face} />
            <g data-part="eyes" className="handed-eyes">
              <path data-part="eyes-shape" d="" />
            </g>
          </svg>
          <div className="handed-paper" data-part="paper">
            <div className="handed-ticket">
              <h2 id="handed-title">{w.done}</h2>
              <p className="mt-2 text-[15.5px] leading-5 text-muted-foreground">{w.received(formatClock(sent.at, timeZone, m))}</p>
              <div className="hand-file mt-5 w-full">
                <FileStack names={files.map((f) => f.name)} />
                <span className="min-w-0 flex-1 text-left">
                  <span className="block text-[15.5px] leading-[19px] font-semibold tracking-[-0.2px]">
                    <MiddleText>{one ? files[0]!.name : w.filesTogether(files.length, size)}</MiddleText>
                  </span>
                  <span className="mt-0.5 block truncate text-[14px] leading-[17px] text-muted-foreground">{one ? [kindOf(endingOf(files[0]!.name)), size].filter(Boolean).join(', ') : w.names(files.map((f) => f.name))}</span>
                </span>
                <DoneIcon className="handed-tick" width={24} height={24} />
              </div>
              {next && (
                <p className="handed-next">
                  <ClockIcon width={20} height={20} />
                  <span>
                    {w.next} {next.task.name}
                    {next.task.dueAt !== null && <>, {next.task.dueAt < now ? w.overdue(spanLabel(now - next.task.dueAt, m)) : inline(momentLabel(next.task.dueAt, now, timeZone, m, tasks))}</>}
                  </span>
                </p>
              )}
              <div className="handed-buttons">
                <a className="kit-button" data-size="medium" href={url} target="_blank" rel="noopener noreferrer">
                  {w.see}
                  <ExternalIcon />
                </a>
                <button ref={finish} type="button" className="kit-button" data-kind="main" data-size="medium" onClick={onClose}>
                  {w.finish}
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div className="handed-over" aria-hidden="true">
        <span className="handed-middle">{!still && times(SPARKS).map((i) => <Star key={i} part="spark" tone={toneOf(i)} />)}</span>
        {times(flying).map((i) => (
          <span key={i} className="handed-file" data-part="file">
            <FileIcon name={files[i]!.name} />
          </span>
        ))}
      </div>
      {/* Until the landing any click means "show me the end", never the button that happens to be under it. */}
      {!landed && <div className="handed-skip" onPointerDown={skip} />}
    </dialog>
  );
}

/** "besok 23.59" at the end of a sentence; a weekday's name keeps its capital. */
const inline = (label: string) => label.replace(', ', ' ').replace(/^(Hari ini|Besok|Today|Tomorrow)/, (day) => day.toLowerCase());
