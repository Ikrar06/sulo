package dev.ikrar.sulo.core.storage

import dev.ikrar.sulo.core.account.isAccountPending
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.OnboardingState
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.platform.KeyValueStore
import dev.ikrar.sulo.core.tasks.OwnTask

/**
 * What the student changes on this device, such as a done mark or a course's name. The change itself is one of the
 * pure functions (setDone, setAlias, addOwnTask, markAllSeen); this reads the newest data, applies it and stores it.
 * All of it answers false when no account is shown, and then stores nothing.
 */
public class UserEdits(private val store: KeyValueStore, private val turn: StoreTurn) {
    public suspend fun courses(change: (List<CourseRecord>) -> List<CourseRecord>): Boolean = edit(UserKeys.courses, change)
    public suspend fun taskState(change: (Map<String, TaskLocalState>) -> Map<String, TaskLocalState>): Boolean = edit(UserKeys.taskState, change)
    public suspend fun ownTasks(change: (List<OwnTask>) -> List<OwnTask>): Boolean = edit(UserKeys.ownTasks, change)
    public suspend fun news(change: (List<ChangeLogEntry>) -> List<ChangeLogEntry>): Boolean = edit(UserKeys.changes, change)
    public suspend fun onboarding(change: (OnboardingState) -> OnboardingState): Boolean = edit(UserKeys.onboarding, change)

    private suspend fun <T> edit(key: UserKey<T>, change: (T) -> T): Boolean = turn.run {
        val userId = currentUser(store)
        if (userId == null || isAccountPending(store)) return@run false
        writeUser(store, userId, key, change(readUser(store, userId, key)))
        true
    }
}
