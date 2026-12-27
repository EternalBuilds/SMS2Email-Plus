package io.github.sms2email.sms2email.preferences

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
    val emailTo: String = "",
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
) {
  fun isConfigured() =
      smtpHost.isNotBlank() &&
          smtpPort > 0 &&
          smtpUser.isNotBlank() &&
          smtpPassword.isNotBlank() &&
          fromEmail.isNotBlank() &&
          emailTo.isNotBlank() &&
          isPgpConfigured()

  fun isPgpConfigured() =
      when (pgpMode) {
        PgpMode.PGP_MODE_OFF -> true
        else -> pgpProvider.isNotBlank() && pgpKeyIds.isNotEmpty() && pgpSignKeyId != 0L
      }
}

data class AppConfig(
    val emails: List<EmailPreference> = emptyList(),
)

data class AvailableSim(
    val slotIndex: Int,
    val subscriptionId: Int,
    val label: String,
)
