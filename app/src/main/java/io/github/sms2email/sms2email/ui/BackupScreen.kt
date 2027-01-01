package io.github.sms2email.sms2email.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import io.github.sms2email.sms2email.backup.ImportFollowUp
import androidx.compose.material.icons.outlined.Info
import io.github.sms2email.sms2email.AboutActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sms2email.sms2email.ui.state.BackupViewModel
import io.github.sms2email.sms2email.ui.state.ImportStep
import io.github.sms2email.sms2email.ui.state.settings
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.backup.MIN_BACKUP_PASSWORD_LENGTH
import io.github.sms2email.sms2email.backup.backupFileName
import io.github.sms2email.sms2email.preferences.BackupSettings
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import io.github.eternalbuilds.kit.ui.Footer
import io.github.eternalbuilds.kit.ui.formatShortDateTime
import io.github.eternalbuilds.kit.ui.AboutSection
import io.github.eternalbuilds.kit.ui.Banner
import io.github.eternalbuilds.kit.ui.BannerTone
import io.github.eternalbuilds.kit.ui.Chevron
import io.github.eternalbuilds.kit.ui.ErrorText
import io.github.eternalbuilds.kit.ui.RowDivider
import io.github.eternalbuilds.kit.ui.SectionCard
import io.github.eternalbuilds.kit.ui.SectionHeader
import io.github.eternalbuilds.kit.ui.pageBackground
import io.github.eternalbuilds.kit.ui.transparentListItem
import io.github.eternalbuilds.kit.ui.ConfirmDialog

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
internal fun SettingsPage(onOpenBackup: () -> Unit, onOpenLogSettings: () -> Unit, onBack: () -> Unit) {
  val context = LocalContext.current
  SubPage("Settings", onBack) {
    SectionHeader("Data")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable(onClick = onOpenBackup),
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Backup, contentDescription = null) },
          headlineContent = { Text("Backup & restore") },
          supportingContent = { Text("Export, import, automatic backup") },
          trailingContent = { Chevron() },
      )
      RowDivider()
      ListItem(
          modifier = Modifier.clickable(onClick = onOpenLogSettings),
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
          headlineContent = { Text("SMS log") },
          supportingContent = { Text("Which SMS to keep, and how long") },
          trailingContent = { Chevron() },
      )
    }
    // The same About group as every EternalBuilds app: version, source code and licenses.
    AboutSection("SMS2Email+", "https://github.com/EternalBuilds/SMS2Email-Plus") {
      context.startActivity(Intent(context, AboutActivity::class.java))
    }
  }
}

/** "Last backup 29 Dec, 11:14 PM · OK", and whether it failed; null before the first one. */
private fun lastBackupText(context: Context, b: BackupSettings): Pair<String, Boolean>? {
  if (b.lastRunAt == 0L) return null
  // The kit's short form, the same in every EternalBuilds app.
  val time = formatShortDateTime(context, LocalDateTime.ofInstant(Instant.ofEpochMilli(b.lastRunAt), ZoneId.systemDefault()))
  return if (b.lastOk) "Last backup $time · OK" to false
  else "Last backup $time · Failed: ${b.lastMessage}" to true
}


@Composable
internal fun BackupPage(onOpenSetup: () -> Unit, onBack: () -> Unit) {
  val vm: BackupViewModel = viewModel { BackupViewModel(settings) }
  val config = vm.config.collectAsStateWithLifecycle().value ?: return
  val importStep by vm.importStep.collectAsStateWithLifecycle()
  val importError by vm.importError.collectAsStateWithLifecycle()
  val imported by vm.imported.collectAsStateWithLifecycle()
  ShowMessages(vm)
  val backup = config.backup
  var exporting by rememberSaveable { mutableStateOf(false) }

  val saveFile =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        vm.saveExport(uri)
      }
  val openFile =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> vm.openImport(uri) }
  fun pickImport() = openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))

  SubPage("Backup & restore", onBack) {
    SectionHeader("Export")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { exporting = true },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileUpload, contentDescription = null) },
          headlineContent = { Text("Export now") },
          supportingContent = { Text("Save all settings to a file") },
          trailingContent = { Chevron() },
      )
    }

    SectionHeader("Import")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable { pickImport() },
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
          headlineContent = { Text("Import from file") },
          supportingContent = { Text("Restore from a backup file") },
          trailingContent = { Chevron() },
      )
    }
    Footer("Adds to or replaces your forwards and settings.")

    SectionHeader("Automatic backup")
    SectionCard {
      ListItem(
          modifier = Modifier.clickable(onClick = onOpenSetup),
          colors = transparentListItem(),
          leadingContent = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
          headlineContent = { Text("Automatic backup") },
          supportingContent = {
            val last = lastBackupText(LocalContext.current, backup)
            val text = last?.first ?: if (backup.enabled) "No backup yet" else "Off"
            if (last?.second == true) ErrorText(text) else Text(text)
          },
          trailingContent = {
            // Turning it on opens the setup page; it is only switched on once everything is set.
            Switch(
                checked = backup.enabled,
                onCheckedChange = { on ->
                  if (on) onOpenSetup() else vm.changeBackup { it.copy(enabled = false) }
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
          TextButton(onClick = onOpenSetup) { Text("Change settings") }
          TextButton(onClick = vm::backUpNow) { Text("Back up now") }
        }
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
    ) { password, include, messages ->
      exporting = false
      vm.prepareExport(password, include, messages)
      saveFile.launch(backupFileName(LocalDateTime.now()))
    }
  }
  importError?.let { message ->
    ModernDialog(
        icon = Icons.Outlined.FileDownload,
        title = "Import",
        subtitle = null,
        onDismiss = vm::importErrorShown,
        actions = {
          DialogButtons("Close", vm::importErrorShown, "Try another file") {
            vm.importErrorShown()
            pickImport()
          }
        },
    ) {
      ResultBox(false, "Cannot import this file", message)
    }
  }
  when (val step = importStep) {
    is ImportStep.NeedsPassword -> UnlockDialog(step.error, onDismiss = vm::cancelImport, onUnlock = vm::unlock)
    is ImportStep.Preview ->
        ImportPreviewDialog(
            step.contents,
            config.emails.size,
            hasBackupSettings = backup.enabled || backup.folderUri.isNotBlank(),
            onDismiss = vm::cancelImport,
            onImport = vm::import,
        )
    null -> {}
  }
  imported?.let { result ->
    ImportDoneDialog(
        count = result.count,
        todo = result.followUp,
        onDismiss = vm::importResultShown,
        onFixBackup = {
          vm.importResultShown()
          onOpenSetup()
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
    onConfirm: (password: String, includeAppPasswords: Boolean, includeMessages: Boolean) -> Unit,
) {
  var protect by rememberSaveable { mutableStateOf(initialPassword.isNotEmpty() || !initialInclude) }
  var password by rememberSaveable { mutableStateOf(initialPassword) }
  var confirm by rememberSaveable { mutableStateOf(initialPassword) }
  var include by rememberSaveable { mutableStateOf(initialInclude) }
  var messages by rememberSaveable { mutableStateOf(false) }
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
          if (protect) onConfirm(password, false, messages) else onConfirm("", include, messages)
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
    MessagesLine(messages, protected = protect) { messages = it }
  }
}

/**
 * Include message log, off by default. Like app passwords, SMS in a file without a password can
 * be read by anyone who has the file, so turning it on there shows a warning.
 */
@Composable
internal fun MessagesLine(
    checked: Boolean,
    protected: Boolean,
    /** Space around the warning, for use inside a card. */
    warningPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onChange: (Boolean) -> Unit,
) {
  ListItem(
      modifier = Modifier.clickable { onChange(!checked) },
      colors = transparentListItem(),
      headlineContent = { Text("Include SMS log") },
      supportingContent = {
        Text(
            when {
              !checked -> "Logged SMS are left out"
              protected -> "Encrypted with the backup"
              else -> "Readable by anyone with the file"
            })
      },
      trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
  )
  if (checked && !protected) {
    Banner(
        BannerTone.WARN,
        "SMS will be readable",
        "Verification codes and bank messages in the SMS log can be read by anyone who opens this file. Add a password to keep them safe.",
        modifier = Modifier.padding(start = warningPadding, end = warningPadding, bottom = warningPadding),
    )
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
  val context = LocalContext.current
  val made =
      runCatching { formatShortDateTime(context, LocalDateTime.ofInstant(Instant.parse(contents.createdAt), ZoneId.systemDefault())) }.getOrNull()
  val n = contents.forwards.size
  ModernDialog(
      icon = Icons.Outlined.FileDownload,
      title = "Import backup",
      subtitle =
          listOfNotNull(
                  made?.let { "Saved $it." },
                  "$n ${if (n == 1) "forward" else "forwards"}, ${contents.accountCount} " +
                      (if (contents.accountCount == 1) "account" else "accounts") +
                      (if (contents.messages.isEmpty()) "." else ", ${contents.messages.size} logged SMS."),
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
