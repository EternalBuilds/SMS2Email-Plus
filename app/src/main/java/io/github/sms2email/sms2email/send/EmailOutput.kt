package io.github.sms2email.sms2email.send

import android.content.Context
import android.os.Build
import android.provider.Settings
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.preferences.EmailPreference
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [forwardName] is what {forward} stands for, such as "Forward 1". */
suspend fun sendEmail(context: Context, event: SmsEvent, email: EmailPreference, forwardName: String) =
    withContext(Dispatchers.IO) {
      // Throws before connecting when an account without encryption points off the home network.
      val properties = smtpProperties(email.smtpHost, email.smtpPort, email.encryptionMode)
      val values = emailValues(context, event, email, forwardName)
      val title = oneLine(renderEmail(email.format.titleOrDefault, values))
      val body = renderEmail(email.format.bodyOrDefault, values)

      val session = smtpSession(properties, email)
      val message = MimeMessage(session)
      message.setFrom(InternetAddress(email.fromEmail))
      message.setRecipients(
          Message.RecipientType.TO, email.recipients.map { InternetAddress(it) }.toTypedArray())
      if (email.pgpMode == PgpMode.PGP_MODE_OFF) {
        message.subject = title
        message.setText(body, "UTF-8")
        message.setHeader("X-SMS2Email-Event-Id", event.id)
      } else {
        // Any failure here throws, so the SMS is never sent unsigned or unencrypted by mistake.
        // The event id header is left out because it is a hash of the sender and the SMS text.
        // The outer title is readable by anyone; the forward's own title goes inside, where
        // Thunderbird and K-9 show it after decrypting.
        message.subject = oneLine(renderEmail(email.format.pgpTitleOrDefault, values))
        message.setContent(pgpMimeMultipart(encryptForEmail(context, email, title, body)))
      }
      Transport.send(message)
    }

/** What the variables stand for in [event]'s email to [email]. */
fun emailValues(context: Context, event: SmsEvent, email: EmailPreference, forwardName: String): EmailValues {
  val input =
      email.inputs.firstOrNull { input ->
        when {
          event.slotIndex != null -> input.slotIndex == event.slotIndex
          event.subscriptionId != null -> input.subscriptionId == event.subscriptionId
          else -> false
        }
      }
  val slot = event.slotIndex ?: input?.slotIndex
  return EmailValues(
      sender = event.sender,
      message = event.body,
      receivedAt = event.receivedAt,
      sim = slot?.let { "SIM ${it + 1}" },
      // The label is the SIM's name from Android, or "SIM n" when Android gave none.
      carrier = input?.label?.takeUnless { it.isBlank() || it == "SIM ${input.slotIndex + 1}" },
      forward = forwardName,
      phone = phoneName(context),
  )
}

/** The phone's name from Android's settings, such as "Pixel 8", or its model. */
fun phoneName(context: Context): String =
    Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
        ?: Build.MODEL.orEmpty()

/** A title is one line; a line break written in it becomes a space. */
private fun oneLine(text: String) = text.replace(Regex("\\s*\\n\\s*"), " ").trim()

/**
 * Connects to the account's mail server and signs in, with the same security as sending, then
 * disconnects. Nothing is sent. Throws with the server's reason when it fails.
 */
suspend fun testConnection(email: EmailPreference) =
    withContext(Dispatchers.IO) {
      val session = smtpSession(smtpProperties(email.smtpHost, email.smtpPort, email.encryptionMode), email)
      val transport = session.getTransport("smtp")
      try {
        transport.connect(email.smtpHost, email.smtpPort, email.smtpUser, email.smtpPassword)
      } finally {
        transport.close()
      }
    }

private fun smtpSession(properties: java.util.Properties, email: EmailPreference): Session =
    Session.getInstance(
        properties,
        object : Authenticator() {
          override fun getPasswordAuthentication() = PasswordAuthentication(email.smtpUser, email.smtpPassword)
        },
    )

private suspend fun encryptForEmail(
    context: Context,
    email: EmailPreference,
    subject: String,
    body: String,
): String =
    signAndEncryptInBackground(
        context,
        email.pgpProvider,
        secretMimeEntity(subject, body),
        email.pgpKeyIds,
        email.pgpSignKeyId,
    )
