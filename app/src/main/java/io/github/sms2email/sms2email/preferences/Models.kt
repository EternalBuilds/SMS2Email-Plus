package io.github.sms2email.sms2email.preferences

import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.SmtpEncryptionMode

fun newEmailPreference() = EmailPreference(newId(), true)

private fun newId() = java.util.UUID.randomUUID().toString()

data class SimInput(
    val id: String,
    val slotIndex: Int,
    val subscriptionId: Int?,
    val label: String,
    val enabled: Boolean = true,
)

data class EmailPreference(
    val id: String,
    val enabled: Boolean,
    /** Every address the SMS is sent to, in one email. */
    val recipients: List<String> = emptyList(),
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 465,
    val smtpUser: String = "",
    val smtpPassword: String = "",
    val fromEmail: String = "",
    val encryptionMode: SmtpEncryptionMode = SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
    val inputs: List<SimInput> = emptyList(),
    val pgpMode: PgpMode = PgpMode.PGP_MODE_OFF,
    val pgpKeyIds: List<Long> = emptyList(),
    val pgpSignKeyId: Long = 0L,
    /** Package name of the OpenPGP app that holds the keys and does the encryption. */
    val pgpProvider: String = "",
    val filters: MessageFilters = MessageFilters(),
    val format: EmailFormat = EmailFormat(),
) {
  fun isConfigured() =
      smtpHost.isNotBlank() &&
          smtpPort > 0 &&
          smtpUser.isNotBlank() &&
          smtpPassword.isNotBlank() &&
          fromEmail.isNotBlank() &&
          recipients.isNotEmpty() &&
          recipients.all { looksLikeEmail(it) } &&
          isPgpConfigured()

  /** The recipients for display, for example "a@x.com, b@y.com". */
  val emailTo: String
    get() = recipients.joinToString(", ")

  fun isPgpConfigured() =
      when (pgpMode) {
        PgpMode.PGP_MODE_OFF -> true
        else -> pgpProvider.isNotBlank() && pgpKeyIds.isNotEmpty() && pgpSignKeyId != 0L
      }
}

/** In the order the editor lists them. */
enum class MatchType {
  STARTS_WITH,
  CONTAINS,
  ENDS_WITH,
  IS_EXACTLY,
  REGEX,
}

/** A check on the sender or the message text. Values are combined with any-of or all-of. */
data class TextCondition(
    val matchType: MatchType = MatchType.CONTAINS,
    val values: List<String> = emptyList(),
    val matchAll: Boolean = false,
)

/**
 * One rule: up to three conditions, all of which must match. A missing condition matches everything:
 * no [sender] means any sender, no [body] any message, no [simSlots] any SIM.
 */
data class FilterRule(
    val id: String = newId(),
    val enabled: Boolean = true,
    val sender: TextCondition? = null,
    val body: TextCondition? = null,
    /** SIM slot indexes; the condition matches an SMS that arrived on any of them. */
    val simSlots: List<Int>? = null,
)

/**
 * Include rules: when any is active, an SMS must match at least one. Exclude rules: an SMS matching
 * any is skipped, whatever the include rules say.
 */
data class MessageFilters(
    val include: List<FilterRule> = emptyList(),
    val exclude: List<FilterRule> = emptyList(),
)

data class AppConfig(
    val emails: List<EmailPreference> = emptyList(),
    val backup: BackupSettings = BackupSettings(),
    val log: LogSettings = LogSettings(),
)

const val DEFAULT_LOG_DAYS = 30
const val MAX_LOG_DAYS = 3650

/** Which SMS the SMS log keeps, and for how long. Off by default; the user turns it on. */
data class LogSettings(
    val keepSent: Boolean = false,
    val keepSkipped: Boolean = false,
    val keepFailed: Boolean = false,
    /** 0 means forever. */
    val keepDays: Int = DEFAULT_LOG_DAYS,
) {
  val isOn: Boolean
    get() = keepSent || keepSkipped || keepFailed
}

enum class BackupFrequency {
  DAILY,
  WEEKLY,
  MONTHLY,
}

const val DEFAULT_BACKUP_KEEP = 2

data class BackupSettings(
    val enabled: Boolean = false,
    val frequency: BackupFrequency = BackupFrequency.DAILY,
    /** 1 = Monday ... 7 = Sunday. */
    val dayOfWeek: Int = 7,
    /** 1 to 28. */
    val dayOfMonth: Int = 1,
    val hour: Int = 2,
    val minute: Int = 0,
    val folderUri: String = "",
    /** Empty: backups are saved without a password. */
    val password: String = "",
    val includeAppPasswords: Boolean = false,
    val keepCount: Int = DEFAULT_BACKUP_KEEP,
    val lastRunAt: Long = 0L,
    val lastOk: Boolean = true,
    val lastMessage: String = "",
    /** Whether the message log is saved in the backups too. */
    val includeMessages: Boolean = false,
)

data class AvailableSim(
    val slotIndex: Int,
    val subscriptionId: Int,
    val label: String,
)
