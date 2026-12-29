package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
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

/** The round first-letter badge of a recipient, in the green the app uses for Send to. */
@Composable
private fun RecipientAvatar(address: String) {
  val dark = isSystemInDarkTheme()
  val bg = if (dark) Color(0xFF1E4D33) else Color(0xFFDDF3E4)
  val fg = if (dark) Color(0xFFA6E9C0) else Color(0xFF1E7A43)
  Box(modifier = Modifier.size(36.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
    Text(
        address.trim().firstOrNull()?.uppercase() ?: "?",
        color = fg,
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.titleSmall,
    )
  }
}

/**
 * One address on a line of its own: its letter badge, the address (wrapping when long) and, in an
 * editor, a remove button.
 */
@Composable
internal fun AddressRow(address: String, onRemove: (() -> Unit)? = null, modifier: Modifier = Modifier) {
  Row(
      modifier = modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    RecipientAvatar(address)
    Spacer(Modifier.size(12.dp))
    Text(
        address,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
    )
    if (onRemove != null) {
      IconButton(onClick = onRemove) {
        Icon(
            Icons.Outlined.Close,
            contentDescription = "Remove $address",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    if (addresses.isNotEmpty()) {
      // One outlined list with dividers, so the addresses read as a set without coloured boxes.
      Column(
          modifier =
              Modifier.fillMaxWidth()
                  .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
      ) {
        addresses.forEachIndexed { index, address ->
          if (index > 0) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 60.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
          }
          AddressRow(
              address,
              onRemove = { onChange(addresses - address) },
              modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
          )
        }
      }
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
  var addresses by rememberSaveable(stateSaver = StringListSaver) { mutableStateOf(initial) }
  var pending by rememberSaveable { mutableStateOf("") }
  val result = withPending(addresses, pending)
  ModernDialog(
      icon = Icons.Outlined.Email,
      title = "Send to",
      subtitle = "Everyone here will get the same email.",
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
