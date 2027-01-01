package io.github.sms2email.sms2email.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.eternalbuilds.kit.ui.MessageTone
import io.github.eternalbuilds.kit.ui.ToneMessage
import io.github.eternalbuilds.kit.ui.ToneSnackbarHost
import io.github.sms2email.sms2email.ui.state.MessageViewModel
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Short in-app messages ("Backup saved") as Material Snackbars. One SnackbarHostState for the
// app, provided at the top; every page's Scaffold shows it in its snackbarHost slot, so the
// message sits above that page's bottom buttons. A result that worked gets a tick, a failure an
// error mark (the kit's ToneSnackbarHost).
// ---------------------------------------------------------------------------------------------

internal val LocalSnackbarHostState = staticCompositionLocalOf { SnackbarHostState() }

/** The Scaffold slot: `Scaffold(snackbarHost = { AppSnackbarHost() })`. */
@Composable
internal fun AppSnackbarHost() {
  ToneSnackbarHost(LocalSnackbarHostState.current)
}

/** Returns a function that shows a message as a Snackbar, replacing one already showing. */
@Composable
internal fun rememberShowMessage(): (String) -> Unit {
  val show = rememberShowToneMessage()
  return remember(show) { { text -> show(ToneMessage(text, MessageTone.INFO)) } }
}

/** Returns a function that shows a result as a Snackbar, with a tick or an error mark. */
@Composable
internal fun rememberShowResult(): (String, MessageTone) -> Unit {
  val show = rememberShowToneMessage()
  return remember(show) { { text, tone -> show(ToneMessage(text, tone)) } }
}

@Composable
private fun rememberShowToneMessage(): (ToneMessage) -> Unit {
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

/** Shows [vm]'s messages as Snackbars, telling it once each one is shown. */
@Composable
internal fun ShowMessages(vm: MessageViewModel) {
  val message by vm.message.collectAsStateWithLifecycle()
  val show = rememberShowToneMessage()
  LaunchedEffect(message) {
    message?.let {
      show(it)
      vm.messageShown()
    }
  }
}
