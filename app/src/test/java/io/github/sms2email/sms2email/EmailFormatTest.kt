package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.send.DEFAULT_BODY
import io.github.sms2email.sms2email.send.DEFAULT_PGP_TITLE
import io.github.sms2email.sms2email.send.DEFAULT_TITLE
import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.send.EmailValues
import io.github.sms2email.sms2email.send.renderEmail
import io.github.sms2email.sms2email.send.unknownVariables
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailFormatTest {
  private val zone = ZoneId.of("Asia/Kolkata")
  private val values =
      EmailValues(
          sender = "HDFCBK",
          message = "OTP 482913 for \$50.\nDo not share.",
          receivedAt = ZonedDateTime.of(2027, 1, 1, 15, 27, 5, 0, zone).toInstant().toEpochMilli(),
          sim = "SIM 2",
          carrier = "T-Mobile",
          forward = "Forward 1",
          phone = "Pixel 8",
          zone = zone,
          locale = Locale.US,
      )

  @Test
  fun defaultsAreTheRequestedOnes() {
    assertEquals("SMS from HDFCBK", renderEmail(DEFAULT_TITLE, values))
    assertEquals("SMS", renderEmail(DEFAULT_PGP_TITLE, values))
    assertEquals(
        "Received: 01 Jan 2027 03:27:05 PM IST\nSIM: SIM 2\n\nOTP 482913 for \$50.\nDo not share.",
        renderEmail(DEFAULT_BODY, values))
  }

  @Test
  fun aLineWhoseVariablesAreAllEmptyIsLeftOut() {
    val oneSim = values.copy(sim = null)
    assertEquals("Received: 01 Jan 2027 03:27:05 PM IST\n\nOTP 482913 for \$50.\nDo not share.", renderEmail(DEFAULT_BODY, oneSim))
    // A line with one value still shows.
    assertEquals("SIM 2 ", renderEmail("{sim} {carrier}", values.copy(carrier = null)))
  }

  @Test
  fun everyVariableAndFormat() {
    assertEquals(
        "HDFCBK|SIM 2|T-Mobile|Forward 1|Pixel 8|2027-01-01|15:27",
        renderEmail("{sender}|{sim}|{carrier}|{forward}|{phone}|{date:yyyy-MM-dd}|{time:HH:mm}", values))
    assertEquals("Fri, 1 Jan", renderEmail("{date:EEE, d MMM}", values))
  }

  @Test
  fun unknownNamesAndBadFormatsShowAsWritten() {
    assertEquals("{sendr} HDFCBK", renderEmail("{sendr} {SENDER}", values))
    assertEquals(listOf("sendr"), unknownVariables("{sendr} {sender} {date:d}"))
    // "#" is a reserved letter, so Java refuses the pattern.
    assertEquals("dd#", renderEmail("{date:dd#}", values))
  }

  @Test
  fun anSmsCannotInjectVariables() {
    assertEquals("{phone}", renderEmail("{message}", values.copy(message = "{phone}")))
  }

  @Test
  fun textEqualToTheDefaultIsStoredAsDefault() {
    val same = EmailFormat(DEFAULT_TITLE, DEFAULT_PGP_TITLE, DEFAULT_BODY)
    assertTrue(same.isDefault)
    assertEquals(EmailFormat(), same.normalized())
    assertEquals("x", EmailFormat(title = "x").normalized().title)
  }
}
