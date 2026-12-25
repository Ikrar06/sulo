package dev.ikrar.sulo.core.storage

import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.tasks.TaskGradeEntry
import dev.ikrar.sulo.core.write.SikolaWrites
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** Everything kept per account, under the names 1.2.0 uses. */
public object UserKeys {
    public val tasks: UserKey<List<Task>> = UserKey("tasks", ListSerializer(Task.serializer()), emptyList())

    /** "Kabar terbaru", newest first. */
    public val changes: UserKey<List<ChangeLogEntry>> = UserKey("changes", ListSerializer(ChangeLogEntry.serializer()), emptyList())

    /** Grade answers by the assignment's cmId. */
    public val taskGrades: UserKey<Map<String, TaskGradeEntry>> =
        UserKey("taskGrades", MapSerializer(String.serializer(), TaskGradeEntry.serializer()), emptyMap())

    public val sikolaWrites: UserKey<SikolaWrites> =
        UserKey("sikolaWrites", SikolaWrites.serializer(), SikolaWrites(noCompletion = emptyList(), calendar = emptyMap()))
}
