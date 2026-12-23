// The writes Sulo may make to SIKOLA (owner decision, 9 Dec 2026: the campus
// permits writes through the student's own session). Only functions Moodle
// opens to a browser session (ajax => true in MOODLE_404_STABLE), each with
// a strict argument schema: anything else, any extra key, any other event
// type, is refused before a byte leaves. Every write is the user's own tap;
// none is ever scheduled, made in the background, retried, or made for
// another person (moodle/client.ts callWrite enforces the gates).
//
// Each function belongs to one feature with its own remote switch under
// `write.<feature>.enabled` in the public config. The default is OFF: a
// feature ships dark and opens only when the config says `true`; anything
// else (missing, not a boolean, no config yet) is off, never permission.

import { z } from 'zod';
import type { RemoteConfig } from '../types';
import type { MoodleCall } from './calls';

export const WRITE_FEATURES = ['notificationsRead', 'completion', 'calendar', 'submit', 'attendance'] as const;
export type WriteFeature = (typeof WRITE_FEATURES)[number];

const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** Whether the maintainer has opened a write feature (config `write.<feature>.enabled === true`). */
export function writeAllowed(config: Pick<RemoteConfig, 'enabled' | 'write'>, feature: WriteFeature): boolean {
  if (!config.enabled || !isObject(config.write)) return false;
  const section = config.write[feature];
  return isObject(section) && section.enabled === true;
}

const id = z.number().int().positive();

/**
 * What a calendar form carries where its sesskey goes until the gateway sends
 * it: the extension's client puts the real sesskey there; on the phone it stays,
 * and only the native side (Kotlin SikolaRequest.withSesskey, Swift
 * SikolaRules.withSesskey) replaces it, so the sesskey never reaches JavaScript.
 */
export const SESSKEY_FORM_MARKER = 'SESSKEYNATIVE';

/** The calendar form, as Moodle's own "New event" dialog posts it: a user event only, never a course, group or site one. */
const calendarFormData = z
  .string()
  .max(4000)
  .refine((raw) => {
    const form = new URLSearchParams(raw);
    return form.get('eventtype') === 'user' && form.get('id') === '0' && !form.has('courseid') && !form.has('groupid') && !form.has('categoryid');
  }, 'only a new user event');

/** Function name to its feature and its exact arguments. */
export const WRITE_FUNCTIONS = {
  core_message_mark_notification_read: { feature: 'notificationsRead', args: z.object({ notificationid: id, timeread: z.number().int().nonnegative() }).strict() },
  core_completion_update_activity_completion_status_manually: { feature: 'completion', args: z.object({ cmid: id, completed: z.boolean() }).strict() },
  core_calendar_submit_create_update_form: { feature: 'calendar', args: z.object({ formdata: calendarFormData }).strict() },
  core_calendar_delete_calendar_events: {
    feature: 'calendar',
    args: z.object({ events: z.array(z.object({ eventid: id, repeat: z.literal(false) }).strict()).length(1) }).strict(),
  },
} as const satisfies Record<string, { feature: WriteFeature; args: z.ZodType }>;

export type WriteFunction = keyof typeof WRITE_FUNCTIONS;

export function isWriteFunction(name: string): name is WriteFunction {
  return Object.prototype.hasOwnProperty.call(WRITE_FUNCTIONS, name);
}

/** The feature of an allowed write with valid arguments; null refuses it. */
export function checkWrite(call: MoodleCall): WriteFeature | null {
  if (!isWriteFunction(call.methodname)) return null;
  const spec = WRITE_FUNCTIONS[call.methodname];
  return spec.args.safeParse(call.args).success ? spec.feature : null;
}

export const writeCalls = {
  markNotificationRead: (notificationid: number, timeread: number): MoodleCall => ({
    methodname: 'core_message_mark_notification_read',
    args: { notificationid, timeread },
  }),
  setCompletion: (cmid: number, completed: boolean): MoodleCall => ({
    methodname: 'core_completion_update_activity_completion_status_manually',
    args: { cmid, completed },
  }),
  createUserEvent: (formdata: string): MoodleCall => ({ methodname: 'core_calendar_submit_create_update_form', args: { formdata } }),
  deleteEvent: (eventid: number): MoodleCall => ({ methodname: 'core_calendar_delete_calendar_events', args: { events: [{ eventid, repeat: false }] } }),
};

/** Moodle's answers to the writes, validated like any read. */
export const writeAnswers = {
  core_message_mark_notification_read: z.object({ notificationid: z.number().int() }).passthrough(),
  core_completion_update_activity_completion_status_manually: z.object({ status: z.boolean() }).passthrough(),
  core_calendar_submit_create_update_form: z
    .object({ validationerror: z.boolean().optional(), event: z.object({ id: z.number().int(), timestart: z.number().int() }).passthrough().optional() })
    .passthrough(),
  core_calendar_delete_calendar_events: z.null().or(z.object({}).passthrough()),
} satisfies Record<WriteFunction, z.ZodType>;

/**
 * The phone's native gate for a write body (Kotlin SikolaRequest.allowedWrite,
 * Swift SikolaRules.allowedWrite, shared vectors in write-vectors.json): exactly
 * one call, exactly the keys core sends, an allowed write with valid arguments,
 * and for the calendar form the sesskey only as the marker the native side
 * replaces (the real one never reaches JavaScript). The function name, or null.
 */
export function writeOfBody(body: string, sesskeyMarker: string): WriteFunction | null {
  let parsed: unknown;
  try {
    parsed = JSON.parse(body);
  } catch {
    return null;
  }
  if (!Array.isArray(parsed) || parsed.length !== 1) return null;
  const item = parsed[0] as Record<string, unknown>;
  if (typeof item !== 'object' || item === null || Object.keys(item).sort().join(',') !== 'args,index,methodname' || item.index !== 0) return null;
  const call = { methodname: String(item.methodname), args: item.args as Record<string, unknown> };
  if (typeof item.methodname !== 'string' || typeof call.args !== 'object' || call.args === null || Array.isArray(call.args)) return null;
  if (checkWrite(call) === null) return null;
  if (call.methodname === 'core_calendar_submit_create_update_form') {
    const form = new URLSearchParams(String(call.args.formdata));
    if (form.getAll('sesskey').length !== 1 || form.get('sesskey') !== sesskeyMarker) return null;
  }
  return call.methodname as WriteFunction;
}
