package dev.ikrar.sulo.core.request

/**
 * The limits of the native 2.0.0 apps, beside [Limits], which stay those of 1.2.0 and the extension. The daily ones
 * are a guard against bugs and not a ration (docs: PANDUAN-INTI-2.0.0, part 3); they are measured on a phone before release.
 * Raised on 28 Dec 2026 at the owner's word: fifteen courses on a tablet left open for twelve hours came past the old ones.
 */
public object NativeLimits {
    public const val DAILY_BUDGET: Int = 1_000
    public const val DAILY_CALL_BUDGET: Int = 20_000
    public const val LOOP_GUARD_POSTS: Int = 30

    /** What checks by themselves leave of the day for openings, pulls, attendance and everything else the student does. */
    public const val TAP_RESERVE_POSTS: Int = 200
    public const val TAP_RESERVE_CALLS: Int = 4_000

    /**
     * Minutes after failures 1, 2 and 3 in a row; from the fourth on, the last. The hours of [Limits] fit a check every
     * three hours: here one hiccup of SIKOLA would leave the phone blind for half a day of checks.
     */
    public val BACKOFF_STEPS_MIN: List<Int> = listOf(10, 30, 60, 180)

    /** Pages of one site per day. Reads by themselves stop at the first number, "Perbarui sekarang" at the second. */
    public const val CAMPUS_AUTO_READS: Int = 60
    public const val CAMPUS_DAILY_READS: Int = 100
    public const val PULL_REFRESH_GAP_SEC: Int = 120

    /** Moodle gives one sign-in key per six minutes, and a refused request starts the wait too. */
    public const val WEB_KEY_GAP_SEC: Int = 6 * 60

    /** After a new token could not be had, automatic reads leave it alone this long. */
    public const val TOKEN_RETRY_GAP_SEC: Int = 60 * 60

    /** NEOSIA's token lives five days; signing in after four leaves a day in reserve (owner's decision, 25 Dec 2026). */
    public const val NEOSIA_RENEW_SEC: Int = 4 * 24 * 60 * 60

    /** After a sign-in that led nowhere, or data that stays closed although it worked. */
    public const val SIGN_IN_RETRY_GAP_SEC: Int = 6 * 60 * 60

    /** Per site, for what Sulo does by itself: a guard against a session that ends again and again. */
    public const val SIGN_INS_PER_DAY: Int = 6

    /** Two quick openings or pulls in a row need no second look. */
    public const val CHECK_GAP_SEC: Int = 120

    /** Everything is compared again this often, whatever the marks of change say. */
    public const val FULL_CHECK_GAP_SEC: Int = 12 * 60 * 60

    /** Functions in one request. More than this could take SIKOLA longer than the phone waits. */
    public const val CALLS_PER_REQUEST: Int = 24

    public fun gateSettings(): GateSettings =
        GateSettings(
            dailyBudget = DAILY_BUDGET, dailyCallBudget = DAILY_CALL_BUDGET, loopGuardPosts = LOOP_GUARD_POSTS, saverPosts = null,
            tapReserve = Quota(TAP_RESERVE_POSTS, TAP_RESERVE_CALLS), backoffMinutes = BACKOFF_STEPS_MIN,
            tapsPastALostLine = PHONE_TAPS_PAST_A_LOST_LINE,
        )
}
