import { z } from 'zod';
import type { RecordedFile } from './recorder';
import { isValidSesskey } from '@sulo/core/sesskey';
import { OWN_TITLE_MAX, type OwnTask } from '@sulo/core/tasks/own';

// Messages between content script, popup, recorder page and service worker.
// Every incoming message is validated before use.

const ownTaskSchema = z
  .object({
    id: z.number().int().negative(),
    title: z.string().min(1).max(OWN_TITLE_MAX),
    courseId: z.number().int().nonnegative().nullable(),
    dueAt: z.number().int().nonnegative().nullable(),
    createdAt: z.number().int().nonnegative(),
  })
  .strict() as unknown as z.ZodType<OwnTask>;

const cmidSchema = z.number().int().positive().max(1_000_000_000);
const agreedSchema = z.literal(true).optional();
const handInStepSchema = z.discriminatedUnion('kind', [
  z.object({ kind: z.literal('read'), page: z.enum(['form', 'status', 'confirm']), cmid: cmidSchema }).strict(),
  z
    .object({
      kind: z.literal('upload'),
      fields: z.array(z.tuple([z.string().max(40), z.string().max(300)])).max(20),
      file: z.object({ name: z.string().min(1).max(200), type: z.string().max(200), base64: z.string().min(1) }).strict(),
    })
    .strict(),
  z.object({ kind: z.literal('save'), cmid: cmidSchema, body: z.string().max(4000), agreed: agreedSchema }).strict(),
  z.object({ kind: z.literal('withdraw'), cmid: cmidSchema, body: z.string().max(400) }).strict(),
  z.object({ kind: z.literal('drop'), cmid: cmidSchema, body: z.string().max(4000) }).strict(),
  z.object({ kind: z.literal('handIn'), cmid: cmidSchema, body: z.string().max(4000), agreed: agreedSchema }).strict(),
]);

export const messageSchema = z.discriminatedUnion('type', [
  z.object({ type: z.literal('sesskey/found'), sesskey: z.string().refine(isValidSesskey) }),
  /** Content script: the user opened a SIKOLA page that is logged out. */
  z.object({ type: z.literal('session/loggedOut') }),
  z.object({ type: z.literal('status/get') }),
  z.object({ type: z.literal('popup/opened') }),
  /** The dashboard opened: Sulo's public config at most once an hour, and the pictures of a sky it names. */
  z.object({ type: z.literal('dashboard/opened') }),
  /** "Muat ulang" or "Perbarui sekarang": restarts Sulo into the version the browser has, or asks for it. */
  z.object({ type: z.literal('update/apply') }),
  /** The popup never syncs on open; only "Perbarui" (manual) and setup ask. */
  /** forceCourseList: "Segarkan daftar" in "Mata kuliahmu" (the 24-hour TTL is skipped once). */
  z.object({ type: z.literal('sync/request'), trigger: z.enum(['manual', 'onboarding']), forceCourseList: z.boolean().optional() }),
  /** "Pakai akun ini": delete the previous account's data and set up the new one. */
  z.object({ type: z.literal('account/useNew') }),
  /** "Nanti, aku akan masuk dengan akun sebelumnya": keep everything hidden. */
  z.object({ type: z.literal('account/defer') }),
  /** "Hapus semua data" after its confirmation dialog. */
  z.object({ type: z.literal('data/wipeAll') }),
  /** "Kirim notifikasi uji" in the reminder settings. */
  z.object({ type: z.literal('notify/test') }),
  /**
   * Presensi page (M7.3), only from the user: opening the page or a course's
   * details (force=false: only when the copy is older than 24 hours), or
   * "Perbarui" there (force=true, 2-minute cooldown).
   */
  /** Content script: the user opened an attendance page on SIKOLA; its cmid (from the URL only). */
  z.object({ type: z.literal('presensi/seenCmid'), cmid: z.number().int().positive().max(1_000_000_000) }),
  z.object({ type: z.literal('presensi/refresh'), target: z.enum(['recap', 'detail']), courseId: z.number().int().positive().optional(), force: z.boolean() }),
  /** "Lihat nilai" on one task, only from the user (tasks/grade-service.ts): its cmid, and `again` for "Cek lagi". */
  // A news entry from a SIKOLA notification was opened: mark it read there too (owner decision 9 Dec 2026, write/notification-read.ts).
  z.object({ type: z.literal('note/opened'), entryId: z.string().min(1).max(200) }),
  // A done mark settled: tick or untick SIKOLA's manual completion when the user chose so (write/completion.ts).
  z.object({ type: z.literal('task/doneSettled'), eventId: z.number().int(), done: z.boolean() }),
  // The user added, edited or deleted added tasks: SIKOLA's calendar follows when they chose so (write/own-calendar.ts).
  z.object({ type: z.literal('own/changed'), changes: z.array(z.tuple([ownTaskSchema.nullable(), ownTaskSchema.nullable()])).min(1).max(50) }),
  // Handing in (write/hand-in.ts): one step of it, from the window the student confirmed. The gateway checks its content.
  z.object({ type: z.literal('task/handInStep'), cmid: cmidSchema, step: handInStepSchema }),
  z.object({ type: z.literal('task/grade'), cmid: z.number().int().positive().max(1_000_000_000), again: z.boolean() }),
  /** A task was opened: what its lecturer wrote and accepts (tasks/details-service.ts). */
  z.object({ type: z.literal('task/details'), cmid: cmidSchema }),
  /** The download button of one file (materials/file.ts), only from the user. */
  z.object({ type: z.literal('material/file'), cmid: cmidSchema }),
  /** "Lihat nilai" on one course (the history lists): its grade report, one page for all its assignments. */
  z.object({ type: z.literal('course/grades'), courseId: z.number().int().positive().max(1_000_000_000), again: z.boolean() }),
  /** The Tugas page opened: the followed courses' grade reports not read in a day, a few at a time. */
  z.object({ type: z.literal('grades/sweep') }),
  /** The dashboard got the NEOSIA permissions in the consent dialog: register the scripts. */
  /** "Pantau tugas baru" switched in the setup, the settings or "Yang baru di Sulo". */
  z.object({ type: z.literal('watch/set'), enabled: z.boolean() }),
  z.object({ type: z.literal('neosia/enable') }),
  /** "Putuskan dan hapus data": scripts off, permissions removed, NEOSIA data deleted. */
  z.object({ type: z.literal('neosia/disable') }),
  /**
   * Bridge on a NEOSIA page: one projected response. Checked loosely here;
   * the service worker validates `capture` with the allowlist schema
   * (lib/neosia/schema.ts) before anything is stored.
   */
  z.object({ type: z.literal('neosia/capture'), capture: z.unknown() }),
  /** The dashboard got the Sipakamase permissions in the consent dialog: register the reader. */
  z.object({ type: z.literal('sipakamase/enable') }),
  /** "Putuskan": reader off, permissions removed, Sipakamase data deleted. */
  z.object({ type: z.literal('sipakamase/disable') }),
  /** "Perbarui sekarang": the five fragments, at most once every 2 minutes. */
  z.object({ type: z.literal('sipakamase/refresh') }),
  /** "Perbarui dari NEOSIA": that NEOSIA page in a new tab, closed by itself once its data came in. */
  z.object({ type: z.literal('neosia/refresh'), page: z.enum(['all', 'home', 'khs', 'krs']) }),
  /**
   * Reader on a Sipakamase page: one fragment's projected data, or that the
   * page asks for a password. Checked loosely here; the service worker
   * validates `message` (core sipakamase/schema.ts) before anything is stored.
   */
  z.object({ type: z.literal('sipakamase/passive'), message: z.unknown() }),
]);
// Dev-only messages live in lib/dev/messages.ts and are handled by a module
// that only development builds contain (scripts/check-no-dev-code.mjs).

export type Message = z.infer<typeof messageSchema>;

// Lives with the shared types (packages/core); re-exported for existing imports.
export type { ConnectionTestResult } from '@sulo/core/types';

export interface StatusResponse {
  hasSesskey: boolean;
  budgetUsed: number;
  budgetLimit: number;
  /** Message from the remote config when the extension is disabled remotely. */
  disabledMessage: string | null;
}

export type RecordResponse =
  | { kind: 'ok'; files: RecordedFile[] }
  | { kind: 'failed'; reason: string }
  | { kind: 'leak_detected'; rules: string[] };
