// A SIKOLA that exists only on this page, to look at every state of handing in: no request leaves the
// browser. Tester and development builds only, and only while the storage key below is set; the import
// stands behind MODE !== 'production' (HandIn.tsx) and scripts/check-no-dev-code.mjs looks for the key.
//
//   chrome.storage.local.set({ 'dev:handIn': 'terkumpul' })

import { browser } from 'wxt/browser';
import type { HandInProblem, HandInRules } from '@sulo/core/view/hand-in';
import type { HandInGate, Sending } from './gate';

const KEY = 'dev:handIn';
const MB = 1024 * 1024;
const LIMITS: HandInRules = { fileCount: 0, maxFiles: 3, maxBytes: 10 * MB, accepted: ['.pdf', '.doc', '.docx'], drafts: false, statement: '' };
const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/** Each story by its name; one that is not here ends in "Terkumpul". */
const RULES: Record<string, Partial<HandInRules>> = {
  draf: { drafts: true, statement: 'Tugas ini hasil kerja saya sendiri, kecuali bagian yang saya beri sumbernya.' },
  penuh: { fileCount: 3 },
  tambah: { fileCount: 1 },
};
const READS: Record<string, HandInProblem> = { tutup: 'closed', isian: 'unsupported', sudah: 'handed_in' };
const SENDS: Record<string, HandInProblem> = { putus: 'cut_off', gagal: 'failed', kembar: 'exists', belumsimpan: 'not_saved', cek: 'unconfirmed' };

export async function demoGate(): Promise<HandInGate | null> {
  const story = (await browser.storage.local.get(KEY))[KEY];
  if (typeof story !== 'string') return null;
  const rules = { ...LIMITS, ...RULES[story] };
  const received = (): Sending => ({ kind: 'handed_in', at: Math.floor(Date.now() / 1000) });
  return {
    maxFiles: 20,
    maxBytes: 100 * MB,
    known: () => rules,
    read: async () => {
      await wait(story === 'lama' ? 60_000 : 700);
      const problem = READS[story];
      return problem ? { kind: 'problem', problem } : { kind: 'ready', rules, graded: story === 'dinilai', late: story === 'lewat' };
    },
    send: async (_cmid, files, keep, onStep) => {
      for (let at = 1; at <= files.length; at += 1) {
        onStep({ step: 'file', at });
        await wait(story === 'mengirim' ? 60_000 : 700);
      }
      onStep({ step: 'saving' });
      await wait(400);
      const problem = SENDS[story] ?? (keep ? 'draft' : undefined);
      if (problem) return { kind: 'problem', problem };
      onStep({ step: 'makingSure' });
      await wait(500);
      return received();
    },
    finish: async () => {
      await wait(900);
      return received();
    },
    interrupted: async () => story === 'terputus',
    dismissInterrupted: () => browser.storage.local.remove(KEY),
  };
}
