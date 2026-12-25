package dev.ikrar.sulo.core.mkpk

import dev.ikrar.sulo.core.sipakamase.ActivityStatus
import dev.ikrar.sulo.core.sipakamase.Connection
import dev.ikrar.sulo.core.sipakamase.ConnectionState
import dev.ikrar.sulo.core.sipakamase.SipakamaseData
import dev.ikrar.sulo.core.sipakamase.nameKey

public enum class MkpkReminderKind {
    /** In the KRS, not passed in SIPAKAMASE yet. Says "belum lulus", never which grade may follow. */
    NOT_PASSED,

    /** Passed, but its grade is not in NEOSIA: it can be claimed. */
    CLAIM,

    /** Passed, but not in the KRS; a claim needs that. */
    NOT_IN_KRS,

    /** Activity credits that no course has yet. */
    CONVERT,

    /** An activity in progress that cannot go on without a companion. */
    NO_COMPANION,
}

public data class MkpkReminder(
    val kind: MkpkReminderKind,
    /** Null for CONVERT. */
    val name: String? = null,
    /** CONVERT: how many credits, of how many activities. */
    val credits: Double? = null,
    val activities: Int? = null,
)

/** What the student can do now, from both sources. A page that was never read gives no reminder. */
public fun mkpkReminders(data: SipakamaseData, progress: MkpkProgress): List<MkpkReminder> {
    val open = data.parts.conversions.orEmpty().filter { it.openCredits > 0 }
    val convert = MkpkReminder(MkpkReminderKind.CONVERT, credits = sumOfCredits(open.map { it.openCredits }), activities = open.size)
    val alone = data.parts.running.orEmpty().filter { it.hasCompanion == false && it.status != ActivityStatus.FINISHED }
    return named(MkpkReminderKind.NOT_PASSED, notPassed(data, progress)) +
        named(MkpkReminderKind.CLAIM, data.parts.claim?.passed.orEmpty().filter { it.inNeosia == false }.map { it.name }) +
        named(MkpkReminderKind.NOT_IN_KRS, notInKrs(data, progress)) +
        listOfNotNull(convert.takeIf { open.isNotEmpty() }) +
        named(MkpkReminderKind.NO_COMPANION, alone.map { it.name })
}

private fun named(kind: MkpkReminderKind, names: List<String>): List<MkpkReminder> = names.map { MkpkReminder(kind, it) }

private fun notPassed(data: SipakamaseData, progress: MkpkProgress): List<String> {
    val (_, _, courses, claim) = data.parts
    if (claim == null && courses == null) return emptyList()
    val claimed = claim?.passed.orEmpty()
    val names = (claimed.map { it.name } + courses?.passed.orEmpty().map { it.name }).map(::nameKey).toSet()
    val codes = claimed.mapNotNull { it.code }.toSet()
    return progress.enrolled.filter { it.code !in codes && nameKey(it.name) !in names }.map { it.name }
}

/** The claim page lists only courses that are programmed, so without it nothing can be said. */
private fun notInKrs(data: SipakamaseData, progress: MkpkProgress): List<String> {
    val claimed = data.parts.claim?.passed ?: return emptyList()
    val known = (claimed.map { it.name } + (progress.enrolled + progress.passed).map { it.name }).map(::nameKey).toSet()
    return data.parts.courses?.passed.orEmpty().map { it.name }.filter { nameKey(it) !in known }
}

public data class CreditsLine(val name: String, val credits: Double)

/** SIPAKAMASE's part of the MKPK card. Null means its page was never read: unknown, which is not zero. */
public data class SipakamaseSummary(
    val state: ConnectionState,
    val readAt: Long?,
    /** Passed there, not in NEOSIA yet. */
    val notInNeosia: List<CreditsLine>?,
    /** Credits of activities that no course has yet, and how many activities have some. */
    val openCredits: Double?,
    val openActivities: Int,
) {
    val notInNeosiaCredits: Double? get() = notInNeosia?.let { lines -> sumOfCredits(lines.map { it.credits }) }
}

public fun sipakamaseSummary(data: SipakamaseData, connection: Connection): SipakamaseSummary {
    if (connection.state == ConnectionState.OFF) return SipakamaseSummary(connection.state, null, null, null, 0)
    val conversions = data.parts.conversions
    val open = conversions.orEmpty().map { it.openCredits }.filter { it > 0 }
    return SipakamaseSummary(
        connection.state, data.lastReadAt,
        notInNeosia = data.parts.claim?.passed?.filter { it.inNeosia == false }?.map { CreditsLine(it.name, it.credits) },
        openCredits = if (conversions == null) null else sumOfCredits(open),
        openActivities = open.size,
    )
}
