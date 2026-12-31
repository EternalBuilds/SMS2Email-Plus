package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.send.TLS_PROTOCOLS
import io.github.sms2email.sms2email.send.UnencryptedConnectionException
import io.github.sms2email.sms2email.send.isLocalNetworkHost
import io.github.sms2email.sms2email.send.smtpProperties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionSecurityTest {
  @Test
  fun `home network servers are recognised without a lookup`() {
    for (h in listOf("localhost", "relay.local", "nas.lan", "box.home.arpa", "10.0.0.5", "172.20.1.1", "192.168.1.10", "127.0.0.1", "169.254.3.4", "::1", "[fe80::1]", "fd12::5")) {
      assertTrue(h, isLocalNetworkHost(h))
    }
  }

  @Test
  fun `internet servers are not home network`() {
    for (h in listOf("smtp.gmail.com", "8.8.8.8", "172.32.0.1", "192.169.0.1", "2001:db8::1", "local.example.com", "10.0.0", "", "localhost.evil.com")) {
      assertFalse(h, isLocalNetworkHost(h))
    }
  }

  @Test
  fun `ssl and starttls check the server and use modern tls`() {
    val ssl = smtpProperties("smtp.gmail.com", 465, SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS)
    assertEquals("true", ssl.getProperty("mail.smtp.ssl.enable"))
    assertEquals("true", ssl.getProperty("mail.smtp.ssl.checkserveridentity"))
    assertEquals(TLS_PROTOCOLS, ssl.getProperty("mail.smtp.ssl.protocols"))
    assertNull(ssl.getProperty("mail.smtp.socketFactory.class"))

    val starttls = smtpProperties("smtp-mail.outlook.com", 587, SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS)
    assertEquals("true", starttls.getProperty("mail.smtp.starttls.required"))
    assertEquals("true", starttls.getProperty("mail.smtp.ssl.checkserveridentity"))
    assertEquals(TLS_PROTOCOLS, starttls.getProperty("mail.smtp.ssl.protocols"))
  }

  @Test
  fun `no encryption is allowed only on the home network`() {
    val p = smtpProperties("192.168.1.10", 25, SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE)
    assertEquals("false", p.getProperty("mail.smtp.ssl.enable"))
  }

  @Test(expected = UnencryptedConnectionException::class)
  fun `no encryption to an internet server is refused`() {
    smtpProperties("smtp.example.com", 25, SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE)
  }
}
