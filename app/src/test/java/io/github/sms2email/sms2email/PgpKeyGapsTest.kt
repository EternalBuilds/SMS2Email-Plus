package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.send.PgpKeyGaps
import io.github.sms2email.sms2email.send.findPgpKeyGaps
import org.junit.Assert.assertEquals
import org.junit.Test

class PgpKeyGapsTest {
  private val found = mapOf("mum@x.com" to 1L, "dad@y.com" to 2L, "me@gmail.com" to 9L)

  @Test
  fun everyoneCovered() {
    val gaps = findPgpKeyGaps(listOf("mum@x.com", "dad@y.com"), "me@gmail.com", listOf(1, 2, 9), found)
    assertEquals(PgpKeyGaps(), gaps)
  }

  @Test
  fun senderKeyNotChosen() {
    val gaps = findPgpKeyGaps(listOf("mum@x.com"), "me@gmail.com", listOf(1), found)
    assertEquals(PgpKeyGaps(sender = "me@gmail.com"), gaps)
  }

  @Test
  fun recipientKeyNotChosen() {
    val gaps = findPgpKeyGaps(listOf("mum@x.com", "dad@y.com"), "me@gmail.com", listOf(1, 9), found)
    assertEquals(PgpKeyGaps(recipients = listOf("dad@y.com")), gaps)
  }

  @Test
  fun keyWithAnotherEmailCoversAnAddressWithoutKey() {
    val gaps =
        findPgpKeyGaps(
            listOf("mum@x.com", "new@z.com"), "me@gmail.com", listOf(1, 9, 77), found + ("new@z.com" to null))
    assertEquals(PgpKeyGaps(), gaps)
  }

  @Test
  fun addressWithoutKeyAndNoSpareKey() {
    val gaps =
        findPgpKeyGaps(listOf("new@z.com"), "me@gmail.com", listOf(9), found + ("new@z.com" to null))
    assertEquals(PgpKeyGaps(recipients = listOf("new@z.com")), gaps)
  }

  @Test
  fun senderWhoIsAlsoARecipientIsWarnedOnceAsRecipient() {
    val gaps = findPgpKeyGaps(listOf("me@gmail.com"), "me@gmail.com", listOf(1), found)
    assertEquals(PgpKeyGaps(recipients = listOf("me@gmail.com")), gaps)
  }

  @Test
  fun noKeysChosenGivesNoWarnings() {
    assertEquals(PgpKeyGaps(), findPgpKeyGaps(listOf("mum@x.com"), "me@gmail.com", emptyList(), found))
  }
}
