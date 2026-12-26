package xyz.liusui.maser.n2n.update

import android.content.Context
import androidx.work.*
import kotlinx.coroutines.CancellationException
import xyz.liusui.maser.n2n.data.CacheDao
import xyz.liusui.maser.n2n.network.*
import java.util.concurrent.TimeUnit

class ConfigSyncWorker(context: Context, params: WorkerParameters, private val repository: ConfigRepository) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = retrying { repository.sync() }
}
class UpdateCheckWorker(context: Context, params: WorkerParameters, private val engine: UpdateEngine) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = retrying {
        val fallbackId = inputData.getString("fallbackId")
        if (fallbackId == null) engine.runCheck() else engine.fallbackAfterInstallError(fallbackId)
    }
}
class TelemetryUploadWorker(context: Context, params: WorkerParameters, private val dao: CacheDao,
    private val repository: UpdateRepository) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = retrying {
        while (true) {
            val pending = dao.pending()
            if (pending.isEmpty()) break
            for (event in pending) {
                try { repository.report(wire.decodeFromString<ReportInput>(event.json)) }
                catch (e: ApiFailure) { if (e.status !in listOf(400, 404, 422)) throw e }
                dao.removeEvent(event.id)
            }
        }
    }
}

private suspend fun CoroutineWorker.retrying(block: suspend () -> Unit): ListenableWorker.Result = try {
    block(); ListenableWorker.Result.success()
} catch (e: CancellationException) { throw e }
catch (e: Exception) {
    android.util.Log.w(
        "MaserWorker",
        "${javaClass.simpleName} failed: ${e.javaClass.simpleName}" + if (e is ApiFailure) " status=${e.status}" else ""
    )
    if (e is ApiFailure && e.status in 400..499 && e.status != 429 && e.status != 408) ListenableWorker.Result.failure()
    else if (runAttemptCount >= 5 && this !is TelemetryUploadWorker) ListenableWorker.Result.failure()
    else ListenableWorker.Result.retry()
}

object Workers {
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private inline fun <reified W : ListenableWorker> interval(hours: Long) = PeriodicWorkRequestBuilder<W>(hours, TimeUnit.HOURS)
        .setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
    private inline fun <reified W : ListenableWorker> once(data: Data = Data.EMPTY) = OneTimeWorkRequestBuilder<W>()
        .setConstraints(network).setInputData(data).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
    fun schedule(context: Context) {
        WorkManager.getInstance(context).apply {
            enqueueUniquePeriodicWork("maser.config.periodic", ExistingPeriodicWorkPolicy.KEEP, interval<ConfigSyncWorker>(6))
            enqueueUniquePeriodicWork("maser.update.periodic", ExistingPeriodicWorkPolicy.KEEP, interval<UpdateCheckWorker>(12))
            enqueueUniquePeriodicWork("maser.telemetry.periodic", ExistingPeriodicWorkPolicy.KEEP, interval<TelemetryUploadWorker>(6))
        }
        config(context); flush(context)
    }
    fun config(context: Context) = WorkManager.getInstance(context)
        .enqueueUniqueWork("maser.config.once", ExistingWorkPolicy.REPLACE, once<ConfigSyncWorker>())
    fun update(context: Context) = WorkManager.getInstance(context)
        .enqueueUniqueWork("maser.update.once", ExistingWorkPolicy.KEEP, once<UpdateCheckWorker>())
    fun fallback(context: Context, id: String) = WorkManager.getInstance(context)
        .enqueueUniqueWork("maser.update.fallback", ExistingWorkPolicy.KEEP, once<UpdateCheckWorker>(workDataOf("fallbackId" to id)))
    fun flush(context: Context) = WorkManager.getInstance(context)
        .enqueueUniqueWork("maser.telemetry.once", ExistingWorkPolicy.KEEP, once<TelemetryUploadWorker>())
}
