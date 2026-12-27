// Handing in, for a page of the dashboard: who may be handed in, the files picked or dropped, the window,
// and "Terkumpul" after it. Nothing here runs while the maintainer's submit switch is off.

import { lazy, Suspense, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import '@/components/kit/kit.css';
import './submit.css';
import { skyMood, type SkyMood } from '@sulo/core/dashboard/sky-mood';
import type { TaskItem } from '@sulo/core/dashboard/tasks';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { readRemoteConfig } from '@sulo/core/remote/remote-config';
import { changeAfterHandIn, filesTogether, forgetRecord, keepRecord, recordOf, type KeptFile } from '@sulo/core/view/hand-in-record';
import { detailsOutdated } from '@sulo/core/tasks/details-service';
import { isOwnTask } from '@sulo/core/tasks/own';
import type { TaskStateMap } from '@sulo/core/tasks/local-state';
import { isSubmittableModule } from '@sulo/core/write/submit-current';
import { systemClock } from '@sulo/core/clock';
import { local, timeZone, type DashboardActions, type DashboardData } from '../data';
import { submitWords } from '@sulo/core/i18n/ext2-submit';
import { useI18n } from '@sulo/ui/i18n';
import { useToast } from '@sulo/ui/ui/toast';
import { useDark } from '@/lib/ui/use-dark';
import { sikolaGate, type HandInGate, type NamedFile } from './gate';
import { WithdrawWindow } from './WithdrawWindow';
import { HandInWindow, type Sent } from './HandInWindow';

const loadShow = () => import('./HandedIn');
const HandedIn = lazy(loadShow);
const loadDemo = import.meta.env.MODE === 'production' ? null : () => import('./demo-gate').then((d) => d.demoGate());

export interface HandIn {
  /** Whether Sulo can hand this one in right now. */
  takes: (item: TaskItem) => boolean;
  /** What can still be done about one that is handed in: one more file from here, or a change on SIKOLA. */
  after: (item: TaskItem) => 'add' | 'change' | null;
  /** Opens the browser's file picker. */
  pick: (item: TaskItem) => void;
  /** One file for the place of one that is handed in: opens the file picker. */
  replace: (item: TaskItem, old: KeptFile) => void;
  /** Takes one that is handed in away again, after asking. */
  remove: (item: TaskItem, old: KeptFile) => void;
  /** Takes back everything that is handed in, after asking. */
  withdraw: (item: TaskItem) => void;
  /** Files dropped on it. */
  take: (item: TaskItem, files: readonly File[]) => void;
  /** Hands in the draft SIKOLA keeps; null where there is none, or only SIKOLA can. */
  finishOf: (item: TaskItem) => (() => void) | null;
  gate: HandInGate;
  /** The window and what follows it, wherever the page puts it. */
  node: ReactNode;
}

const named = (files: readonly File[]): NamedFile[] => files.map((file) => ({ name: file.name, size: file.size, file }));

/** `next`: the task to name on the receipt, once `sent` is handed in. */
export function useHandIn(data: DashboardData, actions: DashboardActions, next: (sent: TaskItem) => TaskItem | null): HandIn {
  const { now } = data;
  const { send, updateUser } = actions;
  const details = data.user?.taskDetails;
  const latest = useRef(details);
  latest.current = details;
  const real = useMemo(
    () =>
      sikolaGate(send, (cmid) => {
        const rules = latest.current?.[String(cmid)]?.rules;
        return rules ? { ...rules, fileCount: 0, drafts: null, statement: '' } : null;
      }),
    [send],
  );
  const [demo, setDemo] = useState<HandInGate | null>(null);
  const [on, setOn] = useState(false);
  useEffect(() => {
    void readRemoteConfig(local)
      .then((c) => setOn(c !== null && writeAllowed(c, 'submit')))
      .catch(() => setOn(false));
    void loadDemo?.().then(setDemo);
  }, []);
  const gate = demo ?? real;

  const [open, setOpen] = useState<{ item: TaskItem; files: NamedFile[]; draft: readonly KeptFile[] | null; drop: KeptFile | null } | null>(null);
  const toast = useToast();
  const { locale } = useI18n();
  const [back, setBack] = useState<TaskItem | null>(null);
  const [receipt, setReceipt] = useState<{ item: TaskItem; sent: Sent; mood: SkyMood; next: TaskItem | null } | null>(null);
  const mood = skyMood(now, timeZone, useDark(data.prefs.theme));

  // One field for every "choose files": which task and which place it is for is remembered until it answers.
  const field = useRef<HTMLInputElement>(null);
  const wanted = useRef<{ item: TaskItem; place: number | null; drop: KeptFile | null } | null>(null);
  const ask = (item: TaskItem, place: number | null, drop: KeptFile | null = null) => {
    const input = field.current;
    if (!input) return;
    wanted.current = { item, place, drop };
    const rules = gate.known(item.task.cmId!);
    input.accept = rules?.accepted.join(',') ?? '';
    input.multiple = place === null && drop === null && Math.min(rules?.maxFiles ?? gate.maxFiles, gate.maxFiles) > 1;
    input.value = '';
    input.click();
  };
  const picked = (files: readonly File[]) => {
    const want = wanted.current;
    if (!want || files.length === 0) return;
    const added = named(files);
    setOpen((was) => {
      if (was?.item.task.eventId !== want.item.task.eventId) return { item: want.item, files: added, draft: null, drop: want.drop };
      return { ...was, files: want.place === null ? [...was.files, ...added] : was.files.map((f, i) => (i === want.place ? added[0]! : f)) };
    });
  };

  const record = (change: (map: TaskStateMap) => TaskStateMap) => void updateUser('taskState', (map) => change(map) as typeof map);
  const can = ({ task }: TaskItem) => (on || demo !== null) && !isOwnTask(task) && task.cmId !== null && isSubmittableModule(task.module) && !details?.[String(task.cmId)]?.elsewhere;
  const takes = (item: TaskItem) => item.status === 'pending' && can(item);
  const after = (item: TaskItem) => (can(item) ? changeAfterHandIn(item, gate.known(item.task.cmId!)?.maxFiles, now) : null);

  const node = (
    <>
      <input ref={field} type="file" hidden onChange={(e) => picked([...(e.target.files ?? [])])} />
      {open && (
        <HandInWindow
          item={open.item}
          now={now}
          gate={gate}
          files={open.files}
          draft={open.draft}
          drop={open.drop}
          onFiles={(files) => setOpen({ ...open, files })}
          onPick={(place) => ask(open.item, place)}
          onSending={() => {
            // Ready before SIKOLA answers, so "Terkumpul" starts without a gap.
            void Promise.all([loadShow(), import('./climb')]).then(([, climb]) => climb.loadClimb(mood));
          }}
          onDraft={(files, elsewhere) => record((map) => keepRecord(map, open.item.task.eventId, { at: systemClock.now(), draft: true, elsewhere, files: [...files] }))}
          onUseDraft={(files) => {
            record((map) => keepRecord(map, open.item.task.eventId, { at: systemClock.now(), draft: true, elsewhere: false, files: [...files] }));
            setOpen({ ...open, files: [], draft: files });
          }}
          onGone={() => record((map) => forgetRecord(map, open.item.task.eventId))}
          onSent={(sent) => {
            const { drop } = open;
            if (drop && sent.files.length === 0) toast.show({ message: submitWords(locale).removed });
            else setReceipt({ item: open.item, sent, mood, next: next(open.item) });
            setOpen(null);
            // The page behind it follows at once, the way a sync would find it.
            const was = recordOf(open.item);
            const before = sent.before ?? (was && !was.draft ? was.files : []);
            record((map) => keepRecord(map, open.item.task.eventId, { at: sent.at, draft: false, elsewhere: false, files: filesTogether(before.filter((f) => f.name !== drop?.name), sent.files) }));
            void updateUser('tasks', (tasks) => tasks.map((t) => (t.eventId === open.item.task.eventId ? { ...t, missingSince: t.missingSince ?? sent.at } : t)));
            // Whether it can still be changed is SIKOLA's to say.
            void updateUser('taskDetails', (map) => detailsOutdated(map, open.item.task.cmId!));
          }}
          onClose={() => setOpen(null)}
        />
      )}
      {back && (
        <WithdrawWindow
          item={back}
          now={now}
          gate={gate}
          files={recordOf(back)?.files ?? []}
          onWithdrawn={() => {
            const { eventId, cmId } = back.task;
            setBack(null);
            toast.show({ message: submitWords(locale).withdraw.done });
            // To do again at once, the way a sync would find it.
            record((map) => forgetRecord(map, eventId));
            void updateUser('tasks', (tasks) => tasks.map((t) => (t.eventId === eventId ? { ...t, missingSince: null } : t)));
            void updateUser('taskDetails', (map) => detailsOutdated(map, cmId!));
          }}
          onClose={() => setBack(null)}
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
    takes,
    after,
    finishOf: (item) => {
      const kept = recordOf(item);
      return takes(item) && kept?.draft && !kept.elsewhere ? () => setOpen({ item, files: [], draft: kept.files, drop: null }) : null;
    },
    pick: (item) => ask(item, null),
    replace: (item, old) => ask(item, null, old),
    remove: (item, old) => setOpen({ item, files: [], draft: null, drop: old }),
    withdraw: setBack,
    take: (item, files) => {
      if (files.length > 0 && !open && !back && !receipt) setOpen({ item, files: named(files), draft: null, drop: null });
    },
    gate,
    node,
  };
}
