package io.github.sms2email.sms2email.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.sms2email.sms2email.log.logEntries
import io.github.sms2email.sms2email.notify
import io.github.sms2email.sms2email.preferences.getConfig
import io.github.sms2email.sms2email.preferences.updateBackup
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Automatic backups. Each run writes one file to the chosen folder, deletes the oldest of this
// app's backups beyond the number to keep, records the result and schedules the next run.
// WorkManager keeps the scheduled run across restarts; Android may start it a little late to
// save battery.
// ---------------------------------------------------------------------------------------------

private const val SCHEDULED_WORK = "auto-backup"
private const val NOW_WORK = "auto-backup-now"
private const val SCHEDULED_TAG = "scheduled"
private const val FAILURE_NOTIFICATION_ID = 0x5b4c0001

/**
 * Schedules the next automatic backup, or cancels it when automatic backup is off. [keepPending]
 * leaves an already scheduled run alone (used at app start, so a run that is due is not pushed
 * back); otherwise the schedule is recalculated, as after a settings change.
 */
suspend fun scheduleAutoBackup(context: Context, keepPending: Boolean = false, fromWorker: Boolean = false) {
  val app = context.applicationContext
  val settings = getConfig(app).backup
  val manager = WorkManager.getInstance(app)
  if (!settings.enabled || settings.folderUri.isBlank()) {
    manager.cancelUniqueWork(SCHEDULED_WORK)
    return
  }
  val now = ZonedDateTime.now()
  val delay = Duration.between(now, nextBackupTime(now, settings)).toMillis().coerceAtLeast(0)
  manager.enqueueUniqueWork(
      SCHEDULED_WORK,
      when {
        keepPending -> ExistingWorkPolicy.KEEP
        // From inside a scheduled run, REPLACE would cancel that very run; queue behind it instead.
        fromWorker -> ExistingWorkPolicy.APPEND_OR_REPLACE
        else -> ExistingWorkPolicy.REPLACE
      },
      OneTimeWorkRequestBuilder<AutoBackupWorker>()
          .setInitialDelay(delay, TimeUnit.MILLISECONDS)
          .addTag(SCHEDULED_TAG)
          .build(),
  )
}

/** Runs an automatic backup right away, for "Back up now". */
fun runAutoBackupNow(context: Context) {
  WorkManager.getInstance(context.applicationContext)
      .enqueueUniqueWork(
          NOW_WORK,
          ExistingWorkPolicy.KEEP,
          OneTimeWorkRequestBuilder<AutoBackupWorker>().build(),
      )
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    val app = applicationContext
    val config = getConfig(app)
    val settings = config.backup
    val result = runCatching {
      if (settings.folderUri.isBlank()) throw BackupException("No backup folder is chosen.")
      val messages = if (settings.includeMessages) logEntries(app) else null
      val text =
          withContext(Dispatchers.Default) {
            writeBackup(
                config.emails,
                settings.password,
                settings.includeAppPasswords,
                appVersion(app),
                settings,
                messages = messages,
                logSettings = config.log,
            )
          }
      withContext(Dispatchers.IO) {
        writeToFolder(app, Uri.parse(settings.folderUri), backupFileName(LocalDateTime.now()), text)
        deleteOldBackups(app, Uri.parse(settings.folderUri), settings.keepCount)
      }
    }
    val message = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }.orEmpty()
    updateBackup(app) {
      it.copy(lastRunAt = System.currentTimeMillis(), lastOk = result.isSuccess, lastMessage = message)
    }
    if (result.isFailure) {
      notify(
          app,
          FAILURE_NOTIFICATION_ID,
          "Automatic backup failed",
          message.ifBlank { "Open SMS2Email+ to check the backup folder." },
          android.R.drawable.ic_dialog_alert,
      )
    }
    // The next run is scheduled whatever happened, so one failure does not stop the schedule.
    scheduleAutoBackup(app, fromWorker = SCHEDULED_TAG in tags)
    return Result.success()
  }
}

/** Writes [text] as a new file named [name] in the folder [treeUri]. */
internal fun writeToFolder(context: Context, treeUri: Uri, name: String, text: String) {
  val resolver = context.contentResolver
  val folder = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
  val file =
      try {
        DocumentsContract.createDocument(resolver, folder, "application/json", name)
      } catch (e: Exception) {
        null
      } ?: throw BackupException("Cannot write to the backup folder. Choose it again in Backup & restore.")
  resolver.openOutputStream(file, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
      ?: throw BackupException("Cannot write to the backup folder.")
}

/** Deletes this app's oldest backups in [treeUri] beyond [keep]. Other files are left alone. */
internal fun deleteOldBackups(context: Context, treeUri: Uri, keep: Int) {
  val resolver = context.contentResolver
  val children =
      DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
  val found = mutableMapOf<String, String>()
  resolver
      .query(
          children,
          arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
          null,
          null,
          null,
      )
      ?.use { cursor -> while (cursor.moveToNext()) found[cursor.getString(1)] = cursor.getString(0) }
  backupsToDelete(found.keys.toList(), keep).forEach { name ->
    runCatching {
      DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(treeUri, found.getValue(name)))
    }
  }
}

/** True when the app may still write to [uri]; false after a reinstall, an import or a revoke. */
fun canWriteFolder(context: Context, uri: String): Boolean =
    uri.isNotBlank() &&
        context.contentResolver.persistedUriPermissions.any { it.uri.toString() == uri && it.isWritePermission }

/** This app's version name, recorded in each backup. */
fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

/** A readable name for a chosen folder, such as "Download/Backups". */
fun folderLabel(uri: String): String {
  if (uri.isBlank()) return ""
  val id = runCatching { DocumentsContract.getTreeDocumentId(Uri.parse(uri)) }.getOrNull() ?: return uri
  return id.substringAfter(':', id).ifBlank { "Internal storage" }
}
