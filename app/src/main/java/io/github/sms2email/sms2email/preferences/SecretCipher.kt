package io.github.sms2email.sms2email.preferences

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small secrets (SMTP passwords) before they are written to the settings file. */
interface SecretCipher {
  /** Returns the encrypted form of [plaintext], bound to [context] (for example the account id). */
  fun encrypt(plaintext: String, context: String): ByteArray

  /**
   * Returns the plaintext, or throws if [encrypted] was changed, belongs to another [context] or
   * the key is gone.
   */
  fun decrypt(encrypted: ByteArray, context: String): String
}

/**
 * AES-256-GCM with a random 96-bit IV per value. The output is `version (1 byte) | IV (12 bytes) |
 * ciphertext + 128-bit tag`. [context] is authenticated (AAD) but not stored, so a value copied to
 * another account no longer decrypts.
 */
class AesGcmSecretCipher(private val key: () -> SecretKey) : SecretCipher {
  override fun encrypt(plaintext: String, context: String): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    // No IV passed in: the provider picks a fresh random one (the Android Keystore requires this).
    cipher.init(Cipher.ENCRYPT_MODE, key())
    cipher.updateAAD(aad(context))
    val iv = cipher.iv
    check(iv.size == IV_BYTES) { "Unexpected IV length ${iv.size}" }
    val sealed = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    return ByteBuffer.allocate(1 + IV_BYTES + sealed.size).put(VERSION).put(iv).put(sealed).array()
  }

  override fun decrypt(encrypted: ByteArray, context: String): String {
    require(encrypted.size > 1 + IV_BYTES + TAG_BYTES) { "Encrypted value is too short." }
    require(encrypted[0] == VERSION) { "Unknown encrypted value version ${encrypted[0]}." }
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(
        Cipher.DECRYPT_MODE,
        key(),
        GCMParameterSpec(TAG_BYTES * 8, encrypted, 1, IV_BYTES),
    )
    cipher.updateAAD(aad(context))
    val plaintext = cipher.doFinal(encrypted, 1 + IV_BYTES, encrypted.size - 1 - IV_BYTES)
    return String(plaintext, Charsets.UTF_8)
  }

  private fun aad(context: String) = "sms2emailplus:$context".toByteArray(Charsets.UTF_8)

  private companion object {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val VERSION: Byte = 1
    const val IV_BYTES = 12
    const val TAG_BYTES = 16
  }
}

/**
 * The key lives in the Android Keystore: it cannot be read out of the phone, not even by this app,
 * and is deleted when the app is uninstalled. It does not require the phone to be unlocked, because
 * SMS are forwarded in the background while the phone is locked.
 */
private object AndroidKeystoreKey {
  private const val PROVIDER = "AndroidKeyStore"
  private const val ALIAS = "sms2emailplus.smtp-password.v1"

  @Synchronized
  fun get(): SecretKey {
    val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
    (store.getKey(ALIAS, null) as? SecretKey)?.let {
      return it
    }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
    generator.init(
        KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build())
    return generator.generateKey()
  }
}

/** The cipher used for stored passwords. Unit tests replace it with an in-memory key. */
@Volatile internal var passwordCipher: SecretCipher = AesGcmSecretCipher(AndroidKeystoreKey::get)

/** Encrypts [password] for the account [accountId]; an empty password stays empty. */
internal fun encryptPassword(password: String, accountId: String): ByteArray =
    if (password.isEmpty()) ByteArray(0) else passwordCipher.encrypt(password, accountId)

/**
 * Decrypts a stored password. If that fails (the Keystore key was lost, for example after a
 * restore to another phone), the password is treated as missing so the account shows as
 * incomplete and nothing is sent until it is entered again.
 */
internal fun decryptPassword(encrypted: ByteArray, accountId: String): String =
    if (encrypted.isEmpty()) ""
    else runCatching { passwordCipher.decrypt(encrypted, accountId) }.getOrDefault("")
