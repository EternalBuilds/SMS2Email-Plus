package io.github.sms2email.sms2email.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.TextCondition
import io.github.sms2email.sms2email.send.FilterList
import io.github.sms2email.sms2email.send.SmsEvent
import io.github.sms2email.sms2email.send.Span
import io.github.sms2email.sms2email.send.acceptsInput
import io.github.sms2email.sms2email.send.activeExcludeCount
import io.github.sms2email.sms2email.send.activeIncludeCount
import io.github.sms2email.sms2email.send.cleanValues
import io.github.sms2email.sms2email.send.cleaned
import io.github.sms2email.sms2email.send.conditionCount
import io.github.sms2email.sms2email.send.describeRule
import io.github.sms2email.sms2email.send.evaluateFilters
import io.github.sms2email.sms2email.send.isUsable
import io.github.sms2email.sms2email.send.regexError
import io.github.eternalbuilds.kit.ui.Banner
import io.github.eternalbuilds.kit.ui.BannerTone
import io.github.eternalbuilds.kit.ui.Chevron
import io.github.eternalbuilds.kit.ui.Footer
import io.github.eternalbuilds.kit.ui.RowDivider
import io.github.eternalbuilds.kit.ui.SectionCard
import io.github.eternalbuilds.kit.ui.pageBackground
import io.github.eternalbuilds.kit.ui.transparentListItem

// ---------------------------------------------------------------------------------------------
// Filters: a row in "Which SMS", the Filters page with its Include and Exclude lists, the rule
// editor and the test dialog. The page and the editor are full-screen dialogs, so they work the
// same in the add-forward journey (a draft) and on a saved forward.
// ---------------------------------------------------------------------------------------------

@Composable
internal fun FiltersRow(filters: MessageFilters, onClick: () -> Unit) {
  ListItem(
      modifier = Modifier.clickable(onClick = onClick),
      colors = transparentListItem(),
      headlineContent = { Text("Filters") },
      supportingContent = { Text(filtersSummary(filters)) },
      trailingContent = { Chevron() },
  )
}

internal fun filtersSummary(filters: MessageFilters): String {
  val include = filters.activeIncludeCount()
  val exclude = filters.activeExcludeCount()
  if (include == 0 && exclude == 0) return "All messages"
  return listOfNotNull(
          include.takeIf { it > 0 }?.let { "$it include ${if (it == 1) "rule" else "rules"}" },
          exclude.takeIf { it > 0 }?.let { "$it exclude ${if (it == 1) "rule" else "rules"}" },
      )
      .joinToString(" · ")
}

private fun simName(slot: Int) = "SIM ${slot + 1}"

private fun FilterList.title() = if (this == FilterList.INCLUDE) "Include" else "Exclude"

private fun FilterList.meaning() =
    if (this == FilterList.INCLUDE) "(only forward if)" else "(never forward if)"

@Composable
private fun spansText(spans: List<Span>): AnnotatedString {
  val accent = MaterialTheme.colorScheme.primary
  return buildAnnotatedString {
    spans.forEach { span ->
      when {
        span.connector ->
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = accent)) { append(span.text) }
        span.emphasis -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) }
        else -> append(span.text)
      }
    }
  }
}

/** A result with a green tick or a red cross, for the filter test and the PGP check. */
@Composable
internal fun ResultBox(ok: Boolean, title: String, text: String?) {
  val dark = isSystemInDarkTheme()
  val (bg, fg) =
      if (ok) {
        if (dark) Color(0xFF173D28) to Color(0xFFA6E9C0) else Color(0xFFDDF3E4) to Color(0xFF1E7A43)
      } else {
        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
      }
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
  ) {
    Row(
        modifier = Modifier.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          if (ok) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
          contentDescription = if (ok) "Passed" else "Failed",
          modifier = Modifier.size(28.dp),
      )
      Spacer(Modifier.size(12.dp))
      Column {
        Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
      }
    }
  }
}

private data class Editing(val list: FilterList, val index: Int?, val rule: FilterRule)

/** Keeps an open rule editor, and what is in it, when the screen is recreated. */
private val EditingSaver =
    Saver<Editing?, String>(
        save = { e -> e?.let { "${it.list.name}|${it.index ?: -1}|" + RuleSaver.run { save(it.rule) } } ?: "" },
        restore = { text ->
          if (text.isEmpty()) null
          else {
            val (list, index, rule) = text.split('|', limit = 3)
            Editing(FilterList.valueOf(list), index.toInt().takeIf { it >= 0 }, RuleSaver.restore(rule)!!)
          }
        },
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FiltersPage(
    filters: MessageFilters,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
    onChange: (MessageFilters) -> Unit,
    onClose: () -> Unit,
) {
  var editing by rememberSaveable(stateSaver = EditingSaver) { mutableStateOf<Editing?>(null) }
  var testing by rememberSaveable { mutableStateOf(false) }

  fun rules(list: FilterList) = if (list == FilterList.INCLUDE) filters.include else filters.exclude

  fun setRules(list: FilterList, rules: List<FilterRule>) =
      onChange(
          if (list == FilterList.INCLUDE) filters.copy(include = rules) else filters.copy(exclude = rules))

  Dialog(
      onDismissRequest = onClose,
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = { Text("Filters") },
              navigationIcon = {
                IconButton(onClick = onClose) {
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
                      .padding(horizontal = 16.dp, vertical = 12.dp),
          ) {
            FilledTonalButton(
                onClick = { testing = true },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
              Text("Test a message")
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
        if (filters.include.isNotEmpty() && filters.activeIncludeCount() == 0) {
          Spacer(Modifier.height(8.dp))
          Banner(
              BannerTone.WARN,
              "All Include rules are off",
              "So every message is forwarded, unless an Exclude rule matches.",
          )
        }

        listOf(FilterList.INCLUDE, FilterList.EXCLUDE).forEach { list ->
          // Same style as the app's other section headers (Privacy, Which SMS).
          Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
          ) {
            Text(
                list.title(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                list.meaning(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          SectionCard {
            val rules = rules(list)
            rules.forEachIndexed { index, rule ->
              ListItem(
                  modifier = Modifier.clickable { editing = Editing(list, index, rule) },
                  colors = transparentListItem(),
                  overlineContent = {
                    Text("Rule ${index + 1}", modifier = Modifier.padding(bottom = 6.dp))
                  },
                  headlineContent = {
                    Text(
                        spansText(describeRule(rule, ::simName)),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color =
                            if (rule.enabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  supportingContent =
                      if (!rule.enabled) {
                        { Text("Off", style = MaterialTheme.typography.bodySmall) }
                      } else null,
                  trailingContent = {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { on ->
                          setRules(list, rules.mapIndexed { i, r -> if (i == index) r.copy(enabled = on) else r })
                        },
                    )
                  },
              )
              RowDivider()
            }
            TextButton(
                onClick = { editing = Editing(list, null, FilterRule()) },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text("Add rule")
            }
          }
        }
      }
    }
  }

  if (testing) {
    TestMessageDialog(filters, availableSims, forwardInputs, onDismiss = { testing = false })
  }

  editing?.let { current ->
    RuleEditor(
        initial = current.rule,
        isNew = current.index == null,
        availableSims = availableSims,
        forwardInputs = forwardInputs,
        onDismiss = { editing = null },
        onSave = { saved ->
          val rules = rules(current.list)
          setRules(
              current.list,
              if (current.index == null) rules + saved
              else rules.mapIndexed { i, r -> if (i == current.index) saved else r })
          editing = null
        },
        onDelete = {
          setRules(current.list, rules(current.list).filterIndexed { i, _ -> i != current.index })
          editing = null
        },
    )
  }
}

// ---------------------------------------------------------------------------------------------
// Test a message
// ---------------------------------------------------------------------------------------------

private data class TestOutcome(val forward: Boolean, val reason: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TestMessageDialog(
    filters: MessageFilters,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
    onDismiss: () -> Unit,
) {
  var sender by rememberSaveable { mutableStateOf("") }
  var body by rememberSaveable { mutableStateOf("") }
  var slot by rememberSaveable { mutableStateOf(availableSims.firstOrNull()?.slotIndex ?: 0) }
  // Cleared on every edit, so a result always belongs to what is in the boxes.
  var outcome by remember { mutableStateOf<TestOutcome?>(null) }

  ModernDialog(
      icon = Icons.Outlined.Sms,
      title = "Test a message",
      subtitle = "Check whether an SMS would be forwarded. Nothing will be sent.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons(
            dismissLabel = "Close",
            onDismiss = onDismiss,
            confirmLabel = "Test",
        ) {
          outcome = testOutcome(filters, forwardInputs, SmsEvent.create(sender, body, slotIndex = slot))
        }
      },
  ) {
    OutlinedTextField(
        value = sender,
        onValueChange = {
          sender = it
          outcome = null
        },
        label = { Text("Sender") },
        placeholder = { Text("VM-HDFCBK or +91 98765 43210") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = body,
        onValueChange = {
          body = it
          outcome = null
        },
        label = { Text("Message") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    if (availableSims.size >= 2) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        availableSims.forEach { sim ->
          FilterChip(
              selected = slot == sim.slotIndex,
              onClick = {
                slot = sim.slotIndex
                outcome = null
              },
              label = { Text(simName(sim.slotIndex)) },
          )
        }
      }
    }
    outcome?.let {
      ResultBox(it.forward, if (it.forward) "Will be forwarded" else "Will be skipped", it.reason)
    }
  }
}

private fun testOutcome(
    filters: MessageFilters,
    forwardInputs: List<SimInput>,
    event: SmsEvent,
): TestOutcome {
  if (!acceptsInput(forwardInputs, event))
      return TestOutcome(false, "${simName(event.slotIndex ?: 0)} is turned off for this forward.")
  val decision = evaluateFilters(filters, event)
  val rule = decision.ruleIndex?.let { "rule ${it + 1}" }
  return TestOutcome(
      decision.forward,
      when {
        decision.list == FilterList.EXCLUDE -> "It matches Exclude $rule."
        decision.list == FilterList.INCLUDE && decision.forward -> "It matches Include $rule."
        decision.list == FilterList.INCLUDE -> "It matches no Include rule."
        else -> "No rule stops it."
      },
  )
}

// ---------------------------------------------------------------------------------------------
// Rule editor
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditor(
    initial: FilterRule,
    isNew: Boolean,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
    onDismiss: () -> Unit,
    onSave: (FilterRule) -> Unit,
    onDelete: () -> Unit,
) {
  var sender by rememberSaveable(stateSaver = OptionalConditionSaver) { mutableStateOf(initial.sender) }
  var body by rememberSaveable(stateSaver = OptionalConditionSaver) { mutableStateOf(initial.body) }
  var sims by rememberSaveable(stateSaver = OptionalSlotsSaver) { mutableStateOf(initial.simSlots) }
  // Text typed but not yet added as a value is still saved, so nothing typed is lost.
  var senderPending by rememberSaveable { mutableStateOf("") }
  var bodyPending by rememberSaveable { mutableStateOf("") }
  var confirmDelete by rememberSaveable { mutableStateOf(false) }

  fun TextCondition?.withPending(pending: String) =
      this?.copy(values = values + pending)?.cleaned()

  val draft =
      initial.copy(
          sender = sender.withPending(senderPending),
          body = body.withPending(bodyPending),
          simSlots = sims,
      )
  val problems = buildList {
    if (draft.sender != null && !draft.sender.isUsable()) add("Add a sender value, or turn Sender off.")
    if (draft.body != null && !draft.body.isUsable()) add("Add a message value, or turn Message off.")
    if (draft.simSlots != null && draft.simSlots.isEmpty()) add("Pick a SIM, or turn SIM off.")
    if (draft.conditionCount() == 0 && isEmpty()) add("Turn on at least one condition.")
    listOfNotNull(draft.sender, draft.body)
        .filter { it.matchType == MatchType.REGEX }
        .flatMap { it.values }
        .firstNotNullOfOrNull { regexError(it) }
        ?.let { add(it) }
  }
  val simChoices =
      (availableSims.map { it.slotIndex } + initial.simSlots.orEmpty()).distinct().sorted()
  // SIMs the forward's own SIM cards choice turns off; marked in the list below.
  val offSims = forwardInputs.filter { !it.enabled }.map { it.slotIndex }.toSet()

  Dialog(
      onDismissRequest = onDismiss,
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = { Text(if (isNew) "Add rule" else "Edit rule") },
              navigationIcon = {
                IconButton(onClick = onDismiss) {
                  Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Cancel")
                }
              },
              actions = {
                if (!isNew) {
                  TextButton(onClick = { confirmDelete = true }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                  }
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
          ) {
            Button(
                onClick = { onSave(draft) },
                enabled = problems.isEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
              Text("Save")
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
                  .padding(top = 8.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ConditionCard(
            title = "Sender",
            condition = sender,
            pending = senderPending,
            onPendingChange = { senderPending = it },
            onChange = { sender = it },
        )
        ConditionCard(
            title = "Message",
            condition = body,
            pending = bodyPending,
            onPendingChange = { bodyPending = it },
            onChange = { body = it },
        )
        SectionCard {
          CardTitleRow(
              title = "SIM",
              on = sims != null,
              onToggle = { on -> sims = if (on) emptyList() else null },
          )
          sims?.let { selected ->
            if (simChoices.isEmpty()) {
              Text(
                  "No SIM detected. Allow SIM access on the forward page.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
              )
            }
            simChoices.forEach { slot ->
              RowDivider()
              val label =
                  (availableSims.firstOrNull { it.slotIndex == slot }?.label ?: "Not detected") +
                      if (slot in offSims) " · turned off for this forward" else ""
              ListItem(
                  modifier =
                      Modifier.clickable {
                        sims = if (slot in selected) selected - slot else selected + slot
                      },
                  colors = transparentListItem(),
                  headlineContent = { Text(simName(slot)) },
                  supportingContent = { Text(label) },
                  trailingContent = { Checkbox(checked = slot in selected, onCheckedChange = null) },
              )
            }
          }
        }

        if (draft.conditionCount() > 0) {
          SectionCard {
            Column(modifier = Modifier.padding(16.dp)) {
              Text(
                  "This rule means",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
              )
              Spacer(Modifier.height(6.dp))
              Text(spansText(describeRule(draft, ::simName)), style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
        // One footer for how matching works, instead of a hint on each card.
        Footer(
            "Senders match without spaces, dashes or country codes like +91. Messages match " +
                "ignoring upper and lower case and extra spaces.",
            modifier = Modifier.padding(top = 0.dp),
        )
      }
    }
  }

  if (confirmDelete) {
    ConfirmDialog(
        title = "Delete this rule?",
        text = "It will be removed from this forward's filters.",
        confirmLabel = "Delete",
        onConfirm = onDelete,
        onDismiss = { confirmDelete = false },
    )
  }
}

/** A card's title with its switch. */
@Composable
private fun CardTitleRow(title: String, on: Boolean, onToggle: (Boolean) -> Unit) {
  ListItem(
      colors = transparentListItem(),
      headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
      trailingContent = { Switch(checked = on, onCheckedChange = onToggle) },
  )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ConditionCard(
    title: String,
    condition: TextCondition?,
    pending: String,
    onPendingChange: (String) -> Unit,
    onChange: (TextCondition?) -> Unit,
) {
  SectionCard {
    CardTitleRow(
        title = title,
        on = condition != null,
        onToggle = { on ->
          onPendingChange("")
          onChange(if (on) TextCondition() else null)
        },
    )
    if (condition != null) ConditionFields(condition, pending, onPendingChange, onChange)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionFields(
    condition: TextCondition,
    pending: String,
    onPendingChange: (String) -> Unit,
    onChange: (TextCondition?) -> Unit,
) {
  Column(
      modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    MatchTypeMenu(condition.matchType) { onChange(condition.copy(matchType = it)) }

    if (condition.values.isNotEmpty()) {
      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        condition.values.forEach { value ->
          InputChip(
              selected = false,
              onClick = { onChange(condition.copy(values = condition.values - value)) },
              label = { Text(value) },
              trailingIcon = {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Remove $value",
                    modifier = Modifier.size(InputChipDefaults.IconSize),
                )
              },
          )
        }
      }
    }

    val isRegex = condition.matchType == MatchType.REGEX
    val error = if (isRegex && pending.isNotBlank()) regexError(pending.trim()) else null
    val duplicate = condition.values.any { it.equals(pending.trim(), ignoreCase = true) }
    fun add() {
      if (pending.isBlank() || error != null) return
      if (!duplicate) onChange(condition.copy(values = condition.values + pending.trim()))
      onPendingChange("")
    }
    OutlinedTextField(
        value = pending,
        onValueChange = onPendingChange,
        label = { Text(if (isRegex) "Add a pattern" else "Add a value") },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
          IconButton(onClick = { add() }, enabled = pending.isNotBlank() && error == null) {
            Icon(Icons.Outlined.Add, contentDescription = "Add value")
          }
        },
        modifier = Modifier.fillMaxWidth(),
    )

    if (condition.cleanValues().size + (if (pending.isNotBlank()) 1 else 0) >= 2) {
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        listOf(false to "Any of these", true to "All of these").forEachIndexed { index, (all, label) ->
          SegmentedButton(
              selected = condition.matchAll == all,
              onClick = { onChange(condition.copy(matchAll = all)) },
              shape = SegmentedButtonDefaults.itemShape(index, 2),
          ) {
            Text(label)
          }
        }
      }
    }
  }
}

private fun MatchType.label() =
    when (this) {
      MatchType.STARTS_WITH -> "Starts with"
      MatchType.CONTAINS -> "Contains"
      MatchType.ENDS_WITH -> "Ends with"
      MatchType.IS_EXACTLY -> "Is exactly"
      MatchType.REGEX -> "Regex (Advanced)"
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchTypeMenu(value: MatchType, onSelect: (MatchType) -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
      expanded = expanded,
      onExpandedChange = { expanded = !expanded },
      modifier = Modifier.fillMaxWidth(),
  ) {
    OutlinedTextField(
        value = value.label(),
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text("Match") },
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        modifier =
            Modifier.menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth(),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      MatchType.entries.forEach { type ->
        DropdownMenuItem(
            text = { Text(type.label()) },
            onClick = {
              expanded = false
              onSelect(type)
            },
        )
      }
    }
  }
}
