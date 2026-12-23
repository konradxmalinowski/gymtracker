package com.konradmalinowski.gymtracker.data.transfer

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import com.konradmalinowski.gymtracker.data.settings.DeviceKeys
import com.konradmalinowski.gymtracker.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val JOB_ID = 1
private const val KEEP = 8
private val AUTO_NAME = Regex("gymtracker-auto-\\d{4}-\\d{2}-\\d{2}\\.zip")

/** The files to delete once a new copy is saved: everything this app wrote itself, except the newest [keep]. */
fun outdatedBackups(names: List<String>, keep: Int = KEEP) = names.filter(AUTO_NAME::matches).sortedDescending().drop(keep)

/** Once a week, a full copy in a folder the person picked, which can belong to a cloud drive app. */
@Singleton
class AutoBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val transfer: TransferRepository,
) {
    private val lock = Mutex()

    suspend fun setFolder(uri: Uri?) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val old = settings.current().backupFolder?.toUri()
        if (uri != null) context.contentResolver.takePersistableUriPermission(uri, flags)
        if (old != null && old != uri) runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        settings.set(DeviceKeys.BACKUP_FOLDER, uri?.toString().orEmpty())
        settings.set(DeviceKeys.BACKUP_FAILED, false)
        ensureScheduled()
    }

    suspend fun ensureScheduled() {
        val jobs = context.getSystemService<JobScheduler>() ?: return
        if (settings.current().backupFolder == null) return jobs.cancel(JOB_ID)
        // Scheduling again would start the week over.
        if (jobs.getPendingJob(JOB_ID) != null) return
        jobs.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, AutoBackupService::class.java))
                .setPeriodic(TimeUnit.DAYS.toMillis(7), TimeUnit.DAYS.toMillis(1))
                .setPersisted(true)
                .build(),
        )
    }

    /** Returns whether a copy was saved. A failure is remembered so the backup screen can say so. */
    suspend fun run(): Boolean = lock.withLock {
        val folder = settings.current().backupFolder?.toUri() ?: return false
        val saved = try {
            save(folder)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("GymTracker", "Automatic backup failed", e)
            false
        }
        if (saved) settings.set(DeviceKeys.BACKUP_LAST, LocalDate.now().toString())
        settings.set(DeviceKeys.BACKUP_FAILED, !saved)
        saved
    }

    private suspend fun save(tree: Uri) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = "gymtracker-auto-${LocalDate.now()}.zip"
        val target = files(tree)[name] ?: DocumentsContract.createDocument(resolver, parent, "application/zip", name)
            ?: throw InvalidBackupException("The folder did not accept a new file")
        transfer.writeZip(target)
        val present = files(tree)
        outdatedBackups(present.keys.toList()).forEach { old -> runCatching { DocumentsContract.deleteDocument(resolver, present.getValue(old)) } }
    }

    private fun files(tree: Uri): Map<String, Uri> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)
        return context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(1).orEmpty(), DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))) }
        }.orEmpty()
    }
}

@AndroidEntryPoint
class AutoBackupService : JobService() {
    @Inject lateinit var backup: AutoBackup
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            backup.run()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
