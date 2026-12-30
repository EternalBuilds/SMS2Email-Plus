package io.github.sms2email.sms2email.send

/**
 * Reads the User ID packets (tag 13, RFC 4880 section 5.11) of an OpenPGP key in binary form, for
 * example "Family <family@outlook.com>". Stops at anything it can't read and returns what it has.
 */
fun keyUserIds(key: ByteArray): List<String> {
  val ids = mutableListOf<String>()
  var pos = 0
  fun octet(i: Int) = key[i].toInt() and 0xFF
  while (pos < key.size) {
    val header = octet(pos++)
    if (header and 0x80 == 0) break
    val tag: Int
    val length: Int
    if (header and 0x40 != 0) {
      // New format (RFC 4880 section 4.2.2).
      tag = header and 0x3F
      if (pos >= key.size) break
      val first = octet(pos++)
      length =
          when {
            first < 192 -> first
            first < 224 -> {
              if (pos >= key.size) break
              ((first - 192) shl 8) + octet(pos++) + 192
            }
            first == 255 -> {
              if (pos + 4 > key.size) break
              val n =
                  (octet(pos) shl 24) or (octet(pos + 1) shl 16) or (octet(pos + 2) shl 8) or
                      octet(pos + 3)
              pos += 4
              n
            }
            else -> break // Partial lengths don't occur in keys.
          }
    } else {
      // Old format (RFC 4880 section 4.2.1).
      tag = (header shr 2) and 0x0F
      val bytes =
          when (header and 0x03) {
            0 -> 1
            1 -> 2
            2 -> 4
            else -> break
          }
      if (pos + bytes > key.size) break
      var n = 0
      repeat(bytes) { n = (n shl 8) or octet(pos++) }
      length = n
    }
    if (length < 0 || pos + length > key.size) break
    if (tag == 13) ids += String(key, pos, length, Charsets.UTF_8)
    pos += length
  }
  return ids
}

/** The email address in a User ID: the part in angle brackets, or the whole ID if it is one. */
fun userIdEmail(userId: String): String? {
  val bracketed = Regex("<([^<>]+@[^<>]+)>").find(userId)?.groupValues?.get(1)
  return (bracketed ?: userId.trim().takeIf { '@' in it && ' ' !in it })?.trim()
}

/**
 * How to show a key: the emails in its User IDs that are among [wanted] (the forward's
 * addresses). A key often has several User IDs, so the others are left out. When none of them is
 * wanted, its first email is shown instead. Empty when the key has no email at all.
 */
fun keyEmails(userIds: List<String>, wanted: List<String> = emptyList()): List<String> {
  val emails = userIds.mapNotNull(::userIdEmail).distinctBy { it.lowercase() }
  val matching = emails.filter { e -> wanted.any { it.equals(e, ignoreCase = true) } }
  return matching.ifEmpty { emails.take(1) }
}
