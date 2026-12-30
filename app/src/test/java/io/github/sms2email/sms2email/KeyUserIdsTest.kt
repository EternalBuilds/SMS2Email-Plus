package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.send.keyEmails
import io.github.sms2email.sms2email.send.keyUserIds
import io.github.sms2email.sms2email.send.userIdEmail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyUserIdsTest {
  private fun newPacket(tag: Int, body: ByteArray) =
      byteArrayOf((0xC0 or tag).toByte(), body.size.toByte()) + body

  private fun oldPacket(tag: Int, body: ByteArray) =
      byteArrayOf((0x80 or (tag shl 2)).toByte(), body.size.toByte()) + body

  @Test
  fun readsUserIdsInBothPacketFormats() {
    val key =
        newPacket(6, byteArrayOf(4, 0, 0, 0)) +
            newPacket(13, "Me <me@gmail.com>".toByteArray()) +
            oldPacket(2, byteArrayOf(1, 2, 3)) +
            oldPacket(13, "Work <me@work.com>".toByteArray()) +
            newPacket(14, byteArrayOf(4))
    assertEquals(listOf("Me <me@gmail.com>", "Work <me@work.com>"), keyUserIds(key))
  }

  @Test
  fun readsTwoOctetLengths() {
    val name = "A".repeat(200) + " <a@x.com>"
    val body = name.toByteArray()
    val len = body.size - 192
    val key = byteArrayOf(0xCD.toByte(), ((len shr 8) + 192).toByte(), len.toByte()) + body
    assertEquals(listOf(name), keyUserIds(key))
  }

  @Test
  fun stopsAtDamagedData() {
    val key = newPacket(13, "Me <me@gmail.com>".toByteArray()) + byteArrayOf(0xCD.toByte(), 50, 1)
    assertEquals(listOf("Me <me@gmail.com>"), keyUserIds(key))
  }

  @Test
  fun emailOfAUserId() {
    assertEquals("me@gmail.com", userIdEmail("Me <me@gmail.com>"))
    assertEquals("me@gmail.com", userIdEmail("me@gmail.com"))
    assertNull(userIdEmail("Just a name"))
  }

  @Test
  fun keepsOnlyTheForwardsEmailsOfAKeyWithSeveralUserIds() {
    val ids = listOf("Me <me@work.com>", "Me <me@gmail.com>", "Me <ME@gmail.com>", "Old <me@old.com>")
    assertEquals(listOf("me@gmail.com"), keyEmails(ids, listOf("me@gmail.com", "dad@yahoo.com")))
  }

  @Test
  fun showsTheFirstEmailWhenNoneBelongsToTheForward() {
    val ids = listOf("Me <me@work.com>", "Me <me@gmail.com>")
    assertEquals(listOf("me@work.com"), keyEmails(ids, listOf("dad@yahoo.com")))
  }
}
