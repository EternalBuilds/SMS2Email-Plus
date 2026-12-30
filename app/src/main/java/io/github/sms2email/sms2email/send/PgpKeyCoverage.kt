package io.github.sms2email.sms2email.send

/** Who can't decrypt a forward's emails with the chosen keys. */
data class PgpKeyGaps(
    /** Recipients that won't be able to read the SMS. */
    val recipients: List<String> = emptyList(),
    /** The Send from address, when its key isn't chosen, so its Sent folder can't be read. */
    val sender: String? = null,
) {
  val isEmpty: Boolean
    get() = recipients.isEmpty() && sender == null
}

/**
 * Compares the chosen [selectedKeys] with the key the PGP app has for each address ([found], from
 * [findKeysFor]). An address the PGP app has no key for counts as covered while there are chosen
 * keys left that belong to no known address: the user may have ticked a key with another email.
 * Those keys go to the recipients first, then to the sender.
 */
fun findPgpKeyGaps(
    recipients: List<String>,
    sender: String,
    selectedKeys: List<Long>,
    found: Map<String, Long?>,
): PgpKeyGaps {
  if (selectedKeys.isEmpty()) return PgpKeyGaps()
  val people = recipients.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
  val senderToCheck =
      sender.trim().takeIf { s -> s.isNotEmpty() && people.none { it.equals(s, ignoreCase = true) } }
  val chosen = selectedKeys.toSet()
  val knownKeys = found.values.filterNotNull().toSet()
  var spareKeys = chosen.count { it !in knownKeys }

  fun covered(address: String): Boolean {
    val key = found[address]
    if (key != null) return key in chosen
    if (spareKeys > 0) {
      spareKeys--
      return true
    }
    return false
  }

  val missing = people.filterNot(::covered)
  val senderMissing = senderToCheck?.takeIf { !covered(it) }
  return PgpKeyGaps(missing, senderMissing)
}
