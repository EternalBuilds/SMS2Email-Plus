package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.EmailPreference as EmailProto
import io.github.sms2email.sms2email.preferences.AesGcmSecretCipher
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.EncryptSmtpPasswordsMigration
import io.github.sms2email.sms2email.preferences.SecretCipher
import io.github.sms2email.sms2email.preferences.decryptPassword
import io.github.sms2email.sms2email.preferences.encryptPassword
import io.github.sms2email.sms2email.preferences.passwordCipher
import io.github.sms2email.sms2email.preferences.toModel
import io.github.sms2email.sms2email.preferences.toProto
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The Android Keystore is not available in JVM tests, so a software AES key stands in for it. */
class SmtpPasswordEncryptionTest {
  private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
  private val cipher = AesGcmSecretCipher { key }
  private lateinit var originalCipher: SecretCipher

  @Before
  fun useTestKey() {
    originalCipher = passwordCipher
    passwordCipher = cipher
  }

  @After
  fun restoreCipher() {
    passwordCipher = originalCipher
  }

  @Test
  fun encryptedPasswordDecryptsBack() {
    val encrypted = cipher.encrypt("app-pässwörd 🔑", "account-1")

    assertEquals("app-pässwörd 🔑", cipher.decrypt(encrypted, "account-1"))
  }

  @Test
  fun encryptedPasswordDoesNotContainThePlainText() {
    val encrypted = cipher.encrypt("hunter2-secret", "account-1")

    assertFalse(String(encrypted, Charsets.ISO_8859_1).contains("hunter2-secret"))
    // version byte + 12-byte IV + ciphertext + 16-byte tag
    assertEquals(1 + 12 + "hunter2-secret".length + 16, encrypted.size)
  }

  @Test
  fun samePasswordEncryptsDifferentlyEachTime() {
    val first = cipher.encrypt("same", "account-1")
    val second = cipher.encrypt("same", "account-1")

    assertFalse(first.contentEquals(second))
    assertNotEquals(first.copyOfRange(1, 13).toList(), second.copyOfRange(1, 13).toList())
  }

  @Test
  fun passwordCopiedToAnotherAccountDoesNotDecrypt() {
    val encrypted = cipher.encrypt("secret", "account-1")

    assertThrows(Exception::class.java) { cipher.decrypt(encrypted, "account-2") }
  }

  @Test
  fun changedEncryptedPasswordIsRejected() {
    val encrypted = cipher.encrypt("secret", "account-1")
    encrypted[encrypted.size - 1] = (encrypted[encrypted.size - 1].toInt() xor 1).toByte()

    assertThrows(Exception::class.java) { cipher.decrypt(encrypted, "account-1") }
  }

  @Test
  fun unknownFormatVersionIsRejected() {
    val encrypted = cipher.encrypt("secret", "account-1")
    encrypted[0] = 9

    assertThrows(IllegalArgumentException::class.java) { cipher.decrypt(encrypted, "account-1") }
  }

  @Test
  fun passwordEncryptedWithAnotherKeyIsTreatedAsMissing() {
    val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    val encrypted = AesGcmSecretCipher { otherKey }.encrypt("secret", "account-1")

    assertEquals("", decryptPassword(encrypted, "account-1"))
    assertEquals("", decryptPassword(byteArrayOf(1, 2, 3), "account-1"))
  }

  @Test
  fun emptyPasswordStaysEmpty() {
    assertArrayEquals(ByteArray(0), encryptPassword("", "account-1"))
    assertEquals("", decryptPassword(ByteArray(0), "account-1"))
  }

  @Test
  fun savedSettingsHoldOnlyTheEncryptedPassword() {
    val proto = EmailPreference("account-1", true, smtpPassword = "secret").toProto()

    assertEquals("", proto.smtpPassword)
    assertFalse(proto.smtpPasswordEncrypted.isEmpty)
    assertFalse(proto.toByteArray().toString(Charsets.ISO_8859_1).contains("secret"))
    assertEquals("secret", proto.toModel().smtpPassword)
  }

  @Test
  fun plainTextPasswordFromOlderVersionStillLoads() {
    val proto = EmailProto.newBuilder().setId("old").setSmtpPassword("legacy").build()

    assertEquals("legacy", proto.toModel().smtpPassword)
  }

  @Test
  fun migrationEncryptsPlainTextPasswordsAndClearsThem() = runBlocking {
    val old =
        Preferences.newBuilder()
            .addEmails(EmailProto.newBuilder().setId("a").setSmtpPassword("pa").build())
            .addEmails(EmailProto.newBuilder().setId("b").build())
            .build()

    assertTrue(EncryptSmtpPasswordsMigration.shouldMigrate(old))
    val migrated = EncryptSmtpPasswordsMigration.migrate(old)

    val (a, b) = migrated.emailsList
    assertEquals("", a.smtpPassword)
    assertEquals("pa", a.toModel().smtpPassword)
    assertEquals("", b.toModel().smtpPassword)
    assertTrue(b.smtpPasswordEncrypted.isEmpty)
    assertFalse(EncryptSmtpPasswordsMigration.shouldMigrate(migrated))
  }
}
