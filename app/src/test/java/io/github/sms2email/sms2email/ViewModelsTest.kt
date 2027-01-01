package io.github.sms2email.sms2email

import androidx.lifecycle.SavedStateHandle
import io.github.sms2email.sms2email.backup.BackupContents
import io.github.sms2email.sms2email.preferences.AppConfig
import io.github.sms2email.sms2email.preferences.AvailableSim
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.preferences.senderKey
import io.github.sms2email.sms2email.ui.state.AddForwardViewModel
import io.github.sms2email.sms2email.ui.state.AppViewModel
import io.github.sms2email.sms2email.ui.state.BackupSetupViewModel
import io.github.sms2email.sms2email.ui.state.BackupViewModel
import io.github.sms2email.sms2email.ui.state.ForwardViewModel
import io.github.sms2email.sms2email.ui.state.HomeViewModel
import io.github.sms2email.sms2email.ui.state.PgpKeysViewModel
import io.github.sms2email.sms2email.ui.state.SenderViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun forward(id: String, to: String = "mum@x.com", from: String = "me@gmail.com") =
      EmailPreference(
          id = id,
          enabled = true,
          recipients = listOf(to),
          smtpUser = from,
          smtpPassword = "secret",
          fromEmail = from,
      )

  /** Keeps [flow] collected, as a screen does, so its WhileSubscribed state stays live. */
  private fun <T> TestScope.watch(flow: StateFlow<T>): StateFlow<T> {
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }
    return flow
  }

  @Test
  fun homeTurnsAForwardOff() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    val vm = HomeViewModel(repo)
    val state = watch(vm.state)
    vm.setEnabled("a", false)
    assertFalse(state.value!!.config.emails.single().enabled)
    assertEquals(1, state.value!!.senders.size)
  }

  @Test
  fun homeChecksFolderAccess() = runTest {
    val repo = FakeSettingsRepository()
    val vm = HomeViewModel(repo)
    vm.checkFolderAccess("content://folder")
    assertFalse(vm.folderWritable.value)
    repo.writableFolders += "content://folder"
    vm.checkFolderAccess("content://folder")
    assertTrue(vm.folderWritable.value)
  }

  @Test
  fun forwardShowsItsForwardAndClosesOnceRemoved() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"), forward("b", to = "dad@y.com"))))
    val vm = ForwardViewModel(repo, "b")
    val state = watch(vm.state)
    assertEquals(listOf("dad@y.com"), state.value!!.forward!!.recipients)
    vm.update { it.copy(recipients = listOf("dad@y.com", "gran@z.com")) }
    assertEquals(2, state.value!!.forward!!.recipients.size)
    vm.remove()
    assertNull(state.value!!.forward)
    assertEquals(listOf("a"), repo.config.value.emails.map { it.id })
  }

  @Test
  fun markingAsReadHidesTheHomeBannerUntilANewSmsFails() = runTest {
    fun failed(id: String, at: Long) =
        io.github.sms2email.sms2email.log.LoggedSms(
            id, "HDFCBK", "OTP", at,
            results = listOf(io.github.sms2email.sms2email.log.ForwardResult("a", "mum@x.com", io.github.sms2email.sms2email.log.Outcome.FAILED, "535", at)))
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    repo.messageLog.value = listOf(failed("one", 2_000))
    val vm = HomeViewModel(repo)
    val state = watch(vm.state)
    assertEquals(1, state.value!!.newFailed)
    vm.markFailedRead()
    assertEquals(0, state.value!!.newFailed)
    repo.messageLog.value = repo.messageLog.value + failed("two", 5_000)
    assertEquals(1, state.value!!.newFailed)
    // The SMS log still has both.
    assertEquals(2, state.value!!.log.failed)
  }

  @Test
  fun forwardReportsATestSend() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    val vm = ForwardViewModel(repo, "a")
    watch(vm.state)
    vm.sendTest()
    assertEquals("Test sent to mum@x.com", vm.message.value?.message)
    assertFalse(vm.test.value.sending)
    vm.messageShown()
    assertNull(vm.message.value?.message)

    repo.sendFailure = "no network"
    vm.sendTest()
    assertEquals("Sending failed: no network", vm.message.value?.message)
  }

  @Test
  fun forwardReportsAConnectionTest() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    val vm = ForwardViewModel(repo, "a")
    watch(vm.state)
    vm.testConnection()
    assertEquals("Connected to ${forward("a").smtpHost}", vm.message.value?.message)
    assertEquals(io.github.eternalbuilds.kit.ui.MessageTone.OK, vm.message.value?.tone)
    assertEquals(listOf("a"), repo.connectionsTested.map { it.id })
    assertTrue(repo.testsSent.isEmpty())
    assertFalse(vm.test.value.busy)
    vm.messageShown()

    repo.sendFailure = "535 bad password"
    vm.testConnection()
    assertEquals("Connection failed: 535 bad password", vm.message.value?.message)
    assertEquals(io.github.eternalbuilds.kit.ui.MessageTone.ERROR, vm.message.value?.tone)
  }

  @Test
  fun addForwardTestsTheSendFromAccount() = runTest {
    val repo = FakeSettingsRepository()
    val vm = AddForwardViewModel(repo)
    vm.testConnection(forward("new"))
    assertEquals("Connected to ${forward("new").smtpHost}", vm.message.value?.message)
    assertTrue(repo.config.value.emails.isEmpty())
  }

  @Test
  fun addForwardSavesItTurnedOn() = runTest {
    val repo = FakeSettingsRepository()
    val vm = AddForwardViewModel(repo)
    assertFalse(vm.saved.value)
    vm.save(forward("new").copy(enabled = false))
    assertTrue(vm.saved.value)
    assertTrue(repo.config.value.emails.single().enabled)
  }

  @Test
  fun accountPageFollowsTheAccountWhenItsAddressChanges() = runTest {
    val old = forward("a")
    val repo = FakeSettingsRepository(AppConfig(listOf(old, forward("b"))))
    val vm = SenderViewModel(repo, SavedStateHandle(), old.senderKey())
    val state = watch(vm.state)
    assertEquals(listOf("a", "b"), state.value!!.account!!.forwardIds)
    vm.update { it.copy(fromEmail = "me@work.com", smtpUser = "me@work.com") }
    val account = state.value!!.account!!
    assertEquals("me@work.com", account.address)
    assertEquals(listOf("a", "b"), account.forwardIds)
  }

  @Test
  fun appSyncsSimsOnceThePhonePermissionIsGranted() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    repo.sims = listOf(AvailableSim(0, 1, "T-Mobile"))
    val vm = AppViewModel(repo)
    watch(vm.config)
    vm.onPhonePermission(true)
    assertEquals(repo.sims, vm.availableSims.value)
    assertEquals(repo.sims, repo.syncedSims.last())
  }

  @Test
  fun backupChangesAndRunsBackups() = runTest {
    val repo = FakeSettingsRepository()
    val vm = BackupViewModel(repo)
    vm.changeBackup { it.copy(keepCount = 5) }
    assertEquals(5, repo.config.value.backup.keepCount)
    vm.backUpNow()
    assertEquals(1, repo.backupsRun)
    assertEquals("Backing up…", vm.message.value?.message)
  }

  @Test
  fun backupExportIsDroppedWhenNoFileIsChosen() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    val vm = BackupViewModel(repo)
    watch(vm.config)
    vm.prepareExport("password1", false)
    vm.saveExport(null)
    assertNull(vm.message.value?.message)
  }

  @Test
  fun backupSetupTurnsBackupsOn() = runTest {
    val repo = FakeSettingsRepository()
    val vm = BackupSetupViewModel(repo)
    vm.enable(repo.config.value.backup.copy(folderUri = "content://folder", hour = 21))
    assertTrue(vm.saved.value)
    assertTrue(repo.config.value.backup.enabled)
    assertEquals(21, repo.config.value.backup.hour)
  }

  @Test
  fun pgpRowsWarnAboutMissingKeysAndShowEmails() = runTest {
    val pgp =
        FakePgpKeyRepository(
            keys = mapOf("mum@x.com" to 1L, "me@gmail.com" to 9L),
            userIds = mapOf(1L to listOf("Mum <mum@x.com>"), 9L to listOf("Me <me@work.com>", "Me <me@gmail.com>")),
        )
    val vm = PgpKeysViewModel(pgp)
    val state = watch(vm.state)
    val draft =
        forward("a")
            .copy(pgpMode = PgpMode.PGP_MODE_SIGN_AND_ENCRYPT, pgpProvider = "okc", pgpKeyIds = listOf(1L), pgpSignKeyId = 9L)
    vm.show(draft, pgpAppInstalled = true)
    assertEquals(
        listOf("You won't be able to read these in the Sent folder of me@gmail.com. Tap to tick your key."),
        state.value.warnings)
    assertEquals(mapOf(1L to listOf("mum@x.com"), 9L to listOf("me@gmail.com")), state.value.labels)

    vm.show(draft.copy(pgpKeyIds = listOf(1L, 9L)), pgpAppInstalled = true)
    assertEquals(emptyList<String>(), state.value.warnings)
  }

  @Test
  fun pgpRowsAskAgainOnlyWhenNeeded() = runTest {
    val pgp = FakePgpKeyRepository(keys = mapOf("mum@x.com" to 1L))
    val vm = PgpKeysViewModel(pgp)
    watch(vm.state)
    val draft = forward("a").copy(pgpProvider = "okc", pgpKeyIds = listOf(1L))
    vm.show(draft, pgpAppInstalled = true)
    // Ticking another key doesn't change which key each address has.
    vm.show(draft.copy(pgpKeyIds = listOf(1L, 2L)), pgpAppInstalled = true)
    assertEquals(1, pgp.asked)
    vm.refresh()
    assertEquals(2, pgp.asked)
  }

  @Test
  fun importReplacesForwards() = runTest {
    val repo = FakeSettingsRepository(AppConfig(listOf(forward("a"))))
    val contents = BackupContents(listOf(forward("b"), forward("c")), includesAppPasswords = true, createdAt = "")
    val (count, _) = repo.import(contents, repo.config.value, replace = true)
    assertEquals(2, count)
    assertEquals(listOf("b", "c"), repo.config.value.emails.map { it.id })
  }
}
