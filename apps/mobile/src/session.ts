// SuloSession, the app's own native plugin (apps/mobile/android, Kotlin).
// JavaScript only ever gets statuses and Moodle's JSON: the SIKOLA cookie
// and the sesskey never cross into this side (one of Sulo's hard rules for the phone).

import { Capacitor, registerPlugin } from '@capacitor/core';

export type SessionStatus = 'none' | 'connected' | 'expired';

/** The attendance screen's own words, from core's dictionary (the app's language). */
export interface AttendanceLabels {
  close: string;
  offline: string;
  scanTitle: string;
  hint: string;
  notSikola: string;
  torchOn: string;
  torchOff: string;
  opening: string;
}

export interface BatchReply {
  /** Present when the request reached SIKOLA. */
  httpStatus?: number;
  /** Moodle's JSON, as text. */
  body?: string;
  /** The session after this request (expired when SIKOLA asked for a login). */
  sessionStatus: SessionStatus;
  /** The kind of network failure (e.g. "UnknownHostException"), never a message. */
  networkError?: string;
  /** No sesskey yet and the request was not started by the user. */
  needsUser?: boolean;
  /** The app was closing: nothing was sent; the sync waits for the next open. */
  deferred?: boolean;
}

export interface PageReply {
  httpStatus?: number;
  html?: string;
  /** A redirect to SIKOLA's login (asked again by core before anything ends). */
  toLogin?: boolean;
  /** The app was closing: nothing was sent. */
  deferred?: boolean;
  sessionStatus: SessionStatus;
  networkError?: string;
}

export interface SuloSessionPlugin {
  /** Low-RAM flag, total RAM, CPU cores, WebView version (perf tier; memory only, never stored or sent). */
  deviceInfo(): Promise<{ lowRamDevice?: boolean; totalRamMb?: number; cpuCores?: number; webView?: string }>;
  /** "Batal" on the different-account screen: the new session is thrown away; the state reads expired. */
  discardSession(): Promise<{ status: SessionStatus }>;
  /** "Pakai akun ini": background watching starts from nothing (no plan, queue, timings). */
  watchReset(): Promise<void>;
  /** FLAG_SECURE on the app's window: no screenshots, recordings or recent-apps preview while grades show. */
  secure(options: { on: boolean }): Promise<void>;
  /** A light or firm haptic tick (the view's own feedback; the system setting decides). */
  haptic(options: { kind: 'light' | 'firm' }): Promise<void>;
  /**
   * SIKOLA's own login page under a native bar (lock, host, close); resolves
   * once signed in or closed. "offline": closed while the page could not load.
   * The bar's words come from the app.
   */
  login(labels?: { close: string; offline: string; retry: string }): Promise<{ status: 'connected' | 'cancelled' | 'offline' }>;
  /**
   * "Pindai presensi" (1.2.0, Android's AttendanceActivity): the camera, then SIKOLA's own attendance page with
   * the session Sulo holds. With `cmid` the camera is skipped and that activity's attendance page opens (a code
   * typed by hand). Answers how the screen ended and, after a page, the activity SIKOLA landed on; never the
   * scanned code or anything the page said.
   */
  attendance(options: AttendanceLabels & { cmid?: string; direct?: boolean }): Promise<{ status: 'visited' | 'cancelled' | 'no_camera' | 'login_required' | 'busy'; cmid?: string | null }>;
  status(): Promise<{ status: SessionStatus }>;
  /**
   * The session is over for sure: core asked twice and SIKOLA said "log in"
   * both times (`reason`: the codes of both answers). The only way the vault
   * ends a session, apart from the user's own Keluar or Batal.
   */
  endSession(options: { reason: string }): Promise<{ status: SessionStatus }>;
  /** Background watching thought the session ended: the app confirms on its next sync (never the worker). */
  suspect(): Promise<{ suspect: boolean; deferred?: boolean }>;
  /** One event code for the session history (lowercase, digits, _:.>+-; no data). */
  note(options: { e: string }): Promise<void>;
  /** The first frame is drawn: the launch screen may go. */
  ready(): Promise<void>;
  /** iPhone: when the app's 7-day profile ends (from its own bundle), or null (the simulator, Android). */
  profileExpiry(): Promise<{ at: number | null }>;
  /** iPhone: the system share sheet for one of Sulo's own guide links (sulo.ikrar.dev only). */
  share(options: { url: string; text: string }): Promise<{ shared: boolean }>;
  /** iPhone: the phone's text size as a factor (0.85 to 1.3); WKWebView does not follow it on its own. */
  textScale(): Promise<{ scale: number }>;
  /** Debug builds: the owner's one-off test budget for today (one background check may use it). */
  devTestBudget(options: { date: string }): Promise<void>;
  /** Debug builds: what happened to the session (times and event codes only, native Diag). */
  diagLog(): Promise<{ events: { at: number; e: string }[]; cookies?: Record<string, number>; headerNames?: string }>;
  /** One batch to service.php. userInitiated decides nosessionupdate (native). */
  /** fresh: over a new connection, closed after (core's second ask). */
  request(options: { body: string; userInitiated: boolean; fresh?: boolean }): Promise<BatchReply>;
  /**
   * One allowlisted SIKOLA page (attendance only: id, mode, view), for
   * something the user started. The HTML comes stripped of its head,
   * scripts, forms and every sesskey (native SikolaPage.forJs).
   */
  page(options: { path: string; userInitiated: boolean }): Promise<PageReply>;
  /**
   * "Kumpulkan dari Sulo" (owner decision 9 Dec 2026), each from the user's own tap and checked natively again
   * (SikolaSubmit, shared submit-vectors.json). The form comes as its form and file manager only, every sesskey
   * replaced by the marker; the upload answers SIKOLA's JSON; the save answers its status (a redirect when taken).
   */
  submitForm(options: { cmid: number; userInitiated: boolean }): Promise<PageReply>;
  submitUpload(options: { fields: [string, string][]; name: string; type: string; base64: string; userInitiated: boolean }): Promise<BatchReply>;
  submitSave(options: { body: string; userInitiated: boolean }): Promise<PageReply>;
  /** Cookies, web storage, the encrypted session and its Keystore key. */
  logout(): Promise<{ status: 'none' }>;
  lockAvailable(): Promise<{ available: boolean }>;
  /** Never unlocked by default: with no screen lock on the phone, reason is "no_device_lock". */
  unlock(): Promise<{ unlocked: boolean; reason?: 'no_device_lock' }>;
  /** Android's settings page for this app (background use); asks for no permission. */
  openAppSettings(): Promise<void>;
  /** Background watching (M8c.3): the plan the native worker follows (watch-native.ts). */
  watchApply(options: { plan: string }): Promise<void>;
  /** The worker's queued answers, each a JSON string, handed over once. */
  watchTake(): Promise<{ answers: string[]; fullSync: boolean }>;
  /** Timings and session ends as JSON strings, the next planned check, the queue length. */
  /** backgroundRefresh: iOS only, whether Background App Refresh lets Sulo run ("available", "denied", "restricted"). */
  watchStatus(): Promise<{ timings: string; sessionEnds: string; plannedAt: number; queued: number; backgroundRefresh?: string }>;
  /** A tapped background notification's id, once. */
  watchTakeOpen(): Promise<{ id: string | null }>;
  /** Debug build only (refused otherwise): one background check now, through the same work. */
  watchRunNow(): Promise<void>;
  /** Debug build only: a simulation without any request (task, due, three, quiet, expired). */
  watchSimulate(options: { kind: 'task' | 'due' | 'three' | 'quiet' | 'expired'; prefix: string }): Promise<{ status: string; changes: number; notices: number }>;
}

const plugin = registerPlugin<SuloSessionPlugin>('SuloSession', {
  // pnpm mobile:web and Vitest: a stand-in with fixtures, no request. Left
  // out of the APK's bundle (the phone always has the native plugin).
  ...(__SULO_WEB_FAKE__ ? { web: () => import('./fake/session').then((m) => m.fakeSession()) } : {}),
});

/**
 * The measuring APK (CI's emulator job, scripts/perf-measure.mjs): the web
 * build with its fixtures packed into the app, so it never reaches SIKOLA.
 * Every call goes to the stand-in except deviceInfo, which asks the real
 * phone. Never in a release or the normal debug APK (no web fakes there).
 */
function measuringSession(): SuloSessionPlugin {
  const fake = import('./fake/session').then((m) => m.fakeSession());
  return new Proxy({} as SuloSessionPlugin, {
    get: (_, name: string) =>
      name === 'then' ? undefined : name === 'deviceInfo' ? () => plugin.deviceInfo() : (...args: unknown[]) => fake.then((f) => (f as unknown as Record<string, (...a: unknown[]) => unknown>)[name]!(...args)),
  });
}

export const SuloSession: SuloSessionPlugin = __SULO_WEB_FAKE__ && Capacitor.isNativePlatform() ? measuringSession() : plugin;
