package dev.ikrar.sulo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import dev.ikrar.sulo.R
import java.time.ZoneId

/**
 * The home-screen widget "Fokus tugas": the one most urgent unfinished task, like the big card on Ringkasan. Its
 * course chip in the course's colour, the mascot (red once the task is late), the title, the time left large in its
 * urgency colour, the due date and "Buka". A small widget keeps the title and the time left only. It reads the same
 * store as "Tugas terdekat" (the first task there is the most urgent one) and is drawn again with it.
 */
class FocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, id)
    }

    companion object {
        private const val REQUEST_ROOT = 7_200
        private const val REQUEST_OPEN = 7_201
        private val COURSE_TINTS = intArrayOf(
            R.color.widget_course_0, R.color.widget_course_1, R.color.widget_course_2, R.color.widget_course_3, R.color.widget_course_4,
            R.color.widget_course_5, R.color.widget_course_6, R.color.widget_course_7, R.color.widget_course_8,
        )

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, FocusWidgetProvider::class.java)).forEach { render(context, manager, it) }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val data = TaskWidgetStore(context).read()
            val words = data?.words ?: WidgetWords.DEFAULT
            val focus = data?.focus ?: FocusWords.DEFAULT
            val now = System.currentTimeMillis() / 1000
            val zone = ZoneId.systemDefault()
            val full = WidgetRules.focusFull(manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0))
            val views = RemoteViews(context.packageName, R.layout.widget_focus)
            val task = data?.tasks?.firstOrNull()

            if (task == null) {
                // Nothing waiting, or nothing sent yet (signed out): the mascot, a title and one quiet line.
                views.setViewVisibility(R.id.widget_focus_top, View.GONE)
                views.setViewVisibility(R.id.widget_focus_bottom, View.GONE)
                views.setImageViewResource(R.id.widget_focus_mascot, R.drawable.widget_mascot)
                views.setTextViewText(R.id.widget_focus_title, if (data == null) words.title else focus.allClear)
                views.setTextViewText(R.id.widget_focus_left, if (data == null) words.signedOut else words.empty)
                views.setTextViewTextSize(R.id.widget_focus_left, TypedValue.COMPLEX_UNIT_SP, 14f)
                Widgets.setColor(context, views, R.id.widget_focus_left, "setTextColor", R.color.widget_muted)
                views.setOnClickPendingIntent(R.id.widget_focus_root, Widgets.open(context, REQUEST_ROOT, "summary|widget"))
                manager.updateAppWidget(id, views)
                return
            }

            val urgency = WidgetRules.urgency(task.dueAt, now)
            val opensTask = Widgets.open(context, REQUEST_ROOT, "task|${task.eventId}|widget")
            views.setImageViewResource(R.id.widget_focus_mascot, if (urgency == WidgetUrgency.OVERDUE) R.drawable.widget_mascot_alarm else R.drawable.widget_mascot)

            val showChip = full && task.course.isNotEmpty()
            views.setViewVisibility(R.id.widget_focus_top, if (showChip) View.VISIBLE else View.GONE)
            if (showChip) {
                views.setTextViewText(R.id.widget_focus_course, task.course)
                Widgets.setColor(context, views, R.id.widget_focus_chip_bg, "setImageTintList", COURSE_TINTS[task.color])
            }

            views.setTextViewText(R.id.widget_focus_title, task.title)
            views.setTextViewText(R.id.widget_focus_left, WidgetRules.focusLeft(task.dueAt, now, zone, focus) ?: words.noDue)
            views.setTextViewTextSize(R.id.widget_focus_left, TypedValue.COMPLEX_UNIT_SP, if (full) 26f else 20f)
            Widgets.setColor(context, views, R.id.widget_focus_left, "setTextColor", Widgets.urgencyColor(urgency))

            views.setViewVisibility(R.id.widget_focus_bottom, if (full) View.VISIBLE else View.GONE)
            if (full) {
                views.setTextViewText(R.id.widget_focus_date, task.dueAt?.let { WidgetRules.focusDate(it, zone, focus.locale) } ?: "")
                views.setTextViewText(R.id.widget_focus_open, focus.open)
                views.setOnClickPendingIntent(R.id.widget_focus_open, Widgets.open(context, REQUEST_OPEN, "task|${task.eventId}|widget"))
            }
            views.setOnClickPendingIntent(R.id.widget_focus_root, opensTask)
            manager.updateAppWidget(id, views)
        }
    }
}
