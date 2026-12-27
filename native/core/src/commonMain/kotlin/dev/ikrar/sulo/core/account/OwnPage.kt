package dev.ikrar.sulo.core.account

import dev.ikrar.sulo.core.html.pageUserId
import dev.ikrar.sulo.core.model.RequestSource
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.request.MoodleClient
import dev.ikrar.sulo.core.request.OutcomeKind
import dev.ikrar.sulo.core.request.RequestOptions

internal enum class PageStatus {
    OK,

    /** [OwnPage.reason] says why. */
    FAILED,

    /** It answers for another account: nothing of it is kept, and the user is asked. */
    ACCOUNT_MISMATCH,

    /** It names no account. */
    USER_UNVERIFIED,
}

internal class OwnPage(val status: PageStatus, val html: String = "", val reason: String? = null)

/** A page of SIKOLA that shows the student's own data, checked to be this account's. */
internal suspend fun ownPage(client: MoodleClient, store: KeyValueStore, userId: Long, path: String, source: RequestSource, now: Long): OwnPage {
    val page = client.fetchPage(path, RequestOptions(source))
    val html = page.html
    if (page.kind != OutcomeKind.OK || html == null) return OwnPage(PageStatus.FAILED, reason = page.refusal?.name ?: page.kind.key)
    val seen = pageUserId(html) ?: return OwnPage(PageStatus.USER_UNVERIFIED)
    if (seen == userId) return OwnPage(PageStatus.OK, html)
    markPending(store, seen, now)
    return OwnPage(PageStatus.ACCOUNT_MISMATCH)
}
