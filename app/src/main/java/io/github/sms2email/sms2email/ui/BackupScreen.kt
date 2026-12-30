package io.github.sms2email.sms2email.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import io.github.sms2email.sms2email.preferences.senderAddress
import io.github.sms2email.sms2email.backup.canWriteFolder
import io.github.sms2email.sms2email.backup.ImportFollowUp
import androidx.compose.material.icons.outlined.Info
import io.github.sms2email.sms2email.AboutActivity
import androidx.compose.ui.platform.LocalContext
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
import java.util.Locale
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
      snackbarHost = { AppSnackbarHost() },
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
  val context = LocalContext.current
  SubPage("Settings", onBack) {
    SectionHeader("Data")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable(onClick = onOpenBackup),
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
          headlineContent = {
            InfoTitle(
                "Backup & restore",
                "Export all forwards and settings to a file, import them from one, and set up " +
                    "automatic backups.")
          },
          trailingContent = { Chevron() },
      )
    }
    SectionHeader("About")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { context.startActivity(Intent(context, AboutActivity::class.java)) },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
          headlineContent = {
            InfoTitle("About and licences", "The app's version, its source code and the open-source licences it uses.")
          },
          trailingContent = { Chevron() },
      )
    }
  }
}

private val STATUS_TIME = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)

/** "Last backup 29 Dec, 11:14 PM · OK", and whether it failed; null before the first one. */
private fun lastBackupText(b: BackupSettings): Pair<String, Boolean>? {
  if (b.lastRunAt == 0L) return null
  val time = STATUS_TIME.format(Instant.ofEpochMilli(b.lastRunAt).atZone(ZoneId.systemDefault()))
  return if (b.lastOk) "Last backup $time · OK" to false
  else "Last backup $time · Failed: ${b.lastMessage}" to true
}

private sealed interface ImportStep {
  data class NeedsPassword(val file: BackupFile.Encrypted, val error: String? = null) : ImportStep

  data class Preview(val contents: BackupContents) : ImportStep
}

@Composable
internal fun BackupPage(context: Context, config: AppConfig, openSetup: Boolean = false, onBack: () -> Unit) {
  val showMessage = rememberShowMessage()
  val scope = rememberCoroutineScope()
  val backup = config.backup
  var exporting by rememberSaveable { mutableStateOf(false) }
  var pendingExport by remember { mutableStateOf<String?>(null) }
  var importStep by remember { mutableStateOf<ImportStep?>(null) }
  var importError by remember { mutableStateOf<String?>(null) }
  var settingUp by rememberSaveable { mutableStateOf(openSetup) }
  var followUp by remember { mutableStateOf<ImportFollowUp?>(null) }
  var importedCount by remember { mutableStateOf(0) }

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
          showMessage(if (ok) "Backup saved" else "Could not save the backup")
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

  SubPage("Backup & restore", onBack) {
    SectionHeader("Export")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { exporting = true },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
          headlineContent = {
            InfoTitle(
                "Export now",
                "Saves all forwards, accounts and settings to a file you choose, optionally " +
                    "protected with a password.")
          },
          trailingContent = { Chevron() },
      )
    }

    SectionHeader("Import")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
          headlineContent = {
            InfoTitle(
                "Import from file",
                "Restores forwards and settings from an SMS2Email+ backup. You'll be able to add " +
                    "them to your current forwards or replace them.")
          },
          trailingContent = { Chevron() },
      )
    }

    SectionHeader("Automatic backup")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { settingUp = true },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
          headlineContent = { Text("Automatic backup") },
          supportingContent = {
            val last = lastBackupText(backup)
            val text = last?.first ?: if (backup.enabled) "No backup yet" else "Off"
            if (last?.second == true) ErrorText(text) else Text(text)
          },
          trailingContent = {
            // Turning it on opens the setup page; it is only switched on once everything is set.
            Switch(
                checked = backup.enabled,
                onCheckedChange = { on ->
                  if (on) settingUp = true else changeBackup { it.copy(enabled = false) }
                },
            )
          },
      )
      if (backup.enabled) {
        RowDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          TextButton(onClick = { settingUp = true }) { Text("Change settings") }
          TextButton(
              onClick = {
                runAutoBackupNow(context)
                showMessage("Backing up…")
              }) {
                Text("Back up now")
              }
        }
      }
    }
  }

  if (settingUp) {
    AutoBackupSetup(
        initial = backup,
        editing = backup.enabled,
        onDismiss = { settingUp = false },
    ) { settings ->
      settingUp = false
      changeBackup { settings.copy(enabled = true) }
      showMessage("Automatic backup is on")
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
            withContext(Dispatchers.Default) {
              writeBackup(config.emails, password, include, appVersion(context), config.backup)
            }
        saveFile.launch(backupFileName(LocalDateTime.now()))
      }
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
        ImportPreviewDialog(
            step.contents,
            config.emails.size,
            hasBackupSettings = backup.enabled || backup.folderUri.isNotBlank(),
            onDismiss = { importStep = null },
        ) { replace ->
          importStep = null
          scope.launch {
            val forwards = prepareImport(step.contents, config.emails, keepIds = replace)
            if (replace) replaceEmails(context, forwards) else addEmails(context, forwards)
            val hadBackupSettings = backup.enabled || backup.folderUri.isNotBlank()
            // "Add" keeps this phone's automatic backup; it only takes the file's when none is set up.
            val imported = step.contents.autoBackup?.takeIf { replace || !hadBackupSettings }
            if (imported != null) {
              updateBackup(context) { current ->
                imported.copy(lastRunAt = current.lastRunAt, lastOk = current.lastOk, lastMessage = current.lastMessage)
              }
              scheduleAutoBackup(context)
            }
            followUp =
                ImportFollowUp(
                    accountsWithoutPassword =
                        forwards.filter { it.smtpPassword.isEmpty() }.map { it.senderAddress() }.distinct(),
                    folderNeedsAccess =
                        imported != null && imported.enabled && !canWriteFolder(context, imported.folderUri),
                    autoBackupPasswordMissing = step.contents.autoBackupWasProtected,
                )
            importedCount = forwards.size
          }
        }
    null -> {}
  }
  followUp?.let { todo ->
    ImportDoneDialog(
        count = importedCount,
        todo = todo,
        onDismiss = { followUp = null },
        onFixBackup = {
          followUp = null
          settingUp = true
        },
    )
  }
}

/** After an import: what came in, and each thing the user still has to do. */
@Composable
private fun ImportDoneDialog(count: Int, todo: ImportFollowUp, onDismiss: () -> Unit, onFixBackup: () -> Unit) {
  val backupTodo = todo.folderNeedsAccess || todo.autoBackupPasswordMissing
  ModernDialog(
      icon = Icons.Outlined.FileDownload,
      title = "Import done",
      subtitle = "Imported $count ${if (count == 1) "forward" else "forwards"}.",
      onDismiss = onDismiss,
      actions = {
        if (backupTodo) DialogButtons("Later", onDismiss, "Set up backup", onConfirm = onFixBackup)
        else DialogButtons("Close", onDismiss, "OK", onConfirm = onDismiss)
      },
  ) {
    if (todo.isEmpty) {
      ResultBox(true, "Everything is ready", "All forwards and settings came across.")
    }
    if (todo.accountsWithoutPassword.isNotEmpty()) {
      Banner(
          BannerTone.WARN,
          "Enter app passwords",
          "The file has no app password for " + todo.accountsWithoutPassword.joinToString() +
              ". Open the account from the home page to add it.",
      )
    }
    if (todo.folderNeedsAccess) {
      Banner(
          BannerTone.WARN,
          "Allow the backup folder again",
          "Android does not carry folder access over. Choose the folder again so automatic backups can save.",
      )
    }
    if (todo.autoBackupPasswordMissing) {
      Banner(
          BannerTone.WARN,
          "Automatic backup is off",
          "It used a password that is not in this file. Set it again to turn automatic backup back on.",
      )
    }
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
        if (warn) ErrorText(value) else Text(value)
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
  var protect by rememberSaveable { mutableStateOf(initialPassword.isNotEmpty() || !initialInclude) }
  var password by rememberSaveable { mutableStateOf(initialPassword) }
  var confirm by rememberSaveable { mutableStateOf(initialPassword) }
  var include by rememberSaveable { mutableStateOf(initialInclude) }
  val tooShort = protect && password.length < MIN_BACKUP_PASSWORD_LENGTH
  val mismatch = protect && password != confirm
  ModernDialog(
      icon = Icons.Outlined.Lock,
      title = title,
      subtitle =
          if (protect) "The file will be encrypted, with app passwords included. You'll need this password to import it."
          else "The file will be plain JSON that anyone will be able to read.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons("Cancel", onDismiss, confirmLabel, confirmEnabled = !tooShort && !mismatch) {
          if (protect) onConfirm(password, false) else onConfirm("", include)
        }
      },
  ) {
    ToggleLine("Protect with a password", protect) { protect = it }
    if (protect) {
      // Errors appear once something is typed, on the field itself.
      val shortShown = tooShort && password.isNotEmpty()
      val mismatchShown = mismatch && confirm.isNotEmpty()
      PasswordField(
          password,
          { password = it },
          "Password",
          isError = shortShown,
          supportingText =
              if (shortShown) "At least $MIN_BACKUP_PASSWORD_LENGTH characters."
              else "Keep it somewhere safe: a forgotten password can't be recovered.",
      )
      PasswordField(
          confirm,
          { confirm = it },
          "Repeat password",
          isError = mismatchShown,
          supportingText = if (mismatchShown) "The passwords don't match." else null,
      )
    } else {
      ToggleLine("Include app passwords", include) { include = it }
      Banner(
          BannerTone.WARN,
          if (include) "App passwords will be readable" else "App passwords will be left out",
          if (include)
              "Anyone who opens this file will be able to sign in to your email accounts. Only do this at your " +
                  "own risk, and keep the file somewhere safe."
          else "After an import, you'll have to enter each account's app password again. Including them is risky.",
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
  var password by rememberSaveable { mutableStateOf("") }
  var busy by remember(error) { mutableStateOf(false) }
  // The error belongs to the password that was tried; typing a new one clears it.
  var shownError by remember(error) { mutableStateOf(error) }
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
    PasswordField(
        password,
        {
          password = it
          shownError = null
        },
        "Password",
        isError = shownError != null,
        supportingText = shownError,
    )
  }
}

@Composable
private fun ImportPreviewDialog(
    contents: BackupContents,
    currentCount: Int,
    hasBackupSettings: Boolean,
    onDismiss: () -> Unit,
    onImport: (replace: Boolean) -> Unit,
) {
  var replace by rememberSaveable { mutableStateOf(currentCount == 0) }
  var confirmReplace by rememberSaveable { mutableStateOf(false) }
  // What this phone would lose: its forwards and, when the file has them, its backup settings.
  val replacesForwards = replace && currentCount > 0
  val replacesBackup = replace && hasBackupSettings && contents.autoBackup != null
  val losses =
      listOfNotNull(
          if (replacesForwards) "your $currentCount current ${if (currentCount == 1) "forward" else "forwards"}" else null,
          if (replacesBackup) "your automatic backup settings" else null,
      )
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
      actions = {
        DialogButtons("Cancel", onDismiss, if (losses.isEmpty()) "Import" else "Replace") {
          if (losses.isEmpty()) onImport(replace) else confirmReplace = true
        }
      },
  ) {
    if (!contents.includesAppPasswords) {
      Banner(
          BannerTone.NEUTRAL,
          "No app passwords in this file",
          "Accounts already on this phone will keep theirs. Others will show as Incomplete until you enter one.",
      )
    }
    if (currentCount > 0) {
      ChoiceLine("Add to my forwards", "Keep the $currentCount you have now", !replace) { replace = false }
      ChoiceLine("Replace my forwards", "Your $currentCount current forwards will be removed", replace, warn = true) {
        replace = true
      }
    }
    if (losses.isNotEmpty()) {
      Banner(
          BannerTone.WARN,
          "Current settings will be replaced",
          "Importing will remove " + losses.joinToString(" and ") + ". This cannot be undone.",
      )
    }
  }
  if (confirmReplace) {
    ConfirmDialog(
        title = "Replace current settings?",
        text =
            "Importing this backup will remove " + losses.joinToString(" and ") +
                ". Export them first if you may need them again.",
        confirmLabel = "Replace",
        onConfirm = { onImport(replace) },
        onDismiss = { confirmReplace = false },
    )
  }
}

@Composable
private fun ChoiceLine(title: String, text: String, selected: Boolean, warn: Boolean = false, onClick: () -> Unit) {
  ListItem(
      modifier = Modifier.clickable(onClick = onClick),
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = {
        if (warn && selected) ErrorText(text) else Text(text)
      },
      trailingContent = { RadioButton(selected = selected, onClick = null) },
  )
}
