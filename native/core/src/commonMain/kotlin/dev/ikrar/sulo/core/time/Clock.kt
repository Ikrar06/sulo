package dev.ikrar.sulo.core.time

/** Every time in the core is unix seconds in UTC. The clock is always passed in, so tests decide what "now" is. */
public interface Clock {
    public fun nowSeconds(): Long

    /** The device's IANA zone, asked every time because it can change while the app runs. Never a fixed offset. */
    public fun timeZone(): String
}

/** Today's local date, YYYY-MM-DD: the key of the daily budget. */
public fun Clock.localDate(): String = localDateKey(nowSeconds(), timeZone())

public fun Clock.localHour(): Int = localParts(nowSeconds(), timeZone()).minuteOfDay / 60
