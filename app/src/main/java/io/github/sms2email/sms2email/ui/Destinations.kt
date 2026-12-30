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

/** Backup & restore; [openSetup] opens the automatic backup setup straight away. */
@Serializable internal data class BackupKey(val openSetup: Boolean = false) : NavKey
