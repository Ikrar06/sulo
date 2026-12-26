// "Selamat datang kembali" in the popup and the dashboard, whichever is opened first after a break
// (view/welcome-back.ts): a window with Sulo looking over its edge. Closing it, or any of its buttons but
// "Perbarui", is the end of it.

import { useEffect, useState } from 'react';
import { welcomeWords } from '@sulo/core/i18n/ext2-welcome';
import type { UserData } from '@sulo/core/storage';
import type { KeyValueStore } from '@sulo/core/types';
import type { PopupView } from '@sulo/core/view/popup-view';
import { forgetBack, readBack, welcomeState, type Back, type WelcomeAct } from '@sulo/core/view/welcome-back';
import { useI18n } from '@sulo/ui/i18n';
import { AlertDialog, AlertDialogContent, AlertDialogDescription, AlertDialogTitle } from '@sulo/ui/ui/alert-dialog';
import { SuloMascot } from '@sulo/ui/mascot/SuloMascot';
import { CloseIcon } from './kit/icons';
import './kit/kit.css';

export interface WelcomeBackProps {
  store: KeyValueStore;
  user: UserData;
  view: PopupView;
  now: number;
  timeZone: string;
  onRefresh: () => Promise<unknown>;
  onGo: (act: Exclude<WelcomeAct, 'refresh' | 'start'>) => void;
}

export function WelcomeBack({ store, user, view, now, timeZone, onRefresh, onGo }: WelcomeBackProps) {
  const { m, locale } = useI18n();
  const w = welcomeWords(locale);
  const [back, setBack] = useState<Back | null>(null);
  const [closed, setClosed] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [tried, setTried] = useState(false);
  // The return is noted while the page is already up; every read of the storage brings a new view.
  useEffect(() => {
    let alive = true;
    void readBack(store, now).then((b) => alive && setBack(b));
    return () => {
      alive = false;
    };
  }, [store, view, now]);

  const state = back && !closed ? welcomeState({ back, user, banner: view.banner, syncing: refreshing || view.syncing, lastSyncAt: view.lastSyncAt, now, tried }) : null;
  if (!state) return null;
  const close = () => {
    setClosed(true);
    void forgetBack(store);
  };
  const press = (act: WelcomeAct) => {
    if (act === 'refresh') {
      setRefreshing(true);
      void onRefresh().finally(() => {
        setRefreshing(false);
        setTried(true);
      });
      return;
    }
    close();
    if (act !== 'start') onGo(act);
  };
  const date = (at: number) => new Intl.DateTimeFormat(m.intl, { timeZone, day: 'numeric', month: 'long' }).format(new Date(at * 1000));
  const lines =
    state.kind === 'reading'
      ? [w.reading]
      : state.kind === 'signIn'
        ? [w.signIn]
        : state.kind === 'unreachable'
          ? [w.unreachable]
          : state.kind === 'stopped'
            ? [w.stopped(date(state.since))]
            : state.all + state.late === 0
              ? [w.nothing]
              : [state.all > 0 && w.fresh(state.tasks, state.grades, state.all), state.late > 0 && w.late(state.late)].filter((l) => l !== false);
  const act = state.kind === 'reading' ? 'refresh' : state.act;
  return (
    <AlertDialog open onOpenChange={(open) => !open && close()}>
      <AlertDialogContent className="max-w-[400px] p-[30px] text-center">
        <div className="kit-peek" aria-hidden="true">
          <SuloMascot mood={state.kind === 'found' && state.all > 0 ? 'happy' : state.kind === 'stopped' ? 'sleepy' : 'neutral'} size={104} />
        </div>
        {act !== 'start' && (
          <button type="button" className="kit-button absolute top-3 right-3" data-kind="plain" data-size="small" data-round="" aria-label={w.close} title={w.close} onClick={close}>
            <CloseIcon width={18} height={18} />
          </button>
        )}
        <AlertDialogTitle className="text-[25px] leading-[30px] tracking-[-0.8px]">{w.title}</AlertDialogTitle>
        <AlertDialogDescription className="mt-2 text-[15px] leading-[22px] text-muted-foreground tabular-nums" aria-live="polite">
          {lines.map((line) => (
            <span key={line} className="block">
              {line}
            </span>
          ))}
        </AlertDialogDescription>
        <button type="button" autoFocus className="kit-button mt-5 w-full" data-kind="main" aria-disabled={state.kind === 'reading' || undefined} onClick={() => state.kind !== 'reading' && press(act)}>
          {state.kind === 'reading' ? w.reading : w.act[act]}
        </button>
      </AlertDialogContent>
    </AlertDialog>
  );
}
