package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------------------------------------
// Explanations and errors. Explanations stay out of the way: a small info button beside a title
// opens them in a dialog, so screens show only titles and values. Errors are shown in place,
// with an error icon so they never rely on colour alone, and screen readers announce them when
// they appear.
// ---------------------------------------------------------------------------------------------

/** A small info button that opens [info] in a dialog titled [title]. */
@Composable
internal fun InfoButton(title: String, info: String) {
  var open by rememberSaveable(title) { mutableStateOf(false) }
  IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
    Icon(
        Icons.Outlined.Info,
        contentDescription = "About $title",
        modifier = Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
  if (open) {
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(info) },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Got it") } },
    )
  }
}

/** A row title followed by its info button. */
@Composable
internal fun InfoTitle(
    title: String,
    info: String,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(title, style = style, color = color, fontWeight = fontWeight, modifier = Modifier.weight(1f, fill = false))
    InfoButton(title, info)
  }
}

/** Errors under a row, one per line. Nothing when there are none. */
@Composable
internal fun ErrorLines(errors: List<String>) {
  if (errors.isNotEmpty()) Column { errors.forEach { ErrorText(it) } }
}

/** One error line: an error icon, then the message, both in the error colour. */
@Composable
internal fun ErrorText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    topPadding: Dp = 4.dp,
) {
  Row(
      verticalAlignment = Alignment.Top,
      modifier =
          modifier.padding(top = topPadding).semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
          },
  ) {
    Icon(
        Icons.Outlined.ErrorOutline,
        contentDescription = "Error",
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 1.dp, end = 6.dp).size(if (style.fontSize.value > 14f) 20.dp else 16.dp),
    )
    Text(text, style = style, color = MaterialTheme.colorScheme.error)
  }
}
