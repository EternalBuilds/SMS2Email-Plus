package io.github.sms2email.sms2email.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.eternalbuilds.kit.ui.Banner
import io.github.eternalbuilds.kit.ui.BannerTone
import io.github.eternalbuilds.kit.ui.BottomActions
import io.github.eternalbuilds.kit.ui.ChipChoice
import io.github.eternalbuilds.kit.ui.ConfirmDialog
import io.github.eternalbuilds.kit.ui.CountField
import io.github.eternalbuilds.kit.ui.DateRangeChip
import io.github.eternalbuilds.kit.ui.ErrorText
import io.github.eternalbuilds.kit.ui.FilterChipRow
import io.github.eternalbuilds.kit.ui.ListGroupHeader
import io.github.eternalbuilds.kit.ui.SelectableRow
import io.github.eternalbuilds.kit.ui.Footer
import io.github.eternalbuilds.kit.ui.MultiChoiceChip
import io.github.eternalbuilds.kit.ui.ResultCount
import io.github.eternalbuilds.kit.ui.RowDivider
import io.github.eternalbuilds.kit.ui.SearchBox
import io.github.eternalbuilds.kit.ui.SectionCard
import io.github.eternalbuilds.kit.ui.SectionHeader
import io.github.eternalbuilds.kit.ui.SettingsPage
import io.github.eternalbuilds.kit.ui.SortChip
import io.github.eternalbuilds.kit.ui.TimeRangeChip
import io.github.eternalbuilds.kit.ui.formatDayHeading
import io.github.eternalbuilds.kit.ui.formatMediumDate
import io.github.eternalbuilds.kit.ui.formatTimeOfDay
import io.github.eternalbuilds.kit.ui.pageBackground
import io.github.eternalbuilds.kit.ui.transparentListItem
import io.github.sms2email.sms2email.log.ForwardResult
import io.github.sms2email.sms2email.log.LogSort
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.matches
import io.github.sms2email.sms2email.log.matchesExceptState
import io.github.sms2email.sms2email.log.sortedBy
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.MAX_LOG_DAYS
import io.github.sms2email.sms2email.send.hasActiveRules
import io.github.sms2email.sms2email.ui.state.LogSettingsViewModel
import io.github.sms2email.sms2email.ui.state.MessageLogViewModel
import io.github.sms2email.sms2email.ui.state.settings
import java.time.Instant
import java.time.ZoneId

// ---------------------------------------------------------------------------------------------
// The SMS log: the list of kept SMS with the same filter row as AudioRecords (from the kit), one
// SMS's page, the Resend sheet both use, and the SMS log settings page. See log/MessageLog.kt
// for what is kept and why.
// ---------------------------------------------------------------------------------------------

private fun zoned(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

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

private fun sortLabel(s: LogSort) =
    when (s) {
      LogSort.NEWEST -> "Newest first"
      LogSort.OLDEST -> "Oldest first"
      LogSort.SENDER_AZ -> "Sender, A to Z"
      LogSort.SENDER_ZA -> "Sender, Z to A"
    }

private fun stateName(state: Outcome?) =
    when (state) {
      null -> "All"
      Outcome.FAILED -> "Failed"
      Outcome.SKIPPED -> "Skipped"
      Outcome.SENT -> "Sent"
    }

/** Whether a forward has anything a resend's "Follow forward filters" would apply. */
private fun EmailPreference.hasFilterSettings() = filters.hasActiveRules() || inputs.any { !it.enabled }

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

/**
 * A row's state line, such as "Failed on Forward 2": the same small text and icon for every
 * state, red only when it failed.
 */
@Composable
private fun StateLine(state: Outcome, text: String) {
  if (state == Outcome.FAILED) {
    ErrorText(text, topPadding = 2.dp)
    return
  }
  Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.Top) {
    Icon(
        if (state == Outcome.SENT) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 1.dp, end = 6.dp).size(16.dp),
    )
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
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
internal fun LogPage(onlyFailed: Boolean, onOpenEntry: (String) -> Unit, onOpenSettings: () -> Unit, onBack: () -> Unit) {
  val context = LocalContext.current
  val vm: MessageLogViewModel = viewModel { MessageLogViewModel(settings) }
  LaunchedEffect(Unit) { vm.open(onlyFailed) }
  val state = vm.state.collectAsStateWithLifecycle().value ?: return
  val selected by vm.selected.collectAsStateWithLifecycle()
  val resending by vm.resending.collectAsStateWithLifecycle()
  val filter by vm.filter.collectAsStateWithLifecycle()
  val sort by vm.sort.collectAsStateWithLifecycle()
  ShowMessages(vm)
  var resendIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  var confirmClear by rememberSaveable { mutableStateOf(false) }

  // The state chips count what the other filters leave; the list also applies the state chip.
  val narrowed = state.entries.filter { filter.matchesExceptState(it) }
  val shown = narrowed.filter { filter.state == null || it.state == filter.state }.sortedBy(sort)
  val failedShown = shown.filter { it.state == Outcome.FAILED }
  val sims = state.entries.mapNotNull { it.slotIndex }.distinct().sorted()
  val selecting = selected.isNotEmpty()
  // An entry that went away (resent, cleared, expired) leaves the selection too.
  LaunchedEffect(state.entries) {
    val ids = state.entries.map { it.id }.toSet()
    if (selected.any { it !in ids }) vm.select(selected.filter { it in ids })
  }
  BackHandler(enabled = selecting) { vm.clearSelection() }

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
                title = { Text("SMS log") },
                actions = {
                  IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "SMS log settings") }
                },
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
                  Text("Clear logs", maxLines = 1)
                }
              }
          state.entries.isNotEmpty() ->
              BottomActions(removeLabel = "Clear all logs", onRemove = { confirmClear = true }) {
                // Only the failed SMS the list shows now, so a filter narrows what is resent.
                if (failedShown.isNotEmpty()) {
                  Button(
                      onClick = { resendIds = failedShown.map { it.id } },
                      enabled = !resending,
                      modifier = Modifier.fillMaxWidth().height(52.dp),
                  ) {
                    Text(if (resending) "Resending…" else "Resend ${failedShown.size} failed SMS")
                  }
                }
              }
        }
      },
  ) { padding ->
    // Off and nothing kept from before: the whole page says so, with the way to turn it on.
    if (!state.log.isOn && state.entries.isEmpty()) {
      Column(
          Modifier.fillMaxSize().padding(padding).padding(32.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
            Icons.Outlined.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("SMS logging is off", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Turn it on to keep failed, skipped or sent SMS here and resend them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpenSettings) { Text("Turn on in settings") }
      }
      return@Scaffold
    }
    // The banner and the filters stay pinned at the top, like AudioRecords; only the list scrolls.
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
      // Off, but SMS kept from before are still here.
      if (!state.log.isOn) {
        Banner(
            BannerTone.WARN,
            "SMS logging is off",
            "New SMS aren't kept.",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            action = "Settings",
            onAction = onOpenSettings,
        )
      }
      Column(Modifier.padding(horizontal = 16.dp)) {
        SearchBox(filter.text, { t -> vm.changeFilter { it.copy(text = t) } }, "Search SMS")
        FilterChipRow {
          SortChip(sort, LogSort.entries, { sortLabel(it) }, vm::changeSort)
          DateRangeChip(filter.fromDate, filter.toDate) { from, to -> vm.changeFilter { it.copy(fromDate = from, toDate = to) } }
          TimeRangeChip(filter.fromTime, filter.toTime) { from, to -> vm.changeFilter { it.copy(fromTime = from, toTime = to) } }
          if (sims.size > 1) {
            MultiChoiceChip(
                label = "SIM",
                icon = Icons.Outlined.SimCard,
                choices = sims.map { ChipChoice(it, "SIM ${it + 1}") },
                selected = filter.sims,
                manyLabel = { "$it SIMs" },
                onChange = { slots -> vm.changeFilter { it.copy(sims = slots) } },
            )
          }
        }
        // The same space under it as the kit's chip row, so the count sits as in AudioRecords.
        FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for (option in listOf(null, Outcome.FAILED, Outcome.SKIPPED, Outcome.SENT)) {
            val count = if (option == null) narrowed.size else narrowed.count { it.state == option }
            FilterChip(
                selected = filter.state == option,
                onClick = { vm.changeFilter { it.copy(state = option) } },
                label = { Text("${stateName(option)} $count") },
            )
          }
        }
        // AudioRecords' count line has a size pill, which makes it taller; this padding gives the
        // SMS log the same space above and below the count.
        ResultCount(
            when {
              state.entries.isEmpty() -> ""
              filter.isEmpty && filter.state == null -> "${state.entries.size} SMS"
              else -> "${shown.size} of ${state.entries.size}"
            },
            Modifier.padding(top = 10.dp, bottom = 14.dp),
        )
      }
      if (shown.isEmpty()) {
        Footer(
            if (state.entries.isEmpty()) "No SMS logged yet." else "No SMS match these filters.",
            Modifier.padding(horizontal = 16.dp),
        )
      }
      // By day for the date orders, by sender for the sender orders, under sticky headings, with
      // the kit's rows: the same list as AudioRecords' library.
      val bySender = sort == LogSort.SENDER_AZ || sort == LogSort.SENDER_ZA
      val groups =
          if (bySender) shown.groupBy { it.sender }.map { (k, v) -> "s:$k" to (k to v) }
          else shown.groupBy { zoned(it.receivedAt).toLocalDate() }.map { (d, v) -> "d:$d" to (formatDayHeading(context, d) to v) }
      LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        for ((key, group) in groups) {
          val (heading, entries) = group
          stickyHeader(key = key, contentType = "header") { ListGroupHeader(heading, "${entries.size}") }
          items(entries, key = { it.id }, contentType = { "sms" }) { entry ->
            val at = zoned(entry.receivedAt)
            val (icon, bg, fg) = outcomeLook(entry.state)
            SelectableRow(
                icon = icon,
                iconBackground = bg,
                iconTint = fg,
                selected = entry.id in selected,
                selecting = selecting,
                onClick = { onOpenEntry(entry.id) },
                onToggle = { vm.toggle(entry.id) },
                clickLabel = "Open",
                selectLabel = "Select",
                headline = { Text(entry.sender, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium) },
                supporting = {
                  Column {
                    Text(entry.body.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    StateLine(entry.state, stateLine(entry, state.forwards))
                  }
                },
                trailing = {
                  Text(
                      // Grouped by sender, the day isn't in the heading, so the row shows it.
                      if (bySender) formatMediumDate(at.toLocalDate()) + "\n" + formatTimeOfDay(context, at.toLocalTime())
                      else formatTimeOfDay(context, at.toLocalTime()),
                      style = MaterialTheme.typography.labelMedium,
                  )
                },
            )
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
        title = if (selected.size == 1) "Clear this log?" else "Clear ${selected.size} logs?",
        text = "Only SMS2Email+'s log is cleared. Your messages app keeps its own copy of each SMS.",
        confirmLabel = "Clear",
        onConfirm = { vm.remove(selected) },
        onDismiss = { confirmRemove = false },
    )
  }
  if (confirmClear) {
    ConfirmDialog(
        title = "Clear all logs?",
        text = "All ${state.entries.size} SMS are cleared from SMS2Email+'s log. Your messages app keeps its own copy.",
        confirmLabel = "Clear all",
        onConfirm = vm::clear,
        onDismiss = { confirmClear = false },
    )
  }
}

// --- One SMS --------------------------------------------------------------------------------

@Composable
internal fun LogEntryPage(id: String, onBack: () -> Unit) {
  val context = LocalContext.current
  val vm: MessageLogViewModel = viewModel { MessageLogViewModel(settings) }
  val state = vm.state.collectAsStateWithLifecycle().value ?: return
  val resending by vm.resending.collectAsStateWithLifecycle()
  ShowMessages(vm)
  val entry = state.entries.firstOrNull { it.id == id }
  var resendOpen by rememberSaveable { mutableStateOf(false) }
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  var shownResult by rememberSaveable { mutableStateOf<String?>(null) }
  // Once it leaves the log (cleared, or resent into a state the log doesn't keep), close.
  var seen by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(entry == null) {
    if (entry != null) seen = true else if (seen) onBack()
  }
  if (entry == null) {
    SettingsPage("SMS", onBack, LocalSnackbarHostState.current) { Footer("This SMS is no longer in the log.") }
    return
  }
  val at = zoned(entry.receivedAt)
  // The sender is the page's title, so the message card only has the text and when it came.
  SettingsPage(
      title = entry.sender,
      onBack = onBack,
      snackbar = LocalSnackbarHostState.current,
      bottomBar = {
        BottomActions(removeLabel = "Clear this log", onRemove = { confirmRemove = true }) {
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
                    formatMediumDate(at.toLocalDate()) + ", " + formatTimeOfDay(context, at.toLocalTime()),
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
            overlineContent = { Text(forwardName(r.forwardId, state.forwards) ?: "Removed forward") },
            headlineContent = { Text(r.label.ifBlank { "No address" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            // A mark only, on the left so the marks line up; the error or the reason opens from it.
            leadingContent = { ResultMark(r) { shownResult = r.forwardId } },
        )
      }
    }
    if (entry.resentAt > 0) {
      val resent = zoned(entry.resentAt)
      Footer("Last resent ${formatMediumDate(resent.toLocalDate())}, ${formatTimeOfDay(context, resent.toLocalTime())}")
    }
  }

  shownResult?.let { forwardId ->
    val r = entry.results.firstOrNull { it.forwardId == forwardId }
    if (r == null) {
      shownResult = null
    } else {
      // Just what happened, such as "Exclude rule 1 matched" or the mail server's error.
      AlertDialog(
          onDismissRequest = { shownResult = null },
          icon = { Icon(outcomeLook(r.outcome).first, contentDescription = null) },
          text = {
            // A short reason reads best centred under the icon; a long server error stays left-aligned.
            val failed = r.outcome == Outcome.FAILED
            SelectionContainer {
              Text(
                  r.detail.ifBlank { if (failed) "Unknown error" else "Its settings left it out" },
                  textAlign = if (failed) TextAlign.Start else TextAlign.Center,
                  modifier = Modifier.fillMaxWidth(),
              )
            }
          },
          confirmButton = { TextButton(onClick = { shownResult = null }) { Text("Close") } },
      )
    }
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
        title = "Clear this log?",
        text = "Only SMS2Email+'s log is cleared. Your messages app keeps its own copy of the SMS.",
        confirmLabel = "Clear",
        onConfirm = { vm.remove(setOf(entry.id)) },
        onDismiss = { confirmRemove = false },
    )
  }
}

/** Sent, failed or skipped, as a mark; failed and skipped open what happened. */
@Composable
private fun ResultMark(r: ForwardResult, onOpen: () -> Unit) {
  when (r.outcome) {
    Outcome.SENT ->
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
          Icon(Icons.Outlined.CheckCircle, contentDescription = "Sent", tint = MaterialTheme.colorScheme.primary)
        }
    Outcome.FAILED ->
        IconButton(onClick = onOpen) {
          Icon(Icons.Outlined.ErrorOutline, contentDescription = "Failed, show the error", tint = MaterialTheme.colorScheme.error)
        }
    Outcome.SKIPPED ->
        IconButton(onClick = onOpen) {
          Icon(Icons.Outlined.Block, contentDescription = "Skipped, show why", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
  }
}

// --- Resend -----------------------------------------------------------------------------------

private enum class SendTo {
  FAILED,
  SKIPPED,
  ALL,
  SELECTED,
}

/**
 * Where to resend [entries]. One choice: where each failed, where each was skipped (each only
 * when it applies), all forwards, or selected forwards, picked with chips. With a single
 * forward there is nothing to choose, so only "Follow forward filters" is left, and that only
 * when the forwards have filters or a SIM choice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResendSheet(
    entries: List<LoggedSms>,
    forwards: List<EmailPreference>,
    onDismiss: () -> Unit,
    onResend: (ResendOptions) -> Unit,
) {
  val one = entries.size == 1
  val usable = forwards.filter { it.isConfigured() }
  val anyFailed = entries.any { it.forwardsWith(Outcome.FAILED).isNotEmpty() }
  val anySkipped = entries.any { it.forwardsWith(Outcome.SKIPPED).isNotEmpty() }
  val choices = listOfNotNull(SendTo.FAILED.takeIf { anyFailed }, SendTo.SKIPPED.takeIf { anySkipped }, SendTo.ALL, SendTo.SELECTED)
  var sendToName by rememberSaveable { mutableStateOf(choices.first().name) }
  val sendTo = SendTo.valueOf(sendToName)
  var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
  var applyFilters by rememberSaveable { mutableStateOf(true) }
  val options =
      if (usable.size == 1) {
        ResendOptions(forwardIds = setOf(usable.single().id), applyFilters = applyFilters)
      } else {
        when (sendTo) {
          SendTo.FAILED -> ResendOptions(failed = true, applyFilters = applyFilters)
          SendTo.SKIPPED -> ResendOptions(skipped = true, applyFilters = applyFilters)
          SendTo.ALL -> ResendOptions(forwardIds = usable.map { it.id }.toSet(), applyFilters = applyFilters)
          SendTo.SELECTED -> ResendOptions(forwardIds = chosen.toSet(), applyFilters = applyFilters)
        }
      }
  val filtersMatter = usable.any { it.hasFilterSettings() }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
      Text(
          if (one) "Resend SMS" else "Resend ${entries.size} SMS",
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
      if (!one) {
        Spacer(Modifier.height(8.dp))
        Banner(
            BannerTone.WARN,
            "Some may fail",
            "Email providers limit how many emails can be sent in a short time, so resending many SMS at once may fail.",
        )
      }
      if (usable.isEmpty()) {
        Footer("No forward is fully set up.")
      } else if (usable.size > 1) {
        SectionHeader("Send to forwards")
        SectionCard(Modifier.selectableGroup()) {
          choices.forEachIndexed { i, choice ->
            if (i > 0) RowDivider()
            ListItem(
                modifier = Modifier.selectable(selected = sendTo == choice, role = Role.RadioButton) { sendToName = choice.name },
                colors = transparentListItem(),
                headlineContent = {
                  Text(
                      when (choice) {
                        SendTo.FAILED -> if (one) "Where it failed" else "Where each one failed"
                        SendTo.SKIPPED -> if (one) "Where it was skipped" else "Where each one was skipped"
                        SendTo.ALL -> "All forwards"
                        SendTo.SELECTED -> "Selected forwards"
                      })
                },
                leadingContent = { RadioButton(selected = sendTo == choice, onClick = null) },
            )
            if (choice == SendTo.SELECTED && sendTo == SendTo.SELECTED) {
              FlowRow(
                  Modifier.padding(start = 72.dp, end = 16.dp, bottom = 12.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                for (forward in usable) {
                  val on = forward.id in chosen
                  FilterChip(
                      selected = on,
                      onClick = { chosen = if (on) chosen - forward.id else chosen + forward.id },
                      label = { Text(forwardName(forward.id, forwards) ?: forward.recipients.firstOrNull().orEmpty()) },
                      leadingIcon = if (on) ({ Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) }) else null,
                  )
                }
              }
            }
          }
        }
      }
      if (filtersMatter && usable.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        SectionCard {
          ListItem(
              modifier = Modifier.clickable { applyFilters = !applyFilters },
              colors = transparentListItem(),
              headlineContent = { Text("Follow forward filters") },
              supportingContent = {
                Text(
                    when {
                      !applyFilters -> "Send even if the SIM or message filters wouldn't"
                      usable.size == 1 -> "Only send if the forward's SIM and message filters allow it"
                      else -> "Only send to forwards whose SIM and message filters allow it"
                    })
              },
              trailingContent = { Switch(checked = applyFilters, onCheckedChange = null) },
          )
        }
      }
      Spacer(Modifier.height(16.dp))
      Button(
          onClick = { onResend(options) },
          enabled = usable.isNotEmpty() && !options.isEmpty,
          modifier = Modifier.fillMaxWidth().height(52.dp),
      ) {
        Text("Resend")
      }
    }
  }
}

// --- Settings ---------------------------------------------------------------------------------

/** Which SMS the log keeps and for how long; from Settings, or the gear on the SMS log. */
@Composable
internal fun LogSettingsPage(onBack: () -> Unit) {
  val vm: LogSettingsViewModel = viewModel { LogSettingsViewModel(settings) }
  val state = vm.state.collectAsStateWithLifecycle().value ?: return
  val log = state.log
  // What is typed, so a half-typed number stays as it is; saved once it is a valid one.
  var daysText by rememberSaveable { mutableStateOf((if (log.keepDays == 0) DEFAULT_DAYS_SHOWN else log.keepDays).toString()) }
  val days = daysText.toIntOrNull()
  val daysError = days == null || days !in 1..MAX_LOG_DAYS
  // With one forward, "at least 1 forward" says nothing, so the switches need no second line.
  val many = state.forwardCount > 1

  SettingsPage("SMS log", onBack, LocalSnackbarHostState.current) {
    SectionHeader("Keep")
    SectionCard {
      SwitchLine("Failed SMS", "When at least 1 forward couldn't send it".takeIf { many }, log.keepFailed) { on ->
        vm.change { it.copy(keepFailed = on) }
      }
      RowDivider()
      SwitchLine("Skipped SMS", "When every forward skipped it".takeIf { many }, log.keepSkipped) { on ->
        vm.change { it.copy(keepSkipped = on) }
      }
      RowDivider()
      SwitchLine("Sent SMS", "When every forward that took it sent it".takeIf { many }, log.keepSent) { on ->
        vm.change { it.copy(keepSent = on) }
      }
    }
    SectionHeader("Keep for")
    SectionCard {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val forever = log.keepDays == 0
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
          SegmentedButton(
              selected = !forever,
              onClick = { vm.change { it.copy(keepDays = days?.takeIf { d -> d in 1..MAX_LOG_DAYS } ?: DEFAULT_DAYS_SHOWN) } },
              shape = SegmentedButtonDefaults.itemShape(0, 2),
          ) { Text("Some days") }
          SegmentedButton(
              selected = forever,
              onClick = { vm.change { it.copy(keepDays = 0) } },
              shape = SegmentedButtonDefaults.itemShape(1, 2),
          ) { Text("Forever") }
        }
        if (!forever) {
          CountField(
              text = daysText,
              onTextChange = { t ->
                daysText = t
                t.toIntOrNull()?.takeIf { it in 1..MAX_LOG_DAYS }?.let { n -> vm.change { it.copy(keepDays = n) } }
              },
              range = 1..MAX_LOG_DAYS,
              isError = daysError,
          )
          if (daysError) ErrorText("From 1 to $MAX_LOG_DAYS days.")
        }
      }
    }
    Footer("Kept only on this phone, encrypted. Turning one off keeps the SMS already in the log.")
  }
}

private const val DEFAULT_DAYS_SHOWN = 30

@Composable
private fun SwitchLine(title: String, text: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
  ListItem(
      modifier = Modifier.clickable { onChange(!checked) },
      colors = transparentListItem(),
      headlineContent = { Text(title) },
      supportingContent = text?.let { { Text(it) } },
      trailingContent = { Switch(checked = checked, onCheckedChange = null) },
  )
}
