package io.github.sms2email.sms2email.send

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// A forward's email title and body, written with variables such as {sender} and
// {date:dd MMM yyyy}. An empty template means the default, so forwards saved before this existed,
// and forwards left as they are, follow any later change to the defaults.
// ---------------------------------------------------------------------------------------------

/**
 * A forward's email format. [title] is the title of an unencrypted email, and of an encrypted one
 * after it is decrypted; [pgpTitle] is what anyone sees on an encrypted one. Empty means default.
 */
data class EmailFormat(val title: String = "", val pgpTitle: String = "", val body: String = "") {
  val titleOrDefault: String
    get() = title.ifEmpty { DEFAULT_TITLE }

  val pgpTitleOrDefault: String
    get() = pgpTitle.ifEmpty { DEFAULT_PGP_TITLE }

  val bodyOrDefault: String
    get() = body.ifEmpty { DEFAULT_BODY }

  val isDefault: Boolean
    get() = normalized() == EmailFormat()

  /** Text equal to the default is stored as empty, so it keeps following the default. */
  fun normalized() =
      EmailFormat(
          title.takeUnless { it == DEFAULT_TITLE }.orEmpty(),
          pgpTitle.takeUnless { it == DEFAULT_PGP_TITLE }.orEmpty(),
          body.takeUnless { it == DEFAULT_BODY }.orEmpty(),
      )
}

const val DEFAULT_TITLE = "SMS from {sender}"
const val DEFAULT_PGP_TITLE = "SMS"
const val DEFAULT_BODY = "Received: {date:dd MMM yyyy} {time:hh:mm:ss a zzz}\nSIM: {sim}\n\n{message}"

/** Every variable, in the order the editor offers them. */
val EMAIL_VARIABLES = listOf("sender", "message", "date", "time", "sim", "carrier", "forward", "phone")

val DATE_FORMATS = listOf("dd MMM yyyy", "d MMM", "dd/MM/yyyy", "MM/dd/yyyy", "yyyy-MM-dd", "EEE, d MMM")
val TIME_FORMATS = listOf("hh:mm:ss a zzz", "hh:mm a", "HH:mm", "HH:mm:ss", "HH:mm z")

/** What the variables stand for in one email. */
data class EmailValues(
    val sender: String,
    val message: String,
    val receivedAt: Long,
    /** "SIM 1"; null when the SIM isn't known. */
    val sim: String?,
    /** The SIM's name, such as "T-Mobile"; null when Android gives none. */
    val carrier: String?,
    /** "Forward 1". */
    val forward: String,
    /** The phone's name, such as "Pixel 8". */
    val phone: String,
    val zone: ZoneId = ZoneId.systemDefault(),
    val locale: Locale = Locale.getDefault(),
)

private val VARIABLE = Regex("""\{([a-zA-Z]+)(?::([^{}]*))?\}""")

/**
 * Fills in [template]. A line whose variables all come out empty is left out, so "SIM: {sim}"
 * disappears when the SIM isn't known; a line without variables, blank ones included, is kept.
 * A variable the app doesn't know is kept as written, so a typo shows in the email.
 */
fun renderEmail(template: String, v: EmailValues): String =
    template
        .replace("\r\n", "\n")
        .split('\n')
        .mapNotNull { line ->
          var anyVariable = false
          var anyValue = false
          val out =
              VARIABLE.replace(line) { m ->
                val value = valueOf(m.groupValues[1].lowercase(), m.groups[2]?.value, v) ?: return@replace m.value
                anyVariable = true
                if (value.isNotEmpty()) anyValue = true
                // The lambda's result is used as it is, so a "$" in the SMS stays a "$".
                value
              }
          if (anyVariable && !anyValue) null else out
        }
        .joinToString("\n")

/** Null for a name the app doesn't know. */
private fun valueOf(name: String, format: String?, v: EmailValues): String? =
    when (name) {
      "sender" -> v.sender
      "message" -> v.message
      "date" -> formatInstant(v, format ?: DATE_FORMATS.first())
      "time" -> formatInstant(v, format ?: TIME_FORMATS.first())
      "sim" -> v.sim.orEmpty()
      "carrier" -> v.carrier.orEmpty()
      "forward" -> v.forward
      "phone" -> v.phone
      else -> null
    }

/** A pattern Java can't read is shown as written, rather than failing the whole email. */
private fun formatInstant(v: EmailValues, pattern: String): String =
    runCatching {
          DateTimeFormatter.ofPattern(pattern, v.locale).format(Instant.ofEpochMilli(v.receivedAt).atZone(v.zone))
        }
        .getOrDefault(pattern)

/** The variables in [template] the app doesn't know, to show as an error in the editor. */
fun unknownVariables(template: String): List<String> =
    VARIABLE.findAll(template).map { it.groupValues[1] }.filter { it.lowercase() !in EMAIL_VARIABLES }.distinct().toList()
