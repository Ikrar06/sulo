import { describe, expect, it } from 'vitest';
import type { MoodleWriter, SubmitOutcome } from '@sulo/core/moodle/client';
import { createMoodleClient } from '@sulo/core/moodle/client';
import { SESSKEY_FORM_MARKER, WRITE_FEATURES } from '@sulo/core/moodle/write-calls';
import { REMOTE_CONFIG_KEY } from '@sulo/core/remote/remote-config';
import { CURRENT_USER_KEY } from '@sulo/core/storage';
import type { UserId } from '@sulo/core/types';
import { checkSubmitStep, isEditSubmissionUrl, parseSubmissionForm, saveBody, uploadFields, type SubmitStep } from '@sulo/core/write/submission-form';
import { submitFile } from '@sulo/core/write/submit';
import { fakeFetch, fixedClock, jsonResponse, memoryStore } from './helpers';

const CMID = 4242;
const USER = 7 as UserId;
const NOW = 1_795_000_000;

/** The shape of SIKOLA's submission form (Moodle 4.4), synthetic values only. */
function formPage(opts: { files?: number; extra?: string; cmid?: number } = {}) {
  return `<html><body>
<form autocomplete="off" action="https://sikola-v2.unhas.ac.id/mod/assign/view.php" method="post" accept-charset="utf-8" id="mform1_x" class="mform">
<input name="lastmodified" type="hidden" value="1790000000" />
<input name="id" type="hidden" value="${opts.cmid ?? CMID}" />
<input name="userid" type="hidden" value="7" />
<input name="action" type="hidden" value="savesubmission" />
<input name="sesskey" type="hidden" value="SESSKEY1234" />
<input name="_qf__mod_assign_submission_form" type="hidden" value="1" />
<input name="mform_isexpanded_id_submissionheader" type="hidden" value="1" />
<input value="555001" name="files_filemanager" type="hidden" />
${opts.extra ?? ''}
<input type="submit" class="btn btn-primary" name="submitbutton" id="id_submitbutton" value="Simpan perubahan" />
<input type="submit" class="btn btn-secondary" name="cancel" value="Batal" />
</form>
<script>M.form_filemanager.init(Y, {"maxbytes":104857600,"areamaxbytes":-1,"maxfiles":"10","subdirs":1,"accepted_types":[".pdf",".docx"],"return_types":15,"context":{"id":3001,"contextlevel":70},"env":"filemanager","itemid":555001,"filecount":${opts.files ?? 1},"client_id":"5f2a9c0d1e3b4","filepicker":{"repositories":{"4":{"id":"4","name":"Recent files","type":"recent"},"5":{"id":"5","name":"Upload a file","type":"upload"}}}});</script>
</body></html>`;
}

describe('reading the submission form', () => {
  it('reads the draft, limits and upload repository of a form it fully knows', () => {
    const read = parseSubmissionForm(formPage(), CMID);
    expect(read).toEqual({
      kind: 'form',
      form: { cmid: CMID, lastModified: 1790000000, draftItemId: 555001, fileCount: 1, maxFiles: 10, maxBytes: 104857600, accepted: ['.pdf', '.docx'], uploadRepoId: 5, contextId: 3001, clientId: '5f2a9c0d1e3b4' },
    });
  });

  it('refuses a form with any other field (online text would be emptied), and a page without the form', () => {
    expect(parseSubmissionForm(formPage({ extra: '<textarea name="onlinetext_editor[text]"></textarea>' }), CMID)).toEqual({ kind: 'unsupported', field: 'onlinetext_editor[text]' });
    expect(parseSubmissionForm(formPage({ extra: '<input type="checkbox" name="submissionstatement" value="1" />' }), CMID).kind).toBe('unsupported');
    expect(parseSubmissionForm('<html><div class="alert">closed</div></html>', CMID)).toEqual({ kind: 'closed' });
    expect(parseSubmissionForm(formPage({ cmid: 1 }), CMID)).toEqual({ kind: 'closed' });
  });

  it('knows the form address and nothing like it', () => {
    expect(isEditSubmissionUrl(`/mod/assign/view.php?id=${CMID}&action=editsubmission`)).toBe(true);
    for (const no of [`/mod/assign/view.php?id=${CMID}`, `/mod/assign/view.php?id=${CMID}&action=submit`, `/mod/assign/view.php?id=${CMID}&action=editsubmission&userid=8`, 'https://example.org/mod/assign/view.php?id=1&action=editsubmission']) {
      expect(isEditSubmissionUrl(no)).toBe(false);
    }
  });
});

describe('the steps the gateway accepts', () => {
  const form = (parseSubmissionForm(formPage(), CMID) as Extract<ReturnType<typeof parseSubmissionForm>, { kind: 'form' }>).form;
  const file = { name: 'laporan.pdf', type: 'application/pdf', bytes: new Uint8Array([37, 80, 68, 70]) };

  it('accepts exactly what Sulo builds', () => {
    expect(checkSubmitStep({ kind: 'form', cmid: CMID })).toBe(true);
    expect(checkSubmitStep({ kind: 'upload', fields: uploadFields(form, file.name), file })).toBe(true);
    expect(checkSubmitStep({ kind: 'save', cmid: CMID, body: saveBody(form, 'Simpan') })).toBe(true);
  });

  it('refuses a real sesskey, an extra field, another action or another assignment', () => {
    const fields = uploadFields(form, file.name);
    const real = fields.map(([k, v]) => [k, k === 'sesskey' ? 'SESSKEY1234' : v] as [string, string]);
    expect(checkSubmitStep({ kind: 'upload', fields: real, file })).toBe(false);
    expect(checkSubmitStep({ kind: 'upload', fields: [...fields, ['overwrite', '1']], file })).toBe(false);
    expect(checkSubmitStep({ kind: 'upload', fields, file: { ...file, name: '../x.pdf' } })).toBe(false);
    expect(checkSubmitStep({ kind: 'upload', fields, file: { ...file, bytes: new Uint8Array() } })).toBe(false);
    const body = saveBody(form, 'Simpan');
    expect(checkSubmitStep({ kind: 'save', cmid: CMID + 1, body })).toBe(false);
    expect(checkSubmitStep({ kind: 'save', cmid: CMID, body: body.replace('savesubmission', 'submit') })).toBe(false);
    expect(checkSubmitStep({ kind: 'save', cmid: CMID, body: `${body}&submissionstatement=1` })).toBe(false);
  });
});

function fakeWriter(plan: { files: number[]; upload?: unknown; save?: SubmitOutcome['kind'] }) {
  const steps: SubmitStep['kind'][] = [];
  let reads = 0;
  const w: Pick<MoodleWriter, 'submitStep'> = {
    submitStep: async (step) => {
      steps.push(step.kind);
      if (step.kind === 'form') return { kind: 'page', html: formPage({ files: plan.files[Math.min(reads++, plan.files.length - 1)] }) };
      if (step.kind === 'upload') return { kind: 'json', data: plan.upload ?? { url: 'x', id: 555001, file: 'laporan.pdf' } };
      return { kind: plan.save ?? 'redirected' } as SubmitOutcome;
    },
  };
  return { w, steps };
}

describe('submitting a file', () => {
  const file = { name: 'laporan.pdf', type: 'application/pdf', bytes: new Uint8Array([37, 80, 68, 70]) };

  it('reads the form, uploads, saves, and sees one more file', async () => {
    const { w, steps } = fakeWriter({ files: [1, 2] });
    expect(await submitFile(w, USER, CMID, file)).toEqual({ kind: 'submitted' });
    expect(steps).toEqual(['form', 'upload', 'save', 'form']);
  });

  it('stops before saving when a file with the name is there, and says when SIKOLA did not take it', async () => {
    const exists = fakeWriter({ files: [1], upload: { event: 'fileexists', newfile: {}, existingfile: {} } });
    expect(await submitFile(exists.w, USER, CMID, file)).toEqual({ kind: 'exists' });
    expect(exists.steps).toEqual(['form', 'upload']);
    expect(await submitFile(fakeWriter({ files: [1], save: 'form_again' }).w, USER, CMID, file)).toEqual({ kind: 'not_saved' });
    expect(await submitFile(fakeWriter({ files: [1, 1] }).w, USER, CMID, file)).toEqual({ kind: 'not_saved' });
  });

  it('sends nothing for a file the assignment does not take', async () => {
    const { w, steps } = fakeWriter({ files: [1] });
    expect(await submitFile(w, USER, CMID, { ...file, name: 'laporan.exe' })).toEqual({ kind: 'refused_file', check: 'wrong_type' });
    expect(steps).toEqual(['form']);
  });
});

describe('submitStep in the gateway', () => {
  const ON = { enabled: true, minIntervalMinutes: 180, message: '', fetchedAt: NOW, write: Object.fromEntries(WRITE_FEATURES.map((f) => [f, { enabled: true }])) };

  function setup(config: unknown = ON) {
    const store = memoryStore({ [REMOTE_CONFIG_KEY]: config, [CURRENT_USER_KEY]: 7 });
    const fetch = fakeFetch((call) => {
      if (call.url.includes('/lib/ajax/service.php')) return jsonResponse([{ error: false, data: { userid: 7, timeremaining: 100 } }]);
      if (call.url.includes('repository_ajax.php')) return jsonResponse({ url: 'x', id: 555001, file: 'laporan.pdf' });
      return new Response(formPage(), { status: 200, headers: { 'content-type': 'text/html; charset=utf-8' } });
    });
    const client = createMoodleClient({ fetch, store, clock: fixedClock('2026-12-09', 10, NOW), baseUrl: 'https://sikola-v2.unhas.ac.id', getSesskey: async () => 'SESSKEY001' });
    return { client, fetch };
  }

  it('puts the real sesskey in the upload and the save in the extension, after asking who is signed in', async () => {
    const { client, fetch } = setup();
    const form = (parseSubmissionForm(formPage(), CMID) as Extract<ReturnType<typeof parseSubmissionForm>, { kind: 'form' }>).form;
    const file = { name: 'laporan.pdf', type: 'application/pdf', bytes: new Uint8Array([37, 80, 68, 70]) };
    expect((await client.submitStep({ kind: 'upload', fields: uploadFields(form, file.name), file }, { source: 'manual', expectUser: USER })).kind).toBe('json');
    const upload = fetch.calls.at(-1)!;
    expect((upload.init?.body as FormData).get('sesskey')).toBe('SESSKEY001');
    expect(fetch.calls.at(-2)!.url).toContain('/lib/ajax/service.php');
    await client.submitStep({ kind: 'save', cmid: CMID, body: saveBody(form, 'Simpan') }, { source: 'manual', expectUser: USER });
    expect(new URLSearchParams(String(fetch.calls.at(-1)!.init?.body)).get('sesskey')).toBe('SESSKEY001');
  });

  it('sends nothing while the maintainer has the feature off, or for a step Sulo does not build', async () => {
    const off = setup({ ...ON, write: {} });
    expect(await off.client.submitStep({ kind: 'form', cmid: CMID }, { source: 'manual', expectUser: USER })).toEqual({ kind: 'refused', reason: 'DISABLED_REMOTELY' });
    const on = setup();
    expect(await on.client.submitStep({ kind: 'save', cmid: CMID, body: `id=${CMID}&action=submit&sesskey=${SESSKEY_FORM_MARKER}` }, { source: 'manual', expectUser: USER })).toEqual({ kind: 'refused', reason: 'NOT_ALLOWLISTED' });
    expect(off.fetch.calls.length + on.fetch.calls.length).toBe(0);
  });
});
