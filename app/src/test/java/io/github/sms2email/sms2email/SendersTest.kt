package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.EmailPreference as EmailProto
import io.github.sms2email.sms2email.preferences.DropUntouchedDefaultEmailMigration
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.EmailProvider
import io.github.sms2email.sms2email.preferences.looksLikeEmail
import io.github.sms2email.sms2email.preferences.senderAccounts
import io.github.sms2email.sms2email.preferences.senderKey
import io.github.sms2email.sms2email.preferences.withSenderOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SendersTest {
  private fun forward(id: String, to: String, user: String = "me@gmail.com", password: String = "pw") =
      EmailPreference(
          id = id,
          enabled = true,
          recipients = listOf(to),
          smtpHost = "smtp.gmail.com",
          smtpPort = 465,
          smtpUser = user,
          smtpPassword = password,
          fromEmail = user,
      )

  @Test
  fun forwardsWithTheSameSignInAreOneAccount() {
    val accounts =
        senderAccounts(
            listOf(
                forward("a", "me@gmail.com"),
                forward("b", "family@outlook.com"),
                forward("c", "x@y.com", user = "work@gmail.com"),
            ))

    assertEquals(2, accounts.size)
    assertEquals(listOf("a", "b"), accounts[0].forwardIds)
    assertEquals("me@gmail.com", accounts[0].address)
    assertEquals(EmailProvider.GMAIL, accounts[0].provider)
    assertEquals(listOf("c"), accounts[1].forwardIds)
  }

  @Test
  fun accountKeyIgnoresPasswordAndCase() {
    assertEquals(
        forward("a", "x", password = "one").senderKey(),
        forward("b", "y", user = "ME@gmail.com", password = "two").senderKey(),
    )
    assertNotEquals(
        forward("a", "x").senderKey(), forward("a", "x").copy(smtpPort = 587).senderKey())
  }

  @Test
  fun forwardsWithoutSignInAreNotAnAccount() {
    assertTrue(senderAccounts(listOf(EmailPreference("draft", true))).isEmpty())
  }

  @Test
  fun reusingAnAccountCopiesOnlyItsSignIn() {
    val account = forward("a", "me@gmail.com")
    val newForward =
        EmailPreference("b", true, recipients = listOf("family@outlook.com"), pgpProvider = "app")
            .withSenderOf(account)

    assertEquals("family@outlook.com", newForward.emailTo)
    assertEquals("app", newForward.pgpProvider)
    assertEquals(account.senderKey(), newForward.senderKey())
    assertEquals("pw", newForward.smtpPassword)
  }

  @Test
  fun providerIsRecognisedFromTheServer() {
    assertEquals(EmailProvider.GMAIL, EmailProvider.forHost(" SMTP.gmail.com "))
    assertEquals(EmailProvider.ICLOUD, EmailProvider.forHost("smtp.mail.me.com"))
    assertEquals(EmailProvider.OTHER, EmailProvider.forHost("mail.example.org"))
  }

  @Test
  fun providerIsRecognisedFromTheAddress() {
    assertEquals(EmailProvider.GMAIL, EmailProvider.forAddress("Me@GMail.com"))
    assertEquals(EmailProvider.OUTLOOK, EmailProvider.forAddress("a@hotmail.com"))
    assertEquals(EmailProvider.YAHOO, EmailProvider.forAddress("a@yahoo.co.in"))
    assertEquals(EmailProvider.ICLOUD, EmailProvider.forAddress("a@me.com"))
    assertEquals(EmailProvider.OTHER, EmailProvider.forAddress("a@company.example"))
    assertEquals(EmailProvider.OTHER, EmailProvider.forAddress("not-an-address"))
  }

  @Test
  fun emailAddressShapeCheck() {
    assertTrue(looksLikeEmail("a@b.co"))
    assertTrue(looksLikeEmail(" family@outlook.com "))
    assertFalse(looksLikeEmail("a@b"))
    assertFalse(looksLikeEmail("a b@c.com"))
    assertFalse(looksLikeEmail("@c.com"))
    assertFalse(looksLikeEmail("a@@c.com"))
  }

  @Test
  fun untouchedDefaultEntryFromOlderVersionsIsRemoved() = runBlocking {
    val old =
        Preferences.newBuilder()
            .addEmails(EmailProto.newBuilder().setId("default-smtp").setSmtpHost("smtp.gmail.com"))
            .build()

    assertTrue(DropUntouchedDefaultEmailMigration.shouldMigrate(old))
    assertEquals(0, DropUntouchedDefaultEmailMigration.migrate(old).emailsCount)
  }

  @Test
  fun filledInDefaultEntryIsKept() = runBlocking {
    val used =
        Preferences.newBuilder()
            .addEmails(EmailProto.newBuilder().setId("default-smtp").setEmailTo("me@gmail.com"))
            .build()

    assertFalse(DropUntouchedDefaultEmailMigration.shouldMigrate(used))
  }
}
