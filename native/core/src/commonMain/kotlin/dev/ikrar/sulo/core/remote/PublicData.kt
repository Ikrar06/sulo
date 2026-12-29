package dev.ikrar.sulo.core.remote

import dev.ikrar.sulo.core.calendar.AcademicCalendar
import dev.ikrar.sulo.core.calendar.movedDates
import dev.ikrar.sulo.core.calendar.parseCalendar
import dev.ikrar.sulo.core.net.Scheduler
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.radar.logNews
import dev.ikrar.sulo.core.request.Limits
import dev.ikrar.sulo.core.storage.StoreTurn
import dev.ikrar.sulo.core.time.Clock
import dev.ikrar.sulo.core.time.localDateKey

public const val CALENDAR_KEY: String = "global:calendar"
internal const val CALENDAR_FILE_KEY: String = "global:remoteFile:calendar"

internal const val CONFIG_FILE_KEY: String = "global:remoteFile:config"

// An app that is opened reads again after this many hours, instead of once a day.
private const val CALENDAR_OPENED_GAP_H = 6
private const val CONFIG_OPENED_GAP_H = 1

/** While Sulo checks by itself, so a stop for everyone arrives the same day. */
private const val CONFIG_WATCH_GAP_H = 6

/** The days of the academic calendar are days here. */
private const val CAMPUS_ZONE = "Asia/Makassar"

public enum class CalendarRefresh {
    NOT_DUE,
    UNCHANGED,
    ACCEPTED,

    /** Valid, but not newer than what is here. */
    KEPT,
    INVALID,
    FAILED,
}

/**
 * What Sulo publishes for every phone: data only, checked before it is kept, and the last good copy stays when a read
 * fails. [bundledCalendar] is the file the app was built with, as text. One per app, on its one scheduler.
 */
public class PublicData(
    scheduler: Scheduler,
    private val store: KeyValueStore,
    private val clock: Clock,
    random: () -> Double,
    bundledCalendar: String,
    private val turn: StoreTurn,
) {
    private val files = PublicFiles(scheduler, store, clock, random)
    private val bundled = requireNotNull(parseCalendar(bundledCalendar)) { "the calendar built into the app is not valid" }

    /** The newer of the last download and the copy in the app, with the days off the config names. */
    public suspend fun calendar(): AcademicCalendar = published().withFreeDays(parseThemes(readRemoteConfig(store).themes))

    private suspend fun published(): AcademicCalendar =
        store.get(CALENDAR_KEY)?.let(::parseCalendar)?.takeIf(bundled::isReplacedBy) ?: bundled

    /** [isOpened] when the app came to the foreground. */
    public suspend fun refreshCalendar(isOpened: Boolean): CalendarRefresh {
        val gap = if (isOpened) CALENDAR_OPENED_GAP_H else DAILY_GAP_H
        val answer = files.read(Limits.CALENDAR_URL, CALENDAR_FILE_KEY, "calendar", gap)
        return when (answer.kind) {
            PublicRead.NOT_DUE -> CalendarRefresh.NOT_DUE
            PublicRead.UNCHANGED -> CalendarRefresh.UNCHANGED
            PublicRead.FAILED -> CalendarRefresh.FAILED
            PublicRead.CHANGED -> keep(answer.text.orEmpty())
        }
    }

    /**
     * The config in force afterwards. A failed read or a file that is not valid leaves the last good one;
     * [RemoteConfig.fetchedAt] is the last try and [RemoteConfig.okAt] the last good read.
     */
    public suspend fun refreshConfig(isOpened: Boolean): RemoteConfig = refreshConfig(if (isOpened) CONFIG_OPENED_GAP_H else DAILY_GAP_H)

    internal suspend fun refreshWatchConfig(): RemoteConfig = refreshConfig(CONFIG_WATCH_GAP_H)

    private suspend fun refreshConfig(gap: Int): RemoteConfig {
        val current = readRemoteConfig(store)
        // Never read, or what is stored cannot be read: read now, and as if new. The digest would answer "unchanged".
        if (current.fetchedAt == 0L) store.remove(listOf(CONFIG_FILE_KEY))
        val answer = files.read(Limits.REMOTE_CONFIG_URL, CONFIG_FILE_KEY, "remote-config", gap)
        if (answer.kind == PublicRead.NOT_DUE) return current
        val now = clock.nowSeconds()
        val okAt = if (answer.kind == PublicRead.UNCHANGED) now else current.okAt
        val next = answer.text?.let { parseRemoteConfig(it, readAt = now) } ?: current.copy(fetchedAt = now, okAt = okAt)
        store.writeJson(REMOTE_CONFIG_KEY, next)
        return next
    }

    private suspend fun keep(text: String): CalendarRefresh {
        val incoming = parseCalendar(text) ?: return CalendarRefresh.INVALID
        if (!published().isReplacedBy(incoming)) return CalendarRefresh.KEPT
        val before = published()
        val now = clock.nowSeconds()
        turn.run {
            store.set(CALENDAR_KEY, text)
            logNews(store, movedDates(before, incoming, localDateKey(now, CAMPUS_ZONE)), now)
        }
        return CalendarRefresh.ACCEPTED
    }
}
