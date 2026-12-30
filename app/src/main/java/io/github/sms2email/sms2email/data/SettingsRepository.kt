package io.github.sms2email.sms2email.data

import android.content.Context
import android.net.Uri
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.backup.BackupException
import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.ImportFollowUp
import io.github.sms2email.sms2email.backup.appVersion
import io.github.sms2email.sms2email.backup.canWriteFolder
import io.github.sms2email.sms2email.backup.prepareImport
import io.github.sms2email.sms2email.backup.readBackup
import io.github.sms2email.sms2email.backup.runAutoBackupNow
import io.github.sms2email.sms2email.backup.scheduleAutoBackup
import io.github.sms2email.sms2email.backup.writeBackup
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.activeSimCards
import io.github.sms2email.sms2email.preferences.addEmail
import io.github.sms2email.sms2email.preferences.addEmails
import io.github.sms2email.sms2email.preferences.configFlow
import io.github.sms2email.sms2email.preferences.removeEmail
import io.github.sms2email.sms2email.preferences.replaceEmails
import io.github.sms2email.sms2email.preferences.senderAddress
import io.github.sms2email.sms2email.preferences.senderKey
import io.github.sms2email.sms2email.preferences.syncInputs
import io.github.sms2email.sms2email.preferences.updateBackup
import io.github.sms2email.sms2email.preferences.updateEmail
import io.github.sms2email.sms2email.preferences.updateEmails
import io.github.sms2email.sms2email.send.SmsEvent
import io.github.sms2email.sms2email.send.sendEmail
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * The app's settings: forwards, their accounts and the automatic backup. The single place the UI
 * reads and changes them, as Android's architecture guide recommends for the data layer. Also
 * owns the work that touches files or the network on the settings' behalf.
 */
class SettingsRepository(context: Context) {
  private val context = context.applicationContext

  /** Every change to the settings, as it is saved. */
  val config: Flow<AppConfig> = configFlow(this.context)

  /** The SIM cards in the phone. Empty without the phone permission. */
  fun availableSims(): List<AvailableSim> = activeSimCards(context)

  suspend fun syncSims(available: List<AvailableSim>) = syncInputs(context, available)

  // Forwards.

  suspend fun addForward(forward: EmailPreference) = addEmail(context, forward)

  suspend fun updateForward(id: String, transform: (EmailPreference) -> EmailPreference) =
      updateEmail(context, id, transform)

  suspend fun removeForward(id: String) = removeEmail(context, id)

  /** Changes every forward that sends from the account [senderKey]. */
  suspend fun updateAccount(senderKey: String, transform: (EmailPreference) -> EmailPreference) =
      updateEmails(context, { it.senderKey() == senderKey }, transform)

  /** Sends a test SMS through [forward]. Throws when sending fails. */
  suspend fun sendTest(forward: EmailPreference) =
      sendEmail(context, SmsEvent.create("[TEST]", "This is a test SMS."), forward)

  // Backups.

  /** Changes the automatic backup settings and schedules the next run to match. */
  suspend fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings) {
    updateBackup(context, transform)
    scheduleAutoBackup(context)
  }

  fun backUpNow() = runAutoBackupNow(context)

  fun canWriteFolder(uri: String): Boolean = canWriteFolder(context, uri)

  /** The settings as backup file text, encrypted when [password] isn't empty. */
  fun exportText(config: AppConfig, password: String, includeAppPasswords: Boolean): String =
      writeBackup(config.emails, password, includeAppPasswords, appVersion(context), config.backup)

  suspend fun writeFile(uri: Uri, text: String) =
      withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use {
          it.write(text.toByteArray(Charsets.UTF_8))
        }
      }

  /** Reads and parses a backup file. Throws [BackupException] for anything that isn't one. */
  suspend fun readFile(uri: Uri): BackupFile =
      withContext(Dispatchers.IO) {
        val text =
            context.contentResolver.openInputStream(uri)!!.use { input ->
              // Real backups are a few kilobytes; refuse anything absurdly large.
              val out = ByteArrayOutputStream()
              val buffer = ByteArray(8192)
              while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_IMPORT_BYTES) {
                  throw BackupException("This file is too large to be a backup.")
                }
              }
              out.toString(Charsets.UTF_8.name())
            }
        readBackup(text)
      }

  /**
   * Imports [contents]: replaces the forwards or adds them after the current ones. Returns how
   * many forwards came in and what is left to do.
   */
  suspend fun import(
      contents: BackupContents,
      current: AppConfig,
      replace: Boolean,
  ): Pair<Int, ImportFollowUp> {
    val forwards = prepareImport(contents, current.emails, keepIds = replace)
    if (replace) replaceEmails(context, forwards) else addEmails(context, forwards)
    val backup = current.backup
    val hadBackupSettings = backup.enabled || backup.folderUri.isNotBlank()
    // "Add" keeps this phone's automatic backup; it only takes the file's when none is set up.
    val imported = contents.autoBackup?.takeIf { replace || !hadBackupSettings }
    if (imported != null) {
      updateBackupSettings { now ->
        imported.copy(lastRunAt = now.lastRunAt, lastOk = now.lastOk, lastMessage = now.lastMessage)
      }
    }
    val followUp =
        ImportFollowUp(
            accountsWithoutPassword =
                forwards.filter { it.smtpPassword.isEmpty() }.map { it.senderAddress() }.distinct(),
            folderNeedsAccess =
                imported != null && imported.enabled && !canWriteFolder(imported.folderUri),
            autoBackupPasswordMissing = contents.autoBackupWasProtected,
        )
    return forwards.size to followUp
  }

  private companion object {
    const val MAX_IMPORT_BYTES = 5 * 1024 * 1024
  }
}
