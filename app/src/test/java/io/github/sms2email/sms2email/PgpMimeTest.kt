package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.send.DEFAULT_PGP_TITLE
import io.github.sms2email.sms2email.send.pgpMimeMultipart
import io.github.sms2email.sms2email.send.secretMimeEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PgpMimeTest {
  private val body = "Received: 01 Jan 2027 03:27:00 PM IST\nSIM: SIM 1\n\nYour code is 482913. Grüße"

  @Test
  fun secretEntityIsTextWithProtectedSubject() {
    val part = MimeMessage(null, ByteArrayInputStream(secretMimeEntity("SMS from +49 170 1234567", body)))

    assertTrue(part.contentType.contains("protected-headers=\"v1\""))
    assertEquals("SMS from +49 170 1234567", MimeUtility.decodeText(part.getHeader("Subject")[0]))
    // MIME text uses CRLF line endings.
    assertEquals(body, (part.content as String).replace("\r\n", "\n"))
  }

  @Test
  fun emailIsPgpMimeWithOnlyCiphertextOutside() {
    val armored = "-----BEGIN PGP MESSAGE-----\n\nhQEMA...\n-----END PGP MESSAGE-----\n"
    val message = MimeMessage(Session.getInstance(Properties()))
    message.subject = DEFAULT_PGP_TITLE
    message.setContent(pgpMimeMultipart(armored))
    message.saveChanges()
    val raw = ByteArrayOutputStream().also { message.writeTo(it) }.toString("UTF-8")

    assertTrue(message.contentType.startsWith("multipart/encrypted"))
    assertTrue(message.contentType.contains("protocol=\"application/pgp-encrypted\""))
    val parts = message.content as MimeMultipart
    assertEquals(2, parts.count)
    assertTrue(parts.getBodyPart(0).isMimeType("application/pgp-encrypted"))
    assertEquals("Version: 1", (parts.getBodyPart(0).inputStream.readBytes()).decodeToString().trim())
    assertTrue(parts.getBodyPart(1).isMimeType("application/octet-stream"))
    assertTrue(raw.contains(armored.trim().replace("\n", "\r\n")))
    assertFalse("SMTP needs CRLF; bare LF found", Regex("(?<!\r)\n").containsMatchIn(raw))
    assertFalse(raw.contains("1234567"))
  }
}
