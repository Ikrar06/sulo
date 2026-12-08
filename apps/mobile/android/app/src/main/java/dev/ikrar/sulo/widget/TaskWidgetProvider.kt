package dev.ikrar.sulo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import dev.ikrar.sulo.R

/**
 * What the widget shows, in app-private storage that is excluded from every backup
 * (data_extraction_rules.xml): the nearest unfinished tasks' titles, course names and due times, as the app last
 * sent them. No session, no link. "Keluar" clears it (SuloSessionPlugin.logout).
 */
class TaskWidgetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(): WidgetData? = WidgetRules.parse(prefs.getString(KEY, null))
    fun save(data: WidgetData): Boolean = prefs.edit().putString(KEY, WidgetRules.toJson(data)).commit()
    fun clear(): Boolean = prefs.edit().remove(KEY).commit()

    private companion object {
        const val PREFS = "sulo_widget"
        const val KEY = "tasks"
    }
}

/**
 * The home-screen widget "Tugas terdekat": the nearest unfinished tasks, each with its course and the time left in
 * its urgency colour. A row opens that task in the app, the header the task list, through the same door as a
 * background notification (WatchNotifier.EXTRA_OPEN, read by AppShell). The time left is worked out at each redraw:
 * Android redraws every 30 minutes (xml/task_widget_info.xml), and the app writes new tasks whenever its data changes.
 */
class TaskWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, id)
    }

    companion object {
        private val ROWS = intArrayOf(R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4)
        private val TITLES = intArrayOf(R.id.widget_title_0, R.id.widget_title_1, R.id.widget_title_2, R.id.widget_title_3, R.id.widget_title_4)
        private val COURSES = intArrayOf(R.id.widget_course_0, R.id.widget_course_1, R.id.widget_course_2, R.id.widget_course_3, R.id.widget_course_4)
        private val LEFTS = intArrayOf(R.id.widget_left_0, R.id.widget_left_1, R.id.widget_left_2, R.id.widget_left_3, R.id.widget_left_4)
        private const val REQUEST_HEADER = 7_100
        private const val REQUEST_ROW = 7_110

        /** Every placed widget drawn again from what is stored (after the app wrote or cleared it). */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, TaskWidgetProvider::class.java)).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val data = TaskWidgetStore(context).read()
            val words = data?.words ?: WidgetWords.DEFAULT
            val now = System.currentTimeMillis() / 1000
            // In portrait the launcher's height is MAX_HEIGHT (AppWidgetManager's documentation).
            val rows = WidgetRules.rowsFor(manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0))
            val views = RemoteViews(context.packageName, R.layout.widget_tasks)
            views.setTextViewText(R.id.widget_header_title, words.title)
            views.setOnClickPendingIntent(R.id.widget_header, open(context, REQUEST_HEADER, "summary|widget"))

            val tasks = data?.tasks.orEmpty()
            val message = when {
                data == null -> words.signedOut
                tasks.isEmpty() -> words.empty
                else -> null
            }
            views.setViewVisibility(R.id.widget_message, if (message == null) View.GONE else View.VISIBLE)
            if (message != null) {
                views.setTextViewText(R.id.widget_message, message)
                views.setOnClickPendingIntent(R.id.widget_message, open(context, REQUEST_HEADER, "summary|widget"))
            }

            ROWS.forEachIndexed { i, row ->
                val task = tasks.getOrNull(i)?.takeIf { i < rows }
                views.setViewVisibility(row, if (task == null) View.GONE else View.VISIBLE)
                if (task == null) return@forEachIndexed
                views.setTextViewText(TITLES[i], task.title)
                views.setTextViewText(COURSES[i], task.course)
                views.setViewVisibility(COURSES[i], if (task.course.isEmpty()) View.GONE else View.VISIBLE)
                views.setTextViewText(LEFTS[i], WidgetRules.left(task.dueAt, now, words))
                Widgets.setColor(context, views, LEFTS[i], "setTextColor", Widgets.urgencyColor(WidgetRules.urgency(task.dueAt, now)))
                views.setOnClickPendingIntent(row, open(context, REQUEST_ROW + i, "task|${task.eventId}|widget"))
            }
            manager.updateAppWidget(id, views)
        }

        private fun open(context: Context, request: Int, noticeId: String) = Widgets.open(context, request, noticeId)
    }
}
