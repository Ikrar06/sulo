// The other four parts of "Kamu": reminders, the academic calendar, what goes to SIKOLA, and privacy.
// Every switch counts at once. Which writes exist is up to the remote config (moodle/write-calls.ts).

import { useState } from 'react';
import { browser } from 'wxt/browser';
import { BellOffIcon } from '@sulo/ui/icons';
import { ShieldIcon } from '@sulo/ui/dashboard-icons';
import { ChevronDownIcon, EyeOffIcon, LockIcon } from '@/components/kit/icons';
import { routeHash } from '@sulo/core/dashboard/routes';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import type { Ext2YouWords } from '@sulo/core/i18n/ext2-you';
import { writeAllowed } from '@sulo/core/moodle/write-calls';
import { UPDATE_CATEGORIES } from '@sulo/core/radar/settings';
import { STAGE_OPTIONS, type ReminderSettings } from '@sulo/core/reminders/settings';
import { CALENDAR_GROUPS, calendarGroup, setCalendarGroup, type CalendarGroup } from '@sulo/core/view/you-page';
import { useI18n } from '@sulo/ui/i18n';
import { useToast } from '@sulo/ui/ui/toast';
import type { DashboardActions, DashboardData } from '../data';
import { WatchRow } from './AccountWindow';
import { EraseWindow } from './EraseWindow';
import { HourSelect, LinkRow, Part, Row, SwitchRow } from './parts';

export interface SettingsProps {
  w: Ext2YouWords;
  data: DashboardData;
  actions: DashboardActions;
}

export function Reminders({ w, data, actions }: SettingsProps) {
  const { m, locale } = useI18n();
  const toast = useToast();
  const t = w.remind;
  const news = newsWords(locale).notices;
  const { reminders: r, updates } = data.prefs;
  const set = (patch: Partial<ReminderSettings>) => void actions.setPrefs({ reminders: { ...r, ...patch } });
  const off = !r.enabled;
  return (
    <>
      {data.view.banner?.kind === 'notifications_off' && (
        <div role="status" className="you-row mb-3">
          <BellOffIcon className="size-5 shrink-0 text-muted-foreground" />
          <span className="min-w-0 flex-1">
            <span className="you-title">{t.off}</span>
            <span className="you-hint">{t.offLine}</span>
          </span>
        </div>
      )}
      <Part title={t.deadlines} id="set-pengingat">
        <SwitchRow title={t.on} on={r.enabled} onChange={(enabled) => set({ enabled })} />
        <div className="you-stages" data-quiet={off || undefined}>
          <span className="you-title" id="you-when">
            {t.when}
          </span>
          <div role="group" aria-labelledby="you-when">
            {STAGE_OPTIONS.map((stage) => {
              const chosen = r.stages.includes(stage);
              const last = chosen && r.stages.length === 1;
              return (
                <button key={stage} type="button" className="you-chip" aria-pressed={chosen} disabled={off} aria-disabled={last || undefined} title={last ? t.atLeastOne : undefined} onClick={() => !last && set({ stages: (chosen ? r.stages.filter((s) => s !== stage) : [...r.stages, stage]).sort((a, b) => b - a) })}>
                  {stage >= 1440 ? m.time.days(stage / 1440) : m.time.hours(stage / 60)}
                </button>
              );
            })}
          </div>
          {r.stages.length === 1 && <span className="you-hint">{t.atLeastOne}</span>}
        </div>
      </Part>

      <Part title={t.news} id="set-kabar">
        <WatchRow w={w} id="set-pantau" />
        {UPDATE_CATEGORIES.map((kind) => (
          <SwitchRow key={kind} title={news.names[kind]} hint={news.hints[kind]} on={updates[kind]} onChange={(on) => void actions.setPrefs({ updates: { ...updates, [kind]: on } })} />
        ))}
      </Part>

      <Part title={t.times}>
        <SwitchRow title={t.morning} hint={t.morningLine} on={r.morning.enabled} disabled={off} onChange={(enabled) => set({ morning: { ...r.morning, enabled } })} />
        {r.morning.enabled && !off && <Row title={t.at}>{(label) => <HourSelect value={r.morning.atMin} labelledBy={label} onChange={(atMin) => set({ morning: { ...r.morning, atMin } })} />}</Row>}
        <SwitchRow title={t.quiet} on={r.quiet.enabled} onChange={(enabled) => set({ quiet: { ...r.quiet, enabled } })} />
        {r.quiet.enabled && (
          <>
            <Row title={t.from}>{(label) => <HourSelect value={r.quiet.startMin} labelledBy={label} onChange={(startMin) => set({ quiet: { ...r.quiet, startMin } })} />}</Row>
            <Row title={t.until}>{(label) => <HourSelect value={r.quiet.endMin} labelledBy={label} onChange={(endMin) => set({ quiet: { ...r.quiet, endMin } })} />}</Row>
            <SwitchRow title={t.atNight} hint={t.atNightLine} on={r.lastStageDuringQuiet} disabled={off} onChange={(lastStageDuringQuiet) => set({ lastStageDuringQuiet })} />
          </>
        )}
        <Row title={t.snooze} hint={t.snoozeLine}>
          {(label) => <HourSelect value={r.snoozeMorningMin} labelledBy={label} onChange={(snoozeMorningMin) => set({ snoozeMorningMin })} />}
        </Row>
      </Part>

      <Part title={t.check} id="set-notifikasi">
        <Row title={t.test} hint={t.checkLine}>
          {() => (
            <button type="button" className="kit-button" data-size="small" onClick={() => void actions.send({ type: 'notify/test' }).then(() => toast.show({ message: t.tested }))}>
              {t.test}
            </button>
          )}
        </Row>
        <details className="you-fold">
          <summary>
            <span className="flex-1">{t.missing}</span>
            <ChevronDownIcon width={18} height={18} />
          </summary>
          {t.steps.map((step) => (
            <p key={step.on} className="you-window-text mb-2">
              <b>{step.on}</b>: {step.text}
            </p>
          ))}
        </details>
      </Part>
    </>
  );
}

export function CampusDates({ w, data, actions }: SettingsProps) {
  const t = w.calendar;
  const { calendar } = data.prefs;
  return (
    <>
      <Part title={t.title} note={t.intro} id="set-kalender">
        {(Object.keys(CALENDAR_GROUPS) as CalendarGroup[]).map((group) => {
          const { on, only } = calendarGroup(calendar, group);
          return <SwitchRow key={group} title={t.groups[group].title} hint={only ? t.only(only.map((k) => t.kinds[k] ?? k)) : t.groups[group].line} on={on} onChange={(next) => void actions.setPrefs({ calendar: setCalendarGroup(calendar, group, next) })} />;
        })}
      </Part>
      <Part title={t.app}>
        <LinkRow title={t.subscribe} hint={t.subscribeLine} href={routeHash('kalender')} />
      </Part>
    </>
  );
}

export function Sending({ w, data, actions }: SettingsProps) {
  const t = w.send;
  const config = data.input.remoteConfig;
  const open = (feature: Parameters<typeof writeAllowed>[1]) => config !== null && writeAllowed(config, feature);
  const [submit, ticks, own] = [open('submit'), open('completion'), open('calendar')];
  if (!submit && !ticks && !own) return <Part title={t.title} note={t.readOnly}>{null}</Part>;
  const also = (
    <>
      {ticks && <SwitchRow title={t.ticks} hint={t.ticksLine} on={data.prefs.doneToSikola} onChange={(doneToSikola) => void actions.setPrefs({ doneToSikola })} />}
      {own && <SwitchRow title={t.own} hint={t.ownLine} on={data.prefs.ownToSikolaCalendar} onChange={(ownToSikolaCalendar) => void actions.setPrefs({ ownToSikolaCalendar })} />}
    </>
  );
  return (
    <>
      <Part title={submit ? t.always : t.also} note={t.intro}>
        {submit ? <Row title={t.handIn} hint={t.handInLine} /> : also}
      </Part>
      {submit && (ticks || own) && (
        <Part title={t.also}>{also}</Part>
      )}
    </>
  );
}

export function PrivacyAndData({ w, data, actions }: SettingsProps) {
  const t = w.privacy;
  const [erasing, setErasing] = useState(false);
  return (
    <>
      <Part title={t.title}>
        <SwitchRow title={t.mode} hint={t.modeLine} on={data.prefs.privacyMode} onChange={(privacyMode) => void actions.setPrefs({ privacyMode })} />
        <LinkRow title={t.policy} hint={t.policyLine} href={browser.runtime.getURL('/privacy.html')} outside />
      </Part>
      <Part title={t.data} id="set-data">
        <ul className="you-points">
          {[LockIcon, ShieldIcon, EyeOffIcon].map((Icon, i) => (
            <li key={t.points[i]}>
              <Icon width={20} height={20} aria-hidden="true" />
              <span>{t.points[i]}</span>
            </li>
          ))}
        </ul>
        {data.user !== null && data.view.onboarded && <LinkRow title={t.courses} hint={t.coursesLine} href={routeHash('mata-kuliah')} />}
        <LinkRow id="set-hapus" title={t.erase} hint={t.eraseLine} tone="danger" onClick={() => setErasing(true)} />
      </Part>
      {erasing && <EraseWindow w={w} onClose={() => setErasing(false)} onErase={() => void actions.send({ type: 'data/wipeAll' }).then(() => window.close())} />}
    </>
  );
}
