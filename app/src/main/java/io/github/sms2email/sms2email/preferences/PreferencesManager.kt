package io.github.sms2email.sms2email.preferences

import io.github.sms2email.sms2email.send.EmailFormat
import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.google.protobuf.ByteString
import com.google.protobuf.InvalidProtocolBufferException
import io.github.sms2email.sms2email.BackupFrequency as BackupFrequencyProto
import io.github.sms2email.sms2email.BackupSettings as BackupProto
import io.github.sms2email.sms2email.EmailPreference as EmailProto
import io.github.sms2email.sms2email.FilterMatchType
import io.github.sms2email.sms2email.FilterRule as RuleProto
import io.github.sms2email.sms2email.InputPreference as InputProto
import io.github.sms2email.sms2email.LogSettings as LogProto
import io.github.sms2email.sms2email.SimCondition as SimConditionProto
import io.github.sms2email.sms2email.TextCondition as TextConditionProto
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.Preferences
import io.github.sms2email.sms2email.SmtpEncryptionMode
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal const val DEFAULT_EMAIL_ID = "default-smtp"
internal const val DEFAULT_MATRIX_ID = "default-matrix"

// A fresh install starts with no forward; the user adds one from the home screen.
internal val initialPreferences: Preferences = Preferences.getDefaultInstance()

internal fun Preferences.isInitialPreferences() =
    emailsCount == 1 &&
        emailsList.single().id == DEFAULT_EMAIL_ID &&
        // Matrix-enabled versions also created a default Matrix entry.
        matricesList.all { it.id == DEFAULT_MATRIX_ID }

private val Context.preferencesDataStore: DataStore<Preferences> by
    dataStore(
        fileName = "preferences.pb",
        serializer = PreferencesSerializer,
        produceMigrations = { context ->
          listOf(
              LegacySmtpPreferencesMigration(context),
              LegacyPreferencesMigration,
              DropUntouchedDefaultEmailMigration,
              // Last, so passwords written by the migrations above are encrypted too.
              EncryptSmtpPasswordsMigration,
          )
        },
    )

object PreferencesSerializer : Serializer<Preferences> {
  override val defaultValue = initialPreferences

  override suspend fun readFrom(input: InputStream): Preferences =
      try {
        Preferences.parseFrom(input)
      } catch (exception: InvalidProtocolBufferException) {
        throw CorruptionException("Cannot read preferences.", exception)
      }

  override suspend fun writeTo(t: Preferences, output: OutputStream) = t.writeTo(output)
}

fun configFlow(context: Context): Flow<AppConfig> =
    context.preferencesDataStore.data.map { prefs ->
      AppConfig(
          emails = prefs.emailsList.map { it.toModel() },
          backup = if (prefs.hasBackup()) prefs.backup.toModel() else BackupSettings(),
          log = if (prefs.hasLog()) prefs.log.toModel() else LogSettings(),
      )
    }

suspend fun getConfig(context: Context): AppConfig = configFlow(context).first()

suspend fun syncInputs(context: Context, available: List<AvailableSim>) {
  if (available.isEmpty()) return
  update(context) { prefs ->
    val emails =
        prefs.emailsList.map { email ->
          email.toBuilder().clearInputs().addAllInputs(email.inputsList.syncWith(available)).build()
        }
    prefs.toBuilder().clearEmails().addAllEmails(emails).build()
  }
}

suspend fun updateEmail(
    context: Context,
    id: String,
    update: (EmailPreference) -> EmailPreference,
) =
    update(context) { prefs ->
      val emails =
          prefs.emailsList.map { old ->
            val email = old.toModel()
            if (email.id == id) update(email).toProto() else old
          }
      prefs.toBuilder().clearEmails().addAllEmails(emails).build()
    }

/** Applies [update] to every forward [matches] accepts, for example all forwards of one account. */
suspend fun updateEmails(
    context: Context,
    matches: (EmailPreference) -> Boolean,
    update: (EmailPreference) -> EmailPreference,
) =
    update(context) { prefs ->
      val emails =
          prefs.emailsList.map { old ->
            val email = old.toModel()
            if (matches(email)) update(email).toProto() else old
          }
      prefs.toBuilder().clearEmails().addAllEmails(emails).build()
    }

/** Replaces every forward, as an import with "Replace" does. */
suspend fun replaceEmails(context: Context, emails: List<EmailPreference>) =
    update(context) { it.toBuilder().clearEmails().addAllEmails(emails.map { e -> e.toProto() }).build() }

/** Adds [emails] after the existing forwards, as an import with "Add" does. */
suspend fun addEmails(context: Context, emails: List<EmailPreference>) =
    update(context) { it.toBuilder().addAllEmails(emails.map { e -> e.toProto() }).build() }

suspend fun updateBackup(context: Context, transform: (BackupSettings) -> BackupSettings) =
    update(context) { prefs ->
      val current = if (prefs.hasBackup()) prefs.backup.toModel() else BackupSettings()
      prefs.toBuilder().setBackup(transform(current).toProto()).build()
    }

suspend fun updateLogSettings(context: Context, transform: (LogSettings) -> LogSettings) =
    update(context) { prefs ->
      val current = if (prefs.hasLog()) prefs.log.toModel() else LogSettings()
      prefs.toBuilder().setLog(transform(current).toProto()).build()
    }

private fun LogProto.toModel() =
    LogSettings(
        keepSent = keepSent,
        keepSkipped = keepSkipped,
        keepFailed = keepFailed,
        keepDays = keepDays.coerceIn(0, MAX_LOG_DAYS),
    )

private fun LogSettings.toProto(): LogProto =
    LogProto.newBuilder()
        .setKeepSent(keepSent)
        .setKeepSkipped(keepSkipped)
        .setKeepFailed(keepFailed)
        .setKeepDays(keepDays)
        .build()

suspend fun addEmail(context: Context, email: EmailPreference) =
    update(context) { it.toBuilder().addEmails(email.toProto()).build() }

suspend fun removeEmail(context: Context, id: String) =
    update(context) {
      it.toBuilder()
          .clearEmails()
          .addAllEmails(it.emailsList.filter { email -> email.id != id })
          .build()
    }

private suspend fun update(
    context: Context,
    transform: (Preferences) -> Preferences,
) {
  context.preferencesDataStore.updateData(transform)
}

private fun List<InputProto>.syncWith(available: List<AvailableSim>): List<InputProto> {
  val existing = associateBy { it.slotIndex }
  return available.map { sim ->
    val old = existing[sim.slotIndex]
    InputProto.newBuilder()
        .setId(old?.id ?: "slot-${sim.slotIndex}")
        .setSlotIndex(sim.slotIndex)
        .setSubscriptionId(sim.subscriptionId)
        .setLabel(sim.label)
        .setEnabled(old?.enabled ?: true)
        .build()
  }
}

private fun InputProto.toModel() =
    SimInput(
        id = id,
        slotIndex = slotIndex,
        subscriptionId = subscriptionId.takeIf { it >= 0 },
        label = label.ifBlank { "SIM ${slotIndex + 1}" },
        enabled = enabled,
    )

private fun SimInput.toProto() =
    InputProto.newBuilder()
        .setId(id)
        .setSlotIndex(slotIndex)
        .setSubscriptionId(subscriptionId ?: -1)
        .setLabel(label)
        .setEnabled(enabled)
        .build()

internal fun EmailProto.toModel() =
    EmailPreference(
        id = id,
        enabled = enabled,
        recipients = parseRecipients(emailTo),
        smtpHost = smtpHost.ifBlank { "smtp.gmail.com" },
        smtpPort = smtpPort.takeIf { it > 0 } ?: 465,
        smtpUser = smtpUser,
        // Older settings may hold a plain text password until EncryptSmtpPasswordsMigration runs.
        smtpPassword =
            if (smtpPasswordEncrypted.isEmpty) smtpPassword
            else decryptPassword(smtpPasswordEncrypted.toByteArray(), id),
        fromEmail = fromEmail,
        encryptionMode = encryptionMode.validEncryption(),
        inputs = inputsList.map { it.toModel() },
        pgpMode = pgpMode.validPgpMode(),
        pgpKeyIds = pgpKeyIdsList.toList(),
        pgpSignKeyId = pgpSignKeyId,
        // Settings from before the app choice existed were made with OpenKeychain.
        pgpProvider =
            pgpProvider.ifBlank {
              if (pgpMode == PgpMode.PGP_MODE_OFF) "" else LEGACY_OPENPGP_PROVIDER
            },
        filters =
            MessageFilters(
                include = includeRulesList.map { it.toModel() },
                exclude = excludeRulesList.map { it.toModel() },
            ),
        format = EmailFormat(titleTemplate, pgpTitleTemplate, bodyTemplate),
    )

internal fun EmailPreference.toProto() =
    EmailProto.newBuilder()
        .setId(id)
        .setEnabled(enabled)
        .setEmailTo(recipients.joinToString(", "))
        .setSmtpHost(smtpHost)
        .setSmtpPort(smtpPort)
        .setSmtpUser(smtpUser)
        .setSmtpPasswordEncrypted(ByteString.copyFrom(encryptPassword(smtpPassword, id)))
        .setFromEmail(fromEmail)
        .setEncryptionMode(encryptionMode)
        .addAllInputs(inputs.map { it.toProto() })
        .setPgpMode(pgpMode)
        .addAllPgpKeyIds(pgpKeyIds)
        .setPgpSignKeyId(pgpSignKeyId)
        .setPgpProvider(pgpProvider)
        .addAllIncludeRules(filters.include.map { it.toProto() })
        .addAllExcludeRules(filters.exclude.map { it.toProto() })
        .setTitleTemplate(format.normalized().title)
        .setPgpTitleTemplate(format.normalized().pgpTitle)
        .setBodyTemplate(format.normalized().body)
        .build()

/** Splits a stored or typed list of addresses on commas, semicolons and whitespace. */
fun parseRecipients(text: String): List<String> =
    text.split(',', ';', ' ', '\n', '\t').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

private const val BACKUP_SECRET_ID = "backup-password"

private fun BackupProto.toModel() =
    BackupSettings(
        enabled = enabled,
        frequency =
            when (frequency) {
              BackupFrequencyProto.BACKUP_WEEKLY -> BackupFrequency.WEEKLY
              BackupFrequencyProto.BACKUP_MONTHLY -> BackupFrequency.MONTHLY
              else -> BackupFrequency.DAILY
            },
        dayOfWeek = dayOfWeek.takeIf { it in 1..7 } ?: 7,
        dayOfMonth = dayOfMonth.takeIf { it in 1..28 } ?: 1,
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        folderUri = folderUri,
        password =
            if (passwordEncrypted.isEmpty) ""
            else runCatching { decryptPassword(passwordEncrypted.toByteArray(), BACKUP_SECRET_ID) }.getOrDefault(""),
        includeAppPasswords = includeAppPasswords,
        keepCount = keepCount.takeIf { it > 0 } ?: DEFAULT_BACKUP_KEEP,
        lastRunAt = lastRunAt,
        lastOk = lastOk,
        lastMessage = lastMessage,
        includeMessages = includeMessages,
    )

private fun BackupSettings.toProto(): BackupProto =
    BackupProto.newBuilder()
        .setEnabled(enabled)
        .setFrequency(
            when (frequency) {
              BackupFrequency.DAILY -> BackupFrequencyProto.BACKUP_DAILY
              BackupFrequency.WEEKLY -> BackupFrequencyProto.BACKUP_WEEKLY
              BackupFrequency.MONTHLY -> BackupFrequencyProto.BACKUP_MONTHLY
            })
        .setDayOfWeek(dayOfWeek)
        .setDayOfMonth(dayOfMonth)
        .setHour(hour)
        .setMinute(minute)
        .setFolderUri(folderUri)
        .setPasswordEncrypted(
            if (password.isEmpty()) ByteString.EMPTY
            else ByteString.copyFrom(encryptPassword(password, BACKUP_SECRET_ID)))
        .setIncludeAppPasswords(includeAppPasswords)
        .setKeepCount(keepCount)
        .setLastRunAt(lastRunAt)
        .setLastOk(lastOk)
        .setLastMessage(lastMessage)
        .setIncludeMessages(includeMessages)
        .build()

private fun RuleProto.toModel() =
    FilterRule(
        id = id.ifBlank { java.util.UUID.randomUUID().toString() },
        enabled = !disabled,
        sender = if (hasSender()) sender.toModel() else null,
        body = if (hasBody()) body.toModel() else null,
        simSlots = if (hasSim()) sim.slotIndexesList.toList() else null,
    )

private fun FilterRule.toProto(): RuleProto {
  val builder =
      RuleProto.newBuilder().setId(id).setDisabled(!enabled)
  sender?.let { builder.setSender(it.toProto()) }
  body?.let { builder.setBody(it.toProto()) }
  simSlots?.let { builder.setSim(SimConditionProto.newBuilder().addAllSlotIndexes(it)) }
  return builder.build()
}

private fun TextConditionProto.toModel() =
    TextCondition(
        matchType =
            when (matchType) {
              FilterMatchType.FILTER_MATCH_ENDS_WITH -> MatchType.ENDS_WITH
              FilterMatchType.FILTER_MATCH_IS_EXACTLY -> MatchType.IS_EXACTLY
              FilterMatchType.FILTER_MATCH_STARTS_WITH -> MatchType.STARTS_WITH
              FilterMatchType.FILTER_MATCH_REGEX -> MatchType.REGEX
              // CONTAINS, and a type written by a newer app version.
              else -> MatchType.CONTAINS
            },
        values = valuesList.toList(),
        matchAll = matchAll,
    )

private fun TextCondition.toProto() =
    TextConditionProto.newBuilder()
        .setMatchType(
            when (matchType) {
              MatchType.CONTAINS -> FilterMatchType.FILTER_MATCH_CONTAINS
              MatchType.ENDS_WITH -> FilterMatchType.FILTER_MATCH_ENDS_WITH
              MatchType.IS_EXACTLY -> FilterMatchType.FILTER_MATCH_IS_EXACTLY
              MatchType.STARTS_WITH -> FilterMatchType.FILTER_MATCH_STARTS_WITH
              MatchType.REGEX -> FilterMatchType.FILTER_MATCH_REGEX
            })
        .addAllValues(values)
        .setMatchAll(matchAll)
        .build()

private fun SmtpEncryptionMode.validEncryption() =
    takeUnless { it == SmtpEncryptionMode.UNRECOGNIZED }
        ?: SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS

private const val LEGACY_OPENPGP_PROVIDER = "org.sufficientlysecure.keychain"

// An unknown mode (written by a newer app version) must not silently turn encryption off.
private fun PgpMode.validPgpMode() =
    takeUnless { it == PgpMode.UNRECOGNIZED } ?: PgpMode.PGP_MODE_SIGN_AND_ENCRYPT
