package dev.ikrar.sulo.coba

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.ikrar.sulo.shared.CelebrationCue
import dev.ikrar.sulo.shared.ScanCue

/**
 * What is heard at the great moments, each sound by the name of its file. It asks for no audio focus, so music that is
 * playing goes on, and a phone set to silent or to vibrate hears nothing.
 */
class StageSound(context: Context, files: Map<String, Int>) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(files.size)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
    private val sounds = files.mapValues { pool.load(context, it.value, 1) }
    private val playing = mutableListOf<Int>()

    /** The student may want none of them. */
    var on = true

    fun play(file: String, volume: Float = 1f) {
        if (!on || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val stream = pool.play(sounds.getValue(file), volume, volume, 1, 0, 1f)
        if (stream != 0) playing += stream
    }

    fun hush() {
        playing.forEach(pool::stop)
        playing.clear()
    }

    fun release() = pool.release()
}

@Composable
fun rememberSound(files: Map<String, Int>): StageSound {
    val context = LocalContext.current.applicationContext
    val sound = remember { StageSound(context, files) }
    sound.on = LocalSettings.current.appSounds
    DisposableEffect(sound) { onDispose(sound::release) }
    return sound
}

val ReadySounds = mapOf(CelebrationCue.LAND.file to R.raw.sent_land)

val SentSounds = CelebrationCue.entries.associate {
    it.file to when (it) {
        CelebrationCue.WHOOSH -> R.raw.sent_whoosh
        CelebrationCue.CATCH -> R.raw.sent_catch
        CelebrationCue.PEEP -> R.raw.sent_peep
        CelebrationCue.JUMP -> R.raw.sent_jump
        CelebrationCue.LAND -> R.raw.sent_land
        CelebrationCue.CHEER -> R.raw.sent_cheer
    }
}

val ScanSounds = ScanCue.entries.associate {
    it.file to when (it) {
        ScanCue.TAKEN -> R.raw.scan_taken
        ScanCue.LIFT -> R.raw.scan_lift
        ScanCue.DONE -> R.raw.scan_done
    }
}
