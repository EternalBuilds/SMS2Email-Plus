package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.TextCondition
import io.github.sms2email.sms2email.preferences.AesGcmSecretCipher
import io.github.sms2email.sms2email.preferences.passwordCipher
import io.github.sms2email.sms2email.preferences.toModel
import io.github.sms2email.sms2email.preferences.toProto
import javax.crypto.KeyGenerator
import io.github.sms2email.sms2email.send.FilterDecision
import io.github.sms2email.sms2email.send.FilterList
import io.github.sms2email.sms2email.send.SmsEvent
import io.github.sms2email.sms2email.send.describeRuleText
import io.github.sms2email.sms2email.send.evaluateFilters
import io.github.sms2email.sms2email.send.isActive
import io.github.sms2email.sms2email.send.regexError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageFiltersTest {
  private fun sms(sender: String = "VM-HDFCBK", body: String = "Hello", slot: Int? = 0) =
      SmsEvent.create(sender, body, slotIndex = slot)

  private fun sender(vararg values: String, type: MatchType = MatchType.CONTAINS, all: Boolean = false) =
      TextCondition(type, values.toList(), all)

  private fun body(vararg values: String, type: MatchType = MatchType.CONTAINS, all: Boolean = false) =
      TextCondition(type, values.toList(), all)

  private fun forwards(filters: MessageFilters, event: SmsEvent) = evaluateFilters(filters, event).forward

  @Test
  fun noRulesForwardsEverything() {
    assertEquals(FilterDecision(true), evaluateFilters(MessageFilters(), sms()))
  }

  @Test
  fun includeNeedsAtLeastOneMatchingRule() {
    val filters =
        MessageFilters(
            include =
                listOf(FilterRule(sender = sender("HDFCBK")), FilterRule(sender = sender("ICICIB"))))
    assertEquals(FilterDecision(true, FilterList.INCLUDE, 1), evaluateFilters(filters, sms("AX-ICICIB")))
    assertEquals(FilterDecision(false, FilterList.INCLUDE), evaluateFilters(filters, sms("JD-AMAZON")))
  }

  @Test
  fun excludeWinsOverInclude() {
    val filters =
        MessageFilters(
            include = listOf(FilterRule(sender = sender("HDFCBK"))),
            exclude = listOf(FilterRule(body = body("promo"))),
        )
    assertTrue(forwards(filters, sms(body = "Rs 500 debited")))
    assertEquals(
        FilterDecision(false, FilterList.EXCLUDE, 0),
        evaluateFilters(filters, sms(body = "Big PROMO today")),
    )
  }

  @Test
  fun excludeOnlyForwardsTheRest() {
    val filters = MessageFilters(exclude = listOf(FilterRule(sender = sender("AMAZON"))))
    assertTrue(forwards(filters, sms("VM-HDFCBK")))
    assertFalse(forwards(filters, sms("JD-AMAZON")))
  }

  @Test
  fun conditionsInARuleAreCombinedWithAnd() {
    val rule = FilterRule(sender = sender("HDFCBK"), body = body("OTP"), simSlots = listOf(0))
    val filters = MessageFilters(include = listOf(rule))
    assertTrue(forwards(filters, sms("VM-HDFCBK", "Your OTP is 1234", slot = 0)))
    assertFalse(forwards(filters, sms("VM-HDFCBK", "Your OTP is 1234", slot = 1)))
    assertFalse(forwards(filters, sms("VM-HDFCBK", "Balance is low", slot = 0)))
    assertFalse(forwards(filters, sms("JD-AMAZON", "Your OTP is 1234", slot = 0)))
  }

  @Test
  fun missingConditionsMatchEverything() {
    val onlySim2 = MessageFilters(include = listOf(FilterRule(simSlots = listOf(1))))
    assertTrue(forwards(onlySim2, sms("anyone", "anything", slot = 1)))
    assertFalse(forwards(onlySim2, sms("anyone", "anything", slot = 0)))
  }

  @Test
  fun anyOfAndAllOfValues() {
    val any = MessageFilters(include = listOf(FilterRule(body = body("debited", "credited"))))
    assertTrue(forwards(any, sms(body = "Rs 5 credited")))
    assertFalse(forwards(any, sms(body = "Hello")))

    val all = MessageFilters(include = listOf(FilterRule(body = body("debited", "Rs", all = true))))
    assertTrue(forwards(all, sms(body = "Rs 5 debited")))
    assertFalse(forwards(all, sms(body = "5 debited")))
  }

  private val otpRule = FilterRule(body = body("OTP", "One Time Password", "verification code"))

  @Test
  fun userExampleOtpOnlyFromSim1() {
    // Forward everything from both SIMs, but no OTPs from SIM 2.
    val filters = MessageFilters(exclude = listOf(otpRule.copy(simSlots = listOf(1))))
    assertTrue(forwards(filters, sms(body = "Your OTP is 4821", slot = 0)))
    assertFalse(forwards(filters, sms(body = "Your OTP is 4821", slot = 1)))
    assertTrue(forwards(filters, sms(body = "Dinner at 8?", slot = 1)))
  }

  @Test
  fun extraSpacesAndLineBreaksAreIgnored() {
    val filters = MessageFilters(include = listOf(otpRule))
    assertTrue(forwards(filters, sms(body = "Your one time\npassword is 1234")))
    assertTrue(forwards(filters, sms(body = "Use  verification   code 99")))
    assertFalse(forwards(filters, sms(body = "Dinner tonight")))
  }

  @Test
  fun matchTypes() {
    fun include(condition: TextCondition) = MessageFilters(include = listOf(FilterRule(body = condition)))
    assertTrue(forwards(include(body("hello world", type = MatchType.IS_EXACTLY)), sms(body = " Hello  World ")))
    assertFalse(forwards(include(body("hello", type = MatchType.IS_EXACTLY)), sms(body = "hello there")))
    assertTrue(forwards(include(body("dear", type = MatchType.STARTS_WITH)), sms(body = "Dear user")))
    assertFalse(forwards(include(body("user", type = MatchType.STARTS_WITH)), sms(body = "Dear user")))
    assertTrue(forwards(include(body("thank you", type = MatchType.ENDS_WITH)), sms(body = "Paid. Thank you ")))
    assertFalse(forwards(include(body("dear", type = MatchType.ENDS_WITH)), sms(body = "Dear user")))
    assertTrue(
        forwards(include(body("\\b\\d{6}\\b", type = MatchType.REGEX)), sms(body = "code 482193 now")))
    assertTrue(forwards(include(body("hdfc|icici", type = MatchType.REGEX)), sms(body = "ICICI bank")))
  }

  @Test
  fun phoneNumbersIgnoreFormatting() {
    fun include(vararg value: String, type: MatchType = MatchType.IS_EXACTLY) =
        MessageFilters(include = listOf(FilterRule(sender = sender(*value, type = type))))
    assertTrue(forwards(include("+91 98765-43210"), sms("+919876543210")))
    assertTrue(forwards(include("09876543210"), sms("+919876543210")))
    assertTrue(forwards(include("9876543210"), sms("+91 98765 43210")))
    assertFalse(forwards(include("9876543211"), sms("+919876543210")))
    assertTrue(forwards(include("98765", type = MatchType.STARTS_WITH), sms("+919876543210")))
    assertTrue(forwards(include("+9198", type = MatchType.STARTS_WITH), sms("+919876543210")))
    assertTrue(forwards(include("43210", type = MatchType.CONTAINS), sms("+919876543210")))
    assertTrue(forwards(include("432-10", type = MatchType.ENDS_WITH), sms("+919876543210")))
  }

  @Test
  fun inactiveRulesAreIgnored() {
    val off = FilterRule(enabled = false, sender = sender("HDFCBK"))
    val empty = FilterRule(sender = sender("  ", ""))
    assertFalse(off.isActive())
    assertFalse(empty.isActive())
    // Only inactive include rules: everything is forwarded.
    assertTrue(forwards(MessageFilters(include = listOf(off, empty)), sms("JD-AMAZON")))
    assertTrue(forwards(MessageFilters(exclude = listOf(off, empty)), sms("VM-HDFCBK")))
  }

  @Test
  fun invalidRegexIsRefusedAndNeverMatches() {
    assertNull(regexError("\\d{6}"))
    assertNotNull(regexError("(unclosed"))
    assertNotNull(regexError("a".repeat(201)))
    val broken = MessageFilters(exclude = listOf(FilterRule(body = body("(unclosed", type = MatchType.REGEX))))
    assertTrue(forwards(broken, sms(body = "(unclosed")))
  }

  @Test
  fun unknownSimNeverMatchesASimCondition() {
    val filters = MessageFilters(include = listOf(FilterRule(simSlots = listOf(0))))
    assertFalse(forwards(filters, sms(slot = null)))
  }

  @Test
  fun describesARuleAsASentence() {
    val rule =
        FilterRule(
            sender = sender("HDFCBK", "ICICIB"),
            body = body("OTP", type = MatchType.ENDS_WITH),
            simSlots = listOf(1),
        )
    assertEquals(
        "Sender contains any of HDFCBK or ICICIB AND Message ends with OTP AND SIM is SIM 2",
        describeRuleText(rule) { "SIM ${it + 1}" },
    )
  }

  @Test
  fun filtersSurviveSaving() {
    val email =
        EmailPreference(
            id = "f",
            enabled = true,
            smtpPassword = "",
            filters =
                MessageFilters(
                    include = listOf(otpRule.copy(id = "a", simSlots = listOf(0, 1))),
                    exclude =
                        listOf(
                            FilterRule(
                                id = "b",
                                enabled = false,
                                sender = sender("x", type = MatchType.REGEX, all = true))),
                ),
        )
    val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    val original = passwordCipher
    passwordCipher = AesGcmSecretCipher { key }
    try {
      assertEquals(email.filters, email.toProto().toModel().filters)
    } finally {
      passwordCipher = original
    }
  }
}
