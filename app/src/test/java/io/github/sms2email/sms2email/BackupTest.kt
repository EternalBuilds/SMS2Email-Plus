package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.backup.BackupException
import io.github.sms2email.sms2email.backup.BackupFile
import io.github.sms2email.sms2email.backup.backupFileName
import io.github.sms2email.sms2email.backup.backupsToDelete
import io.github.sms2email.sms2email.backup.decryptBackup
import io.github.sms2email.sms2email.backup.nextBackupTime
import io.github.sms2email.sms2email.backup.prepareImport
import io.github.sms2email.sms2email.backup.readBackup
import io.github.sms2email.sms2email.backup.writeBackup
import io.github.sms2email.sms2email.preferences.BackupFrequency
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.TextCondition
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
  private val forward =
      EmailPreference(
          id = "f1",
          enabled = true,
          recipients = listOf("family@outlook.com", "dad@yahoo.com"),
          smtpHost = "smtp.gmail.com",
          smtpPort = 465,
          smtpUser = "me@gmail.com",
          smtpPassword = "abcd efgh ijkl mnop",
          fromEmail = "me@gmail.com",
          encryptionMode = SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
          inputs = listOf(SimInput("slot-0", 0, 41, "SIM 1"), SimInput("slot-1", 1, 42, "SIM 2", enabled = false)),
          pgpMode = PgpMode.PGP_MODE_SIGN_AND_ENCRYPT,
          pgpKeyIds = listOf(-0x148a41a12631900fL, 0x1234L),
          pgpSignKeyId = 0x6E7C51DBFA80EAE7L,
          pgpProvider = "org.sufficientlysecure.keychain",
          filters =
              MessageFilters(
                  include = listOf(FilterRule(id = "r1", sender = TextCondition(MatchType.CONTAINS, listOf("HDFCBK")), simSlots = listOf(0))),
                  exclude = listOf(FilterRule(id = "r2", enabled = false, body = TextCondition(MatchType.REGEX, listOf("promo|offer"), matchAll = true))),
              ),
      )

  private fun plain(text: String) = (readBackup(text) as BackupFile.Plain).contents

  @Test
  fun aPasswordProtectedBackupRestoresEverything() {
    val text = writeBackup(listOf(forward), "correct horse", false, "1.4.6-plus.3")
    assertFalse("settings must not be readable", text.contains("family@outlook.com") || text.contains("abcd"))
    val contents = decryptBackup(readBackup(text) as BackupFile.Encrypted, "correct horse")
    assertEquals(listOf(forward), contents.forwards)
    assertTrue(contents.includesAppPasswords)
  }

  @Test
  fun theEmailFormatIsBackedUpAndOlderBackupsGetTheDefault() {
    val custom = forward.copy(format = io.github.sms2email.sms2email.send.EmailFormat("OTP from {sender}", "", "{message}"))
    assertEquals(listOf(custom), plain(writeBackup(listOf(custom), "", true, "x")).forwards)
    // A backup from before the format existed has no "email" part.
    val old = JSONObject(writeBackup(listOf(forward), "", true, "x"))
    old.getJSONObject("settings").getJSONArray("forwards").getJSONObject(0).remove("email")
    assertEquals(io.github.sms2email.sms2email.send.EmailFormat(), plain(old.toString()).forwards.single().format)
  }

  @Test
  fun aPlainBackupLeavesAppPasswordsOutUnlessAskedTo() {
    val without = writeBackup(listOf(forward), "", false, "x")
    assertFalse(without.contains("abcd efgh"))
    val restored = plain(without)
    assertFalse(restored.includesAppPasswords)
    assertEquals(forward.copy(smtpPassword = ""), restored.forwards.single())

    val with = writeBackup(listOf(forward), "", true, "x")
    assertEquals(forward, plain(with).forwards.single())
    assertTrue(plain(with).includesAppPasswords)
  }

  @Test
  fun aWrongPasswordOrAChangedFileIsRefused() {
    val text = writeBackup(listOf(forward), "correct horse", false, "x")
    val file = readBackup(text) as BackupFile.Encrypted
    assertEquals(
        "Wrong password, or the file was changed.",
        assertThrows(BackupException::class.java) { decryptBackup(file, "wrong horse") }.message)

    // Changing a header field the encryption is bound to is noticed too.
    val changed = JSONObject(text).put("iterations", 200_000).toString()
    assertThrows(BackupException::class.java) {
      decryptBackup(readBackup(changed) as BackupFile.Encrypted, "correct horse")
    }
    // A weakened key derivation is refused outright.
    val weak = JSONObject(text).put("iterations", 1).toString()
    assertThrows(BackupException::class.java) {
      decryptBackup(readBackup(weak) as BackupFile.Encrypted, "correct horse")
    }
  }

  @Test
  fun otherFilesAndNewerVersionsAreRefused() {
    assertThrows(BackupException::class.java) { readBackup("hello") }
    assertThrows(BackupException::class.java) { readBackup("""{"format":"other","version":1}""") }
    val newer = JSONObject(writeBackup(listOf(forward), "", false, "x")).put("version", 99).toString()
    assertTrue(
        assertThrows(BackupException::class.java) { readBackup(newer) }.message!!.contains("newer version"))
  }

  @Test
  fun eachEncryptionUsesAFreshSaltAndNonce() {
    val a = JSONObject(writeBackup(listOf(forward), "pw-123456", false, "x"))
    val b = JSONObject(writeBackup(listOf(forward), "pw-123456", false, "x"))
    assertNotEquals(a.getString("salt"), b.getString("salt"))
    assertNotEquals(a.getString("iv"), b.getString("iv"))
  }

  @Test
  fun importingKeepsOrRenewsIdsAndReusesKnownAppPasswords() {
    val contents = plain(writeBackup(listOf(forward), "", false, "x"))
    val existing = listOf(forward.copy(id = "other", recipients = listOf("x@y.com")))
    val replaced = prepareImport(contents, existing, keepIds = true).single()
    assertEquals("f1", replaced.id)
    // The file had no app password, but this phone knows the account's password.
    assertEquals("abcd efgh ijkl mnop", replaced.smtpPassword)

    val added = prepareImport(contents, emptyList(), keepIds = false).single()
    assertNotEquals("f1", added.id)
    assertEquals("", added.smtpPassword)
  }

  @Test
  fun fileNamesAndCleanup() {
    assertEquals(
        "SMS2Email-Plus-backup-2026-12-29-0200.json", backupFileName(LocalDateTime.of(2026, 12, 29, 2, 0)))
    val names =
        listOf(
            "SMS2Email-Plus-backup-2026-12-27-0200.json",
            "SMS2Email-Plus-backup-2026-12-29-0200.json",
            "notes.txt",
            "SMS2Email-Plus-backup-2026-12-28-0200 (1).json",
            "SMS2Email-Plus-backup-2026-12-26-0200.json",
        )
    assertEquals(
        listOf("SMS2Email-Plus-backup-2026-12-27-0200.json", "SMS2Email-Plus-backup-2026-12-26-0200.json"),
        backupsToDelete(names, 2))
    assertEquals(emptyList<String>(), backupsToDelete(listOf("notes.txt"), 1))
    // Two backups in the same minute: the folder app's "(1)" copy is the newer one.
    assertEquals(
        listOf("SMS2Email-Plus-backup-2026-12-29-0200.json"),
        backupsToDelete(
            listOf("SMS2Email-Plus-backup-2026-12-29-0200.json", "SMS2Email-Plus-backup-2026-12-29-0200 (1).json"), 1))
  }

  private val auto =
      BackupSettings(
          enabled = true,
          frequency = BackupFrequency.WEEKLY,
          dayOfWeek = 7,
          hour = 21,
          minute = 30,
          folderUri = "content://tree/primary%3ADownload%2FBackups",
          password = "auto-secret-1",
          keepCount = 7,
      )

  @Test
  fun automaticBackupSettingsTravelWithTheBackup() {
    val text = writeBackup(listOf(forward), "file-pass-1", false, "x", auto)
    val restored = decryptBackup(readBackup(text) as BackupFile.Encrypted, "file-pass-1")
    assertEquals(auto, restored.autoBackup)
    assertFalse(restored.autoBackupWasProtected)
  }

  @Test
  fun aPlainFileNeverHoldsTheAutomaticBackupPassword() {
    val text = writeBackup(listOf(forward), "", false, "x", auto)
    assertFalse(text.contains("auto-secret-1"))
    val restored = plain(text)
    // Without its password the protected schedule must not quietly turn into plain backups.
    assertFalse(restored.autoBackup!!.enabled)
    assertTrue(restored.autoBackupWasProtected)
    assertEquals(auto.folderUri, restored.autoBackup!!.folderUri)
    assertEquals(7, restored.autoBackup!!.keepCount)

    val unprotected = plain(writeBackup(listOf(forward), "", false, "x", auto.copy(password = "")))
    assertTrue(unprotected.autoBackup!!.enabled)
    assertFalse(unprotected.autoBackupWasProtected)
  }

  @Test
  fun screenStateRoundTripsThroughItsSavedForm() {
    assertEquals(forward, io.github.sms2email.sms2email.backup.decodeForward(io.github.sms2email.sms2email.backup.encodeForward(forward)))
    val rule = forward.filters.exclude.single()
    assertEquals(rule, io.github.sms2email.sms2email.backup.decodeRule(io.github.sms2email.sms2email.backup.encodeRule(rule)))
    val condition = forward.filters.include.single().sender!!
    assertEquals(
        condition,
        io.github.sms2email.sms2email.backup.decodeCondition(io.github.sms2email.sms2email.backup.encodeCondition(condition)))
  }

  @Test
  fun timesAreShownIn12HourFormat() {
    assertEquals("12:00 AM", io.github.sms2email.sms2email.backup.formatTime12(0, 0))
    assertEquals("2:05 AM", io.github.sms2email.sms2email.backup.formatTime12(2, 5))
    assertEquals("12:30 PM", io.github.sms2email.sms2email.backup.formatTime12(12, 30))
    assertEquals("11:59 PM", io.github.sms2email.sms2email.backup.formatTime12(23, 59))
    assertEquals(
        "Every Sunday at 2:00 AM",
        io.github.sms2email.sms2email.backup.scheduleSummary(
            BackupSettings(frequency = BackupFrequency.WEEKLY, dayOfWeek = 7, hour = 2)))
  }

  @Test
  fun nextBackupTimes() {
    val zone = ZoneId.of("Asia/Kolkata")
    // Tuesday 29 Dec 2026, 19:42.
    val now = ZonedDateTime.of(2026, 12, 29, 19, 42, 0, 0, zone)
    val daily = BackupSettings(frequency = BackupFrequency.DAILY, hour = 2, minute = 0)
    assertEquals(ZonedDateTime.of(2026, 12, 30, 2, 0, 0, 0, zone), nextBackupTime(now, daily))
    assertEquals(
        ZonedDateTime.of(2026, 12, 29, 21, 0, 0, 0, zone), nextBackupTime(now, daily.copy(hour = 21)))
    // Sunday is day 7: the next one is 3 Jan 2027.
    val weekly = daily.copy(frequency = BackupFrequency.WEEKLY, dayOfWeek = 7)
    assertEquals(ZonedDateTime.of(2027, 1, 3, 2, 0, 0, 0, zone), nextBackupTime(now, weekly))
    // Today, Tuesday, but the time has passed: next week.
    assertEquals(
        ZonedDateTime.of(2027, 1, 5, 2, 0, 0, 0, zone), nextBackupTime(now, weekly.copy(dayOfWeek = 2)))
    val monthly = daily.copy(frequency = BackupFrequency.MONTHLY, dayOfMonth = 1)
    assertEquals(ZonedDateTime.of(2027, 1, 1, 2, 0, 0, 0, zone), nextBackupTime(now, monthly))
  }
}
