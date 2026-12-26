// "Progres MKPK": credits on the transcript against the study program's load, this semester's, what
// Sipakamase still holds, and what the program offers. The load is Sulo's guess until the student confirms it.

import { useEffect, useState, type ReactNode } from 'react';
import { ChevronDownIcon, InfoIcon } from '@/components/kit/icons';
import type { Ext2GradeWords } from '@sulo/core/i18n/ext2-grades';
import { neosiaWords } from '@sulo/core/i18n/neosia';
import { siteNames } from '@sulo/core/i18n/ext2-names';
import { sipakamaseWords } from '@sulo/core/i18n/sipakamase';
import { MKPK_INFO_URL } from '@sulo/core/links';
import { estimateLoad } from '@sulo/core/mkpk/load';
import { mkpkProgress, sksText } from '@sulo/core/mkpk/progress';
import { mkpkReminders, reminderText } from '@sulo/core/mkpk/reminders';
import { summarizeSipakamase } from '@sulo/core/mkpk/sipakamase-summary';
import { Private, usePrivacy } from '@sulo/ui/private';
import { useI18n } from '@sulo/ui/i18n';
import { useSipakamaseConnect } from '../sipakamase-connect';
import type { PageProps } from '../types';

const RADIUS = 47;
const AROUND = 2 * Math.PI * RADIUS;
const REMINDERS = 2;

export function Mkpk({ data, actions, route, w }: Pick<PageProps, 'data' | 'actions' | 'route'> & { w: Ext2GradeWords }) {
  const { locale } = useI18n();
  const masked = usePrivacy();
  const connect = useSipakamaseConnect(actions);
  const [listOpen, setListOpen] = useState(false);
  const [allReminders, setAllReminders] = useState(false);
  const { snapshots, mkpk: transcript } = data.neosia;
  const p = mkpkProgress(snapshots, transcript);
  const load = data.prefs.mkpkLoad;
  const there = p.applies && load !== 'none';
  useEffect(() => {
    if (there && route.detail === 'mkpk') document.getElementById('mkpk')?.scrollIntoView({ block: 'center' });
  }, [route.detail, there]);
  if (!there) return null;

  const m = neosiaWords(locale).mkpk;
  const sw = siteNames(sipakamaseWords(locale));
  const text = (sks: number) => sksText(sks, locale);
  const summary = summarizeSipakamase(data.sipakamase.data, data.sipakamase.connection);
  // Credits not converted (d) are a line above already; the list holds what has a name.
  const reminders = mkpkReminders(data.sipakamase.data, p).filter((r) => r.kind !== 'd');
  const problem = summary.state === 'needs_login' ? sw.card.needsLogin : summary.state === 'broken' ? sw.card.broken : null;
  const read = p.transcriptAt !== null;
  const lines: [string, number | null][] = [
    [w.inTranscript, read ? p.passedSks : null],
    [w.thisSemester, p.krsAt === null ? null : p.enrolledSks],
    [w.notInNeosia, summary.notInNeosiaSks],
    [w.notConverted, summary.unconvertedSks],
  ];
  const share = load === null || masked ? 0 : Math.min(1, p.passedSks / load);

  return (
    <section id="mkpk" aria-label={w.mkpk}>
      <div className="grades-head">
        <h2>{w.mkpk}</h2>
        {load !== null && <p>{w.load(load)}</p>}
      </div>
      <div className="grades-mkpk">
        <div className="grades-ring">
          <svg width="104" height="104" aria-hidden="true">
            <circle cx="52" cy="52" r={RADIUS} />
            {share > 0 && <circle data-share="" cx="52" cy="52" r={RADIUS} strokeDasharray={`${share * AROUND} ${AROUND}`} />}
          </svg>
          <p>
            <b>{read ? <Private>{text(p.passedSks)}</Private> : '–'}</b>
            {w.creditUnit}
          </p>
        </div>
        <dl>
          {lines.map(
            ([label, sks]) =>
              sks !== null && (
                <div key={label}>
                  <dt>{label}</dt>
                  <dd>
                    <Private>{text(sks)}</Private>
                  </dd>
                </div>
              ),
          )}
        </dl>
      </div>
      {!read && <p className="grades-none">{m.noTranscript}</p>}

      {p.offered.length > 0 && (
        <>
          <button type="button" aria-expanded={listOpen} className="grades-offered" onClick={() => setListOpen(!listOpen)}>
            <span>{w.offered}</span>
            <b>{w.courses(p.offered.length)}</b>
            <ChevronDownIcon width={18} height={18} />
          </button>
          {listOpen && (
            <ul className="grades-offers">
              {p.offered.map((o) => (
                <li key={o.code}>
                  <span>{o.name}</span>
                  <span>{w.sks(text(o.sks))}</span>
                </li>
              ))}
            </ul>
          )}
        </>
      )}

      {reminders.length > 0 && (
        <ul className="grades-reminders">
          {(allReminders ? reminders : reminders.slice(0, REMINDERS)).map((r, i) => (
            <li key={`${r.kind} ${i}`}>
              <InfoIcon width={18} height={18} />
              <span>{reminderText(r, sw, text)}</span>
            </li>
          ))}
          {!allReminders && reminders.length > REMINDERS && (
            <li>
              <button type="button" className="grades-link" onClick={() => setAllReminders(true)}>
                {sw.card.more(reminders.length - REMINDERS)}
              </button>
            </li>
          )}
        </ul>
      )}
      {problem && <p className="grades-hint mt-2">{problem}</p>}

      {load === null && <LoadQuestion guess={transcript ? estimateLoad(transcript.letters) : null} words={m} onLoad={(mkpkLoad) => void actions.setPrefs({ mkpkLoad })} />}

      {!summary.connected && (
        <p className="grades-hint mt-2">
          {sw.card.invite}{' '}
          <button type="button" className="grades-link" data-inline="" onClick={connect.start}>
            {sw.connect}
          </button>
        </p>
      )}
      {connect.dialog}
    </section>
  );
}

function LoadQuestion({ guess, words, onLoad }: { guess: 20 | 10 | null; words: ReturnType<typeof neosiaWords>['mkpk']; onLoad: (load: 20 | 10 | 'none') => void }) {
  const [choosing, setChoosing] = useState(false);
  const button = (label: string, onClick: () => void, name?: string): ReactNode => (
    <button key={label} type="button" aria-label={name} className="kit-button" data-kind="card" data-size="small" onClick={onClick}>
      {label}
    </button>
  );
  return guess !== null && !choosing ? (
    <div className="grades-question">
      <p>{words.loadGuess(guess)}</p>
      <div>
        {button(words.correct, () => onLoad(guess))}
        {button(words.change, () => setChoosing(true))}
      </div>
    </div>
  ) : (
    <div className="grades-question">
      <p>{words.loadAsk}</p>
      <div role="group" aria-label={words.loadAsk}>
        {([20, 10, 'none'] as const).map((c) => button(words.loadShort[c], () => onLoad(c), words.choice[c]))}
      </div>
      <p className="grades-hint">
        {words.loadHelp}{' '}
        <a href={MKPK_INFO_URL} target="_blank" rel="noopener noreferrer" className="grades-link" data-inline="">
          {words.rulesShort}
        </a>
      </p>
    </div>
  );
}
