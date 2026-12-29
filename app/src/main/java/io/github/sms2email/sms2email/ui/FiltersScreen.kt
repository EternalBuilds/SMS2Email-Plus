package io.github.sms2email.sms2email.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import io.github.sms2email.sms2email.send.OTP_KEYWORDS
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
import io.github.sms2email.sms2email.send.isActive
import io.github.sms2email.sms2email.send.isUsable
import io.github.sms2email.sms2email.send.otpPresetRule
import io.github.sms2email.sms2email.send.regexError

// ---------------------------------------------------------------------------------------------
// Filters: a row in "Which SMS", the Filters page with its two lists and tester, and the rule
// editor. The page and the editor are full-screen dialogs, so they work the same in the
// add-forward journey (a draft) and on a saved forward.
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
  val onlyRule = filters.include.singleOrNull { it.isActive() }
  if (exclude == 0 && onlyRule != null && onlyRule.isOtpPreset()) return "Only OTP messages"
  return listOfNotNull(
          include.takeIf { it > 0 }?.let { "$it include ${if (it == 1) "rule" else "rules"}" },
          exclude.takeIf { it > 0 }?.let { "$it exclude ${if (it == 1) "rule" else "rules"}" },
      )
      .joinToString(" · ")
}

internal fun FilterRule.isOtpPreset() =
    sender == null && simSlots == null && body?.matchType == MatchType.CONTAINS_WORD &&
        body.cleanValues() == OTP_KEYWORDS && !body.matchAll

private fun simName(slot: Int) = "SIM ${slot + 1}"

private fun FilterList.title() = if (this == FilterList.INCLUDE) "Only forward if…" else "Never forward if…"

@Composable
private fun spansText(spans: List<Span>): AnnotatedString = buildAnnotatedString {
  spans.forEach { span ->
    when {
      span.connector ->
          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)) {
            append(span.text)
          }
      span.emphasis -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) }
      else -> append(span.text)
    }
  }
}

private data class Editing(val list: FilterList, val index: Int?, val rule: FilterRule)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FiltersPage(
    filters: MessageFilters,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
    onChange: (MessageFilters) -> Unit,
    onClose: () -> Unit,
) {
  var editing by remember { mutableStateOf<Editing?>(null) }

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
        containerColor = pageBackground(),
    ) { padding ->
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .padding(padding)
                  .consumeWindowInsets(padding)
                  .imePadding()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp)
                  .navigationBarsPadding()
                  .padding(bottom = 24.dp),
      ) {
        Text(
            "Choose which SMS this forward sends. If an SMS matches both lists, Never forward if wins.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
        if (filters.include.isNotEmpty() && filters.activeIncludeCount() == 0) {
          Spacer(Modifier.height(12.dp))
          Banner(
              BannerTone.WARN,
              "All \"Only forward if\" rules are off",
              "So every message is forwarded, unless a Never forward if… rule matches.",
          )
        }

        listOf(FilterList.INCLUDE, FilterList.EXCLUDE).forEach { list ->
          SectionHeader(list.title())
          Text(
              if (list == FilterList.INCLUDE)
                  "An SMS must match at least one rule. Leave empty to forward all messages."
              else "An SMS that matches any rule is skipped.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
          )
          SectionCard {
            val rules = rules(list)
            if (rules.isEmpty()) {
              ListItem(
                  colors = transparentListItem(),
                  headlineContent = {
                    Text(
                        "No rules",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
              )
            }
            rules.forEachIndexed { index, rule ->
              if (index > 0) RowDivider()
              ListItem(
                  modifier = Modifier.clickable { editing = Editing(list, index, rule) },
                  colors = transparentListItem(),
                  overlineContent = { Text("Rule ${index + 1}") },
                  headlineContent = {
                    Text(
                        if (rule.isOtpPreset()) AnnotatedString("OTP messages")
                        else spansText(describeRule(rule, ::simName)),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color =
                            if (rule.enabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  supportingContent =
                      when {
                        !rule.enabled -> {
                          { Text("Off") }
                        }
                        rule.isOtpPreset() -> {
                          { Text("Message has a word like OTP or verification code", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                        else -> null
                      },
                  trailingContent = {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { on ->
                          setRules(list, rules.mapIndexed { i, r -> if (i == index) r.copy(enabled = on) else r })
                        },
                    )
                  },
              )
            }
            RowDivider()
            Row(modifier = Modifier.padding(horizontal = 8.dp)) {
              TextButton(onClick = { editing = Editing(list, null, FilterRule()) }) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Add rule")
              }
              TextButton(onClick = { setRules(list, rules + otpPresetRule()) }) {
                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("OTP messages")
              }
            }
          }
        }

        SectionHeader("Try a message")
        FilterTester(filters, availableSims, forwardInputs)
      }
    }
  }

  editing?.let { current ->
    RuleEditor(
        list = current.list,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterTester(
    filters: MessageFilters,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
) {
  var sender by rememberSaveable { mutableStateOf("") }
  var body by rememberSaveable { mutableStateOf("") }
  var slot by rememberSaveable { mutableStateOf(availableSims.firstOrNull()?.slotIndex ?: 0) }
  SectionCard {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedTextField(
          value = sender,
          onValueChange = { sender = it },
          label = { Text("Sender") },
          placeholder = { Text("VM-HDFCBK or +91 98765 43210") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("Message") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
      )
      if (availableSims.size >= 2) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          availableSims.forEach { sim ->
            FilterChip(
                selected = slot == sim.slotIndex,
                onClick = { slot = sim.slotIndex },
                label = { Text("${simName(sim.slotIndex)} · ${sim.label}") },
            )
          }
        }
      }
      val result =
          if (sender.isBlank() && body.isBlank()) null
          else testResult(filters, forwardInputs, SmsEvent.create(sender, body, slotIndex = slot))
      if (result == null) {
        Text(
            "Type a sender or a message to see what this forward would do.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Banner(if (result.first) BannerTone.OK else BannerTone.WARN, if (result.first) "Forwarded" else "Skipped", result.second)
      }
    }
  }
}

private fun testResult(
    filters: MessageFilters,
    forwardInputs: List<SimInput>,
    event: SmsEvent,
): Pair<Boolean, String> {
  if (!acceptsInput(forwardInputs, event))
      return false to "${simName(event.slotIndex ?: 0)} is turned off for this forward in SIM cards."
  val decision = evaluateFilters(filters, event)
  val rule = decision.ruleIndex?.let { "rule ${it + 1}" }
  return decision.forward to
      when {
        decision.list == FilterList.EXCLUDE -> "It matches Never forward if… $rule."
        decision.list == FilterList.INCLUDE && decision.forward -> "It matches Only forward if… $rule."
        decision.list == FilterList.INCLUDE -> "It matches no Only forward if… rule."
        else -> "No rule stops it."
      }
}

// ---------------------------------------------------------------------------------------------
// Rule editor
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditor(
    list: FilterList,
    initial: FilterRule,
    isNew: Boolean,
    availableSims: List<AvailableSim>,
    forwardInputs: List<SimInput>,
    onDismiss: () -> Unit,
    onSave: (FilterRule) -> Unit,
    onDelete: () -> Unit,
) {
  var sender by remember { mutableStateOf(initial.sender) }
  var body by remember { mutableStateOf(initial.body) }
  var sims by remember { mutableStateOf(initial.simSlots) }
  // Text typed but not yet added as a value is still saved, so nothing typed is lost.
  var senderPending by remember { mutableStateOf("") }
  var bodyPending by remember { mutableStateOf("") }
  var confirmDelete by remember { mutableStateOf(false) }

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
  val offSims = draft.simSlots.orEmpty().filter { slot -> forwardInputs.any { it.slotIndex == slot && !it.enabled } }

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
                  .padding(bottom = 16.dp),
      ) {
        Text(
            list.title(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
        Text(
            "Every condition you turn on must match. A condition left off matches everything.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        ConditionSection(
            title = "Sender",
            hint = "A name such as HDFCBK, or a number. Spaces, dashes and +91 are ignored.",
            condition = sender,
            pending = senderPending,
            onPendingChange = { senderPending = it },
            onChange = { sender = it },
        )
        ConditionSection(
            title = "Message",
            hint = "Upper and lower case and extra spaces are ignored.",
            condition = body,
            pending = bodyPending,
            onPendingChange = { bodyPending = it },
            onChange = { body = it },
        )

        if (simChoices.size >= 2 || sims != null) {
          SectionHeader("SIM")
          SectionCard {
            ListItem(
                colors = transparentListItem(),
                headlineContent = { Text("Only some SIMs") },
                supportingContent = { Text(if (sims == null) "Any SIM" else "Arrived on one of these") },
                trailingContent = {
                  Switch(checked = sims != null, onCheckedChange = { on -> sims = if (on) emptyList() else null })
                },
            )
            sims?.let { selected ->
              simChoices.forEach { slot ->
                RowDivider()
                val label = availableSims.firstOrNull { it.slotIndex == slot }?.label ?: "not detected"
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
        }

        SectionHeader("This rule means")
        SectionCard {
          Text(
              spansText(describeRule(draft, ::simName)),
              style = MaterialTheme.typography.bodyLarge,
              modifier = Modifier.padding(16.dp),
          )
        }
        if (offSims.isNotEmpty()) {
          Spacer(Modifier.height(12.dp))
          Banner(
              BannerTone.WARN,
              "Part of this rule never matches",
              offSims.joinToString { simName(it) } + " is turned off for this forward in SIM cards.",
          )
        }
        problems.firstOrNull()?.let {
          Spacer(Modifier.height(12.dp))
          Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }
  }

  if (confirmDelete) {
    ConfirmDialog(
        title = "Delete this rule?",
        text = "It is removed from ${list.title()}",
        confirmLabel = "Delete",
        onConfirm = onDelete,
        onDismiss = { confirmDelete = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ConditionSection(
    title: String,
    hint: String,
    condition: TextCondition?,
    pending: String,
    onPendingChange: (String) -> Unit,
    onChange: (TextCondition?) -> Unit,
) {
  SectionHeader(title)
  SectionCard {
    ListItem(
        colors = transparentListItem(),
        headlineContent = { Text("Check the ${title.lowercase()}") },
        supportingContent = { Text(if (condition == null) "Any ${title.lowercase()}" else hint) },
        trailingContent = {
          Switch(
              checked = condition != null,
              onCheckedChange = { on ->
                onPendingChange("")
                onChange(if (on) TextCondition() else null)
              },
          )
        },
    )
    if (condition == null) return@SectionCard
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
}

private fun MatchType.label() =
    when (this) {
      MatchType.CONTAINS -> "contains"
      MatchType.CONTAINS_WORD -> "contains the word"
      MatchType.IS_EXACTLY -> "is exactly"
      MatchType.STARTS_WITH -> "starts with"
      MatchType.REGEX -> "matches regex (advanced)"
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
