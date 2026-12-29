package io.github.sms2email.sms2email

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableSharedFlow
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.sms2email.sms2email.ui.SettingsScreen
import io.github.sms2email.sms2email.ui.theme.SMS2EmailTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
  private val smsPermissionGranted = MutableStateFlow(false)
  private val phonePermissionGranted = MutableStateFlow(false)
  private val notificationPermissionGranted = MutableStateFlow(false)
  private val companionDevices = MutableStateFlow<List<String>?>(null)
  // One-off messages for the screen, shown there as Snackbars.
  private val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

  private val companionChooserLauncher =
      registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        refreshCompanion()
      }

  private val smsPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) messages.tryEmit("SMS permission denied")
        smsPermissionGranted.value = granted
      }

  private val phonePermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) messages.tryEmit("Phone permission denied")
        phonePermissionGranted.value = granted
      }

  private val notificationPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) messages.tryEmit("Notification permission denied")
        notificationPermissionGranted.value = granted
      }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    smsPermissionGranted.value = hasPermission(Manifest.permission.RECEIVE_SMS)
    phonePermissionGranted.value = hasPermission(Manifest.permission.READ_PHONE_STATE)
    notificationPermissionGranted.value = hasNotificationPermission()

    setContent {
      SMS2EmailTheme {
        val smsGranted by smsPermissionGranted.collectAsStateWithLifecycle()
        val phoneGranted by phonePermissionGranted.collectAsStateWithLifecycle()
        val notificationsGranted by notificationPermissionGranted.collectAsStateWithLifecycle()
        val companions by companionDevices.collectAsStateWithLifecycle()
        SettingsScreen(
            context = this@MainActivity,
            isSmsPermissionGranted = smsGranted,
            onRequestSmsPermission = {
              smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
            },
            isPhonePermissionGranted = phoneGranted,
            onRequestPhonePermission = {
              phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            },
            isNotificationPermissionGranted = notificationsGranted,
            onRequestNotificationPermission = {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            },
            companionDevices = companions,
            onPairCompanion = ::pairCompanion,
            onRemoveCompanion = {
              removeCompanionPairing(this@MainActivity)
              refreshCompanion()
            },
            messages = messages,
            modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    refreshCompanion()
  }

  private fun refreshCompanion() {
    notifyIfCompanionLost(this)
    associatedCompanionDevices(this)?.let { companionDevices.value = it }
  }

  private fun pairCompanion() =
      startCompanionPairing(
          this,
          launch = { companionChooserLauncher.launch(IntentSenderRequest.Builder(it).build()) },
          onAssociated = ::refreshCompanion,
          onFailure = { messages.tryEmit(it) },
      )

  private fun hasPermission(permission: String): Boolean =
      checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

  private fun hasNotificationPermission(): Boolean =
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          hasPermission(Manifest.permission.POST_NOTIFICATIONS)
}
