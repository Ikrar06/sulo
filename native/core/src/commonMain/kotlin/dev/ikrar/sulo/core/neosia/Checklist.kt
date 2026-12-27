package dev.ikrar.sulo.core.neosia

/**
 * NEOSIA's own pages that Sulo opens, from a tap. A page counts as done when every answer it is opened for was
 * captured. The login never gets a script.
 */
public enum class NeosiaPage(
    path: String,
    internal val needs: Set<NeosiaEndpoint> = emptySet(),
    /** Counted in "1 dari 2"; the others never hold the checklist open. */
    public val isRequired: Boolean = false,
    internal val isListed: Boolean = false,
) {
    LOGIN("/login"),
    HOME("/", setOf(NeosiaEndpoint.HOME, NeosiaEndpoint.KRS), isRequired = true, isListed = true),
    GRADES("/kartu-hasil-studi", setOf(NeosiaEndpoint.TRANSCRIPT, NeosiaEndpoint.SEMESTERS), isRequired = true, isListed = true),
    KRS("/kartu-rencana-studi", setOf(NeosiaEndpoint.MAX_CREDITS), isListed = true),
    TRANSCRIPT("/transkrip-nilai", setOf(NeosiaEndpoint.TRANSCRIPT)),
    COURSES("/matakuliah", setOf(NeosiaEndpoint.OFFERED_CLASSES));

    public val url: String = NEOSIA_ORIGIN + path

    public companion object {
        /** "Lengkapi data dari NEOSIA", in order. */
        public val CHECKLIST: List<NeosiaPage> = entries.filter { it.isListed }
    }
}

private fun NeosiaData.isStored(endpoint: NeosiaEndpoint): Boolean {
    if (snapshots[endpoint]?.hasData != true) return false
    // Without the ids the transcript's rows cannot be put under a semester.
    val semesters = if (endpoint == NeosiaEndpoint.SEMESTERS) this[endpoint].rows("semesters") else return true
    return semesters.isNotEmpty() && semesters.all { "id" in it }
}

public fun NeosiaData.isDone(page: NeosiaPage): Boolean = page.needs.isNotEmpty() && page.needs.all { isStored(it) }

/** When the last answer the page is needed for came in; null until all of them did. */
public fun NeosiaData.seenAt(page: NeosiaPage): Long? = if (isDone(page)) page.needs.maxOf { snapshots.getValue(it).seenAt } else null

/** What to open next; null when all of the list is done. [last] is what the page opened before this showed. */
public fun nextNeosiaPage(data: NeosiaData, wasSignedIn: Boolean, last: PageResult?): NeosiaPage? {
    val isSignedIn = wasSignedIn || last == PageResult.SIGNED_IN || !data.isEmpty
    return if (last == PageResult.NEEDS_LOGIN || !isSignedIn) NeosiaPage.LOGIN else NeosiaPage.CHECKLIST.firstOrNull { !data.isDone(it) }
}
