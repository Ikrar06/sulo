package dev.ikrar.sulo.core.sipakamase

import dev.ikrar.sulo.core.model.ChangeKind
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.platform.readJson
import dev.ikrar.sulo.core.platform.writeJson
import dev.ikrar.sulo.core.text.collapseSpace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Every key of SIPAKAMASE's data starts with this. The app keeps them encrypted, one store per SIKOLA account. */
public const val SIPAKAMASE_DATA_PREFIX: String = "sipakamase:"
internal const val SIPAKAMASE_DATA_KEY = "${SIPAKAMASE_DATA_PREFIX}data"
private const val NEWS_KEY = "${SIPAKAMASE_DATA_PREFIX}news"
private const val NEWS_MAX = 20

/** What goes away when SIPAKAMASE is disconnected. */
internal val SIPAKAMASE_NEWS = setOf(
    ChangeKind.ACTIVITY_STATUS, ChangeKind.ACTIVITY_NEW, ChangeKind.ACTIVITY_COMPANION, ChangeKind.ACTIVITY_SCORED, ChangeKind.COURSE_IN_NEOSIA,
)

/** The five pages Sulo reads, in the order it reads them: what changes most comes first. */
@Serializable
public enum class Fragment {
    /** Activities in progress. */
    @SerialName("running") RUNNING,
    @SerialName("history") HISTORY,

    /** MKPK courses passed and not yet passed. */
    @SerialName("courses") COURSES,

    /** Which passed courses NEOSIA has. */
    @SerialName("claim") CLAIM,

    /** Credits of each activity that no course has yet. */
    @SerialName("conversions") CONVERSIONS,
    ;

    internal val url: String get() = SIPAKAMASE_ORIGIN + SIPAKAMASE_READ_PATHS[ordinal]
}

@Serializable
public enum class ActivityBasis {
    @SerialName("kompetisi") COMPETITION,
    @SerialName("kewirausahaan") ENTREPRENEURSHIP,
    @SerialName("keorganisasian") ORGANISATION,
    @SerialName("kepesertaan") PARTICIPATION,
    @SerialName("pengabdian") COMMUNITY_SERVICE,
    @SerialName("magang") INTERNSHIP,
    @SerialName("minat") TALENT,
    @SerialName("publikasi") PUBLICATION,
    @SerialName("kepesertaan_kompetisi") COMPETITION_PARTICIPATION,
    @SerialName("unknown") UNKNOWN,
}

@Serializable
public enum class ActivityStatus {
    @SerialName("planned") PLANNED,
    @SerialName("done") DONE,
    @SerialName("finished") FINISHED,

    /** Shown as SIPAKAMASE wrote it. */
    @SerialName("unknown") UNKNOWN,
}

@Serializable
public data class Activity(
    val semester: String,
    val basis: ActivityBasis,
    val kind: String,
    val name: String,
    val status: ActivityStatus,
    val statusText: String,
    /** Null in the history, which does not say. */
    val hasCompanion: Boolean?,
    /** Whether there is a score; the score itself is never read. */
    val hasScore: Boolean,
)

@Serializable
public data class CollectedCourse(val name: String, @SerialName("sks") val credits: Double, @SerialName("collected") val collectedCredits: Double)

@Serializable
public data class CourseLists(val passed: List<CollectedCourse>, val notPassed: List<CollectedCourse>)

@Serializable
public data class ClaimCourse(
    val code: String?,
    val name: String,
    @SerialName("sks") val credits: Double,
    /** Null when SIPAKAMASE wrote something Sulo does not know. */
    val inNeosia: Boolean?,
)

@Serializable
public enum class CourseKind {
    @SerialName("reguler") REGULAR,
    @SerialName("mkpk") MKPK,
    @SerialName("unknown") UNKNOWN,
}

@Serializable
public data class ProgrammedCourse(val code: String, val kind: CourseKind)

@Serializable
public data class Claim(val passed: List<ClaimCourse>, val programmed: List<ProgrammedCourse>)

@Serializable
public data class Conversion(/** The activity's name. */ val name: String, @SerialName("sksTotal") val credits: Double, @SerialName("sksUnconverted") val openCredits: Double)

/** Null for a page that was never read. */
@Serializable
public data class SipakamaseParts(
    val running: List<Activity>? = null,
    val history: List<Activity>? = null,
    val courses: CourseLists? = null,
    val claim: Claim? = null,
    val conversions: List<Conversion>? = null,
) {
    /** Each read replaces only its own page. */
    internal fun with(fragment: Fragment, read: SipakamaseParts): SipakamaseParts = when (fragment) {
        Fragment.RUNNING -> copy(running = read.running)
        Fragment.HISTORY -> copy(history = read.history)
        Fragment.COURSES -> copy(courses = read.courses)
        Fragment.CLAIM -> copy(claim = read.claim)
        Fragment.CONVERSIONS -> copy(conversions = read.conversions)
    }
}

@Serializable
public data class SipakamaseData(
    val v: Int,
    /** The last good read of each page. */
    val readAt: Map<Fragment, Long>,
    val changedAt: Map<Fragment, Long>,
    val parts: SipakamaseParts,
) {
    public val lastReadAt: Long? get() = readAt.values.maxOrNull()

    /**
     * Something still changes without the student: an activity that is not finished, or a passed course that is not in
     * NEOSIA. Also true until both pages were read once.
     */
    internal val isWaiting: Boolean
        get() {
            val running = parts.running ?: return true
            val claim = parts.claim ?: return true
            return running.any { it.status != ActivityStatus.FINISHED } || claim.passed.any { it.inNeosia != true }
        }

    public companion object {
        internal const val VERSION = 1
        public val EMPTY: SipakamaseData = SipakamaseData(VERSION, emptyMap(), emptyMap(), SipakamaseParts())
    }
}

internal fun withFragment(data: SipakamaseData, fragment: Fragment, read: SipakamaseParts, now: Long): SipakamaseData {
    val parts = data.parts.with(fragment, read)
    val changedAt = if (parts == data.parts) data.changedAt else data.changedAt + (fragment to now)
    return SipakamaseData(SipakamaseData.VERSION, data.readAt + (fragment to now), changedAt, parts)
}

/** Names are compared without regard to capitals and spaces. */
internal fun nameKey(name: String): String = name.lowercase().collapseSpace()

public data class ActivityLine(
    val activity: Activity,
    val isInProgress: Boolean,
    /** From the conversion page, matched by name; null when it does not list the activity. */
    val credits: Double?,
    val openCredits: Double?,
)

/** Both lists of activities, those in progress first. */
public fun activityLines(data: SipakamaseData): List<ActivityLine> {
    val conversions = data.parts.conversions.orEmpty().associateBy { nameKey(it.name) }
    fun lines(activities: List<Activity>?, isInProgress: Boolean) = activities.orEmpty().map { activity ->
        val found = conversions[nameKey(activity.name)]
        ActivityLine(activity, isInProgress, found?.credits, found?.openCredits)
    }
    return lines(data.parts.running, isInProgress = true) + lines(data.parts.history, isInProgress = false)
}

public suspend fun readSipakamaseData(store: KeyValueStore): SipakamaseData =
    store.readJson<SipakamaseData>(SIPAKAMASE_DATA_KEY)?.takeIf { it.v == SipakamaseData.VERSION } ?: SipakamaseData.EMPTY

/** One activity whose status changed, in SIPAKAMASE's own words. */
@Serializable
public data class StatusNews(val name: String, val from: String, val to: String, val at: Long)

/**
 * An activity moves from one list to the other when it is finished, so both are compared as one. The lists are read one
 * after the other: [gone] holds what left the first and is not in the second yet.
 */
internal fun statusNews(before: SipakamaseData, after: SipakamaseData, now: Long, gone: Map<String, Activity> = emptyMap()): List<StatusNews> {
    val old = gone + byName(before)
    return byName(after).mapNotNull { (key, activity) ->
        val from = old[key]?.statusText
        if (from == null || from == activity.statusText) null else StatusNews(activity.name, from, activity.statusText, now)
    }
}

internal fun byName(data: SipakamaseData): Map<String, Activity> =
    (data.parts.running.orEmpty() + data.parts.history.orEmpty()).associateBy { nameKey(it.name) }

/** Waiting for the notifications, oldest first. */
internal suspend fun readNews(store: KeyValueStore): List<StatusNews> = store.readJson<List<StatusNews>>(NEWS_KEY).orEmpty()

internal suspend fun writeNews(store: KeyValueStore, news: List<StatusNews>): Unit = store.writeJson(NEWS_KEY, news.takeLast(NEWS_MAX))
