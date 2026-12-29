package io.github.sms2email.sms2email.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.backup.BackupException
import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.MIN_BACKUP_PASSWORD_LENGTH
import io.github.sms2email.sms2email.backup.appVersion
import io.github.sms2email.sms2email.backup.backupFileName
import io.github.sms2email.sms2email.backup.dayName
import io.github.sms2email.sms2email.backup.decryptBackup
import io.github.sms2email.sms2email.backup.folderLabel
import io.github.sms2email.sms2email.backup.prepareImport
import io.github.sms2email.sms2email.backup.readBackup
import io.github.sms2email.sms2email.backup.runAutoBackupNow
import io.github.sms2email.sms2email.backup.scheduleAutoBackup
import io.github.sms2email.sms2email.backup.scheduleSummary
import io.github.sms2email.sms2email.backup.writeBackup
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.BackupFrequency
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.preferences.addEmails
import io.github.sms2email.sms2email.preferences.replaceEmails
import io.github.sms2email.sms2email.preferences.updateBackup
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Settings, and Backup & restore: export now, import from a file, and automatic backups.
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
  Scaffold(
      topBar = {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
              IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
        )
      },
      containerColor = pageBackground(),
  ) { padding ->
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
    ) {
      content()
    }
  }
}

@Composable
internal fun SettingsPage(onOpenBackup: () -> Unit, onBack: () -> Unit) {
  SubPage("Settings", onBack) {
    SectionHeader("Data")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable(onClick = onOpenBackup),
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
          headlineContent = { Text("Backup & restore") },
          supportingContent = { Text("Export, import and automatic backups") },
          trailingContent = { Chevron() },
      )
    }
  }
}

private val STATUS_TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm")

private sealed interface ImportStep {
  data class NeedsPassword(val file: BackupFile.Encrypted, val error: String? = null) : ImportStep

  data class Preview(val contents: BackupContents) : ImportStep
}

@Composable
internal fun BackupPage(context: Context, config: AppConfig, onBack: () -> Unit) {
  val scope = rememberCoroutineScope()
  val backup = config.backup
  var exporting by remember { mutableStateOf(false) }
  var pendingExport by remember { mutableStateOf<String?>(null) }
  var importStep by remember { mutableStateOf<ImportStep?>(null) }
  var importError by remember { mutableStateOf<String?>(null) }
  var editSchedule by rememberSaveable { mutableStateOf(false) }
  var editProtection by rememberSaveable { mutableStateOf(false) }
  var editKeep by rememberSaveable { mutableStateOf(false) }

  fun changeBackup(transform: (BackupSettings) -> BackupSettings) {
    scope.launch {
      updateBackup(context, transform)
      scheduleAutoBackup(context)
    }
  }

  val saveFile =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        scope.launch {
          val ok =
              withContext(Dispatchers.IO) {
                runCatching {
                      context.contentResolver.openOutputStream(uri, "wt")!!.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                      }
                    }
                    .isSuccess
              }
          Toast.makeText(context, if (ok) "Backup saved" else "Could not save the backup", Toast.LENGTH_LONG)
              .show()
        }
      }

  val openFile =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          val result =
              withContext(Dispatchers.IO) {
                runCatching {
                  val text =
                      context.contentResolver.openInputStream(uri)!!.use { input ->
                        // Real backups are a few kilobytes; refuse anything absurdly large.
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                          val n = input.read(buffer)
                          if (n < 0) break
                          out.write(buffer, 0, n)
                          if (out.size() > MAX_IMPORT_BYTES) throw BackupException("This file is too large to be a backup.")
                        }
                        out.toString(Charsets.UTF_8.name())
                      }
                  readBackup(text)
                }
              }
          result.fold(
              onSuccess = { file ->
                importStep =
                    when (file) {
                      is BackupFile.Plain -> ImportStep.Preview(file.contents)
                      is BackupFile.Encrypted -> ImportStep.NeedsPassword(file)
                    }
              },
              onFailure = { importError = it.message ?: "Could not read the file." },
          )
        }
      }

  val pickFolder =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
          context.contentResolver.takePersistableUriPermission(
              uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        changeBackup { it.copy(folderUri = uri.toString(), enabled = true) }
      }

  SubPage("Backup & restore", onBack) {
    SectionHeader("Export")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { exporting = true },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
          headlineContent = { Text("Export now") },
          supportingContent = { Text("Save all forwards and their settings to a file") },
          trailingContent = { Chevron() },
      )
    }

    SectionHeader("Import")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
          headlineContent = { Text("Import from file") },
          supportingContent = { Text("Restore forwards from an SMS2Email+ backup") },
          trailingContent = { Chevron() },
      )
    }

    SectionHeader("Automatic backup")
    SectionCard {
      ListItem(
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
          headlineContent = { Text("Automatic backup") },
          supportingContent = { Text(if (backup.enabled) scheduleSummary(backup) else "Off") },
          trailingContent = {
            Switch(
                checked = backup.enabled,
                onCheckedChange = { on ->
                  if (on && backup.folderUri.isBlank()) pickFolder.launch(null)
                  else changeBackup { it.copy(enabled = on) }
                },
            )
          },
      )
      if (backup.enabled) {
        RowDivider()
        SettingRow("Schedule", scheduleSummary(backup) + " (approximately)") { editSchedule = true }
        RowDivider()
        SettingRow("Folder", folderLabel(backup.folderUri).ifBlank { "Not chosen" }) { pickFolder.launch(null) }
        RowDivider()
        SettingRow(
            "Password",
            when {
              backup.password.isNotEmpty() -> "On"
              backup.includeAppPasswords -> "Off · app passwords included"
              else -> "Off · app passwords left out"
            },
            warn = backup.password.isEmpty() && backup.includeAppPasswords,
        ) {
          editProtection = true
        }
        RowDivider()
        SettingRow("Keep last", "${backup.keepCount} ${if (backup.keepCount == 1) "backup" else "backups"}") {
          editKeep = true
        }
        RowDivider()
        ListItem(
            colors = transparentListItem(),
            headlineContent = { Text("Last backup") },
            supportingContent = {
              val time =
                  if (backup.lastRunAt == 0L) null
                  else STATUS_TIME.format(Instant.ofEpochMilli(backup.lastRunAt).atZone(ZoneId.systemDefault()))
              Text(
                  when {
                    time == null -> "None yet"
                    backup.lastOk -> "$time · OK"
                    else -> "$time · Failed: ${backup.lastMessage}"
                  },
                  color =
                      if (time != null && !backup.lastOk) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
            trailingContent = {
              TextButton(
                  onClick = {
                    runAutoBackupNow(context)
                    Toast.makeText(context, "Backing up…", Toast.LENGTH_SHORT).show()
                  }) {
                    Text("Back up now")
                  }
            },
        )
      }
    }
  }

  if (exporting) {
    ProtectionDialog(
        title = "Export settings",
        confirmLabel = "Export",
        initialPassword = "",
        initialInclude = false,
        onDismiss = { exporting = false },
    ) { password, include ->
      exporting = false
      scope.launch {
        pendingExport =
            withContext(Dispatchers.Default) { writeBackup(config.emails, password, include, appVersion(context)) }
        saveFile.launch(backupFileName(LocalDateTime.now()))
      }
    }
  }
  if (editProtection) {
    ProtectionDialog(
        title = "Backup password",
        confirmLabel = "Save",
        initialPassword = backup.password,
        initialInclude = backup.includeAppPasswords,
        onDismiss = { editProtection = false },
    ) { password, include ->
      editProtection = false
      changeBackup { it.copy(password = password, includeAppPasswords = include) }
    }
  }
  if (editSchedule) {
    ScheduleDialog(backup, onDismiss = { editSchedule = false }) { updated ->
      editSchedule = false
      changeBackup { updated }
    }
  }
  if (editKeep) {
    KeepDialog(backup.keepCount, onDismiss = { editKeep = false }) { keep ->
      editKeep = false
      changeBackup { it.copy(keepCount = keep) }
    }
  }
  importError?.let { message ->
    ModernDialog(
        icon = Icons.Outlined.FileDownload,
        title = "Import",
        subtitle = null,
        onDismiss = { importError = null },
        actions = { DialogButtons("Close", { importError = null }, "Try another file") {
          importError = null
          openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        } },
    ) {
      ResultBox(false, "Cannot import this file", message)
    }
  }
  when (val step = importStep) {
    is ImportStep.NeedsPassword ->
        UnlockDialog(step.error, onDismiss = { importStep = null }) { password ->
          scope.launch {
            importStep =
                withContext(Dispatchers.Default) {
                  runCatching { decryptBackup(step.file, password) }
                      .fold(
                          { ImportStep.Preview(it) },
                          { step.copy(error = it.message ?: "Could not open the backup.") },
                      )
                }
          }
        }
    is ImportStep.Preview ->
        ImportPreviewDialog(step.contents, config.emails.size, onDismiss = { importStep = null }) { replace ->
          importStep = null
          scope.launch {
            val forwards = prepareImport(step.contents, config.emails, keepIds = replace)
            if (replace) replaceEmails(context, forwards) else addEmails(context, forwards)
            Toast.makeText(
                    context,
                    "Imported ${forwards.size} ${if (forwards.size == 1) "forward" else "forwards"}",
                    Toast.LENGTH_LONG)
                .show()
          }
        }
    null -> {}
  }
}

private const val MAX_IMPORT_BYTES = 5 * 1024 * 1024

@Composable
private fun SettingRow(title: String, value: String, warn: Boolean = false, onClick: () -> Unit) {
  ListItem(
      modifier = Modifier.clickable(onClick = onClick),
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = {
        Text(value, color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
      },
      trailingContent = { Chevron() },
  )
}

// --- Dialogs ----------------------------------------------------------------------------------

/**
 * Password protection for an export or for automatic backups. Without a password, app passwords
 * are left out unless the user turns them on after reading the warning.
 */
@Composable
private fun ProtectionDialog(
    title: String,
    confirmLabel: String,
    initialPassword: String,
    initialInclude: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (password: String, includeAppPasswords: Boolean) -> Unit,
) {
  var protect by remember { mutableStateOf(initialPassword.isNotEmpty() || !initialInclude) }
  var password by remember { mutableStateOf(initialPassword) }
  var confirm by remember { mutableStateOf(initialPassword) }
  var include by remember { mutableStateOf(initialInclude) }
  val tooShort = protect && password.length < MIN_BACKUP_PASSWORD_LENGTH
  val mismatch = protect && password != confirm
  ModernDialog(
      icon = Icons.Outlined.Lock,
      title = title,
      subtitle =
          if (protect) "The file is encrypted, app passwords included. You need this password to import it."
          else "The file is plain JSON that anyone can read.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons("Cancel", onDismiss, confirmLabel, confirmEnabled = !tooShort && !mismatch) {
          if (protect) onConfirm(password, false) else onConfirm("", include)
        }
      },
  ) {
    ToggleLine("Protect with a password", protect) { protect = it }
    if (protect) {
      PasswordField(password, { password = it }, "Password")
      PasswordField(confirm, { confirm = it }, "Repeat password")
      Text(
          when {
            tooShort -> "At least $MIN_BACKUP_PASSWORD_LENGTH characters."
            mismatch -> "The passwords do not match."
            else -> "Keep it somewhere safe: a forgotten password cannot be recovered."
          },
          style = MaterialTheme.typography.bodySmall,
          color =
              if (tooShort || mismatch) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      ToggleLine("Include app passwords", include) { include = it }
      Banner(
          BannerTone.WARN,
          if (include) "App passwords will be readable" else "App passwords are left out",
          if (include)
              "Anyone who opens this file can sign in to your email accounts. Only do this at your " +
                  "own risk, and keep the file somewhere safe."
          else "After an import you enter each account's app password again. Including them is risky.",
      )
    }
  }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  ListItem(
      modifier = Modifier.clickable { onChange(!checked) },
      colors = transparentListItem(),
      headlineContent = { Text(label) },
      trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
  )
}

@Composable
private fun UnlockDialog(error: String?, onDismiss: () -> Unit, onUnlock: (String) -> Unit) {
  var password by remember { mutableStateOf("") }
  var busy by remember(error) { mutableStateOf(false) }
  ModernDialog(
      icon = Icons.Outlined.Lock,
      title = "Password protected",
      subtitle = "Enter the password this backup was saved with.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons("Cancel", onDismiss, if (busy) "Opening…" else "Open", confirmEnabled = password.isNotEmpty() && !busy) {
          busy = true
          onUnlock(password)
        }
      },
  ) {
    PasswordField(password, { password = it }, "Password")
    error?.let { ResultBox(false, "Cannot open the backup", it) }
  }
}

@Composable
private fun ImportPreviewDialog(
    contents: BackupContents,
    currentCount: Int,
    onDismiss: () -> Unit,
    onImport: (replace: Boolean) -> Unit,
) {
  var replace by remember { mutableStateOf(currentCount == 0) }
  val made =
      runCatching { STATUS_TIME.format(Instant.parse(contents.createdAt).atZone(ZoneId.systemDefault())) }.getOrNull()
  val n = contents.forwards.size
  ModernDialog(
      icon = Icons.Outlined.FileDownload,
      title = "Import backup",
      subtitle =
          listOfNotNull(
                  made?.let { "Saved $it." },
                  "$n ${if (n == 1) "forward" else "forwards"}, ${contents.accountCount} " +
                      (if (contents.accountCount == 1) "account." else "accounts."),
              )
              .joinToString(" "),
      onDismiss = onDismiss,
      actions = { DialogButtons("Cancel", onDismiss, "Import") { onImport(replace) } },
  ) {
    if (!contents.includesAppPasswords) {
      Banner(
          BannerTone.NEUTRAL,
          "No app passwords in this file",
          "Accounts already on this phone keep theirs. Others show as Incomplete until you enter one.",
      )
    }
    if (currentCount > 0) {
      ChoiceLine("Add to my forwards", "Keep the $currentCount you have now", !replace) { replace = false }
      ChoiceLine("Replace my forwards", "Your $currentCount current forwards are removed", replace, warn = true) {
        replace = true
      }
    }
  }
}

@Composable
private fun ChoiceLine(title: String, text: String, selected: Boolean, warn: Boolean = false, onClick: () -> Unit) {
  ListItem(
      modifier = Modifier.clickable(onClick = onClick),
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = {
        Text(
            text,
            color =
                if (warn && selected) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant)
      },
      trailingContent = { RadioButton(selected = selected, onClick = null) },
  )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleDialog(initial: BackupSettings, onDismiss: () -> Unit, onSave: (BackupSettings) -> Unit) {
  var frequency by remember { mutableStateOf(initial.frequency) }
  var dayOfWeek by remember { mutableStateOf(initial.dayOfWeek) }
  var dayOfMonth by remember { mutableStateOf(initial.dayOfMonth) }
  val time = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
  ModernDialog(
      icon = Icons.Outlined.Schedule,
      title = "Schedule",
      subtitle = "Android runs backups around this time, sometimes a little later to save battery.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons("Cancel", onDismiss, "Save") {
          onSave(
              initial.copy(
                  frequency = frequency,
                  dayOfWeek = dayOfWeek,
                  dayOfMonth = dayOfMonth,
                  hour = time.hour,
                  minute = time.minute,
              ))
        }
      },
  ) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
      BackupFrequency.entries.forEachIndexed { index, f ->
        SegmentedButton(
            selected = frequency == f,
            onClick = { frequency = f },
            shape = SegmentedButtonDefaults.itemShape(index, BackupFrequency.entries.size),
        ) {
          Text(f.name.lowercase().replaceFirstChar { it.uppercase() })
        }
      }
    }
    when (frequency) {
      BackupFrequency.WEEKLY ->
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { d ->
              FilterChip(selected = dayOfWeek == d, onClick = { dayOfWeek = d }, label = { Text(dayName(d).take(3)) })
            }
          }
      BackupFrequency.MONTHLY ->
          Column {
            Text("Day of the month", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              (1..28).forEach { d ->
                FilterChip(selected = dayOfMonth == d, onClick = { dayOfMonth = d }, label = { Text("$d") })
              }
            }
          }
      BackupFrequency.DAILY -> {}
    }
    TimeInput(state = time)
  }
}

@Composable
private fun KeepDialog(initial: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
  var keep by remember { mutableStateOf(initial) }
  ModernDialog(
      icon = Icons.Outlined.Backup,
      title = "Keep last",
      subtitle = "Older automatic backups in the folder are deleted. Other files are never touched.",
      onDismiss = onDismiss,
      actions = { DialogButtons("Cancel", onDismiss, "Save") { onSave(keep) } },
  ) {
    listOf(1, 2, 3, 5, 10).forEach { n ->
      ChoiceLine("$n ${if (n == 1) "backup" else "backups"}", if (n == 2) "Default" else "", keep == n) { keep = n }
    }
  }
}
