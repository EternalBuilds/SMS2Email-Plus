package io.github.sms2email.sms2email.send

import android.content.Context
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

suspend fun sendEmail(context: Context, event: SmsEvent, email: EmailPreference) =
    withContext(Dispatchers.IO) {
      // Throws before connecting when an account without encryption points off the home network.
      val properties = smtpProperties(email.smtpHost, email.smtpPort, email.encryptionMode)

      val session = smtpSession(properties, email)
      val message: Message = MimeMessage(session)
      message.setFrom(InternetAddress(email.fromEmail))
      message.setRecipients(
          Message.RecipientType.TO, email.recipients.map { InternetAddress(it) }.toTypedArray())
      if (email.pgpMode == PgpMode.PGP_MODE_OFF) {
        message.subject = "SMS from ${event.sender}"
        message.setText(event.body)
        message.setHeader("X-SMS2Email-Event-Id", event.id)
      } else {
        // Any failure here throws, so the SMS is never sent unsigned or unencrypted by mistake.
        // The event id header is left out because it is a hash of the sender and the SMS text.
        message.subject = ENCRYPTED_SUBJECT
        message.setContent(pgpMimeMultipart(encryptForEmail(context, event, email)))
      }
      Transport.send(message)
    }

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
    event: SmsEvent,
    email: EmailPreference,
): String =
    signAndEncryptInBackground(
        context,
        email.pgpProvider,
        secretMimeEntity(event, email.inputs),
        email.pgpKeyIds,
        email.pgpSignKeyId,
    )
