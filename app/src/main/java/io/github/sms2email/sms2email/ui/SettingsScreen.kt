package io.github.sms2email.sms2email.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import io.github.sms2email.sms2email.AboutActivity
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.SmtpEncryptionMode
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.EmailProvider
import io.github.sms2email.sms2email.preferences.SenderAccount
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.activeSimCards
import io.github.sms2email.sms2email.backup.canWriteFolder
import io.github.sms2email.sms2email.preferences.addEmail
import io.github.sms2email.sms2email.preferences.configFlow
import io.github.sms2email.sms2email.preferences.looksLikeEmail
import io.github.sms2email.sms2email.preferences.newEmailPreference
import io.github.sms2email.sms2email.preferences.parseRecipients
import io.github.sms2email.sms2email.preferences.removeEmail
import io.github.sms2email.sms2email.preferences.senderAccounts
import io.github.sms2email.sms2email.preferences.senderAddress
import io.github.sms2email.sms2email.preferences.senderKey
import io.github.sms2email.sms2email.preferences.syncInputs
import io.github.sms2email.sms2email.preferences.updateEmail
import io.github.sms2email.sms2email.preferences.updateEmails
import io.github.sms2email.sms2email.preferences.withSenderOf
import io.github.sms2email.sms2email.send.OpenPgpProvider
import io.github.sms2email.sms2email.send.OpenPgpResult
import io.github.sms2email.sms2email.send.SmsEvent
import io.github.sms2email.sms2email.send.findKeyUserIds
import io.github.sms2email.sms2email.send.findKeysFor
import io.github.sms2email.sms2email.send.keyEmails
import io.github.sms2email.sms2email.send.findOpenPgpProviders
import io.github.sms2email.sms2email.send.findPgpKeyGaps
import io.github.sms2email.sms2email.send.formatKeyId
import io.github.sms2email.sms2email.send.secretMimeEntity
import io.github.sms2email.sms2email.send.selectRecipientKeys
import io.github.sms2email.sms2email.send.selectSigningKey
import io.github.sms2email.sms2email.send.sendEmail
import io.github.sms2email.sms2email.send.signAndEncrypt
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Navigation. The app has four places: home, the add-forward journey, a forward, an account.
// Routes are plain strings so they survive rotation (rememberSaveable).
// ---------------------------------------------------------------------------------------------

private const val HOME = "home"
private const val ADD = "add"
private const val FORWARD = "forward:"
private const val SENDER = "sender:"
private const val SETTINGS = "settings"
private const val BACKUP = "backup"
private const val BACKUP_SETUP = "backup:setup"

@Composable
fun SettingsScreen(
    context: Context,
    isSmsPermissionGranted: Boolean,
    onRequestSmsPermission: () -> Unit,
    isPhonePermissionGranted: Boolean,
    onRequestPhonePermission: () -> Unit,
    isNotificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    companionDevices: List<String>? = null,
    onPairCompanion: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRemoveCompanion: () -> Unit = {},
    /** Messages from outside Compose, such as a denied permission, shown as Snackbars. */
    messages: Flow<String> = emptyFlow(),
    modifier: Modifier = Modifier,
) {
  // Created once and collected only while the screen is at least started, as Android recommends.
  val settings = remember(context) { configFlow(context) }
  val config by settings.collectAsStateWithLifecycle(initialValue = null)
  val availableSims =
      remember(isPhonePermissionGranted) {
        if (isPhonePermissionGranted) activeSimCards(context) else emptyList()
      }
  LaunchedEffect(availableSims, config?.emails?.map { it.id }) {
    syncInputs(context, availableSims)
  }
  var route by rememberSaveable { mutableStateOf(HOME) }
  BackHandler(enabled = route != HOME && route != ADD) {
    route = if (route == BACKUP || route == BACKUP_SETUP) SETTINGS else HOME
  }

  val loaded = config ?: return
  val senders = senderAccounts(loaded.emails)

  val snackbar = remember { SnackbarHostState() }
  LaunchedEffect(messages) {
    messages.collect { message ->
      snackbar.currentSnackbarData?.dismiss()
      snackbar.showSnackbar(message)
    }
  }
  CompositionLocalProvider(LocalSnackbarHostState provides snackbar) {
  Box(modifier = modifier) {
    when {
      route == ADD ->
          AddForwardFlow(
              context = context,
              senders = senders,
              forwards = loaded.emails,
              availableSims = availableSims,
              isPhonePermissionGranted = isPhonePermissionGranted,
              onRequestPhonePermission = onRequestPhonePermission,
              onClose = { route = HOME },
          )
      route.startsWith(FORWARD) -> {
        val email = loaded.emails.firstOrNull { it.id == route.removePrefix(FORWARD) }
        if (email == null) {
          LaunchedEffect(Unit) { route = HOME }
        } else {
          ForwardPage(
              context = context,
              email = email,
              availableSims = availableSims,
              isPhonePermissionGranted = isPhonePermissionGranted,
              onRequestPhonePermission = onRequestPhonePermission,
              senders = senders,
              onOpenSender = { route = SENDER + email.senderKey() },
              onBack = { route = HOME },
          )
        }
      }
      route == SETTINGS -> SettingsPage(onOpenBackup = { route = BACKUP }, onBack = { route = HOME })
      route == BACKUP || route == BACKUP_SETUP ->
          BackupPage(
              context = context,
              config = loaded,
              openSetup = route == BACKUP_SETUP,
              onBack = { route = SETTINGS },
          )
      route.startsWith(SENDER) -> {
        val account = senders.firstOrNull { it.key == route.removePrefix(SENDER) }
        if (account == null) {
          LaunchedEffect(Unit) { route = HOME }
        } else {
          SenderPage(
              context = context,
              account = account,
              onKeyChanged = { route = SENDER + it },
              onBack = { route = HOME },
          )
        }
      }
      else ->
          HomePage(
              context = context,
              config = loaded,
              senders = senders,
              isSmsPermissionGranted = isSmsPermissionGranted,
              onRequestSmsPermission = onRequestSmsPermission,
              isNotificationPermissionGranted = isNotificationPermissionGranted,
              onRequestNotificationPermission = onRequestNotificationPermission,
              companionDevices = companionDevices,
              onPairCompanion = onPairCompanion,
              onAddForward = {
                if (!isSmsPermissionGranted) onRequestSmsPermission()
                route = ADD
              },
              onOpenForward = { route = FORWARD + it },
              onOpenSender = { route = SENDER + it },
              onOpenSettings = { route = SETTINGS },
              onFixBackup = { route = BACKUP_SETUP },
          )
    }
  }
  }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomePage(
    context: Context,
    config: AppConfig,
    senders: List<SenderAccount>,
    isSmsPermissionGranted: Boolean,
    onRequestSmsPermission: () -> Unit,
    isNotificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    companionDevices: List<String>?,
    onPairCompanion: () -> Unit,
    onAddForward: () -> Unit,
    onOpenForward: (String) -> Unit,
    onOpenSender: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onFixBackup: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  val forwards = config.emails
  val active = forwards.count { it.enabled && it.isConfigured() }
  // Folder access can be taken away in Android's settings while the app is in the background,
  // so it is state, read again each time the screen resumes.
  val folderUri = config.backup.folderUri
  var folderWritable by remember(folderUri) { mutableStateOf(canWriteFolder(context, folderUri)) }
  LifecycleResumeEffect(folderUri) {
    folderWritable = canWriteFolder(context, folderUri)
    onPauseOrDispose {}
  }
  // Distinct addresses across the forwards that are on, for the status banner.
  val activeAddresses =
      forwards
          .filter { it.enabled && it.isConfigured() }
          .flatMap { it.recipients }
          .distinctBy { it.lowercase() }
          .size
  Scaffold(
      snackbarHost = { AppSnackbarHost() },
      modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
      topBar = {
        LargeTopAppBar(
            title = { Text("SMS2Email+") },
            actions = {
              IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
              }
            },
            scrollBehavior = scrollBehavior,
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
                .padding(bottom = 24.dp),
    ) {
      when {
        !isSmsPermissionGranted ->
            Banner(
                tone = BannerTone.ERROR,
                title = "SMS access is off",
                text = "Needed to forward messages.",
                action = "Allow",
                onAction = onRequestSmsPermission,
            )
        forwards.isEmpty() ->
            Banner(BannerTone.WARN, "Not forwarding yet", "Add a forward to start.")
        active == 0 ->
            Banner(BannerTone.WARN, "Not forwarding", "Turn on or finish setting up a forward.")
        else ->
            Banner(
                BannerTone.OK,
                if (activeAddresses == 1) "Forwarding to 1 address"
                else "Forwarding to $activeAddresses addresses",
                null,
            )
      }
      // Pairing applies to the whole phone; only on Android 17+ and until a device is paired.
      if (companionDevices != null && companionDevices.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        Banner(
            tone = BannerTone.NEUTRAL,
            title = "Verification codes may be delayed",
            text =
                "Android 17 holds back SMS with codes for 3 hours. Pair any Bluetooth device to " +
                    "avoid it; it does not need to stay connected.",
            action = "Pair",
            onAction = onPairCompanion,
        )
      }
      // Things left to do, for example after an import: like the permission banners, until done.
      if (config.backup.enabled && !folderWritable) {
        Spacer(Modifier.height(10.dp))
        Banner(
            tone = BannerTone.WARN,
            title = "Automatic backup can't save",
            text = "Allow access to the backup folder again.",
            action = "Fix",
            onAction = onFixBackup,
        )
      }
      val noPassword = senders.filter { it.sample.smtpPassword.isEmpty() }
      noPassword.forEach { account ->
        Spacer(Modifier.height(10.dp))
        Banner(
            tone = BannerTone.WARN,
            title = "App password needed",
            text = "${account.address} has no app password, so its forwards cannot send.",
            action = "Add",
            onAction = { onOpenSender(account.key) },
        )
      }
      if (isSmsPermissionGranted && !isNotificationPermissionGranted) {
        Spacer(Modifier.height(10.dp))
        Banner(
            tone = BannerTone.NEUTRAL,
            title = "Notifications are off",
            text = "Optional. Tells you when forwarding fails.",
            action = "Allow",
            onAction = onRequestNotificationPermission,
        )
      }

      if (forwards.isEmpty()) {
        SectionHeader("How it works")
        SectionCard {
          StepRow(1, StepTint.BLUE, "Send from", "An email account that sends your SMS")
          RowDivider()
          StepRow(2, StepTint.GREEN, "Send to", "Where they will arrive. Can be the same")
          RowDivider()
          StepRow(3, StepTint.GREY, "Options", "PGP encryption, which SIMs and messages", optional = true)
        }
      }

      SectionHeader("Forwards")
      SectionCard {
        forwards.forEachIndexed { index, email ->
          ListItem(
              modifier = Modifier.clickable { onOpenForward(email.id) },
              colors = transparentListItem(),
              overlineContent = {
                if (email.isConfigured()) {
                  Text("Forward ${index + 1}", modifier = Modifier.padding(bottom = 8.dp))
                } else {
                  ErrorText(
                      "Forward ${index + 1} · Incomplete",
                      style = LocalTextStyle.current,
                      topPadding = 0.dp,
                      modifier = Modifier.padding(bottom = 8.dp),
                  )
                }
              },
              headlineContent = {
                // Each address in its own pill, so a forward to several people reads clearly.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  if (email.recipients.isEmpty()) Text("No address yet")
                  email.recipients.forEach { AddressRow(it) }
                }
              },
              trailingContent = {
                Switch(
                    checked = email.enabled,
                    onCheckedChange = { on ->
                      scope.launch { updateEmail(context, email.id) { it.copy(enabled = on) } }
                    },
                )
              },
          )
          RowDivider()
        }
        ListItem(
            modifier = Modifier.clickable(onClick = onAddForward),
            colors = transparentListItem(),
            leadingContent = {
              Box(
                  modifier =
                      Modifier.size(40.dp)
                          .then(
                              if (forwards.isEmpty())
                                  Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                              else Modifier),
                  contentAlignment = Alignment.Center,
              ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = null,
                    tint =
                        if (forwards.isEmpty()) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                )
              }
            },
            headlineContent = {
              Text(
                  "Add forward",
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Medium,
              )
            },
        )
      }

      if (senders.isNotEmpty()) {
        SectionHeader("Accounts")
        SectionCard {
          senders.forEachIndexed { index, account ->
            if (index > 0) RowDivider()
            ListItem(
                modifier = Modifier.clickable { onOpenSender(account.key) },
                colors = transparentListItem(),
                leadingContent = { LetterAvatar(account.address, StepTint.BLUE) },
                headlineContent = { Text(account.address, maxLines = 1) },
                supportingContent = {
                  Text(
                      "${account.provider.label} · " +
                          if (account.forwardIds.size == 1) "1 forward"
                          else "${account.forwardIds.size} forwards",
                  )
                },
                trailingContent = { Chevron() },
            )
          }
        }
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Add forward: 1 Send from, 2 Send to, 3 Options
// ---------------------------------------------------------------------------------------------

private const val NEW_ACCOUNT = "new"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddForwardFlow(
    context: Context,
    senders: List<SenderAccount>,
    forwards: List<EmailPreference>,
    availableSims: List<AvailableSim>,
    isPhonePermissionGranted: Boolean,
    onRequestPhonePermission: () -> Unit,
    onClose: () -> Unit,
) {
  val showMessage = rememberShowMessage()
  val scope = rememberCoroutineScope()
  var step by rememberSaveable { mutableStateOf(1) }
  var senderChoice by rememberSaveable { mutableStateOf(senders.firstOrNull()?.key ?: NEW_ACCOUNT) }
  // New account form. The provider follows from the address.
  var address by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var host by rememberSaveable { mutableStateOf("") }
  var port by rememberSaveable { mutableStateOf("587") }
  var encryption by rememberSaveable { mutableStateOf(SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS) }
  var username by rememberSaveable { mutableStateOf("") }
  // Send to.
  var sameAddress by rememberSaveable { mutableStateOf(true) }
  // Kept as text so it survives rotation; parsed into addresses where used.
  var otherAddresses by rememberSaveable { mutableStateOf("") }
  var otherPending by rememberSaveable { mutableStateOf("") }
  // Options, kept on a draft so the PGP key choosers can write to it.
  var draft by rememberSaveable(stateSaver = ForwardSaver) { mutableStateOf(newEmailPreference()) }
  var testing by remember { mutableStateOf(false) }
  var copyingStep by rememberSaveable { mutableStateOf<Int?>(null) }

  fun back() {
    if (step > 1) step -= 1 else onClose()
  }
  BackHandler { back() }

  val provider = EmailProvider.forAddress(address)
  val senderEmail: EmailPreference? =
      if (senderChoice == NEW_ACCOUNT) newSenderOrNull(address, password, host, port, encryption, username)
      else senders.firstOrNull { it.key == senderChoice }?.sample
  val sendTo: List<String> =
      if (sameAddress) listOfNotNull(senderEmail?.senderAddress()?.takeIf { it.isNotBlank() })
      else withPending(parseRecipients(otherAddresses), otherPending)

  JourneyScaffold(
      title = "Add forward",
      progress = "$step of 3",
      onBack = ::back,
      primaryLabel = if (step < 3) "Next" else "Save",
      primaryEnabled =
          when (step) {
            1 -> senderEmail != null
            2 -> sendTo.isNotEmpty() && sendTo.all(::looksLikeEmail) &&
                (sameAddress || !pendingInvalid(otherPending))
            else -> draft.pgpMode == PgpMode.PGP_MODE_OFF || draft.isPgpConfigured()
          },
      onPrimary = {
        when (step) {
          1 -> step = 2
          2 -> {
            draft =
                draft.withSenderOf(senderEmail!!).copy(
                    recipients = sendTo,
                    inputs = draft.inputs.ifEmpty { allSims(availableSims) },
                )
            step = 3
          }
          else ->
              scope.launch {
                addEmail(context, draft.copy(enabled = true))
                onClose()
              }
        }
      },
      secondary =
          if (step == 3) {
            {
              // Lets the user try the forward before saving it.
              FilledTonalButton(
                  onClick = {
                    testing = true
                    val forward = draft
                    scope.launch {
                      val result =
                          runCatching {
                            sendEmail(
                                context, SmsEvent.create("[TEST]", "This is a test SMS."), forward)
                          }
                      testing = false
                      showMessage(result.fold(
                                  { "Test sent to ${forward.emailTo}" },
                                  { "Sending failed: ${it.message ?: it.javaClass.simpleName}" }))
                    }
                  },
                  enabled = !testing && draft.isConfigured(),
                  modifier = Modifier.fillMaxWidth().height(52.dp),
              ) {
                Text(if (testing) "Sending…" else "Send a test SMS")
              }
            }
          } else null,
  ) {
    when (step) {
      1 -> {
        PageHeading(
            "Send from",
            "The email account that will send your SMS. It signs in with an app password, which " +
                "your email provider creates for apps like this one.")
        if (senders.isNotEmpty()) {
          SectionHeader("Saved accounts")
          SectionCard {
            senders.forEachIndexed { index, account ->
              if (index > 0) RowDivider()
              ListItem(
                  modifier = Modifier.clickable { senderChoice = account.key },
                  colors = transparentListItem(),
                  leadingContent = { LetterAvatar(account.address, StepTint.BLUE) },
                  headlineContent = { Text(account.address, maxLines = 1) },
                  supportingContent = { Text(account.provider.label) },
                  trailingContent = {
                    RadioButton(selected = senderChoice == account.key, onClick = null)
                  },
              )
            }
          }
          SectionHeader("Or")
          SectionCard {
            ListItem(
                modifier = Modifier.clickable { senderChoice = NEW_ACCOUNT },
                colors = transparentListItem(),
                leadingContent = {
                  Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                },
                headlineContent = {
                  InfoTitle(
                      "New account",
                      "Sign in with an email address and an app password. For Gmail, Outlook, " +
                          "Yahoo and iCloud the server settings will be filled in for you.",
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.Medium,
                  )
                },
                trailingContent = {
                  RadioButton(selected = senderChoice == NEW_ACCOUNT, onClick = null)
                },
            )
          }
        }
        if (senderChoice == NEW_ACCOUNT) {
          if (senders.isNotEmpty()) Spacer(Modifier.height(8.dp))
          NewAccountForm(
              context = context,
              provider = provider,
              address = address,
              onAddress = { address = it },
              password = password,
              onPassword = { password = it },
              host = host,
              onHost = { host = it },
              port = port,
              onPort = { port = it },
              encryption = encryption,
              onEncryption = { encryption = it },
              username = username,
              onUsername = { username = it },
          )
        }
      }
      2 -> {
        PageHeading(
            "Send to",
            "The addresses where your SMS will arrive. It can be the same address as Send from.")
        if (forwards.isNotEmpty()) CopyFromButton { copyingStep = 2 }
        SectionHeader("Address")
        SectionCard {
          ListItem(
              modifier = Modifier.clickable { sameAddress = true },
              colors = transparentListItem(),
              headlineContent = { Text("Same address") },
              supportingContent = { Text(senderEmail?.senderAddress().orEmpty()) },
              trailingContent = { RadioButton(selected = sameAddress, onClick = null) },
          )
          RowDivider()
          ListItem(
              modifier = Modifier.clickable { sameAddress = false },
              colors = transparentListItem(),
              headlineContent = {
                InfoTitle(
                    "Other addresses",
                    "One or more addresses. Everyone here will get the same email, and each " +
                        "of them will see the others.")
              },
              trailingContent = { RadioButton(selected = !sameAddress, onClick = null) },
          )
          if (!sameAddress) {
            RecipientsEditor(
                addresses = parseRecipients(otherAddresses),
                pending = otherPending,
                onPendingChange = { otherPending = it },
                onChange = { otherAddresses = it.joinToString(", ") },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
          }
        }
      }
      else -> {
        PageHeading(
            "Options",
            "PGP encryption, which SIMs and which messages. All of them are optional, and you " +
                "can change them later.")
        if (forwards.isNotEmpty()) CopyFromButton { copyingStep = 3 }
        OptionsSections(
            context = context,
            email = draft,
            onUpdate = { transform -> draft = transform(draft) },
            availableSims = availableSims,
            isPhonePermissionGranted = isPhonePermissionGranted,
            onRequestPhonePermission = onRequestPhonePermission,
            simsAsChecklist = true,
        )
      }
    }
  }

  copyingStep?.let { copyStep ->
    CopyFromDialog(
        forwards = forwards,
        what = if (copyStep == 2) "Send to addresses" else "PGP, SIM cards and filters",
        onDismiss = { copyingStep = null },
        onCopy = { from ->
          if (copyStep == 2) {
            sameAddress = false
            otherAddresses = from.recipients.joinToString(", ")
            otherPending = ""
          } else {
            draft =
                draft.copy(
                    pgpMode = from.pgpMode,
                    pgpProvider = from.pgpProvider,
                    pgpKeyIds = from.pgpKeyIds,
                    pgpSignKeyId = from.pgpSignKeyId,
                    inputs = from.inputs,
                    filters = from.filters,
                )
          }
          showMessage("Copied from the forward")
        },
    )
  }
}

/** The sign-in details typed in [NewAccountForm], or null while they are incomplete. */
private fun newSenderOrNull(
    address: String,
    password: String,
    host: String,
    port: String,
    encryption: SmtpEncryptionMode,
    username: String,
): EmailPreference? {
  val provider = EmailProvider.forAddress(address)
  val valid =
      looksLikeEmail(address) &&
          password.isNotBlank() &&
          (provider != EmailProvider.OTHER ||
              (host.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535))
  if (!valid) return null
  return newEmailPreference()
      .copy(
          smtpHost = if (provider == EmailProvider.OTHER) host.trim() else provider.host,
          smtpPort = if (provider == EmailProvider.OTHER) port.toInt() else provider.port,
          encryptionMode = if (provider == EmailProvider.OTHER) encryption else provider.encryption,
          smtpUser =
              if (provider == EmailProvider.OTHER) username.trim().ifBlank { address.trim() }
              else address.trim(),
          smtpPassword = if (provider == EmailProvider.GMAIL) password.replace(" ", "") else password,
          fromEmail = address.trim(),
      )
}

/** A full-screen form for a new send-from account, used from a forward's page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewAccountDialog(context: Context, onDismiss: () -> Unit, onSave: (EmailPreference) -> Unit) {
  var address by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var host by rememberSaveable { mutableStateOf("") }
  var port by rememberSaveable { mutableStateOf("587") }
  var encryption by rememberSaveable { mutableStateOf(SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS) }
  var username by rememberSaveable { mutableStateOf("") }
  val account = newSenderOrNull(address, password, host, port, encryption, username)
  androidx.compose.ui.window.Dialog(
      onDismissRequest = onDismiss,
      properties =
          androidx.compose.ui.window.DialogProperties(
              usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    JourneyScaffold(
        title = "New account",
        progress = "",
        onBack = onDismiss,
        primaryLabel = "Use this account",
        primaryEnabled = account != null,
        onPrimary = { account?.let(onSave) },
    ) {
      NewAccountForm(
          context = context,
          provider = EmailProvider.forAddress(address),
          address = address,
          onAddress = { address = it },
          password = password,
          onPassword = { password = it },
          host = host,
          onHost = { host = it },
          port = port,
          onPort = { port = it },
          encryption = encryption,
          onEncryption = { encryption = it },
          username = username,
          onUsername = { username = it },
      )
    }
  }
}

/**
 * Chooses which account a forward sends from: one of the existing accounts or a new one. "Edit
 * account" opens the chosen account's own page, where its password and server live.
 */
@Composable
private fun SendFromDialog(
    senders: List<SenderAccount>,
    currentKey: String,
    onDismiss: () -> Unit,
    onPick: (SenderAccount) -> Unit,
    onNewAccount: () -> Unit,
    onEditAccount: () -> Unit,
) {
  var selected by rememberSaveable { mutableStateOf(currentKey) }
  ModernDialog(
      icon = Icons.Outlined.AccountCircle,
      title = "Send from",
      subtitle = "The email account this forward sends from.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons(dismissLabel = "Cancel", onDismiss = onDismiss, confirmLabel = "Save") {
          senders.firstOrNull { it.key == selected }?.let { if (it.key != currentKey) onPick(it) }
          onDismiss()
        }
      },
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
      senders.forEachIndexed { index, account ->
        if (index > 0) RowDivider()
        ListItem(
            modifier = Modifier.clickable { selected = account.key },
            colors = transparentListItem(),
            leadingContent = { LetterAvatar(account.address, StepTint.BLUE) },
            headlineContent = { Text(account.address) },
            supportingContent = { Text(account.provider.label) },
            trailingContent = { RadioButton(selected = selected == account.key, onClick = null) },
        )
      }
      if (senders.isNotEmpty()) RowDivider()
      ListItem(
          modifier = Modifier.clickable(onClick = onNewAccount),
          colors = transparentListItem(),
          leadingContent = {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
              Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
          },
          headlineContent = { Text("New account", color = MaterialTheme.colorScheme.primary) },
      )
    }
    TextButton(onClick = onEditAccount) { Text("Edit ${senders.firstOrNull { it.key == currentKey }?.address ?: "this account"}") }
  }
}

/**
 * Picks an existing forward to copy settings from, while adding a new one. [what] says which
 * settings, for example "Send to addresses".
 */
@Composable
private fun CopyFromDialog(
    forwards: List<EmailPreference>,
    what: String,
    onDismiss: () -> Unit,
    onCopy: (EmailPreference) -> Unit,
) {
  var selected by rememberSaveable { mutableStateOf(forwards.firstOrNull()?.id) }
  ModernDialog(
      icon = Icons.Outlined.ContentCopy,
      title = "Copy from a forward",
      subtitle = "Its $what will be copied into this new forward. You can still change them.",
      onDismiss = onDismiss,
      actions = {
        DialogButtons(
            dismissLabel = "Cancel",
            onDismiss = onDismiss,
            confirmLabel = "Copy",
            confirmEnabled = selected != null,
        ) {
          forwards.firstOrNull { it.id == selected }?.let(onCopy)
          onDismiss()
        }
      },
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
      forwards.forEachIndexed { index, forward ->
        if (index > 0) RowDivider()
        ListItem(
            modifier = Modifier.clickable { selected = forward.id },
            colors = transparentListItem(),
            overlineContent = { Text("Forward ${index + 1}") },
            headlineContent = { Text(forward.recipients.joinToString("\n").ifBlank { "No address" }) },
            trailingContent = { RadioButton(selected = selected == forward.id, onClick = null) },
        )
      }
    }
  }
}

/** The "Copy from another forward" button under a journey page's heading. */
@Composable
private fun CopyFromButton(onClick: () -> Unit) {
  OutlinedButton(onClick = onClick, modifier = Modifier.padding(start = 4.dp, top = 12.dp)) {
    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.size(8.dp))
    Text("Copy from another forward")
  }
}

@Composable
private fun NewAccountForm(
    context: Context,
    provider: EmailProvider,
    address: String,
    onAddress: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    host: String,
    onHost: (String) -> Unit,
    port: String,
    onPort: (String) -> Unit,
    encryption: SmtpEncryptionMode,
    onEncryption: (SmtpEncryptionMode) -> Unit,
    username: String,
    onUsername: (String) -> Unit,
) {
  var showGenerate by rememberSaveable { mutableStateOf(false) }
  val known = provider != EmailProvider.OTHER
  val typedDomain = address.contains('@') && address.substringAfterLast('@').contains('.')
  SectionHeader("New account")
  SectionCard {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Shown once the address looks finished (has a dot after the @), not while typing it.
      val addressError = typedDomain && !looksLikeEmail(address)
      OutlinedTextField(
          value = address,
          onValueChange = onAddress,
          label = { Text("Email address") },
          isError = addressError,
          supportingText =
              when {
                addressError -> {
                  { Text("Not a valid email address") }
                }
                known -> {
                  { Text("${provider.label} · server settings will be filled in for you") }
                }
                else -> null
              },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          modifier = Modifier.fillMaxWidth(),
      )
      PasswordField(value = password, onValueChange = onPassword, label = "App password")
      OutlinedButton(onClick = { showGenerate = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Generate app password")
      }
      if (!known && typedDomain) {
        Text(
            "Enter your provider’s SMTP settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        OutlinedTextField(
            value = host,
            onValueChange = onHost,
            label = { Text("SMTP server") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = port,
            onValueChange = { onPort(it.filter(Char::isDigit).take(5)) },
            label = { Text("Port") },
            isError = port.isNotEmpty() && (port.toIntOrNull() ?: 0) !in 1..65535,
            supportingText =
                if (port.isNotEmpty() && (port.toIntOrNull() ?: 0) !in 1..65535) {
                  { Text("A number from 1 to 65535") }
                } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        EncryptionMenu(value = encryption, onSelect = onEncryption)
        if (encryption == SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE) {
          ErrorText("Without encryption your password and messages will travel unprotected.")
        }
        OutlinedTextField(
            value = username,
            onValueChange = onUsername,
            label = { Text("Username (if not the email address)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
  if (showGenerate) GenerateAppPasswordDialog(context, provider) { showGenerate = false }
}

/** Points the user at their provider's page for creating an app password. */
@Composable
private fun GenerateAppPasswordDialog(
    context: Context,
    detected: EmailProvider,
    onDismiss: () -> Unit,
) {
  val names =
      mapOf(
          EmailProvider.GMAIL to "Google (Gmail)",
          EmailProvider.OUTLOOK to "Microsoft (Outlook, Hotmail)",
          EmailProvider.YAHOO to "Yahoo",
          EmailProvider.ICLOUD to "Apple (iCloud)",
      )
  val order = names.keys.sortedBy { if (it == detected) 0 else 1 }
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text("Generate an app password") },
      text = {
        Column {
          Text(
              "Your email provider creates it. Open its page, create an app password named " +
                  "“SMS2Email+”, then paste it here.",
              style = MaterialTheme.typography.bodyMedium,
          )
          Spacer(Modifier.height(8.dp))
          order.forEach { option ->
            ListItem(
                modifier =
                    Modifier.clickable {
                      context.startActivity(
                          Intent(Intent.ACTION_VIEW, Uri.parse(option.appPasswordHelp)))
                      onDismiss()
                    },
                colors = transparentListItem(),
                headlineContent = { Text(names.getValue(option)) },
                supportingContent =
                    if (option == detected) {
                      { Text("Your provider") }
                    } else null,
                trailingContent = { Chevron() },
            )
          }
          Text(
              "Another provider? Look for “app passwords” in its security settings.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(top = 8.dp),
          )
        }
      },
      confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
  )
}

// ---------------------------------------------------------------------------------------------
// A forward
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForwardPage(
    context: Context,
    email: EmailPreference,
    availableSims: List<AvailableSim>,
    isPhonePermissionGranted: Boolean,
    onRequestPhonePermission: () -> Unit,
    senders: List<SenderAccount>,
    onOpenSender: () -> Unit,
    onBack: () -> Unit,
) {
  val showMessage = rememberShowMessage()
  val scope = rememberCoroutineScope()
  var editAddress by rememberSaveable { mutableStateOf(false) }
  var chooseSender by rememberSaveable { mutableStateOf(false) }
  var newAccount by rememberSaveable { mutableStateOf(false) }
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  var testing by remember { mutableStateOf(false) }
  val update: ((EmailPreference) -> EmailPreference) -> Unit = { transform ->
    scope.launch { updateEmail(context, email.id, transform) }
  }
  Scaffold(
      snackbarHost = { AppSnackbarHost() },
      topBar = {
        TopAppBar(
            title = { Text("Forward") },
            navigationIcon = {
              IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
              }
            },
            actions = {
              Switch(
                  checked = email.enabled,
                  onCheckedChange = { on -> update { it.copy(enabled = on) } },
                  modifier = Modifier.padding(end = 12.dp),
              )
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
        )
      },
      bottomBar = {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .background(pageBackground())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        ) {
          FilledTonalButton(
              onClick = {
                testing = true
                scope.launch {
                  val result =
                      runCatching {
                        sendEmail(context, SmsEvent.create("[TEST]", "This is a test SMS."), email)
                      }
                  testing = false
                  showMessage(result.fold(
                              { "Test sent to ${email.emailTo}" },
                              { "Sending failed: ${it.message ?: it.javaClass.simpleName}" }))
                }
              },
              enabled = email.isConfigured() && !testing,
              modifier = Modifier.fillMaxWidth().height(52.dp),
          ) {
            Text(if (testing) "Sending…" else "Send a test SMS")
          }
          TextButton(
              onClick = { confirmRemove = true },
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          ) {
            Text("Remove forward", color = MaterialTheme.colorScheme.error)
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
    ) {
      SectionCard {
        ListItem(
            modifier = Modifier.clickable { chooseSender = true },
            colors = transparentListItem(),
            leadingContent = { LetterAvatar(email.senderAddress(), StepTint.BLUE) },
            overlineContent = { Text("Send from") },
            headlineContent = { Text(email.senderAddress().ifBlank { "Not set up" }, maxLines = 1) },
            trailingContent = { Chevron() },
        )
        RowDivider()
        ListItem(
            modifier = Modifier.clickable { editAddress = true },
            colors = transparentListItem(),
            leadingContent = { LetterAvatar(email.recipients.firstOrNull().orEmpty(), StepTint.GREEN) },
            overlineContent = { Text("Send to") },
            headlineContent = {
              Text(
                  email.recipients.joinToString("\n").ifBlank { "Not set up" },
                  maxLines = 4,
                  overflow = TextOverflow.Ellipsis,
              )
            },
            trailingContent = { Chevron() },
        )
      }
      OptionsSections(
          context = context,
          email = email,
          onUpdate = update,
          availableSims = availableSims,
          isPhonePermissionGranted = isPhonePermissionGranted,
          onRequestPhonePermission = onRequestPhonePermission,
          simsAsChecklist = false,
      )
    }
  }

  if (chooseSender) {
    SendFromDialog(
        senders = senders,
        currentKey = email.senderKey(),
        onDismiss = { chooseSender = false },
        onPick = { account -> update { it.withSenderOf(account.sample) } },
        onNewAccount = {
          chooseSender = false
          newAccount = true
        },
        onEditAccount = {
          chooseSender = false
          onOpenSender()
        },
    )
  }
  if (newAccount) {
    NewAccountDialog(
        context = context,
        onDismiss = { newAccount = false },
        onSave = { account ->
          update { it.withSenderOf(account) }
          newAccount = false
        },
    )
  }
  if (editAddress) {
    RecipientsDialog(
        initial = email.recipients,
        onDismiss = { editAddress = false },
        onSave = { list -> update { it.copy(recipients = list) } },
    )
  }
  if (confirmRemove) {
    ConfirmDialog(
        title = "Remove this forward?",
        text = "SMS will no longer be sent to ${email.emailTo.ifBlank { "this address" }}.",
        confirmLabel = "Remove",
        onConfirm = {
          scope.launch {
            removeEmail(context, email.id)
            onBack()
          }
        },
        onDismiss = { confirmRemove = false },
    )
  }
}

/** Privacy and Which SMS, shared by step 3 of the journey and the forward page. */
@Composable
private fun OptionsSections(
    context: Context,
    email: EmailPreference,
    onUpdate: ((EmailPreference) -> EmailPreference) -> Unit,
    availableSims: List<AvailableSim>,
    isPhonePermissionGranted: Boolean,
    onRequestPhonePermission: () -> Unit,
    simsAsChecklist: Boolean,
) {
  var showPgpInfo by rememberSaveable { mutableStateOf(false) }
  var showSims by rememberSaveable { mutableStateOf(false) }
  var showFilters by rememberSaveable { mutableStateOf(false) }
  val pgpOn = email.pgpMode == PgpMode.PGP_MODE_SIGN_AND_ENCRYPT

  SectionHeader("Privacy")
  SectionCard {
    ListItem(
        colors = transparentListItem(),
        headlineContent = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PGP encryption")
            IconButton(onClick = { showPgpInfo = true }, modifier = Modifier.size(32.dp)) {
              Icon(
                  Icons.Outlined.Info,
                  contentDescription = "About PGP encryption",
                  modifier = Modifier.size(18.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        supportingContent = { Text(if (pgpOn) "On" else "Sign and encrypt each email") },
        trailingContent = {
          Switch(
              checked = pgpOn,
              onCheckedChange = { on ->
                // With exactly one PGP app installed, pick it; otherwise the user chooses.
                val only = findOpenPgpProviders(context).singleOrNull()?.packageName
                onUpdate {
                  if (!on) it.copy(pgpMode = PgpMode.PGP_MODE_OFF)
                  else
                      it.copy(
                          pgpMode = PgpMode.PGP_MODE_SIGN_AND_ENCRYPT,
                          pgpProvider = it.pgpProvider.ifBlank { only ?: "" },
                      )
                }
              },
          )
        },
    )
    if (pgpOn) PgpRows(context, email, onUpdate, onShowInfo = { showPgpInfo = true })
  }

  SectionHeader("Which SMS")
  SectionCard {
    when {
      !isPhonePermissionGranted ->
          ListItem(
              colors = transparentListItem(),
              headlineContent = {
                InfoTitle(
                    "SIM cards",
                    "SMS from all SIMs will be forwarded. Allow SIM access to choose specific SIMs.")
              },
              supportingContent = { Text("All SIMs") },
              trailingContent = { TextButton(onClick = onRequestPhonePermission) { Text("Allow") } },
          )
      availableSims.size < 2 ->
          ListItem(
              colors = transparentListItem(),
              headlineContent = { Text("SIM cards") },
              supportingContent = {
                Text(
                    if (availableSims.isEmpty()) "No SIM detected"
                    else "SIM ${availableSims[0].slotIndex + 1} · ${availableSims[0].label}")
              },
          )
      simsAsChecklist -> SimChecklist(email.inputs, availableSims) { inputs -> onUpdate { it.copy(inputs = inputs) } }
      else ->
          ListItem(
              modifier = Modifier.clickable { showSims = true },
              colors = transparentListItem(),
              headlineContent = { Text("SIM cards") },
              supportingContent = { Text(simSummary(email.inputs, availableSims)) },
              trailingContent = { Chevron() },
          )
    }
    RowDivider()
    FiltersRow(email.filters) { showFilters = true }
  }

  if (showFilters) {
    FiltersPage(
        filters = email.filters,
        availableSims = availableSims,
        forwardInputs = email.inputs,
        onChange = { filters -> onUpdate { it.copy(filters = filters) } },
        onClose = { showFilters = false },
    )
  }

  if (showPgpInfo) {
    AlertDialog(
        onDismissRequest = { showPgpInfo = false },
        title = { Text("PGP encryption") },
        text = {
          Text(
              "Each email will be signed by this phone and encrypted so only the recipient can " +
                  "read it, in mail apps such as Thunderbird. The subject will just be \"SMS\"; " +
                  "if encryption fails, nothing will be sent.\n\n" +
                  "It needs a PGP app on this phone that holds the keys, for example:\n" +
                  "•  OpenKeychain\n•  PGPony\n•  any other app supporting the OpenPGP API\n\n" +
                  "Tip: a signing key without a passphrase, made just for this phone, keeps " +
                  "forwarding working when you are not around.")
        },
        confirmButton = { TextButton(onClick = { showPgpInfo = false }) { Text("Got it") } },
    )
  }
  if (showSims) {
    AlertDialog(
        onDismissRequest = { showSims = false },
        title = { Text("Which SMS") },
        text = {
          Column {
            SimChecklist(email.inputs, availableSims) { inputs -> onUpdate { it.copy(inputs = inputs) } }
          }
        },
        confirmButton = { TextButton(onClick = { showSims = false }) { Text("Done") } },
    )
  }
}

@Composable
private fun SimChecklist(
    inputs: List<SimInput>,
    availableSims: List<AvailableSim>,
    onChange: (List<SimInput>) -> Unit,
) {
  val current = inputs.ifEmpty { allSims(availableSims) }
  val enabledCount = availableSims.count { sim -> current.isSimEnabled(sim) }
  availableSims.forEachIndexed { index, sim ->
    if (index > 0) RowDivider()
    val checked = current.isSimEnabled(sim)
    // At least one SIM stays selected, otherwise nothing would ever be forwarded.
    val canToggle = !checked || enabledCount > 1
    ListItem(
        modifier =
            Modifier.clickable(enabled = canToggle) {
              onChange(
                  availableSims.map { s ->
                    val old = current.firstOrNull { it.slotIndex == s.slotIndex }
                    SimInput(
                        id = old?.id ?: "slot-${s.slotIndex}",
                        slotIndex = s.slotIndex,
                        subscriptionId = s.subscriptionId,
                        label = s.label,
                        enabled = if (s.slotIndex == sim.slotIndex) !checked else old?.enabled ?: true,
                    )
                  })
            },
        colors = transparentListItem(),
        headlineContent = { Text("SIM ${sim.slotIndex + 1}") },
        supportingContent = { Text(sim.label) },
        trailingContent = { Checkbox(checked = checked, onCheckedChange = null, enabled = canToggle) },
    )
  }
}

private fun List<SimInput>.isSimEnabled(sim: AvailableSim) =
    firstOrNull { it.slotIndex == sim.slotIndex }?.enabled ?: true

private fun allSims(availableSims: List<AvailableSim>) =
    availableSims.map { SimInput("slot-${it.slotIndex}", it.slotIndex, it.subscriptionId, it.label) }

private fun simSummary(inputs: List<SimInput>, availableSims: List<AvailableSim>): String {
  val on = availableSims.filter { inputs.isSimEnabled(it) }
  return when (on.size) {
    availableSims.size -> "All SIMs"
    1 -> "SIM ${on[0].slotIndex + 1} only"
    else -> on.joinToString { "SIM ${it.slotIndex + 1}" }
  }
}

// ---------------------------------------------------------------------------------------------
// A send-from account
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SenderPage(
    context: Context,
    account: SenderAccount,
    onKeyChanged: (String) -> Unit,
    onBack: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var editPassword by rememberSaveable { mutableStateOf(false) }
  var editServer by rememberSaveable { mutableStateOf(false) }
  val sample = account.sample
  fun updateAll(transform: (EmailPreference) -> EmailPreference) {
    val newKey = transform(sample).senderKey()
    scope.launch {
      updateEmails(context, { it.senderKey() == account.key }, transform)
      if (newKey != account.key) onKeyChanged(newKey)
    }
  }
  Scaffold(
      snackbarHost = { AppSnackbarHost() },
      topBar = {
        TopAppBar(
            title = { Text(account.address, maxLines = 1) },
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
    ) {
      SectionHeader("Sign-in")
      SectionCard {
        ListItem(
            colors = transparentListItem(),
            overlineContent = { Text("Provider") },
            headlineContent = { Text(account.provider.label) },
        )
        RowDivider()
        ListItem(
            modifier = Modifier.clickable { editPassword = true },
            colors = transparentListItem(),
            overlineContent = {
              Text(if (account.provider == EmailProvider.OTHER) "Password" else "App password")
            },
            headlineContent = {
              if (sample.smtpPassword.isEmpty()) {
                ErrorText("Not set", style = LocalTextStyle.current, topPadding = 0.dp)
              } else {
                Text("••••••••••••")
              }
            },
            trailingContent = { Chevron() },
        )
      }
      SectionHeader("More")
      SectionCard {
        ListItem(
            modifier = Modifier.clickable { editServer = true },
            colors = transparentListItem(),
            headlineContent = { Text("Server settings") },
            supportingContent = {
              Text(
                  if (account.provider != EmailProvider.OTHER &&
                      sample.smtpPort == account.provider.port &&
                      sample.encryptionMode == account.provider.encryption)
                      "Automatic for ${account.provider.label}"
                  else "${sample.smtpHost} · ${sample.smtpPort} · ${sample.encryptionMode.label()}")
            },
            trailingContent = { Chevron() },
        )
      }
      Spacer(Modifier.height(24.dp))
      Text(
          text =
              (if (account.forwardIds.size == 1) "Used by 1 forward."
              else "Used by ${account.forwardIds.size} forwards.") +
                  " Remove its forwards to remove this account.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
      )
    }
  }

  if (editPassword) {
    TextInputDialog(
        title = if (account.provider == EmailProvider.OTHER) "Password" else "App password",
        label = "New password",
        initial = "",
        password = true,
        isValid = { it.isNotBlank() },
        onDismiss = { editPassword = false },
        onSave = { value ->
          val clean = if (account.provider == EmailProvider.GMAIL) value.replace(" ", "") else value
          updateAll { it.copy(smtpPassword = clean) }
        },
    )
  }
  if (editServer) {
    ServerDialog(
        sample = sample,
        onDismiss = { editServer = false },
        onSave = { host, port, mode, user ->
          updateAll { it.copy(smtpHost = host, smtpPort = port, encryptionMode = mode, smtpUser = user) }
        },
    )
  }
}

@Composable
private fun ServerDialog(
    sample: EmailPreference,
    onDismiss: () -> Unit,
    onSave: (String, Int, SmtpEncryptionMode, String) -> Unit,
) {
  var host by rememberSaveable { mutableStateOf(sample.smtpHost) }
  var port by rememberSaveable { mutableStateOf(sample.smtpPort.toString()) }
  var mode by rememberSaveable { mutableStateOf(sample.encryptionMode) }
  var user by rememberSaveable { mutableStateOf(sample.smtpUser) }
  val valid = host.isNotBlank() && (port.toIntOrNull() ?: 0) in 1..65535 && user.isNotBlank()
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text("Server settings") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(host, { host = it }, label = { Text("SMTP server") }, singleLine = true)
          OutlinedTextField(
              port,
              { port = it.filter(Char::isDigit).take(5) },
              label = { Text("Port") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          )
          EncryptionMenu(value = mode, onSelect = { mode = it })
          OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
        }
      },
      confirmButton = {
        TextButton(
            enabled = valid,
            onClick = {
              onSave(host.trim(), port.toInt(), mode, user.trim())
              onDismiss()
            },
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

// ---------------------------------------------------------------------------------------------
// PGP app and keys
// ---------------------------------------------------------------------------------------------

private enum class OpenPgpStep {
  RECIPIENT,
  SIGNER,
  CHECK,
}

@Composable
private fun ColumnScope.PgpRows(
    context: Context,
    email: EmailPreference,
    onUpdate: ((EmailPreference) -> EmailPreference) -> Unit,
    onShowInfo: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var providers by remember { mutableStateOf(findOpenPgpProviders(context)) }
  val currentEmail by rememberUpdatedState(email)
  var status by remember { mutableStateOf<String?>(null) }
  var statusIsError by remember { mutableStateOf(true) }
  var pendingStep by remember { mutableStateOf<OpenPgpStep?>(null) }
  var choosingApp by remember { mutableStateOf(false) }
  lateinit var launcher: ActivityResultLauncher<IntentSenderRequest>

  fun <T> handle(step: OpenPgpStep, result: OpenPgpResult<T>, onDone: (T) -> Unit) {
    when (result) {
      is OpenPgpResult.Done -> onDone(result.value)
      is OpenPgpResult.NeedsUser -> {
        pendingStep = step
        launcher.launch(IntentSenderRequest.Builder(result.pendingIntent.intentSender).build())
      }
    }
  }

  fun attempt(step: OpenPgpStep, previous: Intent? = null) {
    status = null
    scope.launch {
      val target = currentEmail
      val provider = target.pgpProvider
      runCatching {
            when (step) {
              OpenPgpStep.RECIPIENT ->
                  handle(
                      step,
                      selectRecipientKeys(
                          context, provider, keyAddresses(target), previous),
                  ) { ids ->
                    onUpdate { it.copy(pgpKeyIds = ids) }
                  }
              OpenPgpStep.SIGNER ->
                  handle(step, selectSigningKey(context, provider, previous)) { id ->
                    onUpdate { it.copy(pgpSignKeyId = id) }
                  }
              OpenPgpStep.CHECK ->
                  handle(
                      step,
                      signAndEncrypt(
                          context,
                          provider,
                          secretMimeEntity(
                              SmsEvent.create("[TEST]", "Encryption check"), target.inputs),
                          target.pgpKeyIds,
                          target.pgpSignKeyId,
                          previous,
                      ),
                  ) {
                    status = "Signing and encryption work."
                    statusIsError = false
                  }
            }
          }
          .onFailure {
            status = it.message
            statusIsError = true
          }
    }
  }

  launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
          result ->
        val step = pendingStep ?: return@rememberLauncherForActivityResult
        pendingStep = null
        val data = result.data
        if (result.resultCode != android.app.Activity.RESULT_OK || data == null) {
          status = "Cancelled in the PGP app."
          statusIsError = true
          return@rememberLauncherForActivityResult
        }
        attempt(step, data)
      }

  RowDivider()
  if (providers.isEmpty()) {
    ListItem(
        colors = transparentListItem(),
        headlineContent = {
          ErrorText("No PGP app installed", style = LocalTextStyle.current, topPadding = 0.dp)
        },
        supportingContent = { Text("Install one, then check again.") },
        trailingContent = {
          Row {
            TextButton(onClick = onShowInfo) { Text("Which?") }
            TextButton(
                onClick = {
                  providers = findOpenPgpProviders(context)
                  providers.singleOrNull()?.let { only ->
                    onUpdate { it.copy(pgpProvider = it.pgpProvider.ifBlank { only.packageName }) }
                  }
                }) {
                  Text("Check")
                }
          }
        },
    )
    return
  }

  val appLabel = providers.firstOrNull { it.packageName == email.pgpProvider }?.label
  val keyWarnings = rememberKeyWarnings(context, email, installed = appLabel != null)
  val keyLabels = rememberKeyLabels(context, email, installed = appLabel != null)
  // Keys as their email addresses, or as IDs while the PGP app hasn't said which emails they have.
  fun keyNames(keyIds: List<Long>) =
      keyIds.flatMap { keyLabels[it] ?: listOf(formatKeyId(it)) }.distinctBy { it.lowercase() }
          .joinToString()
  ListItem(
      modifier =
          Modifier.clickable {
            providers = findOpenPgpProviders(context)
            choosingApp = true
          },
      colors = transparentListItem(),
      headlineContent = { Text("PGP app") },
      supportingContent = {
        when {
          email.pgpProvider.isBlank() -> ErrorText("Choose an app")
          appLabel == null -> ErrorText("Not installed any more")
          else -> Text(appLabel)
        }
      },
      trailingContent = { Chevron() },
  )
  if (appLabel != null) {
    RowDivider()
    ListItem(
        modifier = Modifier.clickable { attempt(OpenPgpStep.RECIPIENT) },
        colors = transparentListItem(),
        headlineContent = {
          val sender = email.senderAddress()
          val senderIsRecipient =
              sender.isBlank() || email.recipients.any { it.equals(sender, ignoreCase = true) }
          InfoTitle(
              "Recipient key",
              "Each email will be encrypted to the keys ticked here, and only they will be able " +
                  "to read it. Tick one public key for each recipient." +
                  if (senderIsRecipient) ""
                  else "\n\nAlso tick your own key for $sender. Without it, you won't be able to " +
                      "read the emails in that account's Sent folder.")
        },
        supportingContent = {
          Column {
            Text(
                email.pgpKeyIds.takeIf { it.isNotEmpty() }?.let { keyNames(it) }
                    ?: "Not chosen",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ErrorLines(
                if (email.pgpKeyIds.isEmpty()) listOf("Choose a key, or the SMS won't be sent.")
                else keyWarnings)
          }
        },
        trailingContent = { Chevron() },
    )
    RowDivider()
    ListItem(
        modifier = Modifier.clickable { attempt(OpenPgpStep.SIGNER) },
        colors = transparentListItem(),
        headlineContent = {
          InfoTitle(
              "Signing key",
              "Your private key. Each email will be signed with it, so recipients can check " +
                  "that the SMS came from you and wasn't changed on the way. A key for " +
                  "${email.senderAddress().ifBlank { "the Send from address" }} is best.")
        },
        supportingContent = {
          Column {
            Text(
                email.pgpSignKeyId.takeIf { it != 0L }?.let { id ->
                  // The signing key signs as Send from, so that is the email to show.
                  keyLabels[id]
                      ?.let { e ->
                        e.filter { it.equals(email.senderAddress(), ignoreCase = true) }.ifEmpty { e }
                      }
                      ?.joinToString() ?: formatKeyId(id)
                } ?: "Not chosen",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ErrorLines(
                if (email.pgpSignKeyId == 0L)
                    listOf("Choose your private key, or the SMS won't be sent.")
                else emptyList())
          }
        },
        trailingContent = { Chevron() },
    )
    if (email.isPgpConfigured()) {
      RowDivider()
      ListItem(
          colors = transparentListItem(),
          headlineContent = { Text("Check that signing and encryption work") },
          trailingContent = { TextButton(onClick = { attempt(OpenPgpStep.CHECK) }) { Text("Check") } },
      )
    }
    status?.let {
      Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        ResultBox(
            ok = !statusIsError,
            title = if (statusIsError) "Check failed" else "Check passed",
            text = it,
        )
      }
    }
  }

  if (choosingApp) {
    ChoiceDialog(
        title = "PGP app",
        options = providers,
        label = OpenPgpProvider::label,
        selected = providers.firstOrNull { it.packageName == email.pgpProvider },
        onDismiss = { choosingApp = false },
        onSelect = { chosen ->
          status = null
          onUpdate {
            if (it.pgpProvider == chosen.packageName) it
            // Key IDs belong to the app that holds the keys, so a new app means choosing again.
            else it.copy(pgpProvider = chosen.packageName, pgpKeyIds = emptyList(), pgpSignKeyId = 0L)
          }
        },
    )
  }
}


// ---------------------------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JourneyScaffold(
    title: String,
    progress: String,
    onBack: () -> Unit,
    primaryLabel: String,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
    secondary: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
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
            actions = {
              Text(
                  progress,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(end = 16.dp),
              )
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = pageBackground()),
        )
      },
      bottomBar = {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .background(pageBackground())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                secondary?.invoke()
                Button(
                    onClick = onPrimary,
                    enabled = primaryEnabled,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                  Text(primaryLabel)
                }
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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        content = content,
    )
  }
}

@Composable
private fun PageHeading(title: String, info: String) {
  Box(Modifier.padding(start = 4.dp, top = 8.dp)) {
    InfoTitle(title, info, style = MaterialTheme.typography.headlineMedium)
  }
}

@Composable
internal fun SectionHeader(text: String, info: String? = null) {
  if (info == null) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp),
    )
  } else {
    // The info button is taller than the text, so less padding keeps the same spacing.
    Box(Modifier.padding(start = 4.dp, top = 14.dp)) {
      InfoTitle(
          text,
          info,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
internal fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = cardBackground()),
  ) {
    Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
  }
}

@Composable
internal fun RowDivider() {
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
internal fun Chevron() {
  Icon(
      Icons.AutoMirrored.Outlined.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable internal fun transparentListItem() = ListItemDefaults.colors(containerColor = Color.Transparent)

private enum class StepTint {
  BLUE,
  GREEN,
  GREY,
}

@Composable
private fun tintColors(tint: StepTint): Pair<Color, Color> {
  val dark = isSystemInDarkTheme()
  return when (tint) {
    StepTint.BLUE ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    StepTint.GREEN ->
        if (dark) Color(0xFF1E4D33) to Color(0xFFA6E9C0) else Color(0xFFDDF3E4) to Color(0xFF1E7A43)
    StepTint.GREY ->
        MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
  }
}

@Composable
private fun LetterAvatar(text: String, tint: StepTint) {
  val (bg, fg) = tintColors(tint)
  Box(
      modifier = Modifier.size(40.dp).background(bg, CircleShape),
      contentAlignment = Alignment.Center,
  ) {
    Text(
        text.trim().firstOrNull()?.uppercase() ?: "?",
        color = fg,
        fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun StepRow(number: Int, tint: StepTint, title: String, text: String, optional: Boolean = false) {
  ListItem(
      colors = transparentListItem(),
      leadingContent = { LetterAvatar(number.toString(), tint) },
      headlineContent = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(title)
          if (optional) {
            Text(
                " · optional",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      },
      supportingContent = { Text(text) },
  )
}

internal enum class BannerTone {
  OK,
  WARN,
  ERROR,
  NEUTRAL,
}

@Composable
internal fun Banner(
    tone: BannerTone,
    title: String,
    text: String?,
    action: String? = null,
    onAction: () -> Unit = {},
) {
  val dark = isSystemInDarkTheme()
  val (bg, fg) =
      when (tone) {
        BannerTone.OK ->
            if (dark) Color(0xFF173D28) to Color(0xFFA6E9C0) else Color(0xFFDDF3E4) to Color(0xFF1E7A43)
        BannerTone.WARN ->
            if (dark) Color(0xFF453411) to Color(0xFFF5D38A) else Color(0xFFFFF1D2) to Color(0xFF7A5200)
        BannerTone.ERROR ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        BannerTone.NEUTRAL -> cardBackground() to MaterialTheme.colorScheme.onSurface
      }
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = bg, contentColor = fg),
  ) {
    Row(
        modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (tone == BannerTone.OK) {
        Box(Modifier.size(9.dp).background(fg, CircleShape))
        Spacer(Modifier.size(10.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        text?.let {
          Text(
              it,
              style = MaterialTheme.typography.bodySmall,
              color = if (tone == BannerTone.NEUTRAL) MaterialTheme.colorScheme.onSurfaceVariant else fg,
              modifier = Modifier.padding(top = 2.dp),
          )
        }
      }
      if (action != null) {
        if (tone == BannerTone.NEUTRAL) {
          TextButton(onClick = onAction) { Text(action) }
        } else {
          Button(onClick = onAction) { Text(action) }
        }
      }
    }
  }
}

@Composable
internal fun pageBackground(): Color = MaterialTheme.colorScheme.surfaceContainerLow

@Composable internal fun cardBackground(): Color = MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
internal fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean = false,
    supportingText: String? = null,
) {
  var visible by rememberSaveable { mutableStateOf(false) }
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label) },
      singleLine = true,
      isError = isError,
      supportingText = supportingText?.let { { Text(it) } },
      visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
      trailingIcon = {
        IconButton(onClick = { visible = !visible }) {
          Icon(
              if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
              contentDescription = if (visible) "Hide password" else "Show password",
          )
        }
      },
      modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    isValid: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
  var value by rememberSaveable { mutableStateOf(initial) }
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = {
        if (password) {
          PasswordField(value, { value = it }, label)
        } else {
          OutlinedTextField(
              value = value,
              onValueChange = { value = it },
              label = { Text(label) },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
              modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
            enabled = isValid(value),
            onClick = {
              onSave(value)
              onDismiss()
            },
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: T?,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = {
        Column {
          options.forEach { option ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clickable {
                          onSelect(option)
                          onDismiss()
                        }
                        .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = option == selected, onClick = null)
              Spacer(Modifier.size(12.dp))
              Text(label(option))
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
  AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = { Text(text) },
      confirmButton = {
        TextButton(
            onClick = {
              onDismiss()
              onConfirm()
            },
        ) {
          Text(confirmLabel, color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EncryptionMenu(
    value: SmtpEncryptionMode,
    onSelect: (SmtpEncryptionMode) -> Unit,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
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
        label = { Text("Connection security") },
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        modifier =
            Modifier.menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth(),
    )
    ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
    ) {
      listOf(
              SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_STARTTLS,
              SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
              SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE,
          )
          .forEach { mode ->
            DropdownMenuItem(
                text = { Text(mode.label()) },
                onClick = {
                  expanded = false
                  onSelect(mode)
                },
            )
          }
    }
  }
}

private fun SmtpEncryptionMode.label(): String =
    when (this) {
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS -> "SSL/TLS"
      SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE -> "None"
      else -> "STARTTLS"
    }

/** The addresses whose keys a forward's emails are encrypted to: its recipients and Send from. */
private fun keyAddresses(email: EmailPreference): List<String> =
    (email.recipients + email.senderAddress())
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }

/**
 * Warnings for the Recipient key row: who won't be able to read the emails with the chosen keys.
 * The PGP app is asked again each time the screen comes back, for example after importing a key.
 */
@Composable
private fun rememberKeyWarnings(
    context: Context,
    email: EmailPreference,
    installed: Boolean,
): List<String> {
  var resumes by remember { mutableIntStateOf(0) }
  LifecycleResumeEffect(Unit) {
    resumes++
    onPauseOrDispose {}
  }
  val sender = email.senderAddress()
  val found by
      produceState<Map<String, Long?>?>(
          null, email.pgpProvider, email.recipients, sender, installed, resumes) {
            value =
                if (!installed || email.pgpKeyIds.isEmpty()) null
                else
                    runCatching { findKeysFor(context, email.pgpProvider, keyAddresses(email)) }
                        .getOrNull()
          }
  val known = found
  if (email.pgpKeyIds.isEmpty()) return emptyList()
  if (known == null) {
    // The PGP app couldn't be asked: fall back to counting keys.
    val keys = email.pgpKeyIds.size
    val people = email.recipients.size
    return if (keys < people)
        listOf(
            "$people recipients but ${if (keys == 1) "only 1 key" else "only $keys keys"}. " +
                "Some of them won't be able to read the SMS.")
    else emptyList()
  }
  val gaps = findPgpKeyGaps(email.recipients, sender, email.pgpKeyIds, known)
  return buildList {
    if (gaps.recipients.isNotEmpty()) {
      val names = gaps.recipients.joinToString(", ")
      add(
          "$names won't be able to read the SMS. Tap to tick " +
              (if (gaps.recipients.size == 1) "their key." else "their keys."))
    }
    gaps.sender?.let {
      add(
          "You won't be able to read these in the Sent folder of $it. Tap to tick your key.")
    }
  }
}

/**
 * The emails of each chosen key (recipient and signing) that belong to this forward, for showing
 * instead of its ID.
 * Asked again each time the screen comes back, for example after a key was edited.
 */
@Composable
private fun rememberKeyLabels(
    context: Context,
    email: EmailPreference,
    installed: Boolean,
): Map<Long, List<String>> {
  var resumes by remember { mutableIntStateOf(0) }
  LifecycleResumeEffect(Unit) {
    resumes++
    onPauseOrDispose {}
  }
  val keys = (email.pgpKeyIds + email.pgpSignKeyId).filter { it != 0L }
  val labels by
      produceState(emptyMap<Long, List<String>>(), email.pgpProvider, keys, installed, resumes) {
        if (!installed || keys.isEmpty()) {
          value = emptyMap()
          return@produceState
        }
        val preferred = keyAddresses(email)
        value =
            runCatching { findKeyUserIds(context, email.pgpProvider, keys) }
                .getOrDefault(emptyMap())
                .mapValues { (_, userIds) -> keyEmails(userIds, preferred) }
                .filterValues { it.isNotEmpty() }
      }
  return labels
}
