package io.github.sms2email.sms2email.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Short in-app messages ("Backup saved") as Material Snackbars. One SnackbarHostState for the
// app, provided at the top; every page's Scaffold shows it in its snackbarHost slot, so the
// message sits above that page's bottom buttons.
// ---------------------------------------------------------------------------------------------

internal val LocalSnackbarHostState = staticCompositionLocalOf { SnackbarHostState() }

/** The Scaffold slot: `Scaffold(snackbarHost = { AppSnackbarHost() })`. */
@Composable
internal fun AppSnackbarHost() {
  SnackbarHost(LocalSnackbarHostState.current)
}

/** Returns a function that shows [String] as a Snackbar, replacing one already showing. */
@Composable
internal fun rememberShowMessage(): (String) -> Unit {
  val host = LocalSnackbarHostState.current
  val scope = rememberCoroutineScope()
  return remember(host, scope) {
    { message ->
      scope.launch {
        host.currentSnackbarData?.dismiss()
        host.showSnackbar(message)
      }
    }
  }
}
