// The browser stand-in for SuloSession (pnpm mobile:web, tests). It answers
// from synthetic fixtures; nothing leaves the browser.

import type { BatchReply, PageReply, SessionStatus, SuloSessionPlugin } from '../session';
import { FAKE_DATA, FAKE_PAGES } from './fixtures';

/** Screenshot switches: ?session=connected starts signed in (a cold open with data, scripts/perf-measure.mjs); ?session=expired signs in to an ended session; ?session=ended opens on an ended session over the stored data (signing in again then connects); ?signin=cancel|offline closes the sign-in page; ?lock=wait, ?lock=fail or ?lock=nolock answers the app lock so. */
const param = (name: string) => (typeof location === 'undefined' ? null : new URLSearchParams(location.search).get(name));
// The measuring APK opens cold after signing in once: the stand-in remembers it (this browser or app only).
const FAKE_SIGNED_IN = 'sulo:fake:signedIn';
const remembered = () => { try { return localStorage.getItem(FAKE_SIGNED_IN) === '1'; } catch { return false; } };
let status: SessionStatus = param('session') === 'ended' ? 'expired' : param('session') === 'connected' || remembered() ? 'connected' : 'none';
/** Files the demo's "Kumpulkan" saved this session. */
let submitted = 0;

/** The shape SikolaSubmit.formForJs hands over: the form and the file manager only, the sesskey as the marker. */
function fakeSubmitForm(cmid: number, added: number): string {
  return `<html><body>
<form action="/mod/assign/view.php" method="post" class="mform">
<input name="lastmodified" type="hidden" value="1790000000" />
<input name="id" type="hidden" value="${cmid}" />
<input name="action" type="hidden" value="savesubmission" />
<input name="sesskey" type="hidden" value="SESSKEYNATIVE" />
<input name="_qf__mod_assign_submission_form" type="hidden" value="1" />
<input name="files_filemanager" type="hidden" value="555001" />
<input type="submit" name="submitbutton" value="Simpan perubahan" />
</form>
<script>M.form_filemanager.init(Y, {"maxbytes":104857600,"maxfiles":"10","accepted_types":[".pdf",".docx"],"context":{"id":3001},"itemid":555001,"filecount":${1 + added},"client_id":"5f2a9c0d1e3b4","filepicker":{"repositories":{"5":{"id":"5","name":"Upload a file","type":"upload"}}}});</script>
</body></html>`;
}

export function fakeSession(): SuloSessionPlugin {
  return {
    // The web build has no camera screen: the scanner closes at once.
    attendance: async () => ({ status: 'cancelled' as const }),
    login: async () => {
      // ?signin=cancel or ?signin=offline: the sign-in page closed without signing in (screenshots).
      const signin = param('signin');
      if (signin === 'cancel') return { status: 'cancelled' };
      if (signin === 'offline') return { status: 'offline' };
      status = param('session') === 'expired' ? 'expired' : 'connected';
      try { localStorage.setItem(FAKE_SIGNED_IN, '1'); } catch { /* private mode: only this page load */ }
      return { status: 'connected' };
    },
    status: async () => ({ status }),
    diagLog: async () => ({ events: [] }),
    profileExpiry: async () => ({ at: null }),
    textScale: async () => ({ scale: 1 }),
    share: async () => ({ shared: false }),
    endSession: async () => ((status = 'expired'), { status }),
    suspect: async () => ({ suspect: false }),
    note: async () => undefined,
    ready: async () => undefined,
    devTestBudget: async () => undefined,
    haptic: async () => undefined,
    secure: async () => undefined,
    // ?device=low: a 2 GB, 4-core phone with an old WebView (the lite tier in the browser).
    deviceInfo: async () => (param('device') === 'low' ? { lowRamDevice: true, totalRamMb: 1900, cpuCores: 4, webView: '83.0.4103.106' } : { lowRamDevice: false, totalRamMb: 7600, cpuCores: 8, webView: navigator.userAgent.match(/Chrome\/([\d.]+)/)?.[1] ?? 'web' }),
    discardSession: async () => ((status = 'expired'), { status }),
    watchReset: async () => undefined,
    request: async ({ body }): Promise<BatchReply> => {
      if (status !== 'connected') return { sessionStatus: status };
      const calls = JSON.parse(body) as { methodname: string }[];
      const results = calls.map((c) => ({ error: false, data: FAKE_DATA[c.methodname] ?? {} }));
      return { httpStatus: 200, body: JSON.stringify(results), sessionStatus: status };
    },
    page: async ({ path }): Promise<PageReply> => {
      if (status !== 'connected') return { sessionStatus: status };
      const html = path.includes('mode=1') ? FAKE_PAGES.recap : path.includes('view=5') ? FAKE_PAGES.detail : null;
      return html === null ? { httpStatus: 404, html: '', sessionStatus: status } : { httpStatus: 200, html, sessionStatus: status };
    },
    // "Kumpulkan": a made-up submission form (one file there), a stored upload, a taken save.
    submitForm: async ({ cmid }): Promise<PageReply> => (status !== 'connected' ? { sessionStatus: status } : { httpStatus: 200, html: fakeSubmitForm(cmid, submitted), sessionStatus: status }),
    submitUpload: async ({ name }): Promise<BatchReply> => {
      if (status !== 'connected') return { sessionStatus: status };
      await new Promise((r) => setTimeout(r, 600));
      return { httpStatus: 200, body: JSON.stringify({ url: '', id: 1, file: name }), sessionStatus: status };
    },
    submitSave: async (): Promise<PageReply> => {
      if (status !== 'connected') return { sessionStatus: status };
      submitted += 1;
      return { httpStatus: 303, html: '', sessionStatus: status };
    },
    logout: async () => {
      status = 'none';
      try { localStorage.removeItem(FAKE_SIGNED_IN); } catch { /* nothing kept */ }
      return { status: 'none' };
    },
    lockAvailable: async () => ({ available: true }),
    openAppSettings: async () => undefined,
    watchApply: async () => undefined,
    watchTake: async () => ({ answers: [], fullSync: false }),
    watchStatus: async () => ({ timings: '[]', sessionEnds: '[]', plannedAt: 0, queued: 0 }),
    watchTakeOpen: async () => ({ id: null }),
    watchRunNow: async () => undefined,
    watchSimulate: async () => ({ status: 'web', changes: 0, notices: 0 }),
    unlock: async () => (param('lock') === 'wait' ? new Promise<never>(() => undefined) : param('lock') === 'nolock' ? { unlocked: false, reason: 'no_device_lock' } : param('lock') === 'fail' ? { unlocked: false } : { unlocked: true }),
  };
}

/** Tests: start from a given state. */
export function setFakeStatus(next: SessionStatus) {
  status = next;
}
