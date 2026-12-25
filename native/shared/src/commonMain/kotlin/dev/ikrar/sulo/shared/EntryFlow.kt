package dev.ikrar.sulo.shared

/** From the first start to Hari ini, in this order. */
public enum class EntryStep { OPENING, DEADLINES, REMINDED, YOURS, ACCOUNTS, PREPARING, COURSES, NICKNAME, LETTERS, REMINDERS, READY, FINISHED }

/**
 * [FIRST]: a new install. [AGAIN]: after leaving, so without the opening and the introduction. [SWITCHED]: another
 * SIKOLA account was confirmed; how the phone is set stays as it was.
 */
public enum class EntryMode { FIRST, AGAIN, SWITCHED }

/** A sign-in that led nowhere, in one calm line. */
public enum class EntryNote { NONE, CANCELLED, OFFLINE }

public enum class FirstReading { RUNNING, DONE, FAILED }

/** What is kept between two starts. */
public data class SavedEntry(val step: EntryStep, val mode: EntryMode)

/** The way in, as 1.2.0 has it (`mobile-flow.ts`): which step comes, which may be skipped, and where a closed app goes on. */
public data class EntryFlow(
    val step: EntryStep,
    val mode: EntryMode = EntryMode.FIRST,
    val note: EntryNote = EntryNote.NONE,
    val reading: FirstReading = FirstReading.RUNNING,
    /** Offered to choose from; without any that step is left out. */
    val courses: Int = 0,
) {
    val asks: List<EntryStep>
        get() = (if (mode == EntryMode.SWITCHED) SETUP.take(2) else SETUP).filter { it != EntryStep.COURSES || courses > 0 }

    /** Courses never: with none followed there is nothing to show. */
    val canSkip: Boolean get() = step in INTRODUCTION || step == EntryStep.NICKNAME || step == EntryStep.LETTERS || step == EntryStep.REMINDERS

    public fun next(): EntryFlow = when (step) {
        EntryStep.OPENING, in INTRODUCTION -> to(EntryStep.entries[step.ordinal + 1])
        // Only a sign-in and a reading lead on from these two.
        EntryStep.ACCOUNTS, EntryStep.PREPARING -> this
        in SETUP -> to(after(step))
        else -> to(EntryStep.FINISHED)
    }

    public fun skip(): EntryFlow = if (!canSkip) this else if (step in INTRODUCTION) to(EntryStep.ACCOUNTS) else next()

    /** Null: back leaves the app. Once signed in it never leads to the sign-in again. */
    public fun back(): EntryFlow? = when (step) {
        EntryStep.REMINDED -> to(EntryStep.DEADLINES)
        EntryStep.YOURS -> to(EntryStep.REMINDED)
        EntryStep.ACCOUNTS -> if (mode == EntryMode.FIRST) to(EntryStep.YOURS) else null
        in SETUP -> asks.getOrNull(asks.indexOf(step) - 1)?.let(::to)
        else -> null
    }

    public fun page(index: Int): EntryFlow = INTRODUCTION.getOrNull(index)?.takeIf { step in INTRODUCTION }?.let(::to) ?: this

    public fun told(note: EntryNote): EntryFlow = if (step == EntryStep.ACCOUNTS) copy(note = note) else this

    public fun prepare(): EntryFlow = if (step == EntryStep.ACCOUNTS || step == EntryStep.PREPARING) to(EntryStep.PREPARING).copy(reading = FirstReading.RUNNING) else this

    /** [worked] false stays where it is: "Coba lagi", or on without data. */
    public fun read(worked: Boolean, courses: Int): EntryFlow = when {
        step != EntryStep.PREPARING -> this
        !worked -> copy(reading = FirstReading.FAILED)
        else -> copy(reading = FirstReading.DONE, courses = courses).let { it.to(it.asks.first()) }
    }

    public fun withoutData(): EntryFlow = if (reading == FirstReading.FAILED) copy(courses = 0).let { it.to(it.asks.first()) } else this

    private fun after(from: EntryStep) =
        asks.getOrNull(asks.indexOf(from) + 1) ?: if (mode == EntryMode.SWITCHED) EntryStep.FINISHED else EntryStep.READY

    private fun to(step: EntryStep) = copy(step = step, note = EntryNote.NONE)

    public companion object {
        public val INTRODUCTION: List<EntryStep> = listOf(EntryStep.DEADLINES, EntryStep.REMINDED, EntryStep.YOURS)
        internal val SETUP = listOf(EntryStep.COURSES, EntryStep.NICKNAME, EntryStep.LETTERS, EntryStep.REMINDERS)

        public fun start(mode: EntryMode): EntryFlow = EntryFlow(
            when (mode) {
                EntryMode.FIRST -> EntryStep.OPENING
                EntryMode.AGAIN -> EntryStep.ACCOUNTS
                EntryMode.SWITCHED -> EntryStep.PREPARING
            },
            mode,
        )

        /** Who was signed in before this way in existed has nothing left to do in it. */
        public fun resume(saved: SavedEntry?, signedIn: Boolean, courses: Int): EntryFlow {
            if (saved == null) return if (signedIn) EntryFlow(EntryStep.FINISHED) else start(EntryMode.FIRST)
            if (!signedIn) {
                val again = saved.step == EntryStep.FINISHED || saved.mode == EntryMode.SWITCHED
                return EntryFlow(EntryStep.ACCOUNTS, if (again) EntryMode.AGAIN else saved.mode)
            }
            val at = EntryFlow(saved.step, saved.mode, courses = courses)
            return when {
                saved.step == EntryStep.FINISHED -> at
                // The first reading never came to its end.
                saved.step <= EntryStep.PREPARING || courses == 0 -> at.copy(step = EntryStep.PREPARING)
                else -> at
            }
        }
    }
}
