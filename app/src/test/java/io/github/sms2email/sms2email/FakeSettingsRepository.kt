package io.github.sms2email.sms2email

import android.net.Uri
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.ImportFollowUp
import io.github.sms2email.sms2email.data.PgpKeyRepository
import io.github.sms2email.sms2email.data.SettingsRepository
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.ResendSummary
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.senderKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Settings kept in memory, for ViewModel tests. */
class FakeSettingsRepository(initial: AppConfig = AppConfig()) : SettingsRepository {
  override val config = MutableStateFlow(initial)

  var sims: List<AvailableSim> = emptyList()
  val syncedSims = mutableListOf<List<AvailableSim>>()
  val testsSent = mutableListOf<EmailPreference>()
  /** Set to make test sends fail with this message. */
  var sendFailure: String? = null
  var backupsRun = 0
  val writableFolders = mutableSetOf<String>()

  override fun availableSims() = sims

  override suspend fun syncSims(available: List<AvailableSim>) {
    syncedSims += available
  }

  override suspend fun addForward(forward: EmailPreference) =
      config.update { it.copy(emails = it.emails + forward) }

  override suspend fun updateForward(id: String, transform: (EmailPreference) -> EmailPreference) =
      config.update { c -> c.copy(emails = c.emails.map { if (it.id == id) transform(it) else it }) }

  override suspend fun removeForward(id: String) =
      config.update { c -> c.copy(emails = c.emails.filter { it.id != id }) }

  override suspend fun setFormatForAll(format: io.github.sms2email.sms2email.send.EmailFormat) =
      config.update { c -> c.copy(emails = c.emails.map { it.copy(format = format.normalized()) }) }

  override suspend fun updateAccount(senderKey: String, transform: (EmailPreference) -> EmailPreference) =
      config.update { c ->
        c.copy(emails = c.emails.map { if (it.senderKey() == senderKey) transform(it) else it })
      }

  override suspend fun sendTest(forward: EmailPreference) {
    sendFailure?.let { throw IllegalStateException(it) }
    testsSent += forward
  }

  val connectionsTested = mutableListOf<EmailPreference>()

  override suspend fun testConnection(forward: EmailPreference) {
    sendFailure?.let { throw IllegalStateException(it) }
    connectionsTested += forward
  }

  override suspend fun updateBackupSettings(transform: (BackupSettings) -> BackupSettings) =
      config.update { it.copy(backup = transform(it.backup)) }

  override fun backUpNow() {
    backupsRun++
  }

  override fun canWriteFolder(uri: String) = uri in writableFolders

  override suspend fun exportText(config: AppConfig, password: String, includeAppPasswords: Boolean, includeMessages: Boolean) =
      "export:${config.emails.size}:$password:$includeAppPasswords:$includeMessages"

  override suspend fun updateLogSettings(transform: (LogSettings) -> LogSettings) =
      config.update { it.copy(log = transform(it.log)) }

  override val messageLog = MutableStateFlow<List<LoggedSms>>(emptyList())

  override val homeReadAt = MutableStateFlow(0L)

  override suspend fun markFailedReadOnHome() {
    val newest = messageLog.value.filter { it.state == io.github.sms2email.sms2email.log.Outcome.FAILED }.maxOfOrNull { it.receivedAt } ?: return
    homeReadAt.value = maxOf(homeReadAt.value, newest)
  }
  val resends = mutableListOf<Pair<Collection<String>, ResendOptions>>()

  override suspend fun resend(ids: Collection<String>, options: ResendOptions): ResendSummary {
    resends += ids to options
    return ResendSummary(sms = ids.size)
  }

  override suspend fun removeFromLog(ids: Set<String>) = messageLog.update { it.filter { e -> e.id !in ids } }

  override suspend fun clearLog() {
    messageLog.value = emptyList()
  }

  override suspend fun writeFile(uri: Uri, text: String) = throw UnsupportedOperationException()

  override suspend fun readFile(uri: Uri): BackupFile = throw UnsupportedOperationException()

  override suspend fun import(contents: BackupContents, current: AppConfig, replace: Boolean): Pair<Int, ImportFollowUp> {
    config.update { it.copy(emails = if (replace) contents.forwards else it.emails + contents.forwards) }
    return contents.forwards.size to ImportFollowUp(emptyList(), false, false)
  }
}

/** Keys the "PGP app" has, for ViewModel tests. */
class FakePgpKeyRepository(
    private val keys: Map<String, Long> = emptyMap(),
    private val userIds: Map<Long, List<String>> = emptyMap(),
) : PgpKeyRepository {
  var asked = 0

  override suspend fun keysFor(provider: String, addresses: List<String>): Map<String, Long?> {
    asked++
    return addresses.associateWith { keys[it] }
  }

  override suspend fun userIds(provider: String, keyIds: List<Long>) =
      keyIds.associateWith { userIds[it].orEmpty() }
}
