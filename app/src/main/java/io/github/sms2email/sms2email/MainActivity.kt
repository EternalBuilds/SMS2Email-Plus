package io.github.sms2email.sms2email

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import io.github.sms2email.sms2email.ui.SettingsScreen
import io.github.sms2email.sms2email.ui.theme.SMS2EmailTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
  private val smsPermissionGranted = MutableStateFlow(false)
  private val phonePermissionGranted = MutableStateFlow(false)
  private val notificationPermissionGranted = MutableStateFlow(false)
  private val companionDevices = MutableStateFlow<List<String>?>(null)
  private val companionChooserLauncher =
      registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        refreshCompanion()
      }

  private val smsPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, "SMS permission denied", Toast.LENGTH_SHORT).show()
        smsPermissionGranted.value = granted
      }

  private val phonePermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(this, "Phone permission denied", Toast.LENGTH_SHORT).show()
        phonePermissionGranted.value = granted
      }

  private val notificationPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted)
            Toast.makeText(this, "Notification permission denied", Toast.LENGTH_SHORT).show()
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
        val isDark = isSystemInDarkTheme()
        val smsGranted by smsPermissionGranted.collectAsState()
        val phoneGranted by phonePermissionGranted.collectAsState()
        val notificationsGranted by notificationPermissionGranted.collectAsState()
        val companions by companionDevices.collectAsState()
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
          if (isDark) {
            Image(
                painter = painterResource(id = R.drawable.background_dark),
                contentDescription = "Background",
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                contentScale = ContentScale.FillWidth,
                alpha = 0.3f,
            )
          }
          Surface(
              modifier = Modifier.fillMaxSize(),
              color = Color.Transparent,
              contentColor = MaterialTheme.colorScheme.onBackground,
          ) {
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
                modifier = Modifier.fillMaxSize(),
            )
          }
        }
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
          onFailure = { Toast.makeText(this, it, Toast.LENGTH_LONG).show() },
      )

  private fun hasPermission(permission: String): Boolean =
      checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

  private fun hasNotificationPermission(): Boolean =
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
          hasPermission(Manifest.permission.POST_NOTIFICATIONS)
}
