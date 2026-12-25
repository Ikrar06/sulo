// Handing in, for a page of the dashboard: who may be handed in, the files picked or dropped, the window,
// and "Terkumpul" after it. Nothing here runs while the maintainer's submit switch is off.

import { lazy, Suspense, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import '@/components/kit/kit.css';
import './submit.css';
import { skyMood, type SkyMood } from '@sulo/core/dashboard/sky-mood';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { isOwnTask } from '@sulo/core/tasks/own';
import { isSubmittableModule } from '@sulo/core/write/submit-current';
import { local, timeZone, type DashboardActions, type DashboardData } from '../data';
import { useDark } from '../Sky';
import { sikolaGate, type HandInGate, type NamedFile } from './gate';
import { HandInWindow, type Sent } from './HandInWindow';

const loadShow = () => import('./HandedIn');
const HandedIn = lazy(loadShow);
const loadDemo = import.meta.env.MODE === 'production' ? null : () => import('./demo-gate').then((d) => d.demoGate());

export interface HandIn {
  /** Whether Sulo can hand this one in right now. */
  takes: (item: TaskItem) => boolean;
  /** Opens the browser's file picker. */
  pick: (item: TaskItem) => void;
  /** Files dropped on it. */
  take: (item: TaskItem, files: readonly File[]) => void;
  gate: HandInGate;
  /** The window and what follows it, wherever the page puts it. */
  node: ReactNode;
}

const named = (files: readonly File[]): NamedFile[] => files.map((file) => ({ name: file.name, file }));

/** `next`: the task to name on the receipt, once `sent` is handed in. */
export function useHandIn(data: DashboardData, actions: DashboardActions, next: (sent: TaskItem) => TaskItem | null): HandIn {
  const { now } = data;
  const { send, updateUser } = actions;
  const real = useMemo(() => sikolaGate(send), [send]);
  const [demo, setDemo] = useState<HandInGate | null>(null);
  const [on, setOn] = useState(false);
  useEffect(() => {
    void readRemoteConfig(local)
      .then((c) => setOn(c !== null && writeAllowed(c, 'submit')))
      .catch(() => setOn(false));
    void loadDemo?.().then(setDemo);
  }, []);
  const gate = demo ?? real;

  const [open, setOpen] = useState<{ item: TaskItem; files: NamedFile[] } | null>(null);
  const [receipt, setReceipt] = useState<{ item: TaskItem; sent: Sent; mood: SkyMood; next: TaskItem | null } | null>(null);
  const mood = skyMood(now, timeZone, useDark(data.prefs.theme));

  // One field for every "choose files": which task and which place it is for is remembered until it answers.
  const field = useRef<HTMLInputElement>(null);
  const wanted = useRef<{ item: TaskItem; place: number | null } | null>(null);
  const ask = (item: TaskItem, place: number | null) => {
    const input = field.current;
    if (!input) return;
    wanted.current = { item, place };
    const rules = gate.known(item.task.cmId!);
    input.accept = rules?.accepted.join(',') ?? '';
    input.multiple = place === null && gate.maxFiles > 1;
    input.value = '';
    input.click();
  };
  const picked = (files: readonly File[]) => {
    const want = wanted.current;
    if (!want || files.length === 0) return;
    const added = named(files);
    setOpen((was) => {
      if (was?.item.task.eventId !== want.item.task.eventId) return { item: want.item, files: added };
      return { ...was, files: want.place === null ? [...was.files, ...added] : was.files.map((f, i) => (i === want.place ? added[0]! : f)) };
    });
  };

  const node = (
    <>
      <input ref={field} type="file" hidden onChange={(e) => picked([...(e.target.files ?? [])])} />
      {open && (
        <HandInWindow
          item={open.item}
          now={now}
          gate={gate}
          files={open.files}
          onFiles={(files) => setOpen({ ...open, files })}
          onPick={(place) => ask(open.item, place)}
          onSending={() => {
            // Only a gate that can be sure of "submitted" ever shows it.
            if (gate === demo) void Promise.all([loadShow(), import('./climb')]).then(([, climb]) => climb.loadClimb(mood));
          }}
          onSent={(sent) => {
            setReceipt({ item: open.item, sent, mood, next: next(open.item) });
            setOpen(null);
            // The page behind it follows at once, the way a sync would find it.
            void updateUser('tasks', (tasks) => tasks.map((t) => (t.eventId === open.item.task.eventId ? { ...t, missingSince: sent.at } : t)));
          }}
          onClose={() => setOpen(null)}
        />
      )}
      {receipt && (
        <Suspense fallback={null}>
          <HandedIn sent={receipt.sent} mood={receipt.mood} url={receipt.item.task.url} next={receipt.next} now={now} onClose={() => setReceipt(null)} />
        </Suspense>
      )}
    </>
  );
  return {
    takes: ({ task, status }) => (on || demo !== null) && status === 'pending' && !isOwnTask(task) && task.cmId !== null && isSubmittableModule(task.module),
    pick: (item) => ask(item, null),
    take: (item, files) => {
      if (files.length > 0 && !open && !receipt) setOpen({ item, files: named(files) });
    },
    gate,
    node,
  };
}
