// The shared submit vectors (packages/core/src/write/submit-vectors.json):
// what the phone's native side lets through for "Kumpulkan", and what of the
// submission page it hands JavaScript. Kotlin (SikolaSubmitTest) and Swift
// (SuloTests) run the same file. Regenerate with UPDATE_SUBMIT_VECTORS=1.

import { readFileSync, writeFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { SESSKEY_FORM_MARKER } from '@sulo/core/moodle/write-calls';
import { checkSubmitStep, parseSubmissionForm, saveBody, submissionPageForJs, SUBMIT_MAX_BYTES, uploadFields, type SubmissionForm } from '@sulo/core/write/submission-form';

const FILE = new URL('../../../packages/core/src/write/submit-vectors.json', import.meta.url);
const M = SESSKEY_FORM_MARKER;
const SECRET = 'SESSKEY1234';

const FORM: SubmissionForm = { cmid: 4242, lastModified: 1790000000, draftItemId: 555001, fileCount: 1, maxFiles: 10, maxBytes: 104857600, accepted: ['.pdf'], uploadRepoId: 5, contextId: 3001, clientId: '5f2a9c0d1e3b4' };
const fields = uploadFields(FORM, 'Laporan 2.pdf');
const swap = (key: string, value: string) => fields.map(([k, v]) => [k, k === key ? value : v] as [string, string]);

const uploads: { name: string; fields: [string, string][]; fileName: string; size: number }[] = [
  { name: 'the file picker fields', fields, fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'a real sesskey', fields: swap('sesskey', SECRET), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'a title not the file name', fields: swap('title', 'other.pdf'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'another repository kind', fields: swap('env', 'editor'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'a save path elsewhere', fields: swap('savepath', '/x/'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'no draft item', fields: swap('itemid', '0'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'repository as text', fields: swap('repo_id', 'five'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'a field left out', fields: fields.filter(([k]) => k !== 'author'), fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'an extra field', fields: [...fields, ['overwrite', '1']], fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'fields out of order', fields: [fields[1]!, fields[0]!, ...fields.slice(2)], fileName: 'Laporan 2.pdf', size: 1000 },
  { name: 'a path in the name', fields: swap('title', '../a.pdf').map(([k, v]) => [k, v] as [string, string]), fileName: '../a.pdf', size: 1000 },
  { name: 'an empty file', fields, fileName: 'Laporan 2.pdf', size: 0 },
  { name: 'over the limit', fields, fileName: 'Laporan 2.pdf', size: SUBMIT_MAX_BYTES + 1 },
];

const body = saveBody(FORM, 'Simpan perubahan');
const saves: { name: string; body: string }[] = [
  { name: 'the form fields', body },
  { name: 'a real sesskey', body: body.replace(`sesskey=${M}`, `sesskey=${SECRET}`) },
  { name: 'submit for grading', body: body.replace('action=savesubmission', 'action=submit') },
  { name: 'an extra field', body: `${body}&onlinetext_editor%5Btext%5D=x` },
  { name: 'a field left out', body: body.replace('&mform_isexpanded_id_submissionheader=1', '') },
  { name: 'two sesskeys', body: `${body}&sesskey=${M}` },
  { name: 'no draft', body: body.replace('files_filemanager=555001', 'files_filemanager=0') },
  { name: 'cmid zero', body: body.replace('id=4242', 'id=0') },
  { name: 'not a form', body: 'nope' },
];

/** The shape of SIKOLA's submission page (Moodle 4.4), synthetic values only. */
const page = (form: string) => `<html><head><script>M.cfg = {"sesskey":"${SECRET}"};</script></head><body>
<nav>Ayu Lestari</nav>
${form}
<script>M.form_filemanager.init(Y, {"maxbytes":104857600,"maxfiles":"10","accepted_types":[".pdf"],"context":{"id":3001,"contextlevel":70},"env":"filemanager","itemid":555001,"filecount":1,"client_id":"5f2a9c0d1e3b4","author":"Ayu Lestari","filepicker":{"repositories":{"5":{"id":"5","name":"Upload a file","type":"upload"}}}});</script>
<script>require(['core/first'], function() { M.util.js_complete("${SECRET}"); });</script>
</body></html>`;
const theForm = `<form autocomplete="off" action="https://sikola-v2.unhas.ac.id/mod/assign/view.php" method="post" accept-charset="utf-8" id="mform1_x" class="mform">
<input name="lastmodified" type="hidden" value="1790000000" />
<input name="id" type="hidden" value="4242" />
<input name="action" type="hidden" value="savesubmission" />
<input name="sesskey" type="hidden" value="${SECRET}" />
<input name="_qf__mod_assign_submission_form" type="hidden" value="1" />
<input value="555001" name="files_filemanager" type="hidden" />
<input type="submit" name="submitbutton" value="Simpan perubahan" />
</form>`;
const pages: { name: string; html: string; secrets: string[] }[] = [
  { name: 'the submission page', html: page(theForm), secrets: [SECRET] },
  { name: 'no form (closed)', html: page('<div class="alert">Closed</div>'), secrets: [SECRET] },
  { name: 'a short secret is left alone', html: page(theForm), secrets: ['abc'] },
];

const compute = () => ({
  marker: M,
  maxBytes: SUBMIT_MAX_BYTES,
  uploads: uploads.map((u) => ({ ...u, allowed: checkSubmitStep({ kind: 'upload', fields: u.fields, file: { name: u.fileName, type: '', bytes: { byteLength: u.size } as Uint8Array } }) })),
  saves: saves.map((s) => {
    const id = Number(new URLSearchParams(s.body).get('id'));
    return { ...s, allowed: Number.isSafeInteger(id) && id > 0 && checkSubmitStep({ kind: 'save', cmid: id, body: s.body }) ? id : null };
  }),
  pages: pages.map((p) => ({ ...p, forJs: submissionPageForJs(p.html, p.secrets) })),
});

describe('submit vectors', () => {
  const fresh = compute();
  if (process.env.UPDATE_SUBMIT_VECTORS === '1') writeFileSync(FILE, `${JSON.stringify(fresh, null, 1)}\n`);
  it('the reference still gives the stored vectors (Kotlin and Swift read the same file)', () => {
    expect(JSON.parse(readFileSync(FILE, 'utf8'))).toEqual(fresh);
  });
  it('lets exactly the built upload and save through', () => {
    expect(fresh.uploads.filter((u) => u.allowed).map((u) => u.name)).toEqual(['the file picker fields']);
    expect(fresh.saves.filter((s) => s.allowed !== null).map((s) => s.name)).toEqual(['the form fields']);
  });
  it('hands JavaScript the form and the file manager only, with no sesskey and no name from the page', () => {
    const forJs = fresh.pages[0]!.forJs;
    expect(forJs).not.toContain(SECRET);
    expect(forJs).not.toContain('<nav>');
    expect(forJs).not.toContain('M.cfg');
    expect(forJs).not.toContain('js_complete');
    expect(parseSubmissionForm(forJs, 4242)).toEqual(parseSubmissionForm(page(theForm), 4242));
    expect(fresh.pages[1]!.forJs).toBe('');
  });
});
