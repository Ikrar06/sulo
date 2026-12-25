package dev.ikrar.sulo.coba

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.StyleRes
import androidx.core.content.edit
import dev.ikrar.sulo.shared.SkyMood

/**
 * The plain colour the phone starts Sulo on, one for each sky. The phone shows it before any code of Sulo runs, so it is
 * chosen when Sulo is left: most often it is opened again under the same sky. Android 12 keeps it; an older one, and the
 * very first start, have the colour of the day.
 */
enum class OpeningHour(@param:StyleRes private val theme: Int, @param:ColorRes val colour: Int) {
    MORNING(R.style.Theme_SuloCoba_Morning, R.color.opening_morning),
    NOON(R.style.Theme_SuloCoba_Noon, R.color.opening_noon),
    AFTERNOON(R.style.Theme_SuloCoba_Afternoon, R.color.opening_afternoon),
    NIGHT(R.style.Theme_SuloCoba_Night, R.color.opening_night);

    companion object {
        private const val STORE = "opening"
        private const val HOUR = "hour"

        private fun store(context: Context) = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

        /** What the phone started this very time with. Null: the colour of the day. */
        fun started(context: Context): OpeningHour? {
            if (Build.VERSION.SDK_INT < 31) return null
            val name = store(context).getString(HOUR, null)
            return entries.firstOrNull { it.name == name }
        }

        fun left(activity: Activity, now: Long) {
            if (Build.VERSION.SDK_INT < 31) return
            // The phone itself turns it dark, by the look it has when Sulo is opened.
            val hour = when (SkyMood.at(now, dark = false)) {
                SkyMood.MORNING -> MORNING
                SkyMood.NOON -> NOON
                SkyMood.AFTERNOON -> AFTERNOON
                else -> NIGHT
            }
            if (hour == started(activity)) return
            activity.splashScreen.setSplashScreenTheme(hour.theme)
            store(activity).edit { putString(HOUR, hour.name) }
        }
    }
}
