package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

// ---------------------------------------------------------------------------------------------
// A wide, rounded dialog with an icon, a title, an optional subtitle and a row of two buttons.
// Shared by Send to and Test a message.
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ModernDialog(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
  Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).imePadding(),
        shape = RoundedCornerShape(28.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
              modifier =
                  Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
              contentAlignment = Alignment.Center,
          ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
          }
          Spacer(Modifier.size(14.dp))
          Text(title, style = MaterialTheme.typography.titleLarge)
        }
        subtitle?.let {
          Spacer(Modifier.size(10.dp))
          Text(
              it,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.size(20.dp))
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        Spacer(Modifier.size(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = actions,
        )
      }
    }
  }
}

/** The two buttons of a [ModernDialog]: equal width, the main one on the right. */
@Composable
internal fun RowScope.DialogButtons(
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
) {
  OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(dismissLabel) }
  Button(onClick = onConfirm, enabled = confirmEnabled, modifier = Modifier.weight(1f)) {
    Text(confirmLabel)
  }
}

// ---------------------------------------------------------------------------------------------
// Addresses
// ---------------------------------------------------------------------------------------------

/**
 * One address as a tinted pill, so a list stands out from the card or dialog behind it. Without
 * [onRemove] it is read-only and more compact, as on the home page.
 */
@Composable
internal fun AddressRow(address: String, onRemove: (() -> Unit)? = null) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(16.dp))
              .padding(
                  start = 10.dp,
                  top = if (onRemove == null) 8.dp else 4.dp,
                  bottom = if (onRemove == null) 8.dp else 4.dp,
                  end = if (onRemove == null) 12.dp else 0.dp,
              ),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
        modifier = Modifier.size(28.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      Text(
          address.firstOrNull()?.uppercase() ?: "?",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
      )
    }
    Spacer(Modifier.size(10.dp))
    // Wraps instead of cutting, so the whole address is always readable.
    Text(
        address,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f),
    )
    if (onRemove != null) {
      IconButton(onClick = onRemove) {
        Icon(
            Icons.Outlined.Close,
            contentDescription = "Remove $address",
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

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
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    addresses.forEach { address -> AddressRow(address) { onChange(addresses - address) } }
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
        modifier = Modifier.fillMaxWidth(),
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
  ModernDialog(
      icon = Icons.Outlined.Email,
      title = "Send to",
      subtitle = "Everyone here gets the same email.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons(
            dismissLabel = "Cancel",
            onDismiss = onDismiss,
            confirmLabel = "Save",
            confirmEnabled = result.isNotEmpty() && !pendingInvalid(pending),
        ) {
          onSave(result)
          onDismiss()
        }
      },
  ) {
    RecipientsEditor(
        addresses = addresses,
        pending = pending,
        onPendingChange = { pending = it },
        onChange = { addresses = it },
    )
  }
}
