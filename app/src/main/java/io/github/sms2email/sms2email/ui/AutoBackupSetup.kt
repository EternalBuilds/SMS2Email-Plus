package io.github.sms2email.sms2email.ui

import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sms2email.sms2email.backup.MIN_BACKUP_PASSWORD_LENGTH
import io.github.sms2email.sms2email.backup.canWriteFolder
import io.github.sms2email.sms2email.backup.dayName
import io.github.sms2email.sms2email.backup.folderLabel
import io.github.sms2email.sms2email.backup.formatTime12
import io.github.sms2email.sms2email.preferences.BackupFrequency
import io.github.sms2email.sms2email.preferences.BackupSettings

const val MAX_BACKUP_KEEP = 999

/**
 * The setup page for automatic backups, shown when the user turns them on (and to change them).
 * Nothing is switched on until every option is valid; "Enable" names what is missing, and asks
 * once more when the backups would leave out app passwords or keep them readable.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AutoBackupSetup(
    initial: BackupSettings,
    editing: Boolean,
    onDismiss: () -> Unit,
    onEnable: (BackupSettings) -> Unit,
) {
  val context = LocalContext.current
  var frequency by rememberSaveable { mutableStateOf(initial.frequency) }
  var dayOfWeek by rememberSaveable { mutableStateOf(initial.dayOfWeek) }
  var dayOfMonth by rememberSaveable { mutableStateOf(initial.dayOfMonth) }
  var hour by rememberSaveable { mutableStateOf(initial.hour) }
  var minute by rememberSaveable { mutableStateOf(initial.minute) }
  var folder by rememberSaveable { mutableStateOf(initial.folderUri) }
  // Changing existing backups shows what they use now; a first setup suggests a password.
  var protect by rememberSaveable {
    mutableStateOf(if (editing) initial.password.isNotEmpty() else initial.password.isNotEmpty() || !initial.includeAppPasswords)
  }
  var password by rememberSaveable { mutableStateOf(initial.password) }
  var confirm by rememberSaveable { mutableStateOf(initial.password) }
  var include by rememberSaveable { mutableStateOf(initial.includeAppPasswords) }
  var keepText by rememberSaveable { mutableStateOf(initial.keepCount.toString()) }
  // Folder access is state: read once, then updated by the picker's result, the event that
  // changes it. Android grants it outside the app, so it is not derived from the folder text.
  var folderWritable by remember { mutableStateOf(canWriteFolder(context, initial.folderUri)) }
  // Errors are shown only after the first try, so an empty form does not start out red.
  // ...except when the page is opened to fix a folder the app lost access to.
  var tried by rememberSaveable { mutableStateOf(initial.folderUri.isNotBlank() && !folderWritable) }
  var confirming by remember { mutableStateOf<Pair<String, String>?>(null) }

  val pickFolder =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
          context.contentResolver.takePersistableUriPermission(
              uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        folder = uri.toString()
        folderWritable = canWriteFolder(context, folder)
      }

  val keep = keepText.toIntOrNull()
  val folderError =
      when {
        folder.isBlank() -> "Choose a folder for the backups."
        !folderWritable -> "Allow access to this folder again."
        else -> null
      }
  val passwordError =
      when {
        !protect -> null
        password.length < MIN_BACKUP_PASSWORD_LENGTH -> "The password needs at least $MIN_BACKUP_PASSWORD_LENGTH characters."
        password != confirm -> "The two passwords do not match."
        else -> null
      }
  val keepError = if (keep == null || keep !in 1..MAX_BACKUP_KEEP) "Keep between 1 and $MAX_BACKUP_KEEP backups." else null
  val firstError = listOfNotNull(folderError, passwordError, keepError).firstOrNull()

  fun result() =
      initial.copy(
          frequency = frequency,
          dayOfWeek = dayOfWeek,
          dayOfMonth = dayOfMonth,
          hour = hour,
          minute = minute,
          folderUri = folder,
          password = if (protect) password else "",
          includeAppPasswords = !protect && include,
          keepCount = keep ?: initial.keepCount,
      )

  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = { Text("Automatic backup") },
              navigationIcon = {
                IconButton(onClick = onDismiss) {
                  Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
              },
              colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
          )
        },
        bottomBar = {
          Column(
              modifier =
                  Modifier.fillMaxWidth()
                      .navigationBarsPadding()
                      .imePadding()
                      .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
                // Password protection on but no valid password: nothing to enable yet.
                enabled = passwordError == null,
                onClick = {
                  tried = true
                  if (firstError != null) return@Button
                  when {
                    !protect && include ->
                        confirming =
                            "App passwords will be readable" to
                                "Anyone who opens these backup files will be able to sign in to your email accounts."
                    !protect ->
                        confirming =
                            "App passwords won't be backed up" to
                                "After a restore, you'll have to enter each account's app password " +
                                    "again. Add a password to include them safely."
                    else -> onEnable(result())
                  }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
              Text(if (editing) "Save" else "Enable")
            }
          }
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
                  .padding(bottom = 16.dp),
      ) {
        Text(
            "Backups will be saved to a folder on this phone. Android will run them around the " +
                "chosen time, sometimes a little later to save battery.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        SectionHeader("Schedule")
        SectionCard {
          Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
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
                      FilterChip(
                          selected = dayOfWeek == d,
                          onClick = { dayOfWeek = d },
                          label = { Text(dayName(d).take(3)) },
                      )
                    }
                  }
              BackupFrequency.MONTHLY -> DayOfMonthMenu(dayOfMonth) { dayOfMonth = it }
              BackupFrequency.DAILY -> {}
            }
          }
          RowDivider()
          ListItem(
              modifier =
                  Modifier.clickable {
                    // Android's own clock picker, in 12-hour mode.
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, false).show()
                  },
              colors = transparentListItem(),
              headlineContent = { Text("Time") },
              supportingContent = { Text(formatTime12(hour, minute)) },
              trailingContent = { Chevron() },
          )
        }

        SectionHeader("Folder")
        SectionCard {
          ListItem(
              modifier = Modifier.clickable { pickFolder.launch(null) },
              colors = transparentListItem(),
              headlineContent = { Text(if (folder.isBlank()) "Choose a folder" else folderLabel(folder)) },
              supportingContent = {
                Text(
                    if (tried && folderError != null) folderError else "Where the backup files will be saved",
                    color =
                        if (tried && folderError != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
              trailingContent = { Chevron() },
          )
        }

        SectionHeader("Password")
        SectionCard {
          ListItem(
              modifier = Modifier.clickable { protect = !protect },
              colors = transparentListItem(),
              headlineContent = { Text("Protect with a password") },
              supportingContent = {
                Text(if (protect) "Encrypted, with app passwords included" else "Plain JSON that anyone will be able to read")
              },
              trailingContent = { Switch(checked = protect, onCheckedChange = { protect = it }) },
          )
          Column(
              modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (protect) {
              // Errors use the text fields' own isError and supportingText, as Material recommends.
              val tooShort = password.isNotEmpty() && password.length < MIN_BACKUP_PASSWORD_LENGTH
              val mismatch = confirm.isNotEmpty() && confirm != password
              PasswordField(
                  password,
                  { password = it },
                  "Password",
                  isError = tooShort,
                  supportingText =
                      if (tooShort) "At least $MIN_BACKUP_PASSWORD_LENGTH characters."
                      else "You'll need it to import the backups. A forgotten password can't be recovered.",
              )
              PasswordField(
                  confirm,
                  { confirm = it },
                  "Repeat password",
                  isError = mismatch,
                  supportingText = if (mismatch) "The passwords don't match." else null,
              )
            } else {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Include app passwords", modifier = Modifier.weight(1f))
                Switch(checked = include, onCheckedChange = { include = it })
              }
              Banner(
                  BannerTone.WARN,
                  if (include) "App passwords will be readable" else "App passwords will be left out",
                  if (include)
                      "Anyone who opens these files will be able to sign in to your email accounts. Only at your own risk."
                  else "After a restore, you'll have to enter each account's app password again.",
              )
            }
          }
        }

        SectionHeader("Keep last")
        SectionCard {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              FilledTonalIconButton(
                  onClick = { keepText = ((keep ?: 2) - 1).coerceIn(1, MAX_BACKUP_KEEP).toString() }) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Fewer")
                  }
              Spacer(Modifier.size(12.dp))
              OutlinedTextField(
                  value = keepText,
                  onValueChange = { text -> keepText = text.filter { it.isDigit() }.take(3) },
                  singleLine = true,
                  isError = keepError != null,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
                  modifier = Modifier.width(96.dp),
              )
              Spacer(Modifier.size(12.dp))
              FilledTonalIconButton(
                  onClick = { keepText = ((keep ?: 1) + 1).coerceIn(1, MAX_BACKUP_KEEP).toString() }) {
                    Icon(Icons.Outlined.Add, contentDescription = "More")
                  }
              Spacer(Modifier.size(12.dp))
              Text(if (keep == 1) "backup" else "backups")
            }
            Text(
                keepError ?: "Older automatic backups in the folder will be deleted. Other files won't be touched.",
                style = MaterialTheme.typography.bodySmall,
                color = if (keepError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
          }
        }
      }
    }
  }

  confirming?.let { (title, text) ->
    ConfirmDialog(
        title = title,
        text = text,
        confirmLabel = if (editing) "Save anyway" else "Enable anyway",
        onConfirm = { onEnable(result()) },
        onDismiss = { confirming = null },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayOfMonthMenu(day: Int, onSelect: (Int) -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
    OutlinedTextField(
        value = "Day $day",
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text("Day of the month") },
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        modifier =
            Modifier.menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth(),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      (1..28).forEach { d ->
        DropdownMenuItem(
            text = { Text("Day $d") },
            onClick = {
              expanded = false
              onSelect(d)
            },
        )
      }
    }
  }
}
