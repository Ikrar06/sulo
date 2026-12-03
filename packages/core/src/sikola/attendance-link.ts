// The one SIKOLA address the attendance scanner may open (1.2.0): what a lecturer's QR code holds,
// `/mod/attendance/attendance.php?qrpass=<code>&sessid=<number>` (the plugin's own page; `qrpass` is absent
// for a session without a password). Sulo is not a general QR reader: anything else is refused before
// anything opens. The address is never passed through as scanned; it is rebuilt here from its checked parts.
//
// Written without a URL parser, as plain text rules, so Kotlin (AttendanceLink.kt) and Swift (SikolaRules.swift)
// say exactly the same; all three run the shared vectors (attendance-link-vectors.json). The code is a secret
// for the seconds it lives: never stored, never logged. Pure.

import { SIKOLA_ORIGIN } from '../moodle/limits';

export const ATTENDANCE_PAGE = `${SIKOLA_ORIGIN}/mod/attendance/attendance.php`;
/** A scanned text longer than this is not an attendance code. */
export const LINK_MAX = 400;
/** A lecturer types the fixed code; rotating ones are 15 characters. */
export const PASS_MAX = 100;
const SESSION = /^[1-9][0-9]{0,9}$/;
/** Left as they are in the code; everything else is written as UTF-8 percent bytes. */
const KEPT = /^[A-Za-z0-9\-._~!$'()*+,;:@/?%=]$/;

export interface AttendanceLink {
  sessid: string;
  /** The code from the QR, as scanned; null when the session has none. */
  qrpass: string | null;
  /** The address to open, rebuilt. */
  url: string;
}

function encodePass(pass: string): string | null {
  let out = '';
  for (const ch of pass) {
    const code = ch.codePointAt(0)!;
    if (code < 0x20 || code === 0x7f) return null;
    if (KEPT.test(ch)) out += ch;
    else {
      try {
        out += encodeURIComponent(ch);
      } catch {
        return null;
      }
    }
  }
  return out;
}

/** What a scanned QR code allows Sulo to open, or null. */
export function parseAttendanceLink(scanned: string): AttendanceLink | null {
  const text = scanned.trim();
  if (text.length > LINK_MAX || !text.startsWith(`${ATTENDANCE_PAGE}?`)) return null;
  const query = text.slice(ATTENDANCE_PAGE.length + 1);
  if (query.includes('#')) return null;
  let sessid: string | null = null;
  let qrpass: string | null = null;
  for (const pair of query.split('&')) {
    const eq = pair.indexOf('=');
    if (eq < 0) return null;
    const key = pair.slice(0, eq);
    const value = pair.slice(eq + 1);
    if (key === 'sessid' && sessid === null && SESSION.test(value)) sessid = value;
    else if (key === 'qrpass' && qrpass === null && [...value].length <= PASS_MAX) qrpass = value;
    else return null;
  }
  if (sessid === null) return null;
  const pass = qrpass === null || qrpass === '' ? null : qrpass;
  const encoded = pass === null ? null : encodePass(pass);
  if (pass !== null && encoded === null) return null;
  return { sessid, qrpass: pass, url: encoded === null ? `${ATTENDANCE_PAGE}?sessid=${sessid}` : `${ATTENDANCE_PAGE}?qrpass=${encoded}&sessid=${sessid}` };
}
