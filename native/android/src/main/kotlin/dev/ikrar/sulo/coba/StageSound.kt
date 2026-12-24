package dev.ikrar.sulo.coba

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import dev.ikrar.sulo.shared.CelebrationCue

/**
 * What is heard at "Terkumpul". It asks for no audio focus, so music that is playing goes on, and a phone set to silent
 * or to vibrate hears nothing.
 */
class StageSound(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(CelebrationCue.entries.size)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
    private val sounds = CelebrationCue.entries.associateWith { pool.load(context, it.raw, 1) }
    private val playing = mutableListOf<Int>()

    fun play(cue: CelebrationCue) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val stream = pool.play(sounds.getValue(cue), 1f, 1f, 1, 0, 1f)
        if (stream != 0) playing += stream
    }

    fun hush() {
        playing.forEach(pool::stop)
        playing.clear()
    }

    fun release() = pool.release()
}

private val CelebrationCue.raw: Int
    get() = when (this) {
        CelebrationCue.WHOOSH -> R.raw.sent_whoosh
        CelebrationCue.CATCH -> R.raw.sent_catch
        CelebrationCue.PEEP -> R.raw.sent_peep
        CelebrationCue.JUMP -> R.raw.sent_jump
        CelebrationCue.LAND -> R.raw.sent_land
        CelebrationCue.CHEER -> R.raw.sent_cheer
    }
