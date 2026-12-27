package io.github.sms2email.sms2email.preferences

import androidx.datastore.core.DataMigration
import io.github.sms2email.sms2email.Preferences

/**
 * Older versions created an empty email entry on first start. SMS2Email+ starts empty and adds a
 * forward only when the user sets one up, so an entry the user never filled in is removed.
 */
internal object DropUntouchedDefaultEmailMigration : DataMigration<Preferences> {
  override suspend fun shouldMigrate(currentData: Preferences): Boolean =
      currentData.emailsList.any { it.isUntouchedDefault() }

  override suspend fun migrate(currentData: Preferences): Preferences =
      currentData
          .toBuilder()
          .clearEmails()
          .addAllEmails(currentData.emailsList.filterNot { it.isUntouchedDefault() })
          .build()

  override suspend fun cleanUp() = Unit
}

private fun io.github.sms2email.sms2email.EmailPreference.isUntouchedDefault() =
    id == DEFAULT_EMAIL_ID &&
        emailTo.isBlank() &&
        smtpUser.isBlank() &&
        smtpPassword.isEmpty() &&
        smtpPasswordEncrypted.isEmpty &&
        fromEmail.isBlank()
