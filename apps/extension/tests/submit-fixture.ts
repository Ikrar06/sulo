// SIKOLA's assignment submission form (Moodle 4.4), synthetic values only: shared by the submit tests.

export const CMID = 4242;

/** The shape of SIKOLA's submission form (Moodle 4.4), synthetic values only. */
export function formPage(opts: { files?: number; extra?: string; cmid?: number } = {}) {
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
