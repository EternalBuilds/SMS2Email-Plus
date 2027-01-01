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
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.ResendSummary
import io.github.sms2email.sms2email.log.clearLog as deleteLog
import io.github.sms2email.sms2email.log.logEntries
import io.github.sms2email.sms2email.log.homeReadAtFlow
import io.github.sms2email.sms2email.log.logFlow
import io.github.sms2email.sms2email.log.markFailedReadOnHome as markLogFailedRead
import io.github.sms2email.sms2email.log.mergeIntoLog
import io.github.sms2email.sms2email.log.pruneLog
import io.github.sms2email.sms2email.log.removeFromLog as deleteFromLog
import io.github.sms2email.sms2email.send.resend as resendLogged
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.getConfig
import io.github.sms2email.sms2email.preferences.updateLogSettings as saveLogSettings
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
import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.send.forwardName
import kotlinx.coroutines.flow.first
import io.github.sms2email.sms2email.send.sendEmail
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * The app's settings: forwards, their accounts and the automatic backup. The single place the UI
 * reads and changes them, as Android's architecture guide recommends for the data layer. Also
 * owns the work that touches files or the network on the settings' behalf. An interface, so
 * ViewModel tests can use a fake.
 */
interface SettingsRepository {
  /** Every change to the settings, as it is saved. */
  val config: Flow<AppConfig>

  /** The SIM cards in the phone. Empty without the phone permission. */
  fun availableSims(): List<AvailableSim>

  suspend fun syncSims(available: List<AvailableSim>)

  suspend fun addForward(forward: EmailPreference)

  suspend fun updateForward(id: String, transform: (EmailPreference) -> EmailPreference)

  suspend fun removeForward(id: String)

  /** Changes every forward that sends from the account [senderKey]. */
  suspend fun updateAccount(senderKey: String, transform: (EmailPreference) -> EmailPreference)

  /** Gives every forward the same email title and body. */
  suspend fun setFormatForAll(format: EmailFormat)

  /** Sends a test SMS through [forward]. Throws when sending fails. */
  suspend fun sendTest(forward: EmailPreference)

  /** Signs in to the forward's mail server without sending anything. */
  suspend fun testConnection(forward: EmailPreference)

  /** Changes the automatic backup settings and schedules the next run to match. */
  suspend fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings)

  fun backUpNow()

  fun canWriteFolder(uri: String): Boolean

  /**
   * The settings as backup file text, encrypted when [password] isn't empty, with the message
   * log when [includeMessages].
   */
  suspend fun exportText(config: AppConfig, password: String, includeAppPasswords: Boolean, includeMessages: Boolean): String

  /** Changes which SMS the message log keeps, and drops entries older than it now keeps. */
  suspend fun updateLogSettings(transform: (LogSettings) -> LogSettings)

  /** The message log, newest first. */
  val messageLog: Flow<List<LoggedSms>>

  /** Failed SMS received up to this time are no longer counted on the home page. */
  val homeReadAt: Flow<Long>

  /** Stops the home page counting the failed SMS in the log now; the log keeps them. */
  suspend fun markFailedReadOnHome()

  /** Sends logged SMS again with the current forwards; see [ResendOptions]. */
  suspend fun resend(ids: Collection<String>, options: ResendOptions): ResendSummary

  suspend fun removeFromLog(ids: Set<String>)

  suspend fun clearLog()

  suspend fun writeFile(uri: Uri, text: String)

  /** Reads and parses a backup file. Throws [BackupException] for anything that isn't one. */
  suspend fun readFile(uri: Uri): BackupFile

  /**
   * Imports [contents]: replaces the forwards or adds them after the current ones. Returns how
   * many forwards came in and what is left to do.
   */
  suspend fun import(contents: BackupContents, current: AppConfig, replace: Boolean): Pair<Int, ImportFollowUp>
}

/** The settings in the app's DataStore. */
class DataStoreSettingsRepository(context: Context) : SettingsRepository {
  private val context = context.applicationContext

  override val config: Flow<AppConfig> = configFlow(this.context)

  override fun availableSims(): List<AvailableSim> = activeSimCards(context)

  override suspend fun syncSims(available: List<AvailableSim>) {
    syncInputs(context, available)
  }

  // Forwards.

  override suspend fun addForward(forward: EmailPreference) = addEmail(context, forward)

  override suspend fun updateForward(id: String, transform: (EmailPreference) -> EmailPreference) =
      updateEmail(context, id, transform)

  override suspend fun removeForward(id: String) = removeEmail(context, id)

  override suspend fun updateAccount(senderKey: String, transform: (EmailPreference) -> EmailPreference) =
      updateEmails(context, { it.senderKey() == senderKey }, transform)

  override suspend fun setFormatForAll(format: EmailFormat) =
      updateEmails(context, { true }) { it.copy(format = format.normalized()) }

  override suspend fun sendTest(forward: EmailPreference) =
      sendEmail(
          context,
          SmsEvent.create("[TEST]", "This is a test SMS."),
          forward,
          forwardName(config.first().emails, forward.id),
      )

  override suspend fun testConnection(forward: EmailPreference) =
      io.github.sms2email.sms2email.send.testConnection(forward)

  // Backups.

  override suspend fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings) {
    updateBackup(context, transform)
    scheduleAutoBackup(context)
  }

  override fun backUpNow() = runAutoBackupNow(context)

  override fun canWriteFolder(uri: String): Boolean = canWriteFolder(context, uri)

  override suspend fun exportText(
      config: AppConfig,
      password: String,
      includeAppPasswords: Boolean,
      includeMessages: Boolean,
  ): String {
    val messages = if (includeMessages) logEntries(context) else null
    return withContext(Dispatchers.Default) {
      writeBackup(
          config.emails,
          password,
          includeAppPasswords,
          appVersion(context),
          config.backup,
          messages = messages,
          logSettings = config.log,
      )
    }
  }

  override suspend fun updateLogSettings(transform: (LogSettings) -> LogSettings) {
    saveLogSettings(context, transform)
    pruneLog(context, getConfig(context).log)
  }

  override val messageLog: Flow<List<LoggedSms>> = logFlow(this.context)

  override val homeReadAt: Flow<Long> = homeReadAtFlow(this.context)

  override suspend fun markFailedReadOnHome() = markLogFailedRead(context)

  override suspend fun resend(ids: Collection<String>, options: ResendOptions): ResendSummary =
      resendLogged(context, ids, options)

  override suspend fun removeFromLog(ids: Set<String>) = deleteFromLog(context, ids)

  override suspend fun clearLog() = deleteLog(context)

  override suspend fun writeFile(uri: Uri, text: String) =
      withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use {
          it.write(text.toByteArray(Charsets.UTF_8))
        }
      }

  override suspend fun readFile(uri: Uri): BackupFile =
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

  override suspend fun import(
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
    // "Replace" takes the file's log settings; "Add" keeps this phone's. Logged SMS are always
    // added, except ones the log already has, and then the log's own time limit applies.
    contents.logSettings?.takeIf { replace }?.let { file -> saveLogSettings(context) { file } }
    if (contents.messages.isNotEmpty()) {
      mergeIntoLog(context, contents.messages)
      pruneLog(context, getConfig(context).log)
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
    // Settings are a few kilobytes; a long message log can make a backup much larger.
    const val MAX_IMPORT_BYTES = 50 * 1024 * 1024
  }
}
