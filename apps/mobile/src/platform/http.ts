import { FRESH_CONNECTION_HEADER } from '@sulo/core/moodle/client';
import { SIKOLA_ORIGIN } from '@sulo/core/moodle/limits';
import type { HttpClient } from '@sulo/core/platform';
import { ASSIGN_VIEW, isEditSubmissionUrl, UPLOAD_PATH } from '@sulo/core/write/submission-form';
import { SuloSession, type BatchReply, type PageReply } from '../session';

// Requests to SIKOLA go through SuloSession: the native side adds the
// session cookie, the real sesskey and the Sulo User-Agent, and decides
// nosessionupdate from userInitiated. The core client still does
// everything else (allowlist, budget, queue, backoff, parsing).

/** The core client needs a sesskey to build its URL; the real one is inserted natively. */
export const NATIVE_SESSKEY = 'nativeSesskey';

/** The only HTML page JavaScript may ask for (native allowlist: id, mode, view). */
const ATTENDANCE_PAGE = '/mod/attendance/view.php';

/** What a non-login redirect of the attendance page becomes: an http_error for that course only. */
export const COURSE_PAGE_CLOSED = 403;

/** An attendance page, natively fetched and stripped (no head, scripts, forms or sesskey). */
async function page(path: string, userInitiated: boolean): Promise<Response> {
  const reply = await SuloSession.page({ path, userInitiated });
  if (reply.deferred) return closing();
  if (reply.networkError) throw new TypeError('network');
  // No usable session: SIKOLA's own answer would be a redirect to its login.
  if (reply.httpStatus === undefined || reply.html === undefined) return toLogin();
  if (reply.httpStatus >= 300 && reply.httpStatus < 400) {
    // To SIKOLA's login: core asks once more before anything ends. Anywhere
    // else: this course's page can't be opened (hidden, enrolment ended).
    return reply.toLogin ? toLogin() : new Response(null, { status: COURSE_PAGE_CLOSED });
  }
  return new Response(reply.html, { status: reply.httpStatus, headers: { 'Content-Type': 'text/html' } });
}

/**
 * The app was closing, so nothing was sent (the sync runs on the next open).
 * A 409 reads as that one request's failure: no backoff (only 429 and 5xx
 * count), no session change.
 */
export const DEFERRED_STATUS = 409;
const closing = () => new Response(null, { status: DEFERRED_STATUS });

const toLogin = () => new Response(null, { status: 303, headers: { Location: `${SIKOLA_ORIGIN}/login/index.php` } });

const LOGIN_REQUIRED = JSON.stringify([{ error: true, exception: { errorcode: 'servicerequireslogin', message: '' } }]);

/** A Blob as base64, in chunks (the native bridge carries text only). */
async function blobBase64(blob: Blob): Promise<string> {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let raw = '';
  for (let i = 0; i < bytes.length; i += 0x8000) raw += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(raw);
}

/** A native answer for one "Kumpulkan" step as the Response core reads (moodle/client.ts executeSubmitStep). */
function submitReply(reply: PageReply | BatchReply, text: string | undefined, type: string): Response {
  if (reply.deferred) return closing();
  if (reply.networkError) throw new TypeError('network');
  if (reply.httpStatus === undefined) return toLogin();
  if (reply.httpStatus >= 300 && reply.httpStatus < 400) return 'toLogin' in reply && reply.toLogin ? toLogin() : new Response(null, { status: reply.httpStatus });
  return new Response(text ?? '', { status: reply.httpStatus, headers: { 'Content-Type': type } });
}

/**
 * "Kumpulkan dari Sulo" (owner decision 9 Dec 2026): the form, the upload and the save, each to its own
 * native method, which checks it again (SikolaSubmit). Null for any other request.
 */
async function submitStep(url: URL, init: RequestInit | undefined, userInitiated: boolean): Promise<Response | null> {
  const method = init?.method ?? 'GET';
  const path = `${url.pathname}${url.search}`;
  if (method === 'GET' && isEditSubmissionUrl(path)) {
    const reply = await SuloSession.submitForm({ cmid: Number(url.searchParams.get('id')), userInitiated });
    return submitReply(reply, reply.html, 'text/html');
  }
  if (method === 'POST' && path === UPLOAD_PATH && init?.body instanceof FormData) {
    const file = init.body.get('repo_upload_file');
    if (!(file instanceof Blob)) return new Response('', { status: 404 });
    const fields = [...init.body.entries()].flatMap(([k, v]) => (typeof v === 'string' ? [[k, v] as [string, string]] : []));
    const name = file instanceof File ? file.name : '';
    const reply = await SuloSession.submitUpload({ fields, name, type: file.type, base64: await blobBase64(file), userInitiated });
    return submitReply(reply, reply.body, 'application/json');
  }
  if (method === 'POST' && path === ASSIGN_VIEW && typeof init?.body === 'string') {
    const reply = await SuloSession.submitSave({ body: init.body, userInitiated });
    return submitReply(reply, '', 'text/html');
  }
  return null;
}

export function createSessionHttp(userInitiated: boolean, onBatch?: (body: string) => void): HttpClient {
  return {
    async request(input, init) {
      const url = new URL(input);
      if (url.origin === SIKOLA_ORIGIN) {
        const step = await submitStep(url, init, userInitiated);
        if (step) return step;
      }
      if (url.origin === SIKOLA_ORIGIN && url.pathname === ATTENDANCE_PAGE && (init?.method ?? 'GET') === 'GET') return page(`${url.pathname}${url.search}`, userInitiated);
      if (url.origin !== SIKOLA_ORIGIN || url.pathname !== '/lib/ajax/service.php' || init?.method !== 'POST' || typeof init.body !== 'string') {
        // Anything else is refused here and again natively (SikolaPage, SikolaRequest).
        return new Response('', { status: 404 });
      }
      const fresh = new Headers(init.headers).get(FRESH_CONNECTION_HEADER) === '1';
      const reply = await SuloSession.request({ body: init.body, userInitiated, ...(fresh ? { fresh: true } : {}) });
      if (reply.deferred) return closing();
      if (reply.networkError) throw new TypeError('network');
      // No usable session: answer like Moodle does, so core marks it expired.
      if (reply.httpStatus === undefined || reply.body === undefined) {
        return new Response(reply.needsUser ? JSON.stringify({ errorcode: 'invalidsesskey' }) : LOGIN_REQUIRED, { status: 200, headers: { 'Content-Type': 'application/json' } });
      }
      // SIKOLA sent us to its login (the batch, or /my/ for a sesskey): core asks once more.
      if (reply.httpStatus >= 300 && reply.httpStatus < 400) return toLogin();
      onBatch?.(reply.body);
      return new Response(reply.body, { status: reply.httpStatus, headers: { 'Content-Type': 'application/json' } });
    },
  };
}
