package dev.ikrar.sulo.core.request

/**
 * Every request limit, in this one file. The values are the ones in force (packages/core/src/moodle/limits.ts) and a
 * test compares them. Changing one is a decision of the owner, never a side effect.
 */
public object Limits {
    public const val SIKOLA_ORIGIN: String = "https://sikola-v2.unhas.ac.id"

    /** From this many POSTs today, automatic syncs switch to saver mode. */
    public const val SOFT_DAILY_POSTS: Int = 80

    /** Hard limits per local day, a guard against bugs: HTTP requests, and Moodle function calls. */
    public const val DAILY_BUDGET: Int = 150
    public const val DAILY_CALL_BUDGET: Int = 1000

    /** Background watching stops for the day here, so the rest stays for what the user does. */
    public const val WATCH_STOP_POSTS: Int = 100
    public const val WATCH_STOP_CALLS: Int = 700
    public const val ACTIVE_RESERVE_POSTS: Int = DAILY_BUDGET - WATCH_STOP_POSTS
    public const val ACTIVE_RESERVE_CALLS: Int = DAILY_CALL_BUDGET - WATCH_STOP_CALLS
    public const val SAVER_MIN_GAP_MIN: Int = 60

    /** More than this many POSTs within the window pauses every request. */
    public const val LOOP_GUARD_POSTS: Int = 10
    public const val LOOP_GUARD_WINDOW_SEC: Int = 5 * 60
    public const val LOOP_GUARD_PAUSE_SEC: Int = 30 * 60

    /** "Perbarui" this soon after a good sync sends nothing. */
    public const val MANUAL_COOLDOWN_SEC: Int = 300
    public const val RADAR_AUTO_MAX: Int = 4
    public const val BACKGROUND_INTERVAL_MIN: Int = 180
    public const val JITTER_MAX_MIN: Int = 20
    public const val CATCHUP_DELAY_MAX_MIN: Int = 5
    public const val CATCHUP_FRESH_MIN: Int = 60
    public const val TASKS_TTL_MIN: Int = 180
    public const val TTL_TOLERANCE_MIN: Int = 10
    public const val ONBOARDING_FRESH_MIN: Int = 5
    public const val RELOGIN_FRESH_MIN: Int = 10

    /** While another account is detected: at most one session-only check per this many minutes. */
    public const val MISMATCH_CHECK_GAP_MIN: Int = 10
    public const val QUIET_START_HOUR: Int = 0
    public const val QUIET_END_HOUR: Int = 6
    public const val IDLE_THRESHOLD_SEC: Int = 300
    public const val MAX_STATE_CALLS_PER_BATCH: Int = 10
    public const val REQUEST_TIMEOUT_MS: Int = 20_000

    /** A large file on a slow connection. Running out says nothing about SIKOLA, so it does not start the backoff. */
    public const val UPLOAD_TIMEOUT_MS: Int = 240_000
    public const val HTML_ON_DEMAND_TTL_H: Int = 24
    public const val SESSKEY_FALLBACK_GAP_H: Int = 6
    public const val STALE_WARNING_H: Int = 12
    public const val COURSE_LIST_MIN_GAP_H: Int = 24

    /** Waits after failures 1, 2 and 3 in a row; from the fourth on, the maximum. */
    public val BACKOFF_STEPS_H: List<Int> = listOf(3, 6, 12)
    public const val BACKOFF_MAX_H: Int = 24

    /** The first two network errors in a row wait minutes: usually the phone's own signal, and SIKOLA got nothing. */
    public val NETWORK_BACKOFF_STEPS_MIN: List<Int> = listOf(10, 30)

    public const val REMOTE_CONFIG_URL: String = "https://ikrar06.github.io/sulo-data/config.json"
    public const val REMOTE_CONFIG_MIN_GAP_H: Int = 24
    public const val CALENDAR_URL: String = "https://ikrar06.github.io/sulo-data/calendar/latest.json"
    public const val CALENDAR_LOOKBACK_DAYS: Int = 14
    public const val CALENDAR_LOOKAHEAD_DAYS: Int = 90
    public const val CALENDAR_LIMIT: Int = 50
    public const val NOTIFICATIONS_LIMIT: Int = 20
    public const val NOTIFICATIONS_LIMIT_SMALL: Int = 10

    /** Little left today: first the course structures go, then the course list, then notifications. */
    public const val QUOTA_LOW_POSTS: Int = 10
    public const val QUOTA_LOW_CALLS: Int = 60
    public const val QUOTA_LOWER_POSTS: Int = 6
    public const val QUOTA_LOWER_CALLS: Int = 30
    public const val QUOTA_LOWEST_POSTS: Int = 3
    public const val QUOTA_LOWEST_CALLS: Int = 15

    /** An ordinary sync does not extend the SIKOLA session. */
    public const val SEND_NOSESSIONUPDATE: Boolean = true

    // The browser's periodic light check, and the light check when the app is opened.
    public const val WATCH_ACTIVE_MIN: Int = 15
    public const val WATCH_IDLE_MIN: Int = 30
    public const val WATCH_SLACK_MIN: Int = 1
    public const val POPUP_FRESH_MIN: Int = 2

    /** The remote config may slow the light checks down this far, never speed them up. */
    public const val WATCH_ACTIVE_MAX_MIN: Int = 60
    public const val WATCH_IDLE_MAX_MIN: Int = 110
}
