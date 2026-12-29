package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.sms2email.sms2email.preferences.looksLikeEmail
import io.github.sms2email.sms2email.preferences.parseRecipients

/** "a@x.com", or "a@x.com and 2 more" for a short label. */
internal fun recipientsLabel(recipients: List<String>): String =
    when (recipients.size) {
      0 -> ""
      1 -> recipients[0]
      else -> "${recipients[0]} and ${recipients.size - 1} more"
    }

/**
 * The addresses [addresses] plus what is typed in [pending], when that is a valid address. Typed
 * text counts without pressing add, so a Save or Next never drops it.
 */
internal fun withPending(addresses: List<String>, pending: String): List<String> =
    (addresses + parseRecipients(pending).filter(::looksLikeEmail)).distinctBy { it.lowercase() }

/** True when [pending] holds text that is not a list of valid addresses. */
internal fun pendingInvalid(pending: String) =
    parseRecipients(pending).any { !looksLikeEmail(it) }

/**
 * A list of addresses, each removable, and a field to add more. Pasting several addresses at once
 * (separated by commas or spaces) adds them all.
 */
@Composable
internal fun RecipientsEditor(
    addresses: List<String>,
    pending: String,
    onPendingChange: (String) -> Unit,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
  val invalid = pendingInvalid(pending)
  fun add() {
    if (pending.isBlank() || invalid) return
    onChange(withPending(addresses, pending))
    onPendingChange("")
  }
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    addresses.forEach { address ->
      ListItem(
          colors = transparentListItem(),
          headlineContent = { Text(address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          trailingContent = {
            IconButton(onClick = { onChange(addresses - address) }) {
              Icon(Icons.Outlined.Close, contentDescription = "Remove $address")
            }
          },
      )
    }
    OutlinedTextField(
        value = pending,
        onValueChange = onPendingChange,
        label = { Text(if (addresses.isEmpty()) "Email address" else "Add another address") },
        singleLine = true,
        isError = invalid,
        supportingText = if (invalid) { { Text("Not a valid email address") } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
          IconButton(onClick = { add() }, enabled = pending.isNotBlank() && !invalid) {
            Icon(Icons.Outlined.Add, contentDescription = "Add address")
          }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
  }
}

@Composable
internal fun RecipientsDialog(
    initial: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
  var addresses by remember { mutableStateOf(initial) }
  var pending by remember { mutableStateOf("") }
  val result = withPending(addresses, pending)
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text("Send to") },
      text = {
        RecipientsEditor(
            addresses = addresses,
            pending = pending,
            onPendingChange = { pending = it },
            onChange = { addresses = it },
        )
      },
      confirmButton = {
        TextButton(
            enabled = result.isNotEmpty() && !pendingInvalid(pending),
            onClick = {
              onSave(result)
              onDismiss()
            },
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
