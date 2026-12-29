package dev.ikrar.sulo.core.storage

import dev.ikrar.sulo.core.check.CheckNotes
import dev.ikrar.sulo.core.news.NewsNotes
import dev.ikrar.sulo.core.materials.CourseMaterials
import dev.ikrar.sulo.core.materials.SavedFile
import dev.ikrar.sulo.core.model.ChangeLogEntry
import dev.ikrar.sulo.core.model.CourseRecord
import dev.ikrar.sulo.core.model.CourseSnapshot
import dev.ikrar.sulo.core.model.GradeRead
import dev.ikrar.sulo.core.model.GradeSweepNote
import dev.ikrar.sulo.core.model.LocalStats
import dev.ikrar.sulo.core.model.OnboardingState
import dev.ikrar.sulo.core.model.RadarMeta
import dev.ikrar.sulo.core.model.SyncMeta
import dev.ikrar.sulo.core.model.Task
import dev.ikrar.sulo.core.model.TaskLocalState
import dev.ikrar.sulo.core.presensi.AttendanceData
import dev.ikrar.sulo.core.presensi.NO_ATTENDANCE_DATA
import dev.ikrar.sulo.core.tasks.OwnTask
import dev.ikrar.sulo.core.tasks.TaskDetails
import dev.ikrar.sulo.core.tasks.TaskGradeEntry
import dev.ikrar.sulo.core.write.SikolaWrites
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private fun <T> list(name: String, item: KSerializer<T>): UserKey<List<T>> = UserKey(name, ListSerializer(item), emptyList())

private fun <T> map(name: String, value: KSerializer<T>): UserKey<Map<String, T>> =
    UserKey(name, MapSerializer(String.serializer(), value), emptyMap())

/** Everything kept per account, under the names 1.2.0 uses. */
public object UserKeys {
    public val courses: UserKey<List<CourseRecord>> = list("courses", CourseRecord.serializer())

    /** SIKOLA's tasks alone; screens add the student's own with withOwnTasks. */
    public val tasks: UserKey<List<Task>> = list("tasks", Task.serializer())
    /** For "Kamu", on this device alone: never in a log, a report or a notification. */
    public val studentName: UserKey<String> = UserKey("studentName", String.serializer(), "")
    public val ownTasks: UserKey<List<OwnTask>> = list("ownTasks", OwnTask.serializer())

    /** By event id. */
    public val taskState: UserKey<Map<String, TaskLocalState>> = map("taskState", TaskLocalState.serializer())
    public val sync: UserKey<SyncMeta> = UserKey("sync", SyncMeta.serializer(), SyncMeta(lastSyncAt = null, lastCourseListAt = null))
    public val onboarding: UserKey<OnboardingState> =
        UserKey("onboarding", OnboardingState.serializer(), OnboardingState(completedAt = null, confirmedInProgress = emptyList(), reviewSuggested = emptyList()))

    /** Notifications already given, with the time. */
    public val notified: UserKey<Map<String, Long>> = map("notified", Long.serializer())
    public val stats: UserKey<LocalStats> = UserKey("stats", LocalStats.serializer(), LocalStats(notifyFailures = 0, lastNotifyFailureAt = null))

    /** "Kabar terbaru", newest first. */
    public val changes: UserKey<List<ChangeLogEntry>> = list("changes", ChangeLogEntry.serializer())

    /** By course id. */
    public val snapshots: UserKey<Map<String, CourseSnapshot>> = map("snapshots", CourseSnapshot.serializer())
    public val radar: UserKey<RadarMeta> =
        UserKey("radar", RadarMeta.serializer(), RadarMeta(stateCheckedAt = emptyMap(), notificationsLastId = null, calendarBaseline = false))
    public val attendance: UserKey<AttendanceData> = UserKey("presensi", AttendanceData.serializer(), NO_ATTENDANCE_DATA)

    /** Grade answers by the assignment's cmId. */
    public val taskGrades: UserKey<Map<String, TaskGradeEntry>> = map("taskGrades", TaskGradeEntry.serializer())

    /** Reads of each course's grade report, by course id. */
    public val gradeReads: UserKey<Map<String, GradeRead>> = map("gradeReads", GradeRead.serializer())

    /** What the lecturer wrote about each assignment, by its cmId. */
    public val taskDetails: UserKey<Map<String, TaskDetails>> = map("taskDetails", TaskDetails.serializer())

    /** Files and links of each course, by its id. */
    public val materials: UserKey<Map<String, CourseMaterials>> = map("materials", CourseMaterials.serializer())

    /** Files kept on this device, by their name in the MATERIALS folder. */
    public val savedFiles: UserKey<Map<String, SavedFile>> = map("savedFiles", SavedFile.serializer())

    /** What the checks with the token looked at last. */
    internal val checks: UserKey<CheckNotes> = UserKey("checks", CheckNotes.serializer(), CheckNotes())
    internal val newsNotes: UserKey<NewsNotes> = UserKey("newsNotes", NewsNotes.serializer(), NewsNotes())
    public val gradeSweep: UserKey<GradeSweepNote> = UserKey("gradeSweep", GradeSweepNote.serializer(), GradeSweepNote(at = null))
    public val sikolaWrites: UserKey<SikolaWrites> =
        UserKey("sikolaWrites", SikolaWrites.serializer(), SikolaWrites(noCompletion = emptyList(), calendar = emptyMap()))
}
