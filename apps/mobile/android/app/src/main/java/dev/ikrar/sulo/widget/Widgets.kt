package dev.ikrar.sulo.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import dev.ikrar.sulo.MainActivity
import dev.ikrar.sulo.watch.WatchNotifier

/** What both home-screen widgets ("Tugas terdekat", "Fokus tugas") share: one store, drawn again together. */
object Widgets {
    /** Every placed widget of both kinds drawn again from what is stored (after the app wrote or cleared it). */
    fun refreshAll(context: Context) {
        TaskWidgetProvider.refresh(context)
        FocusWidgetProvider.refresh(context)
    }

    /** "Keluar": nothing of the account stays on the home screen. */
    fun clearAll(context: Context) {
        TaskWidgetStore(context).clear()
        refreshAll(context)
    }

    /** The app, opening what this id names (shell/notify-route.ts): "task|<eventId>|…" a task, "summary|…" the list. */
    fun open(context: Context, request: Int, noticeId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(WatchNotifier.EXTRA_OPEN, noticeId)
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** A colour resource on a view: Android 12 and newer resolve it in the launcher, so dark mode recolours it at once. */
    fun setColor(context: Context, views: RemoteViews, viewId: Int, method: String, colorRes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.setColorStateList(viewId, method, colorRes)
        else views.setInt(viewId, if (method == "setImageTintList") "setColorFilter" else method, context.getColor(colorRes))
    }

    fun urgencyColor(u: WidgetUrgency): Int = when (u) {
        WidgetUrgency.OVERDUE -> dev.ikrar.sulo.R.color.widget_urgency_overdue
        WidgetUrgency.DAY -> dev.ikrar.sulo.R.color.widget_urgency_soon
        WidgetUrgency.THREE_DAYS -> dev.ikrar.sulo.R.color.widget_urgency_week
        WidgetUrgency.NORMAL -> dev.ikrar.sulo.R.color.widget_muted
    }
}
