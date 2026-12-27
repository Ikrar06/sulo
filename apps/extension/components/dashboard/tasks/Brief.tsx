// What the lecturer wrote about a task and the files that come with it. Asked for when the task is opened.

import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Bone } from '@/components/kit/Bone';
import { FileIcon } from '@/components/kit/FileIcon';
import { ExternalIcon } from '@/components/kit/icons';
import { MiddleText } from '@/components/kit/MiddleText';
import type { TaskDetails, TaskDetailsOutcome } from '@sulo/core/tasks/details-service';
import type { Ext2TaskWords } from '@sulo/core/i18n/ext2-tasks';

/** Going through the list with the keys or in a hurry asks for nothing. */
const SETTLE_MS = 450;

export interface BriefProps {
  cmid: number;
  url: string;
  details: TaskDetails | null;
  w: Ext2TaskWords;
  read: (cmid: number) => Promise<TaskDetailsOutcome>;
}

export function Brief({ cmid, url, details, w, read }: BriefProps) {
  const [missed, setMissed] = useState(false);
  /** Handed in while it was open: how it stands on SIKOLA is another matter now. */
  const outdated = details?.until === 0;
  useEffect(() => {
    let live = true;
    const timer = setTimeout(() => void read(cmid).then((r) => live && setMissed(r.status !== 'ok')), SETTLE_MS);
    return () => {
      live = false;
      clearTimeout(timer);
    };
    // Once for each task that is opened; the service keeps what is fresh.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [cmid, outdated]);

  return (
    <section className="tasks-brief" aria-label={w.brief} aria-busy={(!details && !missed) || undefined}>
      <div className="tasks-part">
        <h3>{w.brief}</h3>
      </div>
      {details ? (
        <Written details={details} url={url} w={w} />
      ) : missed ? (
        <p className="text-muted-foreground">{w.briefMissed}</p>
      ) : (
        <>
          <Bone w="min(100%, 420px)" h={12} mt={5} />
          <Bone w="min(70%, 280px)" h={12} mt={11} />
        </>
      )}
    </section>
  );
}

function Written({ details, url, w }: { details: TaskDetails; url: string; w: Ext2TaskWords }) {
  const box = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);
  const [long, setLong] = useState(false);
  useLayoutEffect(() => {
    const el = box.current;
    if (!el) return;
    const measure = () => setLong((was) => (el.hasAttribute('data-open') ? was : el.scrollHeight > el.clientHeight + 4));
    measure();
    const seen = new ResizeObserver(measure);
    seen.observe(el);
    return () => seen.disconnect();
  }, [details]);

  return (
    <>
      {details.text.length > 0 ? (
        <div ref={box} className="tasks-written" data-open={open || undefined}>
          {details.text.map((line, i) => (
            <p key={i}>
              {line.map((run, j) =>
                run.href ? (
                  <a key={j} href={run.href} target="_blank" rel="noopener noreferrer">
                    {run.text}
                  </a>
                ) : (
                  run.text
                ),
              )}
            </p>
          ))}
        </div>
      ) : (
        details.files.length === 0 && !details.pictures && <p className="text-muted-foreground">{w.briefNone}</p>
      )}
      {long && (
        <button type="button" className="kit-button -ml-4 self-start" data-kind="plain" data-size="small" aria-expanded={open} onClick={() => setOpen(!open)}>
          {open ? w.briefLess : w.briefMore}
        </button>
      )}
      {details.pictures && (
        <a className="kit-button mt-2 self-start" data-size="small" href={url} target="_blank" rel="noopener noreferrer">
          {w.briefPictures}
          <ExternalIcon />
        </a>
      )}
      {details.files.length > 0 && (
        <ul className="hand-files" aria-label={w.briefFiles}>
          {details.files.map((f) => (
            <li key={f.url}>
              <a className="hand-file tasks-attached" href={f.url} target="_blank" rel="noopener noreferrer">
                <FileIcon name={f.name} />
                <span className="min-w-0 flex-1 text-[15.5px] leading-[19px] font-semibold tracking-[-0.2px]">
                  <MiddleText>{f.name}</MiddleText>
                </span>
                <ExternalIcon />
              </a>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
