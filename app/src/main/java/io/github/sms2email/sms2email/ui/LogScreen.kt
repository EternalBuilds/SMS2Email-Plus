package io.github.sms2email.sms2email.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.eternalbuilds.kit.ui.BottomActions
import io.github.eternalbuilds.kit.ui.Chevron
import io.github.eternalbuilds.kit.ui.ConfirmDialog
import io.github.eternalbuilds.kit.ui.CountField
import io.github.eternalbuilds.kit.ui.ErrorText
import io.github.eternalbuilds.kit.ui.Footer
import io.github.eternalbuilds.kit.ui.RowDivider
import io.github.eternalbuilds.kit.ui.SectionCard
import io.github.eternalbuilds.kit.ui.SectionHeader
import io.github.eternalbuilds.kit.ui.SettingsPage
import io.github.eternalbuilds.kit.ui.pageBackground
import io.github.eternalbuilds.kit.ui.transparentListItem
import io.github.sms2email.sms2email.log.LogCounts
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.counts
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.MAX_LOG_DAYS
import io.github.sms2email.sms2email.ui.state.LogSettingsViewModel
import io.github.sms2email.sms2email.ui.state.MessageLogViewModel
import io.github.sms2email.sms2email.ui.state.settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// The message log: the list of kept SMS, one SMS's page, the Resend sheet both of them use, and
// the log's section on the Settings page. See log/MessageLog.kt for what is kept and why.
// ---------------------------------------------------------------------------------------------

private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

private fun zoned(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

private fun dayLabel(day: LocalDate): String {
  val today = LocalDate.now()
  return when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> DAY.format(day)
  }
}

/** "Forward 2" for a current forward, by its place on the home page; null once it was removed. */
private fun forwardName(id: String, forwards: List<EmailPreference>): String? =
    forwards.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { "Forward ${it + 1}" }

/** The SMS's state as one short line, such as "Failed on Forward 2". */
private fun stateLine(entry: LoggedSms, forwards: List<EmailPreference>): String {
  fun names(outcome: Outcome) =
      entry.results.filter { it.outcome == outcome }.map { forwardName(it.forwardId, forwards) ?: it.label }
  return when (entry.state) {
    Outcome.FAILED -> "Failed on " + names(Outcome.FAILED).joinToString(", ")
    Outcome.SENT -> names(Outcome.SENT).let { if (it.size == 1) "Sent by ${it.single()}" else "Sent by ${it.size} forwards" }
    Outcome.SKIPPED -> if (entry.results.isEmpty()) "No forward was on" else "Skipped by every forward"
  }
}

@Composable
private fun outcomeLook(outcome: Outcome): Triple<ImageVector, Color, Color> =
    when (outcome) {
      Outcome.FAILED ->
          Triple(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
      Outcome.SENT ->
          Triple(Icons.Outlined.Check, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
      Outcome.SKIPPED ->
          Triple(Icons.Outlined.Block, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

@Composable
private fun OutcomeIcon(outcome: Outcome, selected: Boolean = false) {
  val (icon, bg, fg) = outcomeLook(outcome)
  Box(
      Modifier.size(40.dp).background(if (selected) MaterialTheme.colorScheme.primary else bg, CircleShape),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        if (selected) Icons.Outlined.Check else icon,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.onPrimary else fg,
        modifier = Modifier.size(22.dp),
    )
  }
}

// --- The log -----------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun LogPage(onlyFailed: Boolean, onOpenEntry: (String) -> Unit, onBack: () -> Unit) {
  val vm: MessageLogViewModel = viewModel { MessageLogViewModel(settings) }
  val state = vm.state.collectAsStateWithLifecycle().value ?: return
  val selected by vm.selected.collectAsStateWithLifecycle()
  val resending by vm.resending.collectAsStateWithLifecycle()
  ShowMessages(vm)
  // The filter: null is All.
  var filterName by rememberSaveable { mutableStateOf(if (onlyFailed) Outcome.FAILED.name else null) }
  val filter = filterName?.let { Outcome.valueOf(it) }
  var resendIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }
  val counts = state.entries.counts()
  val shown = state.entries.filter { filter == null || it.state == filter }
  val selecting = selected.isNotEmpty()
  // An entry that went away (resent, removed, expired) leaves the selection too.
  LaunchedEffect(state.entries) {
    val ids = state.entries.map { it.id }.toSet()
    if (selected.any { it !in ids }) vm.select(selected.filter { it in ids })
  }
  androidx.activity.compose.BackHandler(enabled = selecting) { vm.clearSelection() }

  Scaffold(
      snackbarHost = { AppSnackbarHost() },
      topBar = {
        AnimatedContent(selecting, label = "top bar") { inSelection ->
          if (inSelection) {
            TopAppBar(
                navigationIcon = {
                  IconButton(onClick = vm::clearSelection) { Icon(Icons.Outlined.Close, contentDescription = "Clear selection") }
                },
                title = { Text("${selected.size} selected") },
                actions = {
                  IconButton(onClick = { vm.select(shown.map { it.id }) }) {
                    Icon(Icons.Outlined.SelectAll, contentDescription = "Select all")
                  }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            )
          } else {
            TopAppBar(
                navigationIcon = {
                  IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back") }
                },
                title = { Text("Message log") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
            )
          }
        }
      },
      bottomBar = {
        when {
          selecting ->
              Row(
                  Modifier.fillMaxWidth().background(pageBackground()).navigationBarsPadding().padding(16.dp, 12.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                FilledTonalButton(onClick = { resendIds = selected.toList() }, modifier = Modifier.weight(1f), enabled = !resending) {
                  Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(if (resending) "Resending…" else "Resend", maxLines = 1)
                }
                Button(
                    onClick = { confirmRemove = true },
                    modifier = Modifier.weight(1f),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) {
                  Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Remove", maxLines = 1)
                }
              }
          state.entries.isNotEmpty() ->
              BottomActions(removeLabel = "Clear log", onRemove = { confirmClear = true }) {
                if (counts.failed > 0) {
                  Button(
                      onClick = { resendIds = state.entries.filter { it.state == Outcome.FAILED }.map { it.id } },
                      enabled = !resending,
                      modifier = Modifier.fillMaxWidth().height(52.dp),
                  ) {
                    Text(if (resending) "Resending…" else "Resend all failed (${counts.failed})")
                  }
                }
              }
        }
      },
      containerColor = pageBackground(),
  ) { padding ->
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
      item(key = "filters", contentType = "filters") {
        FilterChips(filter, counts) { filterName = it?.name }
      }
      if (shown.isEmpty()) {
        item(key = "empty", contentType = "empty") {
          Footer(
              when {
                !state.log.isOn && state.entries.isEmpty() -> "The message log is off. Turn it on in Settings."
                state.entries.isEmpty() -> "No SMS yet. ${keptLine(state.log)}"
                else -> "No ${filter?.name?.lowercase()} SMS."
              })
        }
      }
      // By day, newest first, each day in its own card.
      shown.groupBy { zoned(it.receivedAt).toLocalDate() }.forEach { (day, entries) ->
        item(key = "day-$day", contentType = "day") {
          Column {
            SectionHeader("${dayLabel(day)} · ${entries.size}")
            SectionCard {
              entries.forEachIndexed { i, entry ->
                if (i > 0) RowDivider()
                val isSelected = entry.id in selected
                ListItem(
                    modifier =
                        Modifier.combinedClickable(
                            onClick = { if (selecting) vm.toggle(entry.id) else onOpenEntry(entry.id) },
                            onLongClick = { vm.toggle(entry.id) },
                        ),
                    colors =
                        if (isSelected)
                            androidx.compose.material3.ListItemDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        else transparentListItem(),
                    leadingContent = { OutcomeIcon(entry.state, isSelected) },
                    headlineContent = { Text(entry.sender, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                      Column {
                        Text(entry.body.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val line = stateLine(entry, state.forwards)
                        if (entry.state == Outcome.FAILED) ErrorText(line, topPadding = 2.dp) else Text(line)
                      }
                    },
                    trailingContent = { Text(TIME.format(zoned(entry.receivedAt)), style = MaterialTheme.typography.labelMedium) },
                )
              }
            }
          }
        }
      }
    }
  }

  resendIds?.let { ids ->
    val entries = state.entries.filter { it.id in ids }
    ResendSheet(
        entries = entries,
        forwards = state.forwards,
        onDismiss = { resendIds = null },
        onResend = { options ->
          resendIds = null
          vm.resend(entries.map { it.id }, options)
        },
    )
  }
  if (confirmRemove) {
    ConfirmDialog(
        title = if (selected.size == 1) "Remove this SMS from the log?" else "Remove ${selected.size} SMS from the log?",
        text = "They are only removed from SMS2Email+'s log. Your messages app keeps its own copy.",
        confirmLabel = "Remove",
        onConfirm = { vm.remove(selected) },
        onDismiss = { confirmRemove = false },
    )
  }
  if (confirmClear) {
    ConfirmDialog(
        title = "Clear the message log?",
        text = "All ${counts.all} SMS are removed from SMS2Email+'s log. Your messages app keeps its own copy.",
        confirmLabel = "Clear",
        onConfirm = vm::clear,
        onDismiss = { confirmClear = false },
    )
  }
}

@Composable
private fun FilterChips(filter: Outcome?, counts: LogCounts, onFilter: (Outcome?) -> Unit) {
  FlowRow(
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    for (option in listOf(null, Outcome.FAILED, Outcome.SKIPPED, Outcome.SENT)) {
      val name =
          when (option) {
            null -> "All"
            Outcome.FAILED -> "Failed"
            Outcome.SKIPPED -> "Skipped"
            Outcome.SENT -> "Sent"
          }
      FilterChip(
          selected = filter == option,
          onClick = { onFilter(option) },
          label = { Text("$name ${counts.of(option)}") },
      )
    }
  }
}

/** What the log keeps, such as "Failed SMS are kept for 30 days." */
private fun keptLine(log: LogSettings): String {
  val kinds =
      listOfNotNull("failed".takeIf { log.keepFailed }, "skipped".takeIf { log.keepSkipped }, "sent".takeIf { log.keepSent })
  if (kinds.isEmpty()) return "The message log is off."
  val what = kinds.joinToString(", ").replaceFirstChar { it.uppercase() }.let {
    val i = it.lastIndexOf(", ")
    if (i < 0) it else it.substring(0, i) + " and " + it.substring(i + 2)
  }
  return "$what SMS are kept " + if (log.keepDays == 0) "until you remove them." else "for ${log.keepDays} ${if (log.keepDays == 1) "day" else "days"}."
}

// --- One SMS --------------------------------------------------------------------------------

@Composable
internal fun LogEntryPage(id: String, onBack: () -> Unit) {
  val vm: MessageLogViewModel = viewModel { MessageLogViewModel(settings) }
  val state = vm.state.collectAsStateWithLifecycle().value ?: return
  val resending by vm.resending.collectAsStateWithLifecycle()
  ShowMessages(vm)
  val entry = state.entries.firstOrNull { it.id == id }
  var resendOpen by rememberSaveable { mutableStateOf(false) }
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  // Once it leaves the log (removed, or resent into a state the log doesn't keep), close.
  var seen by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(entry == null) {
    if (entry != null) seen = true else if (seen) onBack()
  }
  if (entry == null) {
    SettingsPage("SMS", onBack, LocalSnackbarHostState.current) { Footer("This SMS is no longer in the log.") }
    return
  }
  SettingsPage(
      title = entry.sender,
      onBack = onBack,
      snackbar = LocalSnackbarHostState.current,
      bottomBar = {
        BottomActions(removeLabel = "Remove from log", onRemove = { confirmRemove = true }) {
          Button(onClick = { resendOpen = true }, enabled = !resending, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (resending) "Resending…" else "Resend")
          }
        }
      },
  ) {
    SectionHeader("Message")
    SectionCard {
      Column(Modifier.padding(16.dp)) {
        SelectionContainer { Text(entry.body, style = MaterialTheme.typography.bodyLarge) }
        Spacer(Modifier.height(12.dp))
        Text(
            listOfNotNull(
                    "From ${entry.sender}",
                    WHEN.format(zoned(entry.receivedAt)),
                    entry.slotIndex?.let { "SIM ${it + 1}" },
                )
                .joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    SectionHeader("Forwards")
    SectionCard {
      if (entry.results.isEmpty()) {
        ListItem(colors = transparentListItem(), headlineContent = { Text("No forward was on when it came") })
      }
      entry.results.forEachIndexed { i, r ->
        if (i > 0) RowDivider()
        ListItem(
            colors = transparentListItem(),
            leadingContent = { OutcomeIcon(r.outcome) },
            overlineContent = { Text(forwardName(r.forwardId, state.forwards) ?: "Removed forward") },
            headlineContent = { Text(r.label.ifBlank { "No address" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
              val at = if (r.at > 0) TIME.format(zoned(r.at)) else null
              when (r.outcome) {
                Outcome.SENT -> Text(listOfNotNull("Sent", at).joinToString(" · "))
                Outcome.SKIPPED -> Text("Skipped: ${r.detail.ifBlank { "by its settings" }}")
                // Mail servers send multi-line errors; one paragraph of at most 4 lines reads better.
                Outcome.FAILED -> {
                  val detail = r.detail.replace(Regex("\\s+"), " ").trim().ifBlank { "unknown error" }
                  Row(Modifier.padding(top = 2.dp)) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 1.dp, end = 6.dp).size(16.dp),
                    )
                    Text(
                        "Failed: $detail",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            },
        )
      }
    }
    if (entry.resentAt > 0) Footer("Last resent ${WHEN.format(zoned(entry.resentAt))}")
  }

  if (resendOpen) {
    ResendSheet(
        entries = listOf(entry),
        forwards = state.forwards,
        onDismiss = { resendOpen = false },
        onResend = { options ->
          resendOpen = false
          vm.resend(listOf(entry.id), options)
        },
    )
  }
  if (confirmRemove) {
    ConfirmDialog(
        title = "Remove this SMS from the log?",
        text = "It is only removed from SMS2Email+'s log. Your messages app keeps its own copy.",
        confirmLabel = "Remove",
        onConfirm = { vm.remove(setOf(entry.id)) },
        onDismiss = { confirmRemove = false },
    )
  }
}

// --- Resend -----------------------------------------------------------------------------------

/**
 * Where to resend [entries], and whether the forwards' SIM choice and filters apply. Every
 * choice is a checkbox and they add up: for several SMS, the forwards each one failed on and the
 * ones that skipped it, plus any forwards picked here for all of them. For one SMS, just the
 * forwards, with the ones it failed on (or else skipped) ticked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResendSheet(
    entries: List<LoggedSms>,
    forwards: List<EmailPreference>,
    onDismiss: () -> Unit,
    onResend: (ResendOptions) -> Unit,
) {
  val single = entries.singleOrNull()
  val usable = forwards.filter { it.isConfigured() }
  val anyFailed = entries.count { it.forwardsWith(Outcome.FAILED).isNotEmpty() }
  val anySkipped = entries.count { it.forwardsWith(Outcome.SKIPPED).isNotEmpty() }
  var failed by rememberSaveable { mutableStateOf(single == null && anyFailed > 0) }
  var skipped by rememberSaveable { mutableStateOf(single == null && anyFailed == 0 && anySkipped > 0) }
  var chosen by rememberSaveable {
    mutableStateOf(
        if (single == null) emptyList()
        else (single.forwardsWith(Outcome.FAILED).ifEmpty { single.forwardsWith(Outcome.SKIPPED) })
            .filter { id -> usable.any { it.id == id } })
  }
  var applyFilters by rememberSaveable { mutableStateOf(true) }
  val options = ResendOptions(failed, skipped, chosen.toSet(), applyFilters)

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
      Text(
          if (single != null) "Resend SMS" else "Resend ${entries.size} SMS",
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.padding(horizontal = 8.dp),
      )
      Text(
          "With each forward's current settings.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
      SectionHeader("Send to")
      SectionCard {
        if (single == null) {
          CheckLine("Where each one failed", "$anyFailed of ${entries.size} SMS", failed, enabled = anyFailed > 0) { failed = it }
          RowDivider()
          CheckLine("Where each one was skipped", "$anySkipped of ${entries.size} SMS", skipped, enabled = anySkipped > 0) {
            skipped = it
          }
          RowDivider()
        }
        if (usable.size > 1) {
          val all =
              when (chosen.size) {
                0 -> ToggleableState.Off
                usable.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
              }
          ListItem(
              modifier = Modifier.clickable { chosen = if (all == ToggleableState.On) emptyList() else usable.map { it.id } },
              colors = transparentListItem(),
              headlineContent = { Text(if (single == null) "All forwards, for every SMS" else "All forwards") },
              trailingContent = { TriStateCheckbox(state = all, onClick = null) },
          )
          RowDivider()
        }
        usable.forEachIndexed { i, forward ->
          if (i > 0) RowDivider()
          val before = single?.results?.firstOrNull { it.forwardId == forward.id }?.outcome
          CheckLine(
              forwardName(forward.id, forwards) ?: "Forward",
              listOfNotNull(
                      forward.recipients.joinToString(", "),
                      when (before) {
                        Outcome.FAILED -> "failed before"
                        Outcome.SKIPPED -> "skipped it before"
                        Outcome.SENT -> "sent it before"
                        null -> null
                      },
                      "off".takeIf { !forward.enabled },
                  )
                  .joinToString(" · "),
              forward.id in chosen,
          ) { on -> chosen = if (on) chosen + forward.id else chosen - forward.id }
        }
        if (usable.isEmpty()) {
          ListItem(colors = transparentListItem(), headlineContent = { Text("No forward is fully set up") })
        }
      }
      SectionHeader("Rules")
      SectionCard {
        ListItem(
            modifier = Modifier.clickable { applyFilters = !applyFilters },
            colors = transparentListItem(),
            headlineContent = { Text("Use SIM choice and filters") },
            supportingContent = {
              Text(
                  if (applyFilters) "A forward whose SIM choice or filters don't take an SMS skips it"
                  else "Sends even if a forward's SIM choice or filters would skip it")
            },
            trailingContent = { Switch(checked = applyFilters, onCheckedChange = null) },
        )
      }
      Spacer(Modifier.height(16.dp))
      Button(
          onClick = { onResend(options) },
          enabled = !options.isEmpty,
          modifier = Modifier.fillMaxWidth().height(52.dp),
      ) {
        Text("Resend")
      }
    }
  }
}

@Composable
private fun CheckLine(title: String, text: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
  ListItem(
      modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = text?.takeIf { it.isNotBlank() }?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
      trailingContent = { Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
  )
}

// --- Settings ---------------------------------------------------------------------------------

/** The Message log group on the Settings page: what it keeps, for how long, and a way in. */
@Composable
internal fun LogSettingsSection(onOpenLog: () -> Unit) {
  val vm: LogSettingsViewModel = viewModel { LogSettingsViewModel(settings) }
  val log = vm.log.collectAsStateWithLifecycle().value ?: return
  val counts by vm.counts.collectAsStateWithLifecycle()
  // What is typed, so a half-typed number stays as it is; saved once it is a valid one.
  var daysText by rememberSaveable { mutableStateOf((if (log.keepDays == 0) DEFAULT_DAYS_SHOWN else log.keepDays).toString()) }
  val days = daysText.toIntOrNull()
  val daysError = days == null || days !in 1..MAX_LOG_DAYS

  SectionHeader("Message log")
  SectionCard {
    SwitchLine("Keep failed SMS", "When a forward couldn't send it", log.keepFailed) { on -> vm.change { it.copy(keepFailed = on) } }
    RowDivider()
    SwitchLine("Keep skipped SMS", "When every forward's SIM choice or filters left it out", log.keepSkipped) { on ->
      vm.change { it.copy(keepSkipped = on) }
    }
    RowDivider()
    SwitchLine("Keep sent SMS", "When it was forwarded", log.keepSent) { on -> vm.change { it.copy(keepSent = on) } }
    RowDivider()
    SwitchLine("Keep forever", "Until you remove them", log.keepDays == 0) { on ->
      vm.change { it.copy(keepDays = if (on) 0 else days?.takeIf { d -> d in 1..MAX_LOG_DAYS } ?: DEFAULT_DAYS_SHOWN) }
    }
    if (log.keepDays != 0) {
      Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        CountField(
            text = daysText,
            onTextChange = { t ->
              daysText = t
              t.toIntOrNull()?.takeIf { it in 1..MAX_LOG_DAYS }?.let { n -> vm.change { it.copy(keepDays = n) } }
            },
            range = 1..MAX_LOG_DAYS,
            unit = if (days == 1) "day" else "days",
            isError = daysError,
        )
        if (daysError) ErrorText("Keep them for 1 to $MAX_LOG_DAYS days, or forever.")
      }
    }
    RowDivider()
    ListItem(
        modifier = Modifier.clickable(onClick = onOpenLog),
        colors = transparentListItem(),
        leadingContent = { Icon(Icons.Outlined.History, contentDescription = null) },
        headlineContent = { Text("Open message log") },
        supportingContent = { Text(countsLine(counts)) },
        trailingContent = { Chevron() },
    )
  }
  Footer("Kept only on this phone, encrypted. Turning one off keeps the SMS already in the log.")
}

private const val DEFAULT_DAYS_SHOWN = 30

/** "3 failed · 12 sent", or "Empty". */
internal fun countsLine(c: LogCounts): String =
    listOfNotNull(
            "${c.failed} failed".takeIf { c.failed > 0 },
            "${c.skipped} skipped".takeIf { c.skipped > 0 },
            "${c.sent} sent".takeIf { c.sent > 0 },
        )
        .joinToString(" · ")
        .ifEmpty { "Empty" }

@Composable
private fun SwitchLine(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  ListItem(
      modifier = Modifier.clickable { onChange(!checked) },
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = { Text(text) },
      trailingContent = { Switch(checked = checked, onCheckedChange = null) },
  )
}
