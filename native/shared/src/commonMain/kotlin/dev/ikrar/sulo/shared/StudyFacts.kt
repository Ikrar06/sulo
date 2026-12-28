package dev.ikrar.sulo.shared

import kotlinx.datetime.LocalDate

/** NEOSIA's own window and answers. Null: NEOSIA has not said. */
public data class KrsFacts(
    val start: LocalDate,
    val end: LocalDate,
    val paid: Boolean? = null,
    val survey: Boolean? = null,
    val credits: Int? = null,
    /** Null, here too: not said, so nothing may claim that it still has to be done. */
    val chosen: Boolean? = null,
    val sent: Boolean = false,
    val approved: Boolean = false,
    val adviser: String = "",
    val semester: String = "",
)

/**
 * What NEOSIA and SIPAKAMASE told, already read elsewhere: Hari ini never asks them anything.
 * Null times mean the student has not connected that one.
 */
public data class StudyFacts(
    val neosiaAt: Long? = null,
    val sipakamaseAt: Long? = null,
    /** As written there, "3,54". Never in a notification, a log or an export. */
    val gpa: String? = null,
    val creditsDone: Int = 0,
    val creditsAll: Int = 0,
    val mkpkDone: Int? = null,
    val mkpkAll: Int = 20,
    val surveyMissing: Boolean = false,
    /** Activities that are not turned into credits yet. */
    val loose: Int = 0,
    val krs: KrsFacts? = null,
)

/** The student's own numbers: how many credits the programme asks for, and MKPK (null: none in this curriculum). */
internal fun StudyFacts.aimedAt(goals: Pair<Int, Int?>?): StudyFacts {
    val (credits, load) = goals ?: return this
    return copy(creditsAll = credits, mkpkAll = load ?: 0, mkpkDone = mkpkDone.takeIf { load != null })
}

internal fun StudyFacts.without(account: Account): StudyFacts = when (account) {
    Account.SIKOLA -> StudyFacts()
    Account.NEOSIA -> StudyFacts(sipakamaseAt = sipakamaseAt, loose = loose)
    Account.SIPAKAMASE -> copy(sipakamaseAt = null, loose = 0)
}
