package dev.ikrar.sulo.core.request

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.json.asInteger
import dev.ikrar.sulo.core.json.asObject
import dev.ikrar.sulo.core.json.asText
import dev.ikrar.sulo.core.json.parseJson
import dev.ikrar.sulo.core.model.ClientRefusal
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.net.Outgoing
import dev.ikrar.sulo.core.net.formBody
import dev.ikrar.sulo.core.net.parseForm
import dev.ikrar.sulo.core.platform.FileUpload
import dev.ikrar.sulo.core.platform.FormField
import dev.ikrar.sulo.core.platform.HttpReply
import dev.ikrar.sulo.core.presensi.ScanLink
import dev.ikrar.sulo.core.presensi.readScanReply
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.write.DROP_PATH
import dev.ikrar.sulo.core.write.SESSKEY_FORM_MARKER
import dev.ikrar.sulo.core.write.SubmitStep
import dev.ikrar.sulo.core.write.UPLOAD_FILE_FIELD
import dev.ikrar.sulo.core.write.UPLOAD_PATH
import dev.ikrar.sulo.core.write.WriteFeature
import dev.ikrar.sulo.core.write.checkWrite
import dev.ikrar.sulo.core.write.isAllowed
import dev.ikrar.sulo.core.write.writeAllowed
import dev.ikrar.sulo.core.write.writeBody
import dev.ikrar.sulo.core.write.writeOfBody
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Writing to SIKOLA, apart from [MoodleClient] on purpose: sync and background work never get this. Every write is the
 * user's own tap, for the account [user] they see on the screen, and is sent at most once.
 */
public interface MoodleWriter {
    public suspend fun callWrite(call: MoodleCall, user: Long): GateOutcome

    /** One request of a hand-in. */
    public suspend fun submitStep(step: SubmitStep, user: Long): GateOutcome

    /** The one request that hands in a scanned attendance code. [onLeaving] is told just before the code itself goes out. */
    public suspend fun sendScan(link: ScanLink, user: Long, onLeaving: () -> Unit): GateOutcome
}

/** Uses the gate's queue, budget and backoff, so a write waits its turn like any other request. Handing in has no quota. */
public class SikolaWriter(private val gate: SikolaGate) : MoodleWriter {
    private val manual = RequestOptions()
    private val submit = RequestOptions(RequestSource.SUBMIT)
    private val scan = RequestOptions(RequestSource.ATTENDANCE)

    override suspend fun callWrite(call: MoodleCall, user: Long): GateOutcome = gate.logged("write:${call.methodname}") {
        val body = writeBody(call)
        val feature = if (writeOfBody(body) == null) null else checkWrite(call)
        guarded(feature, user, manual) { sesskey ->
            val sent = writeBody(MoodleCall(call.methodname, withSesskey(call.args, sesskey)))
            val url = batchPath(sesskey, gate.settings.noSessionUpdate)
            send(post(url, manual, calls = 1, contentType = "application/json", body = sent), manual) { readWrite(it, call) }
        }
    }

    override suspend fun submitStep(step: SubmitStep, user: Long): GateOutcome = gate.logged("submit:${step.logName}") {
        val feature = WriteFeature.SUBMIT.takeIf { isAllowed(step, user) }
        val outcome = guarded(feature, user, submit, asksWho = step !is SubmitStep.Read) { sesskey -> sendStep(step, sesskey) }
        if (outcome.kind == OutcomeKind.INVALID_SESSKEY) badResponse("invalid sesskey") else outcome
    }

    override suspend fun sendScan(link: ScanLink, user: Long, onLeaving: () -> Unit): GateOutcome = gate.logged("scan") {
        guarded(WriteFeature.ATTENDANCE, user, scan) {
            onLeaving()
            send(Outgoing(link.url, "GET", trigger = scan.source.key), scan, ::readScanReply)
        }
    }

    private suspend fun sendStep(step: SubmitStep, sesskey: String): GateOutcome = when (step) {
        is SubmitStep.Read -> send(Outgoing(Limits.SIKOLA_ORIGIN + step.page.path(step.cmId), "GET", trigger = submit.source.key), submit) { reply ->
            val page = interpretPage(reply)
            if (page.kind == OutcomeKind.OK) GateOutcome(OutcomeKind.PAGE, html = page.html) else page
        }
        is SubmitStep.Upload -> {
            val file = step.file.copy(type = step.file.type.ifEmpty { "application/octet-stream" })
            val upload = FileUpload(UPLOAD_FILE_FIELD, file, step.fields.map { it.filled(sesskey) })
            send(post(UPLOAD_PATH, submit, upload = upload).copy(timeoutMs = Limits.UPLOAD_TIMEOUT_MS), submit) { readJson(it, "upload") }
        }
        is SubmitStep.Drop -> send(form(DROP_PATH, step.body, sesskey), submit) { readJson(it, "drop") }
        is SubmitStep.Save -> send(form(ASSIGN_PAGE, step.body, sesskey), submit, ::readSaved)
        is SubmitStep.HandIn -> send(form(ASSIGN_PAGE, step.body, sesskey), submit, ::readSaved)
        is SubmitStep.Withdraw -> send(form(ASSIGN_PAGE, step.body, sesskey), submit, ::readSaved)
    }

    private fun form(path: String, body: String, sesskey: String) =
        post(path, submit, contentType = "application/x-www-form-urlencoded", body = formBody(parseForm(body).map { it.filled(sesskey) }))

    /**
     * In order: Sulo builds this write, its switch is on, no other account is waiting, and SIKOLA itself names the
     * same account in a request of its own ([asksWho]; not for a page that is only read). Then the checks every
     * request passes.
     */
    private suspend fun guarded(
        feature: WriteFeature?,
        user: Long,
        options: RequestOptions,
        asksWho: Boolean = true,
        task: suspend (sesskey: String) -> GateOutcome,
    ): GateOutcome {
        if (feature == null) return refused(ClientRefusal.NOT_ALLOWLISTED)
        if (!writeAllowed(readRemoteConfig(gate.store), feature)) return refused(ClientRefusal.DISABLED_REMOTELY)
        if (isAccountPending(gate.store) || currentUser(gate.store) != user) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH)
        if (asksWho) {
            val who = gate.batch(listOf(MoodleCalls.sessionTimeRemaining()), options)
            if (who.kind != OutcomeKind.OK) return who
            if (who.results.first().data.asObject()?.get("userid").asInteger() != user) return GateOutcome(OutcomeKind.ACCOUNT_MISMATCH)
        }
        gate.closedReason(options.source)?.let { return refused(it) }
        val sesskey = gate.host.sesskey()
        return if (sesskey.isNullOrEmpty()) refused(ClientRefusal.NO_SESSKEY) else task(sesskey)
    }

    /** Once. An answer that asks to sign in only makes the gate ask about the session, never send the write again. */
    private suspend fun send(outgoing: Outgoing, options: RequestOptions, read: (HttpReply) -> GateOutcome): GateOutcome {
        val outcome = gate.send(outgoing, options, read)
        return if (outcome.kind == OutcomeKind.LOGIN_REQUIRED) gate.settleLogin(outcome, options) else outcome
    }

    private fun post(path: String, options: RequestOptions, calls: Int = 0, contentType: String? = null, body: String? = null, upload: FileUpload? = null) =
        Outgoing(Limits.SIKOLA_ORIGIN + path, "POST", contentType, body, upload, trigger = options.source.key, calls = calls)
}

private fun FormField.filled(sesskey: String): FormField =
    if (name == "sesskey" && value == SESSKEY_FORM_MARKER) copy(value = sesskey) else this

private fun withSesskey(args: JsonObject, sesskey: String): JsonObject {
    val form = args["formdata"].asText() ?: return args
    return JsonObject(args + ("formdata" to JsonPrimitive(formBody(parseForm(form).map { it.filled(sesskey) }))))
}

private fun readWrite(reply: HttpReply, call: MoodleCall): GateOutcome {
    val outcome = interpretBatch(reply, listOf(call))
    if (outcome.kind != OutcomeKind.OK) return outcome
    val result = outcome.results.first()
    return if (result.isOk) GateOutcome(OutcomeKind.OK, data = result.data) else GateOutcome(OutcomeKind.WRITE_ERROR, errorcode = result.errorcode)
}

private val SubmitStep.logName: String
    get() = when (this) {
        is SubmitStep.Read -> page.key
        is SubmitStep.Upload -> "upload"
        is SubmitStep.Save -> "save"
        is SubmitStep.HandIn -> "handIn"
        is SubmitStep.Drop -> "drop"
        is SubmitStep.Withdraw -> "withdraw"
    }

/** What the file manager's own addresses answer. */
private fun readJson(reply: HttpReply, what: String): GateOutcome = when {
    reply.isRedirect -> loginRequired("${what}_redirect")
    !reply.isSuccess -> httpError(reply.status)
    else -> parseJson(reply.body)?.let { GateOutcome(OutcomeKind.JSON, data = it) } ?: badResponse("$what answer not json")
}

private fun readSaved(reply: HttpReply): GateOutcome = when {
    reply.isRedirect -> GateOutcome(OutcomeKind.REDIRECTED)
    reply.isSuccess -> GateOutcome(OutcomeKind.FORM_AGAIN)
    else -> httpError(reply.status)
}
