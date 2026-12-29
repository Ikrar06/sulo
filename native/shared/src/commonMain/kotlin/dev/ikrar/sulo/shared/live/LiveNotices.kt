package dev.ikrar.sulo.shared.live

import dev.ikrar.sulo.core.feedback.AskMoment
import dev.ikrar.sulo.core.feedback.AskReply
import dev.ikrar.sulo.core.feedback.answerAsk
import dev.ikrar.sulo.core.feedback.decideAsk
import dev.ikrar.sulo.core.feedback.feedbackAsk
import dev.ikrar.sulo.core.model.SkipReason
import dev.ikrar.sulo.core.model.SyncOutcome
import dev.ikrar.sulo.core.model.SyncResult
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.remote.Release
import dev.ikrar.sulo.core.remote.RemoteConfig
import dev.ikrar.sulo.core.remote.SuloApp
import dev.ikrar.sulo.core.remote.androidRelease
import dev.ikrar.sulo.core.remote.broadcastsFor
import dev.ikrar.sulo.core.remote.dismissRelease
import dev.ikrar.sulo.core.remote.greetingOn
import dev.ikrar.sulo.core.remote.iosRelease
import dev.ikrar.sulo.core.remote.readDismissal
import dev.ikrar.sulo.core.remote.readRemoteConfig
import dev.ikrar.sulo.core.request.NativeLimits
import dev.ikrar.sulo.core.storage.UserKeys
import dev.ikrar.sulo.core.storage.currentUser
import dev.ikrar.sulo.core.storage.readUser
import dev.ikrar.sulo.core.sync.readSyncStatus
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDate
import dev.ikrar.sulo.core.view.StatusLine
import dev.ikrar.sulo.core.view.readStatusLine
import dev.ikrar.sulo.shared.Broadcast
import dev.ikrar.sulo.shared.BroadcastAction
import dev.ikrar.sulo.shared.BroadcastLevel
import dev.ikrar.sulo.shared.NewVersion
import dev.ikrar.sulo.shared.NoticeFacts
import dev.ikrar.sulo.shared.NoticeMemory
import dev.ikrar.sulo.shared.Trouble
import dev.ikrar.sulo.shared.TroubleKind

/** Ids apart by a space, which no id has. */
private const val CLOSED_KEY = "global:closedMessages"
private const val NEWS_SHOWN_KEY = "global:newsShownFor"

/** What stands on "Hari ini" beside the student's own things. The core judges, this only puts it in the pages' words. */
internal class LiveNotices(private val store: KeyValueStore, private val clock: Clock, private val versionCode: Int, private val isAndroid: Boolean) {
    /** [isKnown]: someone who was here with an earlier version hears what is new, and a new student does not. */
    suspend fun memory(isKnown: Boolean): NoticeMemory {
        val isSeen = !isKnown || store.get(NEWS_SHOWN_KEY) == versionCode.toString()
        if (!isKnown) store.set(NEWS_SHOWN_KEY, versionCode.toString())
        return NoticeMemory(
            closed = store.get(CLOSED_KEY).orEmpty().split(' ').filter { it.isNotEmpty() }.toSet(),
            versionLater = readDismissal(store)?.let { it.versionCode to it.at },
            whatsNewSeen = isSeen,
        )
    }

    suspend fun facts(): NoticeFacts {
        val now = clock.nowSeconds()
        val config = readRemoteConfig(store)
        val app = if (isAndroid) SuloApp.ANDROID else SuloApp.IOS
        return NoticeFacts(
            trouble = trouble(config),
            broadcasts = config.broadcastsFor(app, versionCode.toLong(), now).map(::shown),
            version = release(config)?.takeIf { it.versionCode > versionCode }?.let(::shown),
            newCourses = currentUser(store)?.let { readUser(store, it, UserKeys.onboarding).reviewSuggested.size } ?: 0,
            // The page itself holds the question back while something is wrong or a newer version waits.
            asks = decideAsk(store, now, AskMoment(isOnboarded = true, hasReleaseNotice = false, hasProblem = false)).ask != null,
            greeting = config.greetingOn(clock.localDate())?.let { it.title.id to it.line.id },
        )
    }

    /** Only what the student just answered is written. */
    suspend fun keep(before: NoticeMemory, now: NoticeMemory) {
        val config = readRemoteConfig(store)
        val at = clock.nowSeconds()
        if (now.closed != before.closed) store.set(CLOSED_KEY, now.closed.joinToString(" "))
        if (now.whatsNewSeen && !before.whatsNewSeen) store.set(NEWS_SHOWN_KEY, versionCode.toString())
        if (now.versionLater != before.versionLater) release(config)?.takeIf { it.versionCode == now.versionLater?.first }?.let { dismissRelease(store, it, at) }
        val reply = when {
            now.askDone && !before.askDone -> AskReply.NEVER
            now.askLater != before.askLater -> AskReply.LATER
            else -> return
        }
        feedbackAsk(config)?.let { answerAsk(store, it, reply, at) }
    }

    private fun release(config: RemoteConfig): Release? = if (isAndroid) androidRelease(config) else iosRelease(config)

    private suspend fun trouble(config: RemoteConfig): Trouble? {
        // Without anyone signed in there is nothing that could be in trouble.
        if (currentUser(store) == null) return null
        return when (readStatusLine(store, clock, isOnline = true, areNotificationsAllowed = true, NativeLimits.gateSettings())) {
            StatusLine.DISABLED_REMOTELY -> Trouble(TroubleKind.STOPPED, config.message)
            StatusLine.SESSION_EXPIRED -> Trouble(TroubleKind.SESSION_ENDED)
            StatusLine.OFFLINE -> Trouble(TroubleKind.OFFLINE)
            StatusLine.PARSER_BROKEN -> Trouble(TroubleKind.CHANGED)
            StatusLine.SIKOLA_ACTION -> Trouble(TroubleKind.NEEDS_SIKOLA)
            StatusLine.DAY_LIMIT -> Trouble(TroubleKind.RESTING)
            else -> Trouble(TroubleKind.UNREACHABLE).takeIf { isUnreachable(readSyncStatus(store).lastOutcome) }
        }
    }

    private fun isUnreachable(last: SyncOutcome?): Boolean = last?.status == SyncResult.SERVER_ERROR || last?.reason == SkipReason.BACKING_OFF

    private fun shown(release: Release) = NewVersion(
        name = release.versionName, code = release.versionCode, notes = release.notes?.id.orEmpty(), required = versionCode < release.minVersionCode,
        requiredFrom = release.requiredFrom, readOnlyAllowed = release.isReadOnlyAllowed, link = release.url,
    )

    private fun shown(message: dev.ikrar.sulo.core.remote.Broadcast) = Broadcast(
        message.id, BroadcastLevel.valueOf(message.level.name), message.title.id, message.line.id, message.body.id, message.start, message.end,
        BroadcastAction.valueOf(message.action.name),
    )
}
