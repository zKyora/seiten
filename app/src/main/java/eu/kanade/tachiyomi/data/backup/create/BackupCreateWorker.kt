package eu.kanade.tachiyomi.data.backup.create

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hippo.unifile.UniFile
import dev.kyora.seiten.drive.SeitenDrive
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.isRunning
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.storage.service.StorageManager
import java.util.concurrent.TimeUnit
class BackupCreateWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject
    private lateinit var backupCreatorFactory: BackupCreator.Factory

    @Inject
    private lateinit var storageManager: StorageManager

    @Inject private lateinit var notifier: BackupNotifier

    override suspend fun doWork(): Result {
        graph.inject(this)

        val isAutoBackup = inputData.getBoolean(IS_AUTO_BACKUP_KEY, true)

        if (isAutoBackup && BackupRestoreWorker.isRunning(context.workManager)) return Result.retry()

        val uri = inputData.getString(LOCATION_URI_KEY)?.toUri()
            ?: withContext(Dispatchers.IO) { getAutomaticBackupLocation() }
            ?: return Result.failure()

        setForegroundSafely()

        val options = inputData.getBooleanArray(OPTIONS_KEY)?.let { BackupOptions.fromBooleanArray(it) }
            ?: BackupOptions()

        return try {
            val location =
                withContext(Dispatchers.IO) {
                    backupCreatorFactory.create(isAutoBackup = isAutoBackup).backup(uri, options)
                }
            val local = location.toUri()
            val erroDoDrive = enviarParaDrive(local)
            // Torii: se o envio ao Drive falhar, avisa — senão o backup na nuvem para sem ninguém perceber
            if (erroDoDrive != null) {
                notifier.showBackupError("Google Drive: $erroDoDrive Abra Mais › Google Drive para reconectar.")
            }
            if (local.scheme == "file") {
                // Seiten: cópia temporária feita só para mandar ao Drive (botão "Enviar backup agora").
                // Não dá para compartilhar um arquivo interno pela notificação, então ela é apagada aqui.
                local.path?.let { java.io.File(it).delete() }
            } else if (!isAutoBackup && erroDoDrive == null) {
                notifier.showBackupComplete(UniFile.fromUri(context, local)!!)
            }
            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            if (!isAutoBackup) notifier.showBackupError(e.message)
            Result.failure()
        } finally {
            context.cancelNotification(Notifications.ID_BACKUP_PROGRESS)
        }
    }

    // Seiten: com o Drive ligado, toda cópia (automática ou manual) também vai para a pasta Seiten do Drive.
    // Se falhar, o backup local continua valendo e o erro aparece na tela do Drive.
    // Devolve o motivo quando o envio falha (null = enviado, ou Drive desligado).
    private suspend fun enviarParaDrive(local: Uri): String? {
        val drive = SeitenDrive(context)
        if (!drive.ativo) return null
        return try {
            val arquivo = UniFile.fromUri(context, local) ?: return "não achei o arquivo do backup."
            val dados = withContext(Dispatchers.IO) { arquivo.openInputStream().use { it.readBytes() } }
            drive.enviar(dados, drive.nomeNoDrive(arquivo.name ?: BackupCreator.getFilename()))
            null
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Não foi possível enviar o backup para o Drive" }
            (e.message ?: e.javaClass.simpleName).trimEnd('.') + "."
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_BACKUP_PROGRESS,
            notifier.showBackupProgress().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    private fun getAutomaticBackupLocation(): Uri? {
        return storageManager.getAutomaticBackupsDirectory()?.uri
    }

    companion object {
        suspend fun isManualJobRunning(context: Context): Boolean {
            return context.workManager.isRunning(TAG_MANUAL)
        }

        fun setupTask(context: Context, prefInterval: Int? = null) {
            val backupPreferences = context.appGraph.backupPreferences
            val interval = prefInterval ?: backupPreferences.backupInterval.get()
            if (interval > 0) {
                val constraints = Constraints(
                    requiredNetworkType = if (SeitenDrive(context).ativo) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED,
                    requiresBatteryNotLow = true,
                )

                val request = PeriodicWorkRequestBuilder<BackupCreateWorker>(
                    interval.toLong(),
                    TimeUnit.HOURS,
                    10,
                    TimeUnit.MINUTES,
                )
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .addTag(TAG_AUTO)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(IS_AUTO_BACKUP_KEY to true))
                    .build()

                context.workManager.enqueueUniquePeriodicWork(TAG_AUTO, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                context.workManager.cancelUniqueWork(TAG_AUTO)
            }
        }

        fun startNow(context: Context, uri: Uri, options: BackupOptions) {
            val inputData = workDataOf(
                IS_AUTO_BACKUP_KEY to false,
                LOCATION_URI_KEY to uri.toString(),
                OPTIONS_KEY to options.asBooleanArray(),
            )
            val request = OneTimeWorkRequestBuilder<BackupCreateWorker>()
                .addTag(TAG_MANUAL)
                .setInputData(inputData)
                .build()
            context.workManager.enqueueUniqueWork(TAG_MANUAL, ExistingWorkPolicy.KEEP, request)
        }
    }
}

private const val TAG_AUTO = "BackupCreator"
private const val TAG_MANUAL = "$TAG_AUTO:manual"

private const val IS_AUTO_BACKUP_KEY = "is_auto_backup" // Boolean
private const val LOCATION_URI_KEY = "location_uri" // String
private const val OPTIONS_KEY = "options" // BooleanArray
