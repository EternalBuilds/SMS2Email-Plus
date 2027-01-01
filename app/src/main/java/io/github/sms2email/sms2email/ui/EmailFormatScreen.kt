package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.eternalbuilds.kit.ui.BottomActions
import io.github.eternalbuilds.kit.ui.CardControls
import io.github.eternalbuilds.kit.ui.ConfirmDialog
import io.github.eternalbuilds.kit.ui.ErrorText
import io.github.eternalbuilds.kit.ui.Footer
import io.github.eternalbuilds.kit.ui.FormatChip
import io.github.eternalbuilds.kit.ui.InsertChip
import io.github.eternalbuilds.kit.ui.InsertChipRow
import io.github.eternalbuilds.kit.ui.RowDivider
import io.github.eternalbuilds.kit.ui.SecondaryAction
import io.github.eternalbuilds.kit.ui.SectionCard
import io.github.eternalbuilds.kit.ui.SectionHeader
import io.github.eternalbuilds.kit.ui.insertAtCursor
import io.github.eternalbuilds.kit.ui.pageBackground
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.send.DATE_FORMATS
import io.github.sms2email.sms2email.send.EMAIL_VARIABLES
import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.send.EmailValues
import io.github.sms2email.sms2email.send.TIME_FORMATS
import io.github.sms2email.sms2email.send.phoneName
import io.github.sms2email.sms2email.send.renderEmail
import io.github.sms2email.sms2email.send.unknownVariables

// ---------------------------------------------------------------------------------------------
// A forward's email title and body, with the variable chips shared with AudioRecords' pattern
// editor, and a preview of a sample SMS. A full-screen dialog, like the filters page.
// ---------------------------------------------------------------------------------------------

/** The fields, so chips go to the one being edited. */
private enum class FormatField {
  TITLE,
  PGP_TITLE,
  BODY,
}

/**
 * Edits [format]. With [encrypted], there are two titles: the one anyone sees and the one
 * shown after decrypting. [otherForwards] is how many other forwards "Save for all forwards"
 * would change; with none, it isn't offered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EmailFormatPage(
    format: EmailFormat,
    encrypted: Boolean,
    forwardName: String,
    inputs: List<SimInput>,
    otherForwards: Int,
    onSave: (EmailFormat) -> Unit,
    onSaveForAll: (EmailFormat) -> Unit,
    onClose: () -> Unit,
) {
  var title by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(format.titleOrDefault)) }
  var pgpTitle by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(format.pgpTitleOrDefault)) }
  var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(format.bodyOrDefault)) }
  var focused by rememberSaveable { mutableStateOf(FormatField.BODY) }
  var confirmAll by rememberSaveable { mutableStateOf(false) }
  val edited = EmailFormat(title.text, pgpTitle.text, body.text)
  val unknown = unknownVariables(title.text + pgpTitle.text + body.text)
  val valid = unknown.isEmpty() && title.text.isNotBlank() && (!encrypted || pgpTitle.text.isNotBlank())
  val context = LocalContext.current
  val sample = remember(forwardName, inputs) { sampleValues(forwardName, inputs, phoneName(context)) }

  fun insert(text: String) {
    when (focused) {
      FormatField.TITLE -> title = title.insertAtCursor(text)
      FormatField.PGP_TITLE -> pgpTitle = pgpTitle.insertAtCursor(text)
      FormatField.BODY -> body = body.insertAtCursor(text)
    }
  }

  @Composable
  fun Chips(field: FormatField) {
    if (focused != field) return
    InsertChipRow {
      for (v in EMAIL_VARIABLES.filter { it != "date" && it != "time" }) {
        InsertChip(Icons.Outlined.DataObject, v) { insert("{$v}") }
      }
      FormatChip(Icons.Outlined.CalendarToday, "date", DATE_FORMATS, { renderEmail("{date:$it}", sample) }) { insert("{date:$it}") }
      FormatChip(Icons.Outlined.Schedule, "time", TIME_FORMATS, { renderEmail("{time:$it}", sample) }) { insert("{time:$it}") }
    }
  }

  Dialog(
      onDismissRequest = onClose,
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = { Text("Title and body") },
              navigationIcon = {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
              },
              colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
          )
        },
        bottomBar = {
          BottomActions {
            if (otherForwards > 0) {
              SecondaryAction("Save for all forwards", onClick = { confirmAll = true }, enabled = valid)
            }
            Button(
                onClick = {
                  onSave(edited.normalized())
                  onClose()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
              Text("Save")
            }
          }
        },
        containerColor = pageBackground(),
    ) { padding ->
      Column(
          Modifier.fillMaxSize()
              .padding(padding)
              .consumeWindowInsets(padding)
              .imePadding()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp)
              .padding(bottom = 16.dp),
      ) {
        SectionHeader("Title")
        SectionCard {
          CardControls {
            if (encrypted) {
              Column {
                FormatTextField(pgpTitle, { pgpTitle = it }, "Title anyone can see", singleLine = true) { focused = FormatField.PGP_TITLE }
                Chips(FormatField.PGP_TITLE)
              }
            }
            Column {
              FormatTextField(title, { title = it }, if (encrypted) "Title after decrypting" else "Title", singleLine = true) {
                focused = FormatField.TITLE
              }
              Chips(FormatField.TITLE)
            }
          }
        }
        if (encrypted) {
          Footer("The email is encrypted, but its outside title isn't. Keep codes and names out of it.")
        }

        SectionHeader("Body")
        SectionCard {
          CardControls {
            Column {
              FormatTextField(body, { body = it }, "Body", singleLine = false) { focused = FormatField.BODY }
              Chips(FormatField.BODY)
            }
          }
        }
        if (unknown.isNotEmpty()) {
          ErrorText(
              "Unknown: " + unknown.joinToString(", ") { "{$it}" } + ". Use the chips to add a variable.",
              Modifier.padding(start = 16.dp, end = 16.dp),
          )
        }
        Footer("A line whose variables are all empty is left out, such as SIM when Android doesn't say which SIM.")

        SectionHeader("Preview")
        SectionCard {
          CardControls {
            if (encrypted) PreviewPart("Before decrypting", oneLine(renderEmail(pgpTitle.text, sample)))
            PreviewPart(if (encrypted) "After decrypting" else "Title", oneLine(renderEmail(title.text, sample)))
            RowDivider()
            PreviewPart("Body", renderEmail(body.text, sample))
          }
        }
        Footer("A made-up SMS, received now.")

        if (!edited.isDefault) {
          TextButton(
              onClick = {
                title = TextFieldValue(EmailFormat().titleOrDefault)
                pgpTitle = TextFieldValue(EmailFormat().pgpTitleOrDefault)
                body = TextFieldValue(EmailFormat().bodyOrDefault)
              },
              modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          ) {
            Text("Use the default title and body")
          }
        }
      }
    }
    if (confirmAll) {
      ConfirmDialog(
          title = "Save for all forwards?",
          text =
              if (otherForwards == 1) "The other forward's title and body will be replaced with these."
              else "The title and body of the other $otherForwards forwards will be replaced with these.",
          confirmLabel = "Save for all",
          onConfirm = {
            onSaveForAll(edited.normalized())
            onClose()
          },
          onDismiss = { confirmAll = false },
      )
    }
  }
}

@Composable
private fun FormatTextField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    label: String,
    singleLine: Boolean,
    onFocus: () -> Unit,
) {
  OutlinedTextField(
      value = value,
      onValueChange = onChange,
      label = { Text(label) },
      singleLine = singleLine,
      minLines = if (singleLine) 1 else 5,
      modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
  )
}

@Composable
private fun PreviewPart(label: String, text: String) {
  Column {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SelectionContainer { Text(text.ifEmpty { " " }, style = MaterialTheme.typography.bodyMedium) }
  }
}

private fun oneLine(text: String) = text.replace(Regex("\\s*\\n\\s*"), " ").trim()

/** A bank OTP on the forward's first SIM, received now. */
private fun sampleValues(forwardName: String, inputs: List<SimInput>, phone: String): EmailValues {
  val sim = inputs.firstOrNull()
  return EmailValues(
      sender = "HDFCBK",
      message = "482913 is your OTP for a payment of Rs 2,499. Do not share it with anyone.",
      receivedAt = System.currentTimeMillis(),
      sim = "SIM ${(sim?.slotIndex ?: 0) + 1}",
      carrier = sim?.label?.takeUnless { it.isBlank() || it == "SIM ${sim.slotIndex + 1}" } ?: "T-Mobile",
      forward = forwardName,
      phone = phone,
  )
}

/** The line under the row that opens [EmailFormatPage]: "Default", or the title as written. */
internal fun formatSummary(format: EmailFormat): String = if (format.isDefault) "Default" else format.titleOrDefault

