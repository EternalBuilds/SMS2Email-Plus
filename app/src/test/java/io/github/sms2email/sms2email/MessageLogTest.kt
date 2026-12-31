package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.decryptBackup
import io.github.sms2email.sms2email.backup.readBackup
import io.github.sms2email.sms2email.backup.writeBackup
import io.github.sms2email.sms2email.log.ForwardResult
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.ResendSummary
import io.github.sms2email.sms2email.log.counts
import io.github.sms2email.sms2email.log.expired
import io.github.sms2email.sms2email.log.keeps
import io.github.sms2email.sms2email.log.mergeResults
import io.github.sms2email.sms2email.log.resendTargets
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.TextCondition
import io.github.sms2email.sms2email.send.SmsEvent
import io.github.sms2email.sms2email.send.skipReason
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLogTest {
  private fun forward(id: String, filters: MessageFilters = MessageFilters()) =
      EmailPreference(
          id = id,
          enabled = true,
          recipients = listOf("$id@example.com"),
          smtpUser = "me@gmail.com",
          smtpPassword = "pw",
          fromEmail = "me@gmail.com",
          filters = filters,
      )

  private fun result(id: String, outcome: Outcome, detail: String = "") = ForwardResult(id, "$id@example.com", outcome, detail, 1)

  private fun sms(id: String, vararg results: ForwardResult, receivedAt: Long = 1_000) =
      LoggedSms(id, "HDFCBK", "Your OTP is 123456", receivedAt, results = results.toList())

  @Test
  fun `an SMS is failed if any forward failed, then sent, then skipped`() {
    assertEquals(Outcome.FAILED, sms("a", result("f1", Outcome.SENT), result("f2", Outcome.FAILED)).state)
    assertEquals(Outcome.SENT, sms("a", result("f1", Outcome.SENT), result("f2", Outcome.SKIPPED)).state)
    assertEquals(Outcome.SKIPPED, sms("a", result("f1", Outcome.SKIPPED)).state)
    assertEquals(Outcome.SKIPPED, sms("a").state)
  }

  @Test
  fun `by default only failed SMS are kept, for 30 days`() {
    val log = LogSettings()
    assertTrue(log.keeps(Outcome.FAILED))
    assertFalse(log.keeps(Outcome.SENT))
    assertFalse(log.keeps(Outcome.SKIPPED))
    assertEquals(30, log.keepDays)
  }

  @Test
  fun `entries older than the days kept expire, and forever keeps them all`() {
    val now = TimeUnit.DAYS.toMillis(100)
    val old = sms("old", receivedAt = now - TimeUnit.DAYS.toMillis(31))
    val recent = sms("recent", receivedAt = now - TimeUnit.DAYS.toMillis(29))
    assertEquals(setOf("old"), LogSettings(keepDays = 30).expired(listOf(old, recent), now))
    assertEquals(setOf("old", "recent"), LogSettings(keepDays = 7).expired(listOf(old, recent), now))
    assertTrue(LogSettings(keepDays = 0).expired(listOf(old, recent), now).isEmpty())
  }

  @Test
  fun `a resend replaces the results of the forwards that ran again`() {
    val old = listOf(result("f1", Outcome.SENT), result("f2", Outcome.FAILED, "534"))
    val merged = mergeResults(old, listOf(result("f2", Outcome.SENT), result("f3", Outcome.SKIPPED)))
    assertEquals(listOf("f1", "f2", "f3"), merged.map { it.forwardId })
    assertEquals(listOf(Outcome.SENT, Outcome.SENT, Outcome.SKIPPED), merged.map { it.outcome })
  }

  @Test
  fun `resend targets add up failed, skipped and chosen forwards`() {
    val forwards = listOf(forward("f1"), forward("f2"), forward("f3"), forward("f4"))
    val entry = sms("a", result("f1", Outcome.SENT), result("f2", Outcome.FAILED), result("f3", Outcome.SKIPPED))
    fun ids(o: ResendOptions) = resendTargets(entry, o, forwards).map { it.id }
    assertEquals(listOf("f2"), ids(ResendOptions(failed = true)))
    assertEquals(listOf("f3"), ids(ResendOptions(skipped = true)))
    assertEquals(listOf("f2", "f3"), ids(ResendOptions(failed = true, skipped = true)))
    assertEquals(listOf("f2", "f4"), ids(ResendOptions(failed = true, forwardIds = setOf("f4"))))
    assertEquals(listOf("f1", "f2", "f3", "f4"), ids(ResendOptions(forwardIds = forwards.map { it.id }.toSet())))
    assertTrue(ResendOptions().isEmpty)
  }

  @Test
  fun `removed or unfinished forwards are left out of a resend`() {
    val entry = sms("a", result("gone", Outcome.FAILED), result("f1", Outcome.FAILED))
    val unfinished = forward("f1").copy(smtpPassword = "")
    assertTrue(resendTargets(entry, ResendOptions(failed = true), listOf(unfinished)).isEmpty())
  }

  @Test
  fun `the skip reason names the rule`() {
    val event = SmsEvent.create("AD-PROMO", "Big offer today")
    val exclude = forward("f1", MessageFilters(exclude = listOf(FilterRule(body = TextCondition(MatchType.CONTAINS, listOf("offer"))))))
    val include = forward("f2", MessageFilters(include = listOf(FilterRule(sender = TextCondition(MatchType.CONTAINS, listOf("HDFC"))))))
    assertEquals("Exclude rule 1 matched", skipReason(exclude, event))
    assertEquals("No include rule matched", skipReason(include, event))
    assertNull(skipReason(forward("f3"), event))
  }

  @Test
  fun `the resend summary reads well`() {
    assertEquals("Resent 3 SMS: 4 sent, 1 failed", ResendSummary(sms = 3, sent = 4, failed = 1).describe())
    assertEquals("No forward to resend it to", ResendSummary(sms = 1, noTarget = 1).describe())
  }

  @Test
  fun `counts by state`() {
    val c = listOf(sms("a", result("f", Outcome.FAILED)), sms("b", result("f", Outcome.SENT)), sms("c")).counts()
    assertEquals(listOf(3, 1, 1, 1), listOf(c.all, c.failed, c.sent, c.skipped))
  }

  @Test
  fun `the message log travels in an encrypted backup only when chosen`() {
    val entry = sms("a", result("f1", Outcome.FAILED, "534 login"))
    val log = LogSettings(keepSent = true, keepDays = 0)
    val without = writeBackup(listOf(forward("f1")), "correct horse", false, "1", logSettings = log)
    val withLog = writeBackup(listOf(forward("f1")), "correct horse", false, "1", messages = listOf(entry), logSettings = log)
    assertFalse("the SMS must be encrypted", withLog.contains("123456"))
    val none = decryptBackup(readBackup(without) as BackupFile.Encrypted, "correct horse")
    assertTrue(none.messages.isEmpty())
    assertEquals(log, none.logSettings)
    val back = decryptBackup(readBackup(withLog) as BackupFile.Encrypted, "correct horse")
    assertEquals(listOf(entry), back.messages)
  }

  @Test
  fun `a backup without a password holds the log in plain text when the user chose it`() {
    val entry = sms("a", result("f1", Outcome.SENT))
    val text = writeBackup(listOf(forward("f1")), "", false, "1", messages = listOf(entry))
    assertTrue(text.contains("Your OTP is 123456"))
    assertEquals(listOf(entry), (readBackup(text) as BackupFile.Plain).contents.messages)
  }
}
