package dev.ikrar.sulo.coba

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CHAIN = "sulo-pantau"

/**
 * "Pantau tugas baru" while Sulo is closed: one look, which plans the next, because the wait changes with the hour, the
 * battery and the connection. Android keeps the plan when the phone restarts and may wake Sulo later than asked.
 */
object Watching {
    /** Whenever Sulo leaves the screen; the wait begins anew. Null: nothing is planned any more. */
    fun plan(context: Context, seconds: Int?) {
        if (seconds == null) return stop(context)
        WorkManager.getInstance(context).enqueueUniqueWork(CHAIN, ExistingWorkPolicy.REPLACE, look(seconds))
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(CHAIN)
    }

    /** From within a look: behind it, because replacing would stop the look itself. */
    suspend fun then(context: Context, seconds: Int) {
        WorkManager.getInstance(context).enqueueUniqueWork(CHAIN, ExistingWorkPolicy.APPEND_OR_REPLACE, look(seconds)).await()
    }

    private fun look(seconds: Int) = OneTimeWorkRequestBuilder<WatchWorker>()
        .setInitialDelay(seconds.toLong(), TimeUnit.SECONDS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
}

/** Stopped halfway by the phone, it runs again later; the core knows what was read already. */
class WatchWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.Main) {
        openSulo(applicationContext)?.inBackground(applicationContext)?.let { Watching.then(applicationContext, it) }
        Result.success()
    }
}
