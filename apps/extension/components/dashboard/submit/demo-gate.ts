// A SIKOLA that exists only on this page, to look at every state of handing in: no request leaves the
// browser. Tester and development builds only, and only while the storage key below is set; the import
// stands behind MODE !== 'production' (HandIn.tsx) and scripts/check-no-dev-code.mjs looks for the key.
//
//   chrome.storage.local.set({ 'dev:handIn': 'terkumpul' })

import { browser } from 'wxt/browser';
import type { HandInProblem, HandInRules } from '@sulo/core/view/hand-in';
import type { HandInGate, Sending, Trouble } from './gate';

const KEY = 'dev:handIn';
const MB = 1024 * 1024;
const LIMITS: HandInRules = { fileCount: 0, maxFiles: 3, maxBytes: 10 * MB, accepted: ['.pdf', '.doc', '.docx'], drafts: false, statement: '' };
const STATEMENT = 'Tugas ini hasil kerja saya sendiri, kecuali bagian yang saya beri sumbernya.';
const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

/** Each story by its name; one that is not here ends in "Terkumpul". */
const RULES: Record<string, Partial<HandInRules>> = {
  terkumpul: { drafts: null },
  draf: { drafts: true, statement: STATEMENT },
  penuh: { fileCount: 3 },
  drafpenuh: { fileCount: 3, drafts: true, statement: STATEMENT },
  tambah: { fileCount: 1 },
  ubah: { fileCount: 2 },
  ubahgagal: { fileCount: 2 },
  ubahputus: { fileCount: 2 },
};
const READS: Record<string, HandInProblem> = { tutup: 'closed', isian: 'unsupported', sudah: 'handed_in' };
const SENDS: Record<string, Omit<Trouble, 'kind'>> = {
  putus: { problem: 'cut_off', sent: [] },
  gagal: { problem: 'failed' },
  ubahgagal: { problem: 'failed' },
  ubahputus: { problem: 'cut_off', sent: [], gone: ['Bagian 1.pdf'] },
  sibuk: { problem: 'failed', until: Math.floor(Date.now() / 1000) + 5400 },
  putussibuk: { problem: 'cut_off', sent: [], until: Math.floor(Date.now() / 1000) + 5400 },
  kembar: { problem: 'exists', which: [0] },
  belumsimpan: { problem: 'not_saved' },
  cek: { problem: 'unconfirmed' },
  // The lecturer's statement only comes up once the draft is there.
  pernyataan: { problem: 'draft', statement: STATEMENT },
  kelompok: { problem: 'draft', elsewhere: true },
};

export async function demoGate(): Promise<HandInGate | null> {
  const story = (await browser.storage.local.get(KEY))[KEY];
  if (typeof story !== 'string') return null;
  const rules = { ...LIMITS, ...RULES[story] };
  /** What an earlier send left there. */
  let there = rules.fileCount;
  const received = (): Sending => ({ kind: 'handed_in', at: Math.floor(Date.now() / 1000) });
  return {
    maxFiles: 20,
    maxBytes: 100 * MB,
    // Like the real one, which only learns of a draft by asking.
    known: () => (story === 'drafpenuh' ? null : rules),
    read: async () => {
      await wait(story === 'lama' ? 60_000 : 700);
      const problem = READS[story];
      return problem ? { kind: 'problem', problem } : { kind: 'ready', rules: { ...rules, fileCount: there }, graded: story === 'dinilai', late: story === 'lewat', there: Array.from({ length: there }, (_, i) => ({ name: `Bagian ${i + 1}.pdf`, size: MB })) };
    },
    send: async (_cmid, files, { keep, drop = [] }, { onStep }) => {
      for (let at = 1; at <= files.length; at += 1) {
        onStep({ step: 'file', at });
        await wait(story === 'mengirim' ? 60_000 : 700);
      }
      there += files.length - drop.length;
      onStep({ step: 'saving' });
      await wait(400);
      const trouble = SENDS[story] ?? (keep ? { problem: 'draft' as const } : undefined);
      if (trouble) return { kind: 'problem', ...trouble };
      onStep({ step: 'makingSure' });
      await wait(500);
      return received();
    },
    finish: async () => {
      await wait(900);
      return received();
    },
    check: async () => {
      await wait(900);
      return received();
    },
    withdraw: async (_cmid, look) => {
      await wait(1200);
      return look ? 'withdrawn' : (({ ubahgagal: 'failed', ubahputus: 'cut_off', kelompok: 'group' } as const)[story as 'kelompok'] ?? 'withdrawn');
    },
    interrupted: async () => story === 'terputus',
    dismissInterrupted: () => browser.storage.local.remove(KEY),
  };
}
