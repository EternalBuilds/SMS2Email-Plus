package io.github.sms2email.sms2email

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.eternalbuilds.kit.ui.LicensesPage
import io.github.sms2email.sms2email.ui.theme.SMS2EmailTheme

/** The licenses of the libraries this app uses, on the page every EternalBuilds app shares. */
class AboutActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { SMS2EmailTheme { LicensesPage(R.raw.aboutlibraries, onBack = ::finish) } }
  }
}
