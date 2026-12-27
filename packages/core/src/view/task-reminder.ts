// What a task's details say about its reminders (2.0.0): the next one, and until when it can be put off.
// The same rules as the planner that sends them (reminders/plan.ts); tests hold the two together.

import { lastStage, type ReminderSettings } from '../reminders/settings';
import { addDays, localParts, windowEnd, zonedToUnix } from '../reminders/zoned';
import type { UnixSeconds } from '../types';

export interface NextReminder {
  at: UnixSeconds;
  /** Minutes before the due time it stands for; null: it was put off to here. */
  stage: number | null;
}

/** The next reminder of a task that is still to do; null when none is left. */
export function nextReminder(dueAt: UnixSeconds, snoozedUntil: UnixSeconds | null, now: UnixSeconds, settings: ReminderSettings, timeZone: string): NextReminder | null {
  if (!settings.enabled || dueAt <= now) return null;
  const quiet = (at: UnixSeconds) => (settings.quiet.enabled ? windowEnd(at, settings.quiet, timeZone) : at);
  const last = lastStage(settings);
  const snooze = snoozedUntil !== null && snoozedUntil < dueAt ? snoozedUntil : null;
  const all: NextReminder[] = settings.stages
    .map((stage) => ({ stage, at: dueAt - stage * 60 }))
    .filter((s) => snooze === null || s.at > snooze)
    .map((s) => ({ stage: s.stage, at: s.stage === last && settings.lastStageDuringQuiet ? s.at : quiet(s.at) }));
  if (snooze !== null) all.push({ stage: null, at: quiet(snooze) });
  return all.filter((r) => r.at > now && r.at < dueAt).sort((a, b) => a.at - b.at)[0] ?? null;
}

export interface SnoozeOption {
  kind: 'hour' | 'hours3' | 'morning';
  until: UnixSeconds;
}

/** Only times whose reminder still comes before the deadline: a later one would never be sent. */
export function snoozeOptions(dueAt: UnixSeconds, now: UnixSeconds, settings: ReminderSettings, timeZone: string): SnoozeOption[] {
  if (!settings.enabled) return [];
  const morning = zonedToUnix(addDays(localParts(now, timeZone).dateKey, 1), settings.snoozeMorningMin, timeZone);
  const options: SnoozeOption[] = [
    { kind: 'hour', until: now + 3600 },
    { kind: 'hours3', until: now + 3 * 3600 },
    { kind: 'morning', until: morning },
  ];
  return options.filter((o) => (settings.quiet.enabled ? windowEnd(o.until, settings.quiet, timeZone) : o.until) < dueAt);
}
