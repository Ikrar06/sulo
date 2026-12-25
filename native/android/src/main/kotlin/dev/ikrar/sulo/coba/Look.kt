package dev.ikrar.sulo.coba

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings.Global
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import dev.ikrar.sulo.shared.MotionChoice
import dev.ikrar.sulo.shared.PhoneKind
import dev.ikrar.sulo.shared.Settings
import dev.ikrar.sulo.shared.ThemeChoice
import kotlin.math.roundToInt

/** What the student chose, for the pages that look different because of it. */
val LocalSettings = compositionLocalOf { Settings() }

private val LocalDark = compositionLocalOf<Boolean?> { null }

/** What the texts call this device. An open foldable is as wide as a tablet, so both go by the same word. */
@Composable
fun thisPhone(): PhoneKind = LocalConfiguration.current.phone

val Configuration.phone: PhoneKind get() = if (smallestScreenWidthDp >= WIDE_DP) PhoneKind.ANDROID_WIDE else PhoneKind.ANDROID

private const val WIDE_DP = 600

/** By Sulo's own setting first, then by the phone's. */
@Composable
fun isDark(): Boolean = LocalDark.current ?: isSystemInDarkTheme()

@Composable
fun Look(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        ThemeChoice.PHONE -> null
    }
    CompositionLocalProvider(LocalSettings provides settings, LocalDark provides dark) {
        SuloTheme { OwnTextSize(content = content) }
    }
}

/**
 * The letters as large as chosen in Sulo. Every sheet and menu opens a window of its own that reads the size from the
 * phone again, so each of them asks once more. [closer]: everything in it is drawn this much larger.
 */
@Composable
fun OwnTextSize(closer: Float = 1f, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val phone = LocalDensity.current
    val chosen = LocalSettings.current.textSize.scale
    val own = remember(context, phone, chosen, closer) {
        when {
            chosen != null -> context.density(phone.density * closer, chosen)
            closer == 1f -> phone
            else -> Density(phone.density * closer, phone.fontScale)
        }
    }
    CompositionLocalProvider(LocalDensity provides own, content = content)
}

/** The phone's own way of enlarging: a small word grows by all of it, a title that is large already by much less. */
private fun Context.density(density: Float, fontScale: Float): Density {
    val asked = Configuration(resources.configuration).also {
        it.fontScale = fontScale
        it.densityDpi = (density * 160).roundToInt()
    }
    return Density(createConfigurationContext(asked))
}

/** How long every movement takes, for all of Sulo at once: 0 lets each of them stand at its end right away. */
private class OwnMotion(private val context: Context, private val choice: () -> MotionChoice) : MotionDurationScale {
    override val scaleFactor: Float
        get() = when (choice()) {
            MotionChoice.LIGHT -> 0f
            MotionChoice.FULL -> 1f
            MotionChoice.AUTO -> Global.getFloat(context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f)
        }
}

@OptIn(ExperimentalComposeUiApi::class)
fun View.ownMotion(lifecycle: Lifecycle, choice: () -> MotionChoice): CompositionContext =
    createLifecycleAwareWindowRecomposer(OwnMotion(context.applicationContext, choice), lifecycle)
