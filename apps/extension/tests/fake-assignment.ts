// An assignment on a SIKOLA that exists only in the tests: it keeps files and a status, and answers with the
// markup of Moodle 4.4's mod_assign (locallib.php, renderer.php, lib/form/filemanager.php). Synthetic values only.
import type { FetchLike } from '@sulo/core/types';

export const HAND_CMID = 4242;
const ORIGIN = 'https://sikola-v2.unhas.ac.id';
export const STATEMENT_HTML = '<div class="text_to_html">Tugas ini hasil kerja saya sendiri &amp; kelompok saya, <a href="https://example.org/x">kecuali yang saya sebut</a>.</div>';
export const STATEMENT = 'Tugas ini hasil kerja saya sendiri & kelompok saya, kecuali yang saya sebut.';

export interface FakeOptions {
  drafts?: boolean;
  statement?: boolean;
  status?: 'new' | 'draft' | 'submitted';
  files?: { name: string; size: number }[];
  maxFiles?: number;
  closed?: boolean;
  /** Other members of the group have to submit too. */
  team?: boolean;
  /** The lecturer allows several attempts: what SIKOLA calls the row that counts them, in the student's language. */
  attempts?: string;
  /** SIKOLA shows a grade. */
  graded?: boolean;
  extra?: string;
  /** Whose form it is, when not the signed-in student's. */
  userid?: number;
  user?: number;
}

export function fakeAssignment(o: FakeOptions = {}) {
  const state = { status: o.status ?? 'new', files: [...(o.files ?? [])], modified: 1_790_000_000, ticked: 0 };
  const log: string[] = [];
  const areas = new Map<string, { name: string; size: number }[]>();
  let nextArea = 555001;
  /** What goes wrong, by the log's name for the request: thrown once, before or after SIKOLA did its part. */
  const faults = new Map<string, 'lost' | 'never' | 'twice' | 'login' | '500' | 'no'>();

  const html = (body: string, status = 200) => new Response(`<!DOCTYPE html><html><body>${body}</body></html>`, { status, headers: { 'content-type': 'text/html; charset=utf-8' } });
  const redirect = () => new Response(null, { status: 303, headers: { location: `${ORIGIN}/mod/assign/view.php?id=${HAND_CMID}&action=view` } });
  const locked = () => o.closed === true || (o.drafts === true && state.status === 'submitted');
  const box = () => `<div class="mb-3 row fitem"><div class="col-md-9 checkbox"><div class="form-check d-flex"><input type="checkbox" name="submissionstatement" class="form-check-input " value="1" id="id_submissionstatement" aria-required="true" >
<span id="id_submissionstatement_description">${STATEMENT_HTML}</span><div class="ml-2 d-flex align-items-center align-self-start"><div class="text-danger" title="Wajib"><i class="icon fa fa-exclamation-circle" title="Wajib" role="img"></i></div></div></div>
<div class="form-control-feedback invalid-feedback" id="id_error_submissionstatement">Harus disetujui</div></div></div>`;

  function form() {
    if (locked()) return html('<div class="errorbox">nopermission</div>', 404);
    const area = String(nextArea++);
    areas.set(area, [...state.files]);
    const list = state.files.map((f) => ({ filename: f.name, filepath: '/', fullname: f.name, size: f.size, filesize: '1 KB', author: 'Ikrar "{}"', license: 'unknown', type: 'file', url: `${ORIGIN}/draftfile.php/1/${f.name}`, icon: 'x'.repeat(3000) }));
    const options = {
      path: [{ name: 'Berkas', path: '/' }], itemid: Number(area), list, filecount: list.length, mainfile: '', maxbytes: 10 * 1024 * 1024, maxfiles: String(o.maxFiles ?? 3), client_id: '5f2a9c0d1e3b4', subdirs: 1,
      accepted_types: ['.pdf', '.docx'], return_types: 15, context: { id: 3001, contextlevel: 70 }, areamaxbytes: -1, filepicker: { repositories: { 5: { id: '5', name: 'Unggah', type: 'upload' } } },
    };
    return html(`<form action="${ORIGIN}/mod/assign/view.php" method="post" id="mform1_x" class="mform"><input name="lastmodified" type="hidden" value="${state.modified}" /><input name="id" type="hidden" value="${HAND_CMID}" />
<input name="userid" type="hidden" value="${o.userid ?? o.user ?? 7}" /><input name="action" type="hidden" value="savesubmission" /><input name="sesskey" type="hidden" value="SESSKEY001" /><input name="_qf__mod_assign_submission_form" type="hidden" value="1" />
<input name="mform_isexpanded_id_submissionheader" type="hidden" value="1" />${o.statement && !o.drafts ? box() : ''}<input value="${area}" name="files_filemanager" type="hidden" id="id_files_filemanager" />${o.extra ?? ''}
<input type="submit" name="submitbutton" value="Simpan perubahan" /><input type="submit" name="cancel" value="Batal" /></form>
<script>M.form_filemanager.set_templates(Y, {"a":"{b}"}); M.form_filemanager.init(Y, ${JSON.stringify(options).replace(/\//g, '\\/')});</script>`);
  }

  function status() {
    const cell = state.status === 'new' ? 'cell c1 lastcol' : `submissionstatus${state.status} cell c1 lastcol`;
    const button = o.drafts && state.status === 'draft' && !o.closed && !(o.team && state.ticked > 0) ? `<form method="get" action="${ORIGIN}/mod/assign/view.php"><input type="hidden" name="id" value="${HAND_CMID}"><input type="hidden" name="action" value="submit"><button type="submit">Kumpulkan</button></form>` : '';
    return html(`<h2>submissionstatussubmitted</h2><div class="submissionstatustable"><h3>Status</h3><div class="box submissionsummarytable"><table class="generaltable"><tbody>${o.team ? '<tr><th>Kelompok</th><td class="cell c1 lastcol">Kelompok 3</td></tr>' : ''}${o.attempts ? `<tr class="">\n<th class="cell c0" style="" scope="row">${o.attempts}</th>\n<td class="cell c1 lastcol" style="">Upaya 1.</td>\n</tr>` : ''}<tr><th>Status pengumpulan</th><td class="${cell}">teks apa pun</td></tr><tr><th>Penilaian</th><td class="submission${o.graded ? '' : 'not'}graded cell c1 lastcol">x</td></tr></tbody></table></div></div>${button}${state.status !== 'new' && !locked() ? `<form method="get" action="${ORIGIN}/mod/assign/view.php"><input type="hidden" name="id" value="${HAND_CMID}"><input type="hidden" name="action" value="removesubmissionconfirm"><button type="submit">x</button></form>` : ''}`);
  }

  const confirm = () =>
    html(state.files.length === 0 ? '<div class="submitforgrading"><h4>Belum siap</h4></div>' : `<div class="submitforgrading"><form action="${ORIGIN}/mod/assign/view.php" method="post" class="mform" id="mform1_y"><input name="id" type="hidden" value="${HAND_CMID}" /><input name="action" type="hidden" value="confirmsubmit" /><input name="sesskey" type="hidden" value="SESSKEY001" />
<input name="_qf__mod_assign_confirm_submission_form" type="hidden" value="1" />${o.statement ? box() : ''}<div>Yakin?</div><input type="submit" name="submitbutton" value="Lanjutkan" /><input type="submit" name="cancel" value="Batal" /></form></div>`);

  function post(body: URLSearchParams) {
    if (body.get('sesskey') !== 'SESSKEY001') return html('sesskey', 404);
    if (body.get('action') === 'savesubmission') {
      const area = areas.get(body.get('files_filemanager') ?? '') ?? [];
      const agreed = !o.statement || o.drafts || body.get('submissionstatement') === '1';
      if (locked() || !agreed || area.length === 0 || (state.status !== 'new' && state.modified > Number(body.get('lastmodified')))) return html('<form class="mform">lagi</form>');
      state.files = area.slice(0, o.maxFiles ?? 3);
      state.status = o.drafts ? 'draft' : 'submitted';
      state.modified += 60;
      return redirect();
    }
    if (body.get('action') === 'removesubmission') {
      // Neither a grade nor a group is looked at, and it goes back to the page either way.
      if (!locked() && body.get('userid') === String(o.user ?? 7)) Object.assign(state, { status: 'new', files: [] });
      return redirect();
    }
    if (body.get('action') !== 'confirmsubmit' || locked() || (o.statement && body.get('submissionstatement') !== '1')) return html('<form class="mform">lagi</form>');
    state.ticked += 1;
    if (!o.team) state.status = 'submitted';
    return redirect();
  }

  function upload(body: FormData) {
    const file = body.get('repo_upload_file') as File;
    const area = areas.get(String(body.get('itemid')))!;
    // clean_param(PARAM_FILE) drops some signs without a word.
    const name = String(body.get('title')).replace(/[&'"<>|`:\\/]/g, '');
    if (area.some((f) => f.name === name)) return Response.json({ event: 'fileexists', newfile: {}, existingfile: {} });
    area.push({ name, size: file.size });
    return Response.json({ url: 'x', id: Number(body.get('itemid')), file: name });
  }

  /** repository/draftfiles_ajax.php, action=delete: only the draft area; `false` when there is no such file. */
  function drop(body: URLSearchParams) {
    const area = areas.get(body.get('itemid') ?? '');
    const at = area?.findIndex((f) => f.name === body.get('filename')) ?? -1;
    if (body.get('sesskey') !== 'SESSKEY001' || body.get('filepath') !== '/' || at < 0) return Response.json(false);
    area!.splice(at, 1);
    return Response.json({ filepath: '/' });
  }

  const fetch: FetchLike = async (input, init) => {
    const url = new URL(String(input));
    if (url.pathname === '/lib/ajax/service.php') {
      log.push('who');
      const fault = faults.get('who');
      faults.delete('who');
      if (fault === 'never' || fault === 'lost') throw new TypeError('network');
      if (fault === '500') return html('', 500);
      if (fault === 'login') return Response.json([{ error: true, exception: { errorcode: 'servicerequireslogin', message: 'x' } }]);
      return Response.json([{ error: false, data: { userid: o.user ?? 7, timeremaining: 100 } }]);
    }
    const action = url.searchParams.get('action');
    const body = init?.body;
    const name = url.pathname.includes('draftfiles_ajax') ? 'drop' : url.pathname.includes('repository_ajax') ? 'upload' : init?.method === 'POST' ? ({ confirmsubmit: 'handIn', removesubmission: 'withdraw' }[new URLSearchParams(String(body)).get('action') ?? ''] ?? 'save') : action === 'editsubmission' ? 'form' : action === 'submit' ? 'confirm' : 'status';
    log.push(name);
    const fault = faults.get(name);
    faults.delete(name);
    if (fault === 'never') throw new TypeError('network');
    if (fault === 'login') return new Response(null, { status: 303, headers: { location: `${ORIGIN}/login/index.php` } });
    if (fault === '500') return html('', 500);
    if (fault === 'no') return Response.json(false);
    const answer = name === 'drop' ? drop(new URLSearchParams(String(body))) : name === 'upload' ? upload(body as FormData) : name === 'form' ? form() : name === 'confirm' ? confirm() : name === 'status' ? status() : post(new URLSearchParams(String(body)));
    if (fault === 'twice') return post(new URLSearchParams(String(body)));
    if (fault === 'lost') throw new TypeError('network');
    return answer;
  };
  return { fetch, state, log, faults };
}
