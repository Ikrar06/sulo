// The single gateway for every request to SIKOLA (project rules: one gateway, never parallel).
// Pure module: fetch, storage, clock and sesskey are injected.
//
// Every request passes the same gates, in order: allowlist, remote kill
// switch, session not EXPIRED, not backing off, (sesskey for JSON), budget.
// The budget (requests and function calls) is reserved before sending. The
// fetch itself goes through the per-domain scheduler (lib/net/scheduler.ts),
// which owns the SIKOLA backoff; a login redirect sets the session EXPIRED.

import { recordTech, statusOf } from '../net/tech-log';
import type { ClientRefusal, Clock, FetchLike, KeyValueStore, RequestSource, UserId } from '../types';
import { createScheduler, type Scheduler } from '../net/scheduler';
import { readRemoteConfig } from '../remote/remote-config';
import { holdsHandIn, isBackingOff, readBackoff } from './backoff';
import { reserveRequest } from './budget';
import { calls, isAllowedFunction, isAllowedPage, type MoodleCall } from './calls';
import { ATTENDANCE_PATH, isReadOnlyAttendanceUrl } from '../presensi/urls';
import { isReadOnlyResourceUrl, RESOURCE_PATH } from '../materials/file';
import { ASSIGN_PATH, isReadOnlyAssignUrl } from '../tasks/grade';
import { COURSE_REPORT_PATH, isReadOnlyCourseReportUrl } from '../tasks/course-grades';
import { DAILY_BUDGET, DAILY_CALL_BUDGET, SEND_NOSESSIONUPDATE, UPLOAD_TIMEOUT_MS } from './limits';
import { batchResponseSchema, topLevelErrorSchema } from './schemas';
import { readSession, writeSession } from './session';
import { SESSKEY_FORM_MARKER, checkWrite, writeAllowed, type WriteFeature } from './write-calls';
import { ASSIGN_VIEW, DROP_PATH, UPLOAD_PATH, checkSubmitStep, editSubmissionPath, readPath, type SubmitStep } from '../write/submission-form';
import { readPending } from '../account/pending';
import { currentUser } from '../storage';

export interface MoodleClientDeps {
  fetch: FetchLike;
  store: KeyValueStore;
  clock: Clock;
  baseUrl: string;
  getSesskey: () => Promise<string | null>;
  dailyBudget?: number;
  dailyCallBudget?: number;
  /** Shared scheduler (background). Without one, the client makes its own from fetch. */
  scheduler?: Scheduler;
  /** Adds nosessionupdate=true to batches; default SEND_NOSESSIONUPDATE. */
  noSessionUpdate?: boolean;
  /**
   * Session age log (net/session-age.ts): the phone in every build (its
   * Diagnostik screen), the extension in development builds. Told about
   * outcomes after the fact; never changes what is sent.
   */
  sessionAge?: { success(now: number): Promise<void>; expired(now: number): Promise<void> };
  /**
   * Mobile: a calendar form keeps SESSKEY_FORM_MARKER for the native side to
   * replace (getSesskey there is only a placeholder). Without it, the client
   * puts the real sesskey in the form (the extension).
   */
  nativeFormSesskey?: boolean;
  /**
   * Mobile: a login answer alone never ends the session. After `wait()` (a
   * few seconds), one more small batch, core_session_time_remaining alone,
   * through the same gateway and budget, must say the same. Otherwise the
   * outcome is session_unconfirmed (a passing failure). Without it, the
   * first login answer ends the session (the extension).
   */
  confirmLogin?: { wait(): Promise<void> };
  /** Told once the session is over for sure (why: the codes of both answers). The vault follows it. */
  onSessionEnded?: (why: string) => Promise<void>;
  /** The phone only (M8e E3): true while the installed version is below a required update; every request is refused. */
  updateRequired?: () => Promise<boolean>;
}

export type CallResult = { ok: true; data: unknown } | { ok: false; errorcode: string };

/** Outcomes shared by JSON batches and HTML pages. */
export type TransportFailure =
  | { kind: 'refused'; reason: ClientRefusal }
  | { kind: 'login_required'; why?: string }
  /** SIKOLA answered "log in" once, and the second ask did not agree: a passing failure, the session stays. */
  | { kind: 'session_unconfirmed'; why: string }
  | { kind: 'network_error' }
  | { kind: 'timeout' }
  | { kind: 'http_error'; status: number }
  | { kind: 'bad_response'; detail: string };

export type BatchOutcome = { kind: 'ok'; results: CallResult[] } | { kind: 'invalid_sesskey' } | TransportFailure;

export type PageOutcome = { kind: 'ok'; html: string } | TransportFailure;

/** Tags each request for the per-source counter. */
export interface RequestOptions {
  source?: RequestSource;
  /** True when the batch also carries the daily course list. */
  withCourseList?: boolean;
  /**
   * Over a new connection, closed after (mobile: core's second ask before a
   * session ends). Passed to the platform's fetch as FRESH_CONNECTION_HEADER;
   * the mobile adaptor turns it into a native option and never sends it on.
   */
  freshConnection?: boolean;
  /**
   * Sends this batch without nosessionupdate, so SIKOLA counts it as
   * activity: only the extension's "Pantau tugas baru" checks, while the
   * user has it on (docs/ATURAN-REQUEST.md, rule 13). Everything else keeps
   * the client's setting.
   */
  keepSession?: boolean;
}

/** The marker for RequestOptions.freshConnection, read by the mobile HTTP adaptor (never sent to SIKOLA). */
export const FRESH_CONNECTION_HEADER = 'X-Sulo-Fresh-Connection';

/**
 * One write, from the user's own tap (moodle/write-calls.ts). `expectUser` is
 * the account whose data Sulo shows: a session call goes first, alone, and
 * the write is sent only when SIKOLA names that same account.
 */
export interface WriteOptions {
  source: 'manual';
  expectUser: UserId;
}

export type WriteOutcome =
  | { kind: 'ok'; data: unknown }
  /** SIKOLA refused this write with an error code (nothing changed). */
  | { kind: 'write_error'; errorcode: string }
  /** Another account is signed in to SIKOLA: nothing was written. */
  | { kind: 'account_mismatch' }
  | { kind: 'invalid_sesskey' }
  | TransportFailure;

/**
 * The write side of the same gateway, kept apart from MoodleClient on purpose:
 * sync, Radar and the background worker take a MoodleClient and so cannot write.
 */
export interface MoodleWriter {
  /** One allowlisted write, never retried, never in the background (owner decision 9 Dec 2026). */
  callWrite(call: MoodleCall, options: WriteOptions): Promise<WriteOutcome>;
  /**
   * One step of "Kumpulkan dari Sulo" through SIKOLA's own submission form
   * (write/submission-form.ts): the form page, one upload into its draft area,
   * the form saved, or a draft handed in. Same gates as callWrite, under the
   * `submit` switch; a page that is only read (`read`) skips the separate
   * session call, since nothing is written.
   */
  submitStep(step: SubmitStep, options: WriteOptions): Promise<SubmitOutcome>;
}

export type SubmitOutcome =
  /** The page asked for (steps `form` and `read`). */
  | { kind: 'page'; html: string }
  /** The upload's JSON answer (step `upload`). */
  | { kind: 'json'; data: unknown }
  /** SIKOLA moved on after the save (it redirects when the form was taken); verified by reading the form again. */
  | { kind: 'redirected' }
  /** SIKOLA showed the form again after the save: it was not taken. */
  | { kind: 'form_again' }
  | { kind: 'account_mismatch' }
  | TransportFailure;

export interface MoodleClient {
  callBatch(calls: readonly MoodleCall[], options?: RequestOptions): Promise<BatchOutcome>;
  /** GET an allowlisted HTML page, e.g. "/my/". Only on user request. */
  fetchPage(pathAndQuery: string, options?: RequestOptions): Promise<PageOutcome>;
}

const LOGIN_ERRORCODES = new Set(['servicerequireslogin', 'requireloginerror']);

/** A call Moodle never ran: an earlier call in its batch failed and Moodle stopped there. */
export const NOT_RUN_CODE = 'not_run';
const NOT_RUN: CallResult = { ok: false, errorcode: NOT_RUN_CODE };

/**
 * A batch, and when Moodle stopped it at a call's error, the calls that did
 * not run once more, in at most ONE extra POST (with the session call
 * first, in the same budget). A second stop leaves the rest for the next
 * sync. The answers are merged back in place.
 */
export async function callBatchOnceMore(client: MoodleClient, list: readonly MoodleCall[], options: RequestOptions): Promise<BatchOutcome> {
  const first = await client.callBatch(list, options);
  if (first.kind !== 'ok') return first;
  const missing = first.results.flatMap((r, i) => (!r.ok && r.errorcode === NOT_RUN_CODE ? [i] : []));
  if (missing.length === 0) return first;
  const again = await client.callBatch([calls.sessionTimeRemaining(), ...missing.map((i) => list[i]!)], { source: options.source, ...(options.keepSession ? { keepSession: true } : {}) });
  if (again.kind !== 'ok') return first;
  const merged = [...first.results];
  missing.forEach((i, k) => {
    merged[i] = again.results[k + 1] ?? NOT_RUN;
  });
  return { kind: 'ok', results: merged };
}
const SESSKEY_ERRORCODES = new Set(['invalidsesskey']);

export function createMoodleClient(input: MoodleClientDeps): MoodleClient & MoodleWriter {
  const deps: ResolvedDeps = {
    ...input,
    scheduler: input.scheduler ?? createScheduler({ fetch: input.fetch, store: input.store, clock: input.clock }),
  };
  // Promise chain that serializes requests within this context. It holds no
  // data, only ordering, so losing it on service worker restart is harmless.
  let tail: Promise<unknown> = Promise.resolve();
  const enqueue = <T>(task: () => Promise<T>): Promise<T> => {
    const run = tail.then(task);
    tail = run.catch(() => undefined);
    return run;
  };

  return {
    // Every outcome goes into the technical log (function names and status only).
    callBatch: (calls, options = {}) =>
      enqueue(async () => {
        const outcome = await executeBatch(deps, calls, options);
        await recordTech(deps.store, { at: deps.clock.now(), fn: calls.map((c) => c.methodname).join('+'), status: statusOf(outcome) }).catch(() => undefined);
        await noteSessionAge(deps, outcome.kind);
        return outcome;
      }),
    callWrite: (call, options) =>
      enqueue(async () => {
        const outcome = await executeWrite(deps, call, options);
        await recordTech(deps.store, { at: deps.clock.now(), fn: `write:${call.methodname}`, status: outcome.kind === 'write_error' ? `write_error ${outcome.errorcode}` : outcome.kind === 'ok' || outcome.kind === 'account_mismatch' ? outcome.kind : statusOf(outcome) }).catch(() => undefined);
        await noteSessionAge(deps, outcome.kind);
        return outcome;
      }),
    submitStep: (step, options) =>
      enqueue(async () => {
        const outcome = await executeSubmitStep(deps, step, options);
        const status = outcome.kind === 'page' || outcome.kind === 'json' || outcome.kind === 'redirected' || outcome.kind === 'form_again' || outcome.kind === 'account_mismatch' ? outcome.kind : statusOf(outcome);
        await recordTech(deps.store, { at: deps.clock.now(), fn: `submit:${step.kind === 'read' ? step.page : step.kind}`, status }).catch(() => undefined);
        await noteSessionAge(deps, outcome.kind === 'page' || outcome.kind === 'json' ? 'ok' : outcome.kind);
        return outcome;
      }),
    fetchPage: (path, options = {}) =>
      enqueue(async () => {
        const outcome = await executePage(deps, path, options);
        await recordTech(deps.store, { at: deps.clock.now(), fn: 'page', status: statusOf(outcome) }).catch(() => undefined);
        await noteSessionAge(deps, outcome.kind);
        return outcome;
      }),
  };
}

type ResolvedDeps = MoodleClientDeps & { scheduler: Scheduler };

/** A success or a logout seen by a request that was going to happen anyway. */
async function noteSessionAge(deps: MoodleClientDeps, kind: string): Promise<void> {
  if (!deps.sessionAge) return;
  const now = deps.clock.now();
  if (kind === 'ok') await deps.sessionAge.success(now).catch(() => undefined);
  else if (kind === 'login_required') await deps.sessionAge.expired(now).catch(() => undefined);
}

/** The batch endpoint. nosessionupdate keeps Sulo's checks from extending the SIKOLA session. */
export function batchPath(sesskey: string, noSessionUpdate: boolean = SEND_NOSESSIONUPDATE): string {
  const query = `sesskey=${encodeURIComponent(sesskey)}${noSessionUpdate ? '&nosessionupdate=true' : ''}`;
  return `/lib/ajax/service.php?${query}`;
}

async function executeBatch(deps: ResolvedDeps, calls: readonly MoodleCall[], options: RequestOptions): Promise<BatchOutcome> {
  if (calls.length === 0 || !calls.every((c) => isAllowedFunction(c.methodname))) {
    return refused('NOT_ALLOWLISTED');
  }
  const gate = await checkGates(deps, options.source);
  if (gate) return gate;

  const sesskey = await deps.getSesskey();
  if (!sesskey) return refused('NO_SESSKEY');

  const sent = await send(
    deps,
    batchPath(sesskey, options.keepSession ? false : deps.noSessionUpdate),
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...(options.freshConnection ? { [FRESH_CONNECTION_HEADER]: '1' } : {}) },
      body: JSON.stringify(calls.map((c, index) => ({ index, methodname: c.methodname, args: c.args }))),
    },
    options,
    calls.length,
  );
  if (sent.kind !== 'response') return sent;

  const outcome = await interpretBatch(sent.response, calls);
  if (outcome.kind === 'login_required') return settleLogin(deps, outcome, options);
  return outcome;
}

/**
 * Before any write: only the user's own tap, the feature's remote switch, no
 * account waiting for the user's answer, and SIKOLA itself naming the same
 * account in a separate session call. Null when the write may go.
 */
async function writerGate(deps: ResolvedDeps, feature: WriteFeature, options: WriteOptions): Promise<{ kind: 'account_mismatch' } | { kind: 'invalid_sesskey' } | TransportFailure | null> {
  const blocked = await ownGate(deps, feature, options);
  if (blocked) return blocked;
  // Who is signed in, asked alone, so nothing is written for the wrong account.
  const who = await executeBatch(deps, [calls.sessionTimeRemaining()], { source: feature === 'submit' ? 'submit' : 'manual' });
  if (who.kind !== 'ok') return who;
  const session = who.results[0];
  const userid = session?.ok ? (session.data as { userid?: unknown }).userid : undefined;
  return userid === options.expectUser ? null : { kind: 'account_mismatch' };
}

/** The part of writerGate that Sulo can answer by itself, without a request. */
async function ownGate(deps: ResolvedDeps, feature: WriteFeature, options: WriteOptions): Promise<{ kind: 'account_mismatch' } | TransportFailure | null> {
  // Only the user's own tap; the type says so, and so does this check for callers outside TypeScript.
  if (options.source !== 'manual') return refused('NOT_ALLOWLISTED');
  if (!writeAllowed(await readRemoteConfig(deps.store), feature)) return refused('DISABLED_REMOTELY');
  // Data is locked per account (hard rule 10): never write while another account waits for the user's answer.
  if ((await readPending(deps.store)) !== null || (await currentUser(deps.store)) !== options.expectUser) return { kind: 'account_mismatch' };
  return null;
}

async function executeWrite(deps: ResolvedDeps, call: MoodleCall, options: WriteOptions): Promise<WriteOutcome> {
  if (options.source !== 'manual') return refused('NOT_ALLOWLISTED');
  const feature = checkWrite(call);
  if (feature === null) return refused('NOT_ALLOWLISTED');
  const blocked = await writerGate(deps, feature, options);
  if (blocked) return blocked;

  const gate = await checkGates(deps);
  if (gate) return gate;
  const sesskey = await deps.getSesskey();
  if (!sesskey) return refused('NO_SESSKEY');
  const args = deps.nativeFormSesskey ? call.args : withFormSesskey(call.args, sesskey);
  const sent = await send(
    deps,
    batchPath(sesskey, deps.noSessionUpdate),
    { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify([{ index: 0, methodname: call.methodname, args }]) },
    { source: 'manual' },
    1,
  );
  if (sent.kind !== 'response') return sent;
  const outcome = await interpretBatch(sent.response, [call]);
  if (outcome.kind === 'login_required') return settleLogin(deps, outcome, { source: 'manual' });
  if (outcome.kind !== 'ok') return outcome;
  const result = outcome.results[0];
  if (!result) return { kind: 'bad_response', detail: 'no result' };
  return result.ok ? { kind: 'ok', data: result.data } : { kind: 'write_error', errorcode: result.errorcode };
}

/** A calendar form with the real sesskey in place of the marker (the extension); other arguments unchanged. */
function withFormSesskey(args: Record<string, unknown>, sesskey: string): Record<string, unknown> {
  if (typeof args.formdata !== 'string') return args;
  const form = new URLSearchParams(args.formdata);
  if (form.get('sesskey') !== SESSKEY_FORM_MARKER) return args;
  form.set('sesskey', sesskey);
  return { ...args, formdata: form.toString() };
}

/** The sesskey in place of the marker, in the extension; the phone's native side does it there. */
const fillSesskey = (deps: ResolvedDeps, value: string, sesskey: string): string => (deps.nativeFormSesskey || value !== SESSKEY_FORM_MARKER ? value : sesskey);

/** What the file manager's own addresses answer. */
async function jsonAnswer(deps: ResolvedDeps, sent: Awaited<ReturnType<typeof send>>, what: string, options: RequestOptions): Promise<SubmitOutcome> {
  if (sent.kind !== 'response') return sent;
  const r = sent.response;
  if (isRedirect(r)) return settleLogin(deps, { kind: 'login_required', why: `${what}_redirect` }, options);
  if (!r.ok) return { kind: 'http_error', status: r.status };
  try {
    return { kind: 'json', data: await r.json() };
  } catch {
    return { kind: 'bad_response', detail: `${what} answer not json` };
  }
}

async function executeSubmitStep(deps: ResolvedDeps, step: SubmitStep, options: WriteOptions): Promise<SubmitOutcome> {
  if (options.source !== 'manual' || !checkSubmitStep(step)) return refused('NOT_ALLOWLISTED');
  if (step.kind === 'withdraw' && new URLSearchParams(step.body).get('userid') !== String(options.expectUser)) return refused('NOT_ALLOWLISTED');
  const blocked = await (step.kind === 'read' ? ownGate : writerGate)(deps, 'submit', options);
  if (blocked) return blocked.kind === 'invalid_sesskey' ? { kind: 'bad_response', detail: 'invalid sesskey' } : blocked;
  const gate = await checkGates(deps, 'submit');
  if (gate) return gate;
  const sesskey = await deps.getSesskey();
  if (!sesskey) return refused('NO_SESSKEY');
  const submit = { source: 'submit' as const };

  if (step.kind === 'form' || step.kind === 'read') {
    const sent = await send(deps, step.kind === 'read' ? readPath(step.page, step.cmid) : editSubmissionPath(step.cmid), { method: 'GET' }, submit, 0);
    if (sent.kind !== 'response') return sent;
    const page = await interpretPage(sent.response);
    if (page.kind === 'login_required') return settleLogin(deps, page, submit);
    return page.kind === 'ok' ? { kind: 'page', html: page.html } : page;
  }

  if (step.kind === 'upload') {
    const body = new FormData();
    body.append('repo_upload_file', new Blob([step.file.bytes as Uint8Array<ArrayBuffer>], { type: step.file.type || 'application/octet-stream' }), step.file.name);
    for (const [k, v] of step.fields) body.append(k, fillSesskey(deps, v, sesskey));
    return jsonAnswer(deps, await send(deps, UPLOAD_PATH, { method: 'POST', body }, submit, 0, UPLOAD_TIMEOUT_MS), 'upload', submit);
  }

  const form = new URLSearchParams(step.body);
  form.set('sesskey', fillSesskey(deps, form.get('sesskey') ?? '', sesskey));
  const init = { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: form.toString() };
  if (step.kind === 'drop') return jsonAnswer(deps, await send(deps, DROP_PATH, init, submit, 0), 'drop', submit);
  const sent = await send(deps, ASSIGN_VIEW, init, submit, 0);
  if (sent.kind !== 'response') return sent;
  if (isRedirect(sent.response)) return { kind: 'redirected' };
  return sent.response.ok ? { kind: 'form_again' } : { kind: 'http_error', status: sent.response.status };
}

async function executePage(deps: ResolvedDeps, pathAndQuery: string, options: RequestOptions): Promise<PageOutcome> {
  const url = safeUrl(pathAndQuery, deps.baseUrl);
  if (!url || !isAllowedPage(url.pathname)) return refused('NOT_ALLOWLISTED');
  // Attendance: the read-only student view only (never take, sessions.php or a form).
  if (url.pathname === ATTENDANCE_PATH && !isReadOnlyAttendanceUrl(`${url.pathname}${url.search}`)) return refused('NOT_ALLOWLISTED');
  // An assignment: the student's view by id only (never an action, a form or a sesskey).
  if (url.pathname === ASSIGN_PATH && !isReadOnlyAssignUrl(`${url.pathname}${url.search}`)) return refused('NOT_ALLOWLISTED');
  // A course's grade report: the student's own, by course id only (never a userid or another report).
  if (url.pathname === COURSE_REPORT_PATH && !isReadOnlyCourseReportUrl(`${url.pathname}${url.search}`)) return refused('NOT_ALLOWLISTED');
  // A file: the page about it, by id only.
  if (url.pathname === RESOURCE_PATH && !isReadOnlyResourceUrl(`${url.pathname}${url.search}`)) return refused('NOT_ALLOWLISTED');
  const gate = await checkGates(deps);
  if (gate) return gate;

  const sent = await send(deps, `${url.pathname}${url.search}`, { method: 'GET' }, options, 0);
  if (sent.kind !== 'response') return sent;

  const outcome = await interpretPage(sent.response);
  if (outcome.kind === 'login_required') return settleLogin(deps, outcome, options);
  return outcome;
}

/**
 * A login answer: the session ends here, or (confirmLogin) only when a
 * second, separate ask a few seconds later says the same.
 */
async function settleLogin(deps: ResolvedDeps, first: { kind: 'login_required'; why?: string }, options: RequestOptions): Promise<TransportFailure> {
  const why = first.why ?? 'login';
  if (deps.confirmLogin) {
    await deps.confirmLogin.wait();
    const again = await askSessionOnly(deps, options);
    await recordTech(deps.store, { at: deps.clock.now(), fn: 'confirm:core_session_time_remaining', status: statusOf(again) }).catch(() => undefined);
    if (again.kind !== 'login_required') return { kind: 'session_unconfirmed', why: `${why}>${again.kind}` };
    return endSession(deps, `${why}+${again.why ?? 'login'}`);
  }
  return endSession(deps, why);
}

async function endSession(deps: ResolvedDeps, why: string): Promise<TransportFailure> {
  await writeSession(deps.store, deps.clock, 'EXPIRED');
  await deps.onSessionEnded?.(why).catch(() => undefined);
  return { kind: 'login_required', why };
}

/** The confirming ask: core_session_time_remaining alone, budgeted like any batch. */
async function askSessionOnly(deps: ResolvedDeps, options: RequestOptions): Promise<BatchOutcome> {
  const sesskey = await deps.getSesskey();
  if (!sesskey) return refused('NO_SESSKEY');
  const only = [calls.sessionTimeRemaining()];
  const sent = await send(
    deps,
    batchPath(sesskey, options.keepSession ? false : deps.noSessionUpdate),
    // A new connection: the second ask must not ride the first answer's connection (owner's rule, 20 Nov 2026).
    { method: 'POST', headers: { 'Content-Type': 'application/json', [FRESH_CONNECTION_HEADER]: '1' }, body: JSON.stringify(only.map((c, index) => ({ index, methodname: c.methodname, args: c.args }))) },
    options,
    1,
  );
  if (sent.kind !== 'response') return sent;
  return interpretBatch(sent.response, only);
}

async function checkGates(deps: MoodleClientDeps, source?: RequestSource): Promise<TransportFailure | null> {
  // The phone below a required update's minVersionCode (M8e E3): nothing leaves for SIKOLA.
  if (deps.updateRequired && (await deps.updateRequired())) return refused('UPDATE_REQUIRED');
  if (!(await readRemoteConfig(deps.store)).enabled) return refused('DISABLED_REMOTELY');
  if ((await readSession(deps.store)).state === 'EXPIRED') return refused('SESSION_EXPIRED');
  if ((source === 'submit' ? holdsHandIn : isBackingOff)(await readBackoff(deps.store), deps.clock.now())) return refused('BACKING_OFF');
  return null;
}

type SendResult = { kind: 'response'; response: Response } | TransportFailure;

/** Hands the request to the scheduler, which reserves the budget just before fetch. */
async function send(deps: ResolvedDeps, path: string, init: RequestInit, options: RequestOptions, callCount: number, timeoutMs?: number): Promise<SendResult> {
  const source = options.source ?? 'manual';
  const result = await deps.scheduler.request('sikola', `${deps.baseUrl}${path}`, init, {
    trigger: source,
    calls: callCount,
    ...(timeoutMs === undefined ? {} : { timeoutMs }),
    reserve: () =>
      reserveRequest(
        deps.store,
        deps.clock,
        deps.dailyBudget ?? DAILY_BUDGET,
        source,
        options.withCourseList ?? false,
        callCount,
        deps.dailyCallBudget ?? DAILY_CALL_BUDGET,
      ),
  });
  return result;
}

function isRedirect(response: Response): boolean {
  return response.type === 'opaqueredirect' || (response.status >= 300 && response.status < 400);
}

/**
 * Reads a batch response. The session counts as gone (login_required) or the
 * sesskey as invalid only from the top level (redirect, HTML, top-level
 * error) or from core_session_time_remaining itself. When that call
 * succeeded, the session is valid whatever the other calls returned: an
 * error on one course's get_state is that call's error, never a logout.
 */
export async function interpretBatch(response: Response, calls: readonly MoodleCall[]): Promise<BatchOutcome> {
  const expected = calls.length;
  if (isRedirect(response)) return { kind: 'login_required', why: 'redirect' };
  if (!response.ok) return { kind: 'http_error', status: response.status };

  const contentType = response.headers.get('content-type') ?? '';
  if (contentType.includes('text/html')) return { kind: 'login_required', why: 'html' };
  if (!contentType.includes('json')) return { kind: 'bad_response', detail: `content-type ${contentType || 'missing'}` };

  let json: unknown;
  try {
    json = await response.json();
  } catch {
    return { kind: 'bad_response', detail: 'invalid json' };
  }

  const topLevel = topLevelErrorSchema.safeParse(json);
  if (topLevel.success) return classifyError(topLevel.data.errorcode, 'top');

  const parsed = batchResponseSchema.safeParse(json);
  if (!parsed.success) return { kind: 'bad_response', detail: 'schema mismatch' };

  const results: CallResult[] = parsed.data.map((item) =>
    item.error ? { ok: false, errorcode: item.exception.errorcode } : { ok: true, data: item.data },
  );
  // The session call decides first: Moodle stops a batch at its first error,
  // so a session call that failed is often the only answer there is.
  const sessionIndex = calls.findIndex((c) => c.methodname === 'core_session_time_remaining');
  const session = sessionIndex >= 0 ? results[sessionIndex] : undefined;
  if (session && !session.ok && (LOGIN_ERRORCODES.has(session.errorcode) || SESSKEY_ERRORCODES.has(session.errorcode))) {
    return classifyError(session.errorcode, 'session');
  }
  // Moodle stops a batch at its first error: the calls after it did not run (not a broken answer).
  const last = results[results.length - 1];
  if (results.length > 0 && results.length < expected && last && !last.ok) {
    return { kind: 'ok', results: [...results, ...Array.from({ length: expected - results.length }, () => NOT_RUN)] };
  }
  if (results.length !== expected) return { kind: 'bad_response', detail: 'length mismatch' };
  return { kind: 'ok', results };
}

async function interpretPage(response: Response): Promise<PageOutcome> {
  if (isRedirect(response)) return { kind: 'login_required', why: 'page_redirect' };
  if (!response.ok) return { kind: 'http_error', status: response.status };
  const contentType = response.headers.get('content-type') ?? '';
  if (!contentType.includes('text/html')) return { kind: 'bad_response', detail: `content-type ${contentType || 'missing'}` };
  try {
    return { kind: 'ok', html: await response.text() };
  } catch {
    return { kind: 'bad_response', detail: 'unreadable body' };
  }
}

function classifyError(errorcode: string, where: 'top' | 'session'): BatchOutcome {
  if (LOGIN_ERRORCODES.has(errorcode)) return { kind: 'login_required', why: `${where}:${errorcode}` };
  if (SESSKEY_ERRORCODES.has(errorcode)) return { kind: 'invalid_sesskey' };
  return { kind: 'bad_response', detail: `errorcode ${errorcode}` };
}

function refused(reason: ClientRefusal): { kind: 'refused'; reason: ClientRefusal } {
  return { kind: 'refused', reason };
}

function safeUrl(pathAndQuery: string, baseUrl: string): URL | null {
  try {
    const url = new URL(pathAndQuery, baseUrl);
    return url.origin === new URL(baseUrl).origin ? url : null;
  } catch {
    return null;
  }
}
