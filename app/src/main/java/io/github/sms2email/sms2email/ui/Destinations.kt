package io.github.sms2email.sms2email.ui

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------------------------
// The app's screens, as Navigation 3 keys. They are serializable so the back stack survives
// rotation and the app being stopped in the background.
// ---------------------------------------------------------------------------------------------

@Serializable internal data object HomeKey : NavKey

@Serializable internal data object AddForwardKey : NavKey

@Serializable internal data class ForwardKey(val id: String) : NavKey

/** A send-from account, by its [senderKey][io.github.sms2email.sms2email.preferences.senderKey]. */
@Serializable internal data class SenderKey(val key: String) : NavKey

@Serializable internal data object SettingsKey : NavKey

@Serializable internal data object BackupKey : NavKey

/** The automatic backup setup, opened from Backup & restore or from a home-page banner. */
@Serializable internal data object BackupSetupKey : NavKey

/** The message log; [onlyFailed] opens it on the Failed filter, as the home banner does. */
@Serializable internal data class LogKey(val onlyFailed: Boolean = false) : NavKey

/** One logged SMS, by its id. */
@Serializable internal data class LogEntryKey(val id: String) : NavKey

/** Which SMS the log keeps; from Settings or the log's own gear. */
@Serializable internal data object LogSettingsKey : NavKey
