package dev.ikrar.sulo.coba

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import dev.ikrar.sulo.shared.EntryTexts
import dev.ikrar.sulo.shared.YouStore
import dev.ikrar.sulo.shared.YouTexts

/** The phone's own question, by finger, face or its code. Sulo hears only whether it was right. */
class PhoneLock(private val activity: ComponentActivity) {
    private val guard = activity.getSystemService(KeyguardManager::class.java)
    private var answer: ((Boolean) -> Unit)? = null
    private val byCode = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { told(it.resultCode == Activity.RESULT_OK) }

    /** There is a code, a pattern or a finger on this phone to ask for. */
    val there: Boolean get() = guard.isDeviceSecure

    fun ask(title: String, onAnswer: (Boolean) -> Unit) {
        // One question at a time: the phone refuses a second one anyway.
        if (answer != null) return
        if (!there) return onAnswer(false)
        answer = onAnswer
        if (Build.VERSION.SDK_INT >= 30) prompt(title) else askForCode(title)
    }

    fun openSettings() = activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))

    private fun told(right: Boolean) {
        answer?.also { answer = null }?.invoke(right)
    }

    @Suppress("DEPRECATION")
    private fun askForCode(title: String) {
        guard.createConfirmDeviceCredentialIntent(title, null)?.let(byCode::launch) ?: told(false)
    }

    @RequiresApi(30)
    private fun prompt(title: String) {
        BiometricPrompt.Builder(activity).setTitle(title).setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(
                CancellationSignal(), activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = told(true)

                    // Closed, or too many tries. A single wrong finger is the phone's own to tell.
                    override fun onAuthenticationError(code: Int, words: CharSequence) = told(false)
                },
            )
    }
}

/** On and off alike only after the phone's own question: whoever holds an open phone may not take the lock away. */
@Composable
fun rememberLockSwitch(you: YouStore): (Boolean) -> Unit {
    val phone = LocalPhoneLock.current
    val context = LocalContext.current
    val kind = thisPhone()
    return { on ->
        if (phone == null || !phone.there) Toast.makeText(context, EntryTexts.lockFirst(kind), Toast.LENGTH_SHORT).show()
        else phone.ask(YouTexts.APP_LOCK) { right -> if (right) you.lock(on) }
    }
}

val LocalPhoneLock = staticCompositionLocalOf<PhoneLock?> { null }
