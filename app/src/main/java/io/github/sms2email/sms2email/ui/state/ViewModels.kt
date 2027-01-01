package io.github.sms2email.sms2email.ui.state

import io.github.sms2email.sms2email.data.PgpKeyRepository
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import io.github.sms2email.sms2email.CustomApplication
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.ImportFollowUp
import io.github.sms2email.sms2email.backup.decryptBackup
import io.github.sms2email.sms2email.data.SettingsRepository
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.log.LogCounts
import io.github.sms2email.sms2email.log.newFailed
import io.github.sms2email.sms2email.log.LogFilter
import io.github.sms2email.sms2email.log.LogSort
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.counts
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.SenderAccount
import io.github.sms2email.sms2email.preferences.senderAccounts
import io.github.sms2email.sms2email.preferences.senderKey
import io.github.eternalbuilds.kit.ui.MessageTone
import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.send.forwardName
import io.github.eternalbuilds.kit.ui.ToneMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// ViewModels, one per screen, as Android's architecture guide recommends. Each one turns the
// repository's settings into its screen's state, and does the screen's work (saving, sending a
// test, importing) so that it survives rotation and the composables only draw.
// ---------------------------------------------------------------------------------------------

/** The repository, for a ViewModel's initializer: `viewModel { HomeViewModel(settings) }`. */
internal val CreationExtras.settings: SettingsRepository
  get() = (this[APPLICATION_KEY] as CustomApplication).settings

/** What the PGP app knows about keys, for a ViewModel's initializer. */
internal val CreationExtras.pgpKeys: PgpKeyRepository
  get() = (this[APPLICATION_KEY] as CustomApplication).pgpKeys

private fun <T> kotlinx.coroutines.flow.Flow<T>.stateIn(vm: ViewModel, initial: T): StateFlow<T> =
    stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

/**
 * A one-off message for the screen, such as "Test sent". It is state, as Android recommends: the
 * screen shows it as a Snackbar, then calls [messageShown].
 */
abstract class MessageViewModel : ViewModel() {
  private val _message = MutableStateFlow<ToneMessage?>(null)
  val message: StateFlow<ToneMessage?> = _message.asStateFlow()

  /** [tone] puts a tick or an error mark before the text. */
  protected fun show(message: String, tone: MessageTone = MessageTone.INFO) {
    _message.value = ToneMessage(message, tone)
  }

  /** A tick and [ok]'s text when [result] worked, otherwise an error mark and [failed]'s. */
  protected fun <T> showResult(result: Result<T>, ok: (T) -> String, failed: (Throwable) -> String) =
      result.fold({ show(ok(it), MessageTone.OK) }, { show(failed(it), MessageTone.ERROR) })

  fun messageShown() {
    _message.value = null
  }
}

private fun Throwable.sendingFailed() = "Sending failed: ${message ?: javaClass.simpleName}"

/** The whole app's settings and the phone's SIM cards, for the screens to share. */
class AppViewModel(private val settings: SettingsRepository) : ViewModel() {
  /** Null until the settings are first read. */
  val config: StateFlow<AppConfig?> = settings.config.stateIn(this, null)

  private val _sims = MutableStateFlow<List<AvailableSim>>(emptyList())
  val availableSims: StateFlow<List<AvailableSim>> = _sims.asStateFlow()

  init {
    // Each forward keeps one entry per SIM in the phone, also for forwards added later.
    viewModelScope.launch {
      combine(config.map { c -> c?.emails?.map { it.id } }.distinctUntilChanged(), _sims) { _, sims ->
            sims
          }
          .collect { settings.syncSims(it) }
    }
  }

  /** The SIMs can only be read with the phone permission. */
  fun onPhonePermission(granted: Boolean) {
    _sims.value = if (granted) settings.availableSims() else emptyList()
  }
}

data class HomeUiState(
    val config: AppConfig,
    val senders: List<SenderAccount>,
    /** How many SMS the message log holds in each state. */
    val log: LogCounts = LogCounts(),
    /** Failed SMS received since the user last marked them as read, for the home banner. */
    val newFailed: Int = 0,
)

class HomeViewModel(private val settings: SettingsRepository) : ViewModel() {
  val state: StateFlow<HomeUiState?> =
      combine(settings.config, settings.messageLog, settings.homeReadAt) { c, log, readAt ->
            HomeUiState(c, senderAccounts(c.emails), log.counts(), log.newFailed(readAt))
          }
          .stateIn(this, null)

  /** Hides the failed SMS banner until a new SMS fails; the SMS log keeps them all. */
  fun markFailedRead() {
    viewModelScope.launch { settings.markFailedReadOnHome() }
  }

  private val _folderWritable = MutableStateFlow(true)
  /** Whether automatic backups can still write to their folder. */
  val folderWritable: StateFlow<Boolean> = _folderWritable.asStateFlow()

  /** Folder access can be taken away in Android's settings, so this is read on every resume. */
  fun checkFolderAccess(folderUri: String) {
    _folderWritable.value = folderUri.isBlank() || settings.canWriteFolder(folderUri)
  }

  fun setEnabled(id: String, on: Boolean) {
    viewModelScope.launch { settings.updateForward(id) { it.copy(enabled = on) } }
  }
}

/**
 * Whether a test SMS is being sent or the connection tested, so the buttons can show "Sending…"
 * or "Testing…". Only one runs at a time.
 */
data class TestState(val sending: Boolean = false, val connecting: Boolean = false) {
  val busy: Boolean
    get() = sending || connecting
}

private fun connectedTo(forward: EmailPreference) = "Connected to ${forward.smtpHost}"

private fun Throwable.connectionFailed() = "Connection failed: ${message ?: javaClass.simpleName}"

class ForwardViewModel(private val settings: SettingsRepository, private val id: String) :
    MessageViewModel() {
  /** [forwardName] is "Forward 2", by its place on the home page; [forwardCount] counts all. */
  data class UiState(
      val forward: EmailPreference?,
      val senders: List<SenderAccount>,
      val forwardName: String = "",
      val forwardCount: Int = 0,
  )

  /** The forward is null once it was removed. */
  val state: StateFlow<UiState?> =
      settings.config
          .map { c ->
            UiState(c.emails.firstOrNull { it.id == id }, senderAccounts(c.emails), forwardName(c.emails, id), c.emails.size)
          }
          .stateIn(this, null)

  private val _test = MutableStateFlow(TestState())
  val test: StateFlow<TestState> = _test.asStateFlow()

  fun update(transform: (EmailPreference) -> EmailPreference) {
    viewModelScope.launch { settings.updateForward(id, transform) }
  }

  /** Once it is removed, the state's forward turns null and the screen closes. */
  fun remove() {
    viewModelScope.launch { settings.removeForward(id) }
  }

  fun sendTest() {
    val forward = state.value?.forward ?: return
    _test.value = TestState(sending = true)
    viewModelScope.launch {
      val result = runCatching { settings.sendTest(forward) }
      _test.value = TestState()
      showResult(result, { "Test sent to ${forward.emailTo}" }, { it.sendingFailed() })
    }
  }

  /** Every forward, this one included, gets [format]. */
  fun setFormatForAll(format: EmailFormat) {
    viewModelScope.launch {
      settings.setFormatForAll(format)
      show("Title and body saved for all forwards", MessageTone.OK)
    }
  }

  fun testConnection() {
    val forward = state.value?.forward ?: return
    _test.value = TestState(connecting = true)
    viewModelScope.launch {
      val result = runCatching { settings.testConnection(forward) }
      _test.value = TestState()
      showResult(result, { connectedTo(forward) }, { it.connectionFailed() })
    }
  }
}

class AddForwardViewModel(private val settings: SettingsRepository) : MessageViewModel() {
  private val _test = MutableStateFlow(TestState())
  val test: StateFlow<TestState> = _test.asStateFlow()

  private val _saved = MutableStateFlow(false)
  /** True once the forward is saved, and the journey can close. */
  val saved: StateFlow<Boolean> = _saved.asStateFlow()

  fun save(forward: EmailPreference) {
    viewModelScope.launch {
      settings.addForward(forward.copy(enabled = true))
      _saved.value = true
    }
  }

  /** Lets the user try the forward before saving it. */
  fun sendTest(forward: EmailPreference) {
    _test.value = TestState(sending = true)
    viewModelScope.launch {
      val result = runCatching { settings.sendTest(forward) }
      _test.value = TestState()
      showResult(result, { "Test sent to ${forward.emailTo}" }, { it.sendingFailed() })
    }
  }

  /** The forwards already saved get [format]; the screen gives it to the one being added. */
  fun setFormatForAll(format: EmailFormat) {
    viewModelScope.launch {
      settings.setFormatForAll(format)
      show("Title and body saved for all forwards", MessageTone.OK)
    }
  }

  /** Lets the user check the Send from account on step 1, before going on. */
  fun testConnection(sender: EmailPreference) {
    _test.value = TestState(connecting = true)
    viewModelScope.launch {
      val result = runCatching { settings.testConnection(sender) }
      _test.value = TestState()
      showResult(result, { connectedTo(sender) }, { it.connectionFailed() })
    }
  }
}

/**
 * A send-from account. Changing its address or server changes its key, so the key is kept in
 * saved state and follows the change, and the screen stays open on the same account.
 */
class SenderViewModel(
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
    initialKey: String,
) : MessageViewModel() {
  data class UiState(val account: SenderAccount?)

  private val key: StateFlow<String> = saved.getStateFlow(KEY, initialKey)

  private val _test = MutableStateFlow(TestState())
  val test: StateFlow<TestState> = _test.asStateFlow()

  /** Signs in with the account as saved, the same way every forward that uses it does. */
  fun testConnection() {
    val sample = state.value?.account?.sample ?: return
    _test.value = TestState(connecting = true)
    viewModelScope.launch {
      val result = runCatching { settings.testConnection(sample) }
      _test.value = TestState()
      showResult(result, { connectedTo(sample) }, { it.connectionFailed() })
    }
  }

  /** Null while loading; the account is null once no forward uses it any more. */
  val state: StateFlow<UiState?> =
      combine(settings.config, key) { c, k -> UiState(senderAccounts(c.emails).firstOrNull { it.key == k }) }
          .stateIn(this, null)

  fun update(transform: (EmailPreference) -> EmailPreference) {
    val account = state.value?.account ?: return
    val newKey = transform(account.sample).senderKey()
    viewModelScope.launch {
      settings.updateAccount(account.key, transform)
      // Only after saving, so the screen never looks for the new key before it exists.
      saved[KEY] = newKey
    }
  }

  private companion object {
    const val KEY = "senderKey"
  }
}

class BackupSetupViewModel(private val settings: SettingsRepository) : ViewModel() {
  /** The automatic backup settings as they are now; null while loading. */
  val backup: StateFlow<BackupSettings?> = settings.config.map { it.backup }.stateIn(this, null)

  private val _saved = MutableStateFlow(false)
  /** True once the settings are saved and backups are on, and the page can close. */
  val saved: StateFlow<Boolean> = _saved.asStateFlow()

  fun canWriteFolder(uri: String) = settings.canWriteFolder(uri)

  fun enable(backup: BackupSettings) {
    viewModelScope.launch {
      settings.updateBackupSettings { backup.copy(enabled = true) }
      _saved.value = true
    }
  }
}

/** Which SMS the message log keeps, for the Settings page. */
class LogSettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
  data class UiState(val log: LogSettings, val forwardCount: Int)

  /** Null while loading. */
  val state: StateFlow<UiState?> = settings.config.map { UiState(it.log, it.emails.size) }.stateIn(this, null)

  fun change(transform: (LogSettings) -> LogSettings) {
    viewModelScope.launch { settings.updateLogSettings(transform) }
  }
}

/**
 * The message log page and an SMS's own page: the entries, the current forwards to resend to,
 * and resending and removing. The selection lives here so it survives rotation.
 */
class MessageLogViewModel(private val settings: SettingsRepository) : MessageViewModel() {
  data class UiState(val entries: List<LoggedSms>, val forwards: List<EmailPreference>, val log: LogSettings)

  /** Null while loading. */
  val state: StateFlow<UiState?> =
      combine(settings.messageLog, settings.config) { log, c -> UiState(log, c.emails, c.log) }.stateIn(this, null)

  private val _selected = MutableStateFlow<Set<String>>(emptySet())
  val selected: StateFlow<Set<String>> = _selected.asStateFlow()

  private val _filter = MutableStateFlow(LogFilter())
  val filter: StateFlow<LogFilter> = _filter.asStateFlow()

  private val _sort = MutableStateFlow(LogSort.NEWEST)
  val sort: StateFlow<LogSort> = _sort.asStateFlow()

  private var opened = false

  /** Once per page: the home banner opens the log on Failed. */
  fun open(onlyFailed: Boolean) {
    if (opened) return
    opened = true
    if (onlyFailed) _filter.value = LogFilter(state = Outcome.FAILED)
  }

  fun changeFilter(transform: (LogFilter) -> LogFilter) {
    _filter.value = transform(_filter.value)
  }

  fun changeSort(sort: LogSort) {
    _sort.value = sort
  }

  private val _resending = MutableStateFlow(false)
  val resending: StateFlow<Boolean> = _resending.asStateFlow()

  fun toggle(id: String) {
    _selected.value = _selected.value.let { if (id in it) it - id else it + id }
  }

  fun select(ids: Collection<String>) {
    _selected.value = ids.toSet()
  }

  fun clearSelection() {
    _selected.value = emptySet()
  }

  fun resend(ids: Collection<String>, options: ResendOptions) {
    if (ids.isEmpty() || options.isEmpty) return
    _resending.value = true
    viewModelScope.launch {
      val result = runCatching { settings.resend(ids, options) }
      _resending.value = false
      clearSelection()
      result.fold(
          { summary ->
            val tone =
                when {
                  summary.failedSms > 0 -> MessageTone.ERROR
                  summary.sms == 0 || summary.noTarget == summary.sms -> MessageTone.INFO
                  else -> MessageTone.OK
                }
            show(summary.describe(), tone)
          },
          { show(it.sendingFailed(), MessageTone.ERROR) },
      )
    }
  }

  fun remove(ids: Set<String>) {
    viewModelScope.launch {
      settings.removeFromLog(ids)
      clearSelection()
      show(if (ids.size == 1) "Log cleared" else "${ids.size} logs cleared")
    }
  }

  fun clear() {
    viewModelScope.launch {
      settings.clearLog()
      clearSelection()
      show("All logs cleared")
    }
  }
}

/** Where an import is: asking for the file's password, or showing what the file holds. */
sealed interface ImportStep {
  data class NeedsPassword(val file: BackupFile.Encrypted, val error: String? = null) : ImportStep

  data class Preview(val contents: BackupContents) : ImportStep
}

data class ImportResult(val count: Int, val followUp: ImportFollowUp)

class BackupViewModel(private val settings: SettingsRepository) : MessageViewModel() {
  val config: StateFlow<AppConfig?> = settings.config.stateIn(this, null)

  private val _importStep = MutableStateFlow<ImportStep?>(null)
  val importStep: StateFlow<ImportStep?> = _importStep.asStateFlow()

  private val _importError = MutableStateFlow<String?>(null)
  val importError: StateFlow<String?> = _importError.asStateFlow()

  private val _imported = MutableStateFlow<ImportResult?>(null)
  val imported: StateFlow<ImportResult?> = _imported.asStateFlow()

  // The export is prepared here while the user picks where to save it. It can hold app
  // passwords and SMS, so it is never written to saved state.
  private var pendingExport: kotlinx.coroutines.Deferred<String>? = null

  fun changeBackup(transform: (BackupSettings) -> BackupSettings) {
    viewModelScope.launch { settings.updateBackupSettings(transform) }
  }

  fun backUpNow() {
    settings.backUpNow()
    show("Backing up…")
  }

  /** Prepares the file; then the screen asks where to save it and calls [saveExport]. */
  fun prepareExport(password: String, includeAppPasswords: Boolean, includeMessages: Boolean = false) {
    val current = config.value ?: return
    pendingExport?.cancel()
    pendingExport =
        viewModelScope.async { settings.exportText(current, password, includeAppPasswords, includeMessages) }
  }

  fun saveExport(uri: Uri?) {
    val text = pendingExport
    pendingExport = null
    if (uri == null || text == null) {
      text?.cancel()
      return
    }
    viewModelScope.launch {
      val ok = runCatching { settings.writeFile(uri, text.await()) }.isSuccess
      if (ok) show("Backup saved", MessageTone.OK) else show("Could not save the backup", MessageTone.ERROR)
    }
  }

  fun openImport(uri: Uri?) {
    if (uri == null) return
    viewModelScope.launch {
      runCatching { settings.readFile(uri) }
          .fold(
              onSuccess = { file ->
                _importStep.value =
                    when (file) {
                      is BackupFile.Plain -> ImportStep.Preview(file.contents)
                      is BackupFile.Encrypted -> ImportStep.NeedsPassword(file)
                    }
              },
              onFailure = { _importError.value = it.message ?: "Could not read the file." },
          )
    }
  }

  fun unlock(password: String) {
    val step = _importStep.value as? ImportStep.NeedsPassword ?: return
    _importStep.value =
        runCatching { decryptBackup(step.file, password) }
            .fold(
                { ImportStep.Preview(it) },
                { step.copy(error = it.message ?: "Could not open the backup.") })
  }

  fun import(replace: Boolean) {
    val step = _importStep.value as? ImportStep.Preview ?: return
    val current = config.value ?: return
    _importStep.value = null
    viewModelScope.launch {
      val (count, followUp) = settings.import(step.contents, current, replace)
      _imported.value = ImportResult(count, followUp)
    }
  }

  fun cancelImport() {
    _importStep.value = null
  }

  fun importErrorShown() {
    _importError.value = null
  }

  fun importResultShown() {
    _imported.value = null
  }
}
