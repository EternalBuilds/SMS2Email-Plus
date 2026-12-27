package io.github.sms2email.sms2email.preferences

import io.github.sms2email.sms2email.SmtpEncryptionMode

/**
 * Known email providers. Choosing one fills in the SMTP server, port and encryption, so the user
 * only enters an address and an app password.
 */
enum class EmailProvider(
    val label: String,
    val host: String,
    val port: Int,
    val encryption: SmtpEncryptionMode,
    /** Where the provider explains or creates app passwords; null for [OTHER]. */
    val appPasswordHelp: String?,
) {
  GMAIL(
      "Gmail",
      "smtp.gmail.com",
      465,
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
      "https://myaccount.google.com/apppasswords",
  ),
  OUTLOOK(
      "Outlook",
      "smtp-mail.outlook.com",
      587,
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS,
      "https://support.microsoft.com/account-billing/" +
          "how-to-get-and-use-app-passwords-5896ed9b-4263-e681-128a-a6f2979a7944",
  ),
  YAHOO(
      "Yahoo",
      "smtp.mail.yahoo.com",
      465,
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
      "https://help.yahoo.com/kb/SLN15241.html",
  ),
  ICLOUD(
      "iCloud",
      "smtp.mail.me.com",
      587,
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS,
      "https://support.apple.com/102654",
  ),
  OTHER("Other", "", 587, SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS, null);

  companion object {
    private val domains =
        mapOf(
            GMAIL to listOf("gmail.com", "googlemail.com"),
            OUTLOOK to listOf("outlook.com", "hotmail.com", "live.com", "msn.com"),
            YAHOO to listOf("yahoo.com", "ymail.com", "rocketmail.com"),
            ICLOUD to listOf("icloud.com", "me.com", "mac.com"),
        )

    /** The provider for an email address, from its domain; [OTHER] when it is not known. */
    fun forAddress(address: String): EmailProvider {
      val domain = address.trim().substringAfterLast('@', "").lowercase()
      if (domain.isEmpty()) return OTHER
      // Yahoo uses country domains too, for example yahoo.co.in or yahoo.fr.
      if (domain.startsWith("yahoo.")) return YAHOO
      return domains.entries.firstOrNull { (_, list) -> domain in list }?.key ?: OTHER
    }

    fun forHost(host: String): EmailProvider =
        entries.firstOrNull { it != OTHER && it.host.equals(host.trim(), ignoreCase = true) }
            ?: OTHER
  }
}

/**
 * A "send from" account: the sign-in details one or more forwards share. Forwards are stored one
 * per [EmailPreference]; forwards with the same sign-in details are shown as one account, and
 * editing the account updates all of them.
 */
data class SenderAccount(
    val key: String,
    /** One of the forwards, used for the account's sign-in details. */
    val sample: EmailPreference,
    val forwardIds: List<String>,
) {
  val address: String
    get() = sample.senderAddress()

  val provider: EmailProvider
    get() = EmailProvider.forHost(sample.smtpHost)
}

/** The sign-in details that identify an account. The password is left out on purpose. */
fun EmailPreference.senderKey(): String =
    listOf(
            smtpHost.trim().lowercase(),
            smtpPort.toString(),
            smtpUser.trim().lowercase(),
            fromEmail.trim().lowercase(),
            encryptionMode.name,
        )
        .joinToString("|")

fun EmailPreference.senderAddress(): String = fromEmail.ifBlank { smtpUser }

/** Accounts in the order their first forward appears. Forwards without sign-in are skipped. */
fun senderAccounts(emails: List<EmailPreference>): List<SenderAccount> =
    emails
        .filter { it.smtpUser.isNotBlank() || it.fromEmail.isNotBlank() }
        .groupBy { it.senderKey() }
        .map { (key, group) -> SenderAccount(key, group.first(), group.map { it.id }) }

/** Copies the sign-in details of [from] into this forward, leaving its own settings alone. */
fun EmailPreference.withSenderOf(from: EmailPreference): EmailPreference =
    copy(
        smtpHost = from.smtpHost,
        smtpPort = from.smtpPort,
        smtpUser = from.smtpUser,
        smtpPassword = from.smtpPassword,
        fromEmail = from.fromEmail,
        encryptionMode = from.encryptionMode,
    )

/** Basic shape check for an email address typed by the user. */
fun looksLikeEmail(value: String): Boolean {
  val v = value.trim()
  val at = v.indexOf('@')
  return at > 0 && at == v.lastIndexOf('@') && v.indexOf('.', at) > at + 1 && !v.endsWith(".") &&
      v.none { it.isWhitespace() }
}
