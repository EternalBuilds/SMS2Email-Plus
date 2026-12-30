package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------------------------------------
// Supporting text under a row, the way Material shows it under a text field: a quiet hint while
// all is well, replaced by error text when something is wrong. An error never relies on colour
// alone: it has an error icon, and screen readers announce it when it appears.
// ---------------------------------------------------------------------------------------------

/** Shows [errors] when there are any, otherwise [hint]. */
@Composable
internal fun SupportingText(hint: String?, errors: List<String> = emptyList()) {
  if (errors.isEmpty()) {
    hint?.let {
      Text(
          it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 4.dp),
      )
    }
  } else {
    Column { errors.forEach { ErrorText(it) } }
  }
}

/** One error line: an error icon, then the message, both in the error colour. */
@Composable
internal fun ErrorText(text: String, modifier: Modifier = Modifier) {
  Row(
      verticalAlignment = Alignment.Top,
      modifier =
          modifier.padding(top = 4.dp).semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
          },
  ) {
    Icon(
        Icons.Outlined.ErrorOutline,
        contentDescription = "Error",
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 1.dp, end = 6.dp).size(16.dp),
    )
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
  }
}
