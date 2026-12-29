package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.EmailPreference as EmailProto
import io.github.sms2email.sms2email.preferences.AesGcmSecretCipher
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.SecretCipher
import io.github.sms2email.sms2email.preferences.parseRecipients
import io.github.sms2email.sms2email.preferences.passwordCipher
import io.github.sms2email.sms2email.preferences.toModel
import io.github.sms2email.sms2email.preferences.toProto
import javax.crypto.KeyGenerator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EmailSettingsTest {
  private lateinit var originalCipher: SecretCipher

  @Before
  fun useTestKey() {
    originalCipher = passwordCipher
    val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    passwordCipher = AesGcmSecretCipher { key }
  }

  @After
  fun restoreCipher() {
    passwordCipher = originalCipher
  }

  private val complete =
      EmailPreference(
          id = "a",
          enabled = true,
          recipients = listOf("to@example.com"),
          smtpUser = "user",
          smtpPassword = "pw",
          fromEmail = "from@example.com",
      )

  @Test
  fun accountWithoutEncryptionIsConfiguredWhenSmtpFieldsAreSet() {
    assertTrue(complete.isConfigured())
    assertFalse(complete.copy(smtpPassword = "").isConfigured())
  }

  @Test
  fun encryptionNeedsAppRecipientAndSigningKey() {
    val encrypted = complete.copy(pgpMode = PgpMode.PGP_MODE_SIGN_AND_ENCRYPT)

    assertFalse(encrypted.isConfigured())
    assertFalse(encrypted.copy(pgpProvider = "app", pgpKeyIds = listOf(1L)).isConfigured())
    assertTrue(
        encrypted
            .copy(pgpProvider = "app", pgpKeyIds = listOf(1L), pgpSignKeyId = 2L)
            .isConfigured())
  }

  @Test
  fun encryptionSettingsSurviveSaveAndLoad() {
    val saved =
        complete.copy(
            pgpMode = PgpMode.PGP_MODE_SIGN_AND_ENCRYPT,
            pgpProvider = "com.example.pgp",
            pgpKeyIds = listOf(11L, 12L),
            pgpSignKeyId = 13L,
        )

    assertEquals(saved, saved.toProto().toModel())
  }

  @Test
  fun encryptedAccountsFromBeforeTheAppChoiceUseOpenKeychain() {
    val old =
        EmailProto.newBuilder()
            .setId("old")
            .setPgpMode(PgpMode.PGP_MODE_SIGN_AND_ENCRYPT)
            .addPgpKeyIds(1L)
            .setPgpSignKeyId(2L)
            .build()

    assertEquals("org.sufficientlysecure.keychain", old.toModel().pgpProvider)
    assertEquals("", old.toBuilder().setPgpMode(PgpMode.PGP_MODE_OFF).build().toModel().pgpProvider)
  }

  @Test
  fun unknownEncryptionModeFromANewerVersionKeepsEncryptionOn() {
    val fromNewerVersion =
        EmailProto.parseFrom(
            EmailProto.newBuilder().setId("x").setPgpModeValue(99).build().toByteArray())

    assertEquals(PgpMode.PGP_MODE_SIGN_AND_ENCRYPT, fromNewerVersion.toModel().pgpMode)
  }

  @Test
  fun severalRecipientsAreSavedAndLoaded() {
    val email =
        EmailPreference(
            "multi",
            true,
            recipients = listOf("a@example.com", "b@example.org"),
            smtpPassword = "secret",
        )
    val proto = email.toProto()
    assertEquals("a@example.com, b@example.org", proto.emailTo)
    assertEquals(email.recipients, proto.toModel().recipients)
  }

  @Test
  fun aSingleAddressFromAnOlderVersionStillLoads() {
    val proto = EmailProto.newBuilder().setId("old").setEmailTo("me@example.com").build()
    assertEquals(listOf("me@example.com"), proto.toModel().recipients)
  }

  @Test
  fun recipientListsAreSplitAndDeduplicated() {
    assertEquals(
        listOf("a@x.com", "b@y.com", "c@z.com"),
        parseRecipients(" a@x.com, b@y.com;c@z.com  A@X.com\n"),
    )
    assertEquals(emptyList<String>(), parseRecipients(" , "))
  }

  @Test
  fun everyRecipientMustBeAnAddress() {
    val ok =
        EmailPreference(
            "c", true, recipients = listOf("a@x.com"), smtpUser = "u", smtpPassword = "p",
            fromEmail = "u@x.com")
    assertTrue(ok.isConfigured())
    assertFalse(ok.copy(recipients = listOf("a@x.com", "nope")).isConfigured())
    assertFalse(ok.copy(recipients = emptyList()).isConfigured())
  }
}
