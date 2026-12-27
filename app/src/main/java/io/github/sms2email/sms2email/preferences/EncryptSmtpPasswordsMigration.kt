package io.github.sms2email.sms2email.preferences

import androidx.datastore.core.DataMigration
import com.google.protobuf.ByteString
import io.github.sms2email.sms2email.Preferences

/**
 * Moves SMTP passwords saved in plain text (by older versions or the legacy migrations, which run
 * first) into the encrypted field and clears the plain text field.
 */
internal object EncryptSmtpPasswordsMigration : DataMigration<Preferences> {
  override suspend fun shouldMigrate(currentData: Preferences): Boolean =
      currentData.emailsList.any { it.smtpPassword.isNotEmpty() }

  override suspend fun migrate(currentData: Preferences): Preferences {
    val emails =
        currentData.emailsList.map { email ->
          if (email.smtpPassword.isEmpty()) email
          else
              email
                  .toBuilder()
                  .setSmtpPasswordEncrypted(
                      ByteString.copyFrom(encryptPassword(email.smtpPassword, email.id)))
                  .clearSmtpPassword()
                  .build()
        }
    return currentData.toBuilder().clearEmails().addAllEmails(emails).build()
  }

  override suspend fun cleanUp() = Unit
}
