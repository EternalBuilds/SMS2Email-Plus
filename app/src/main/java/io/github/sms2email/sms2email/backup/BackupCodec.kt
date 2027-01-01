package io.github.sms2email.sms2email.backup

import io.github.sms2email.sms2email.send.EmailFormat
import io.github.sms2email.sms2email.PgpMode
import io.github.sms2email.sms2email.SmtpEncryptionMode
import io.github.sms2email.sms2email.preferences.BackupFrequency
import io.github.sms2email.sms2email.preferences.BackupSettings
import io.github.sms2email.sms2email.preferences.DEFAULT_BACKUP_KEEP
import io.github.sms2email.sms2email.log.ForwardResult
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.preferences.DEFAULT_LOG_DAYS
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.MAX_LOG_DAYS
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.TextCondition
import io.github.sms2email.sms2email.preferences.looksLikeEmail
import io.github.sms2email.sms2email.preferences.senderKey
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// ---------------------------------------------------------------------------------------------
// Backup files. Always a JSON document with the same name pattern. Without a password the
// settings are inside it in plain JSON (app passwords only when the user opts in); with a
// password the settings are AES-256-GCM encrypted with a key derived by PBKDF2-SHA256.
// ---------------------------------------------------------------------------------------------

const val BACKUP_FORMAT = "sms2email-plus-backup"
const val BACKUP_VERSION = 1
const val MIN_BACKUP_PASSWORD_LENGTH = 8
private const val KDF = "PBKDF2WithHmacSHA256"
private const val CIPHER = "AES-256-GCM"
// OWASP's 2023 recommendation for PBKDF2-HMAC-SHA256.
internal const val PBKDF2_ITERATIONS = 600_000
private const val SALT_BYTES = 16
private const val IV_BYTES = 12

private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

/** For example SMS2Email-Plus-backup-2026-12-29-0200.json. */
fun backupFileName(time: LocalDateTime): String = "SMS2Email-Plus-backup-${time.format(FILE_TIME)}.json"

/** Backup files this app wrote, including copies a folder app renamed, such as "… (1).json". */
private val BACKUP_NAME = Regex("""^SMS2Email-Plus-backup-\d{4}-\d{2}-\d{2}-\d{4}( \(\d+\))?\.json$""")

fun isBackupFileName(name: String) = BACKUP_NAME.matches(name)

/** The backups to delete so that only the newest [keep] remain. Other files are never listed. */
fun backupsToDelete(names: List<String>, keep: Int): List<String> =
    names
        .filter(::isBackupFileName)
        // Newest first: by the time in the name, then by the copy number a folder app added.
        .sortedWith(
            compareByDescending<String> { it.substring(22, 37) }
                .thenByDescending { Regex("""\((\d+)\)""").find(it)?.groupValues?.get(1)?.toInt() ?: 0 })
        .drop(keep.coerceAtLeast(1))

class BackupException(message: String) : Exception(message)

/** Things the user has to do after an import, shown once and then as banners on the home page. */
data class ImportFollowUp(
    val accountsWithoutPassword: List<String>,
    val folderNeedsAccess: Boolean,
    val autoBackupPasswordMissing: Boolean,
) {
  val isEmpty: Boolean
    get() = accountsWithoutPassword.isEmpty() && !folderNeedsAccess && !autoBackupPasswordMissing
}

/** What an import found in a file. */
data class BackupContents(
    val forwards: List<EmailPreference>,
    val includesAppPasswords: Boolean,
    val createdAt: String,
    /** The automatic backup settings, if the file has them. The folder permission does not travel. */
    val autoBackup: BackupSettings? = null,
    /** The automatic backup used a password that this file does not contain. */
    val autoBackupWasProtected: Boolean = false,
    /** The message log, if the file has it. */
    val messages: List<LoggedSms> = emptyList(),
    /** Which SMS the log keeps, if the file has it (backups made before the log don't). */
    val logSettings: LogSettings? = null,
) {
  val accountCount: Int
    get() = forwards.map { it.senderKey() }.distinct().size
}

/** A read backup file: settings in plain JSON, or encrypted and waiting for the password. */
sealed interface BackupFile {
  data class Plain(val contents: BackupContents) : BackupFile

  class Encrypted internal constructor(internal val document: JSONObject) : BackupFile
}

/** The JSON text of a backup of [forwards]. [password] encrypts it; empty means no password. */
fun writeBackup(
    forwards: List<EmailPreference>,
    password: String,
    includeAppPasswordsWhenPlain: Boolean,
    appVersion: String,
    autoBackup: BackupSettings? = null,
    now: Instant = Instant.now(),
    random: SecureRandom = SecureRandom(),
    /** The message log, when the user chose to include it; null leaves it out. */
    messages: List<LoggedSms>? = null,
    logSettings: LogSettings? = null,
): String {
  val encrypted = password.isNotEmpty()
  val withPasswords = encrypted || includeAppPasswordsWhenPlain
  val settings = settingsJson(forwards, withPasswords)
  logSettings?.let { settings.put("messageLog", it.toJson()) }
  messages?.let { list -> settings.put("messages", JSONArray(list.map { it.toJson() })) }
  // The automatic backup password is a secret too: only inside an encrypted file.
  autoBackup?.let { settings.put("autoBackup", it.toJson(includePassword = encrypted)) }
  val document =
      JSONObject()
          .put("format", BACKUP_FORMAT)
          .put("version", BACKUP_VERSION)
          .put("createdAt", now.toString())
          .put("app", appVersion)
          .put("encrypted", encrypted)
  if (!encrypted) {
    document.put("settings", settings)
  } else {
    val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
    val iv = ByteArray(IV_BYTES).also(random::nextBytes)
    document
        .put("cipher", CIPHER)
        .put("kdf", KDF)
        .put("iterations", PBKDF2_ITERATIONS)
        .put("salt", b64(salt))
        .put("iv", b64(iv))
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, PBKDF2_ITERATIONS), GCMParameterSpec(128, iv))
    cipher.updateAAD(aad(document))
    document.put("data", b64(cipher.doFinal(settings.toString().toByteArray(Charsets.UTF_8))))
  }
  return document.toString(2)
}

/** Reads a backup file's text. Throws [BackupException] with a message for the user. */
fun readBackup(text: String): BackupFile {
  val document =
      try {
        JSONObject(text)
      } catch (_: JSONException) {
        throw BackupException("This file is not an SMS2Email+ backup.")
      }
  if (document.optString("format") != BACKUP_FORMAT) throw BackupException("This file is not an SMS2Email+ backup.")
  val version = document.optInt("version", 0)
  if (version > BACKUP_VERSION) throw BackupException("This backup was made by a newer version of SMS2Email+. Update the app first.")
  if (version < 1) throw BackupException("This backup file is damaged.")
  return if (document.optBoolean("encrypted")) {
    BackupFile.Encrypted(document)
  } else {
    BackupFile.Plain(parseSettings(document.optJSONObject("settings"), document.optString("createdAt")))
  }
}

/** Decrypts an encrypted backup. A wrong password and a changed file give the same message. */
fun decryptBackup(file: BackupFile.Encrypted, password: String): BackupContents {
  val d = file.document
  if (d.optString("cipher") != CIPHER || d.optString("kdf") != KDF) throw BackupException("This backup file is damaged.")
  val iterations = d.optInt("iterations", 0)
  // Bounds, so a crafted file can neither weaken the key nor hang the phone.
  if (iterations !in 100_000..10_000_000) throw BackupException("This backup file is damaged.")
  val plain =
      try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, unb64(d.getString("salt")), iterations),
            GCMParameterSpec(128, unb64(d.getString("iv"))))
        cipher.updateAAD(aad(d))
        cipher.doFinal(unb64(d.getString("data")))
      } catch (_: AEADBadTagException) {
        throw BackupException("Wrong password, or the file was changed.")
      } catch (e: Exception) {
        if (e is BackupException) throw e
        throw BackupException("This backup file is damaged.")
      }
  val settings =
      try {
        JSONObject(String(plain, Charsets.UTF_8))
      } catch (_: JSONException) {
        throw BackupException("This backup file is damaged.")
      }
  return parseSettings(settings, d.optString("createdAt"))
}

/**
 * Prepares imported forwards. With [keepIds] (Replace) their ids stay; otherwise (Add) they get
 * new ones. An account the file has no app password for takes it from a matching account on this
 * phone, so it keeps working.
 */
fun prepareImport(contents: BackupContents, existing: List<EmailPreference>, keepIds: Boolean): List<EmailPreference> {
  val knownPasswords =
      existing.filter { it.smtpPassword.isNotEmpty() }.associate { it.senderKey() to it.smtpPassword }
  return contents.forwards.map { forward ->
    forward.copy(
        id = if (keepIds) forward.id else UUID.randomUUID().toString(),
        smtpPassword = forward.smtpPassword.ifEmpty { knownPasswords[forward.senderKey()].orEmpty() },
    )
  }
}

// --- JSON -------------------------------------------------------------------------------------

private fun settingsJson(forwards: List<EmailPreference>, withPasswords: Boolean): JSONObject =
    JSONObject()
        .put("includesAppPasswords", withPasswords)
        .put("forwards", JSONArray(forwards.map { it.toJson(withPasswords) }))

private fun EmailPreference.toJson(withPassword: Boolean): JSONObject =
    JSONObject()
        .put("id", id)
        .put("enabled", enabled)
        .put("recipients", JSONArray(recipients))
        .put(
            "account",
            JSONObject()
                .put("fromEmail", fromEmail)
                .put("smtpHost", smtpHost)
                .put("smtpPort", smtpPort)
                .put("smtpUser", smtpUser)
                .put("security", encryptionMode.name)
                .apply { if (withPassword) put("appPassword", smtpPassword) })
        .put(
            "sims",
            JSONArray(
                inputs.map {
                  JSONObject()
                      .put("slotIndex", it.slotIndex)
                      .put("subscriptionId", it.subscriptionId ?: -1)
                      .put("label", it.label)
                      .put("enabled", it.enabled)
                }))
        .put(
            "pgp",
            JSONObject()
                .put("mode", pgpMode.name)
                .put("app", pgpProvider)
                .put("recipientKeyIds", JSONArray(pgpKeyIds.map(::hexKey)))
                .put("signingKeyId", if (pgpSignKeyId == 0L) "" else hexKey(pgpSignKeyId)))
        .put(
            "filters",
            JSONObject()
                .put("include", JSONArray(filters.include.map { it.toJson() }))
                .put("exclude", JSONArray(filters.exclude.map { it.toJson() })))
        // Empty means the default, the same as in the settings.
        .put(
            "email",
            format.normalized().let {
              JSONObject().put("title", it.title).put("encryptedTitle", it.pgpTitle).put("body", it.body)
            })

private fun FilterRule.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("enabled", enabled)
        .apply {
          sender?.let { put("sender", it.toJson()) }
          body?.let { put("message", it.toJson()) }
          simSlots?.let { put("sims", JSONArray(it)) }
        }

private fun TextCondition.toJson(): JSONObject =
    JSONObject().put("match", matchType.name).put("values", JSONArray(values)).put("all", matchAll)

private fun parseSettings(settings: JSONObject?, createdAt: String): BackupContents {
  if (settings == null) throw BackupException("This backup file is damaged.")
  val array = settings.optJSONArray("forwards") ?: throw BackupException("This backup file is damaged.")
  val forwards =
      try {
        (0 until array.length()).map { parseForward(array.getJSONObject(it)) }
      } catch (_: JSONException) {
        throw BackupException("This backup file is damaged.")
      }
  return BackupContents(
      forwards,
      settings.optBoolean("includesAppPasswords"),
      createdAt,
      settings.optJSONObject("autoBackup")?.let(::parseAutoBackup),
      settings.optJSONObject("autoBackup")?.let { it.optBoolean("passwordProtected") && it.optString("password").isEmpty() } ?: false,
      messages = objects(settings.optJSONArray("messages")).mapNotNull(::parseMessage),
      logSettings = settings.optJSONObject("messageLog")?.let(::parseLogSettings),
  )
}

private fun LogSettings.toJson(): JSONObject =
    JSONObject().put("sent", keepSent).put("skipped", keepSkipped).put("failed", keepFailed).put("days", keepDays)

private fun parseLogSettings(j: JSONObject) =
    LogSettings(
        keepSent = j.optBoolean("sent"),
        keepSkipped = j.optBoolean("skipped"),
        keepFailed = j.optBoolean("failed"),
        keepDays = j.optInt("days", DEFAULT_LOG_DAYS).coerceIn(0, MAX_LOG_DAYS),
    )

private fun LoggedSms.toJson(): JSONObject =
    JSONObject()
        .put("id", id)
        .put("sender", sender)
        .put("message", body)
        .put("receivedAt", receivedAt)
        .put("subscriptionId", subscriptionId ?: -1)
        .put("slotIndex", slotIndex ?: -1)
        .put("resentAt", resentAt)
        .put(
            "forwards",
            JSONArray(
                results.map {
                  JSONObject()
                      .put("id", it.forwardId)
                      .put("label", it.label)
                      .put("result", it.outcome.name)
                      .put("detail", it.detail)
                      .put("at", it.at)
                }))

/** A logged SMS from a backup; null for one without an id or a sender. */
private fun parseMessage(j: JSONObject): LoggedSms? {
  val id = j.optString("id").ifBlank { return null }
  val sender = j.optString("sender").ifBlank { return null }
  return LoggedSms(
      id = id,
      sender = sender,
      body = j.optString("message"),
      receivedAt = j.optLong("receivedAt"),
      subscriptionId = j.optInt("subscriptionId", -1).takeIf { it >= 0 },
      slotIndex = j.optInt("slotIndex", -1).takeIf { it >= 0 },
      resentAt = j.optLong("resentAt"),
      results =
          objects(j.optJSONArray("forwards")).map {
            ForwardResult(
                forwardId = it.optString("id"),
                label = it.optString("label"),
                // An unknown result reads as failed, so it can be resent.
                outcome = enumOr(it.optString("result"), Outcome.FAILED),
                detail = it.optString("detail"),
                at = it.optLong("at"),
            )
          },
  )
}

private fun parseForward(j: JSONObject): EmailPreference {
  val account = j.getJSONObject("account")
  val pgp = j.optJSONObject("pgp") ?: JSONObject()
  val filters = j.optJSONObject("filters") ?: JSONObject()
  return EmailPreference(
      id = j.optString("id").ifBlank { UUID.randomUUID().toString() },
      enabled = j.optBoolean("enabled", true),
      recipients = strings(j.optJSONArray("recipients")).filter(::looksLikeEmail),
      fromEmail = account.optString("fromEmail"),
      smtpHost = account.optString("smtpHost").ifBlank { "smtp.gmail.com" },
      smtpPort = account.optInt("smtpPort", 465).takeIf { it in 1..65535 } ?: 465,
      smtpUser = account.optString("smtpUser"),
      smtpPassword = account.optString("appPassword"),
      encryptionMode =
          enumOr(account.optString("security"), SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS)
              .takeUnless { it == SmtpEncryptionMode.UNRECOGNIZED }
              ?: SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS,
      inputs =
          objects(j.optJSONArray("sims")).map {
            SimInput(
                id = "slot-${it.optInt("slotIndex")}",
                slotIndex = it.optInt("slotIndex"),
                subscriptionId = it.optInt("subscriptionId", -1).takeIf { id -> id >= 0 },
                label = it.optString("label"),
                enabled = it.optBoolean("enabled", true),
            )
          },
      // An unknown mode must not silently turn encryption off.
      pgpMode =
          enumOr(pgp.optString("mode"), PgpMode.PGP_MODE_OFF).let {
            if (it == PgpMode.UNRECOGNIZED) PgpMode.PGP_MODE_SIGN_AND_ENCRYPT else it
          },
      pgpProvider = pgp.optString("app"),
      pgpKeyIds = strings(pgp.optJSONArray("recipientKeyIds")).mapNotNull(::parseKey),
      pgpSignKeyId = parseKey(pgp.optString("signingKeyId")) ?: 0L,
      filters =
          MessageFilters(
              include = objects(filters.optJSONArray("include")).map(::parseRule),
              exclude = objects(filters.optJSONArray("exclude")).map(::parseRule),
          ),
      // Older backups have no "email": the defaults.
      format =
          (j.optJSONObject("email") ?: JSONObject()).let {
            EmailFormat(it.optString("title"), it.optString("encryptedTitle"), it.optString("body")).normalized()
          },
  )
}

private fun BackupSettings.toJson(includePassword: Boolean): JSONObject =
    JSONObject()
        .put("enabled", enabled)
        .put("frequency", frequency.name)
        .put("dayOfWeek", dayOfWeek)
        .put("dayOfMonth", dayOfMonth)
        .put("hour", hour)
        .put("minute", minute)
        .put("folder", folderUri)
        .put("keep", keepCount)
        .put("includeAppPasswords", includeAppPasswords)
        .put("includeMessages", includeMessages)
        .put("passwordProtected", password.isNotEmpty())
        .apply { if (includePassword && password.isNotEmpty()) put("password", password) }

private fun parseAutoBackup(j: JSONObject) =
    BackupSettings(
        frequency = enumOr(j.optString("frequency"), BackupFrequency.DAILY),
        dayOfWeek = j.optInt("dayOfWeek", 7).takeIf { it in 1..7 } ?: 7,
        dayOfMonth = j.optInt("dayOfMonth", 1).takeIf { it in 1..28 } ?: 1,
        hour = j.optInt("hour", 2).coerceIn(0, 23),
        minute = j.optInt("minute", 0).coerceIn(0, 59),
        folderUri = j.optString("folder"),
        keepCount = j.optInt("keep", DEFAULT_BACKUP_KEEP).takeIf { it >= 1 } ?: DEFAULT_BACKUP_KEEP,
        includeAppPasswords = j.optBoolean("includeAppPasswords"),
        includeMessages = j.optBoolean("includeMessages"),
        password = j.optString("password"),
        // Protected backups whose password was not in the file must not quietly become plain.
        enabled = j.optBoolean("enabled") && !(j.optBoolean("passwordProtected") && j.optString("password").isEmpty()),
    )

private fun parseRule(j: JSONObject) =
    FilterRule(
        id = j.optString("id").ifBlank { UUID.randomUUID().toString() },
        enabled = j.optBoolean("enabled", true),
        sender = j.optJSONObject("sender")?.let(::parseCondition),
        body = j.optJSONObject("message")?.let(::parseCondition),
        simSlots = j.optJSONArray("sims")?.let { a -> (0 until a.length()).map { a.getInt(it) } },
    )

private fun parseCondition(j: JSONObject) =
    TextCondition(
        matchType = MatchType.entries.firstOrNull { it.name == j.optString("match") } ?: MatchType.CONTAINS,
        values = strings(j.optJSONArray("values")),
        matchAll = j.optBoolean("all"),
    )

private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback

private fun strings(a: JSONArray?): List<String> =
    if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }

private fun objects(a: JSONArray?): List<JSONObject> =
    if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }

private fun hexKey(id: Long) = "%016X".format(id)

private fun parseKey(text: String): Long? =
    text.removePrefix("0x").takeIf { it.isNotBlank() }?.let { runCatching { java.lang.Long.parseUnsignedLong(it, 16) }.getOrNull() }

// --- Crypto -----------------------------------------------------------------------------------

private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
  val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
  try {
    return SecretKeySpec(SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded, "AES")
  } finally {
    spec.clearPassword()
  }
}

/** The header fields the encryption is bound to, so none of them can be changed unnoticed. */
private fun aad(d: JSONObject): ByteArray =
    listOf(
            d.optString("format"),
            d.optInt("version").toString(),
            d.optString("cipher"),
            d.optString("kdf"),
            d.optInt("iterations").toString(),
            d.optString("salt"),
            d.optString("iv"),
        )
        .joinToString("|")
        .toByteArray(Charsets.UTF_8)

private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

private fun unb64(text: String): ByteArray =
    try {
      Base64.getDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
      throw BackupException("This backup file is damaged.")
    }

// --- Screen state ----------------------------------------------------------------------------
// The same JSON, so forms can keep what was typed when Android recreates the screen (for
// example on rotation). This is in-memory saved state, not a file.

internal fun encodeForward(e: EmailPreference): String = e.toJson(withPassword = true).toString()

internal fun decodeForward(text: String): EmailPreference = parseForward(JSONObject(text))

internal fun encodeRule(r: FilterRule): String = r.toJson().toString()

internal fun decodeRule(text: String): FilterRule = parseRule(JSONObject(text))

internal fun encodeCondition(c: TextCondition): String = c.toJson().toString()

internal fun decodeCondition(text: String): TextCondition = parseCondition(JSONObject(text))
