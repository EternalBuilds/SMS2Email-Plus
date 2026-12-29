package io.github.sms2email.sms2email.send

import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.MatchType
import io.github.sms2email.sms2email.preferences.MessageFilters
import io.github.sms2email.sms2email.preferences.TextCondition

// ---------------------------------------------------------------------------------------------
// Message filters. Three levels, each with one meaning:
//   values in a condition    -> any of / all of (chosen per condition)
//   conditions in a rule     -> all             (fixed: Sender AND Message AND SIM)
//   rules in a list          -> any rule        (fixed)
// Exclude rules are checked first and always win. Matching ignores case and runs of whitespace.
// ---------------------------------------------------------------------------------------------

enum class FilterList {
  INCLUDE,
  EXCLUDE,
}

/** Whether to forward, and the rule that decided it ([ruleIndex] is null when no rule did). */
data class FilterDecision(
    val forward: Boolean,
    val list: FilterList? = null,
    val ruleIndex: Int? = null,
)

const val MAX_REGEX_LENGTH = 200

/** Words the "OTP messages" preset looks for, as whole words. */
val OTP_KEYWORDS =
    listOf(
        "OTP",
        "One Time Password",
        "One-Time Password",
        "verification code",
        "security code",
        "passcode",
        "login code",
    )

fun otpPresetRule() =
    FilterRule(body = TextCondition(MatchType.CONTAINS_WORD, OTP_KEYWORDS, matchAll = false))

fun evaluateFilters(filters: MessageFilters, event: SmsEvent): FilterDecision {
  filters.exclude.forEachIndexed { index, rule ->
    if (rule.isActive() && rule.matches(event)) return FilterDecision(false, FilterList.EXCLUDE, index)
  }
  val include = filters.include.withIndex().filter { it.value.isActive() }
  if (include.isEmpty()) return FilterDecision(true)
  val match = include.firstOrNull { it.value.matches(event) }
  return if (match != null) FilterDecision(true, FilterList.INCLUDE, match.index)
  else FilterDecision(false, FilterList.INCLUDE)
}

/** True when [filters] has any rule that is switched on and has something to check. */
fun MessageFilters.hasActiveRules() = (include + exclude).any { it.isActive() }

fun MessageFilters.activeIncludeCount() = include.count { it.isActive() }

fun MessageFilters.activeExcludeCount() = exclude.count { it.isActive() }

/** A rule counts only when it is on and at least one condition has a value to check. */
fun FilterRule.isActive() = enabled && conditionCount() > 0

fun FilterRule.conditionCount() =
    listOf(sender?.isUsable() == true, body?.isUsable() == true, simSlots?.isNotEmpty() == true)
        .count { it }

fun TextCondition.isUsable() = cleanValues().isNotEmpty()

/** Non-blank, trimmed, without duplicates (ignoring case). */
fun TextCondition.cleanValues(): List<String> =
    values.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** A copy with tidy values, as saved by the editor. */
fun TextCondition.cleaned() = copy(values = cleanValues())

/** Null when [pattern] is a usable regex, otherwise a short reason to show the user. */
fun regexError(pattern: String): String? {
  if (pattern.length > MAX_REGEX_LENGTH) return "Too long, at most $MAX_REGEX_LENGTH characters"
  return try {
    Regex(pattern)
    null
  } catch (e: Exception) {
    "Not a valid pattern: ${e.message?.lineSequence()?.firstOrNull() ?: "syntax error"}"
  }
}

fun FilterRule.matches(event: SmsEvent): Boolean {
  val results = buildList {
    sender?.takeIf { it.isUsable() }?.let { add(it.matchesSender(event.sender)) }
    body?.takeIf { it.isUsable() }?.let { add(it.matchesText(event.body)) }
    simSlots?.takeIf { it.isNotEmpty() }?.let { slots ->
      add(event.slotIndex != null && event.slotIndex in slots)
    }
  }
  // A rule with no conditions is not active, so it never reaches this point with an empty list.
  return results.isNotEmpty() && results.all { it }
}

internal fun TextCondition.matchesText(text: String): Boolean =
    combine(cleanValues()) { value -> textMatches(matchType, normalizeText(text), value) }

internal fun TextCondition.matchesSender(sender: String): Boolean =
    combine(cleanValues()) { value ->
      if (matchType != MatchType.REGEX && isPhoneNumber(sender) && isNumberPart(value)) {
        phoneMatches(matchType, sender, value)
      } else {
        textMatches(matchType, normalizeText(sender), value)
      }
    }

private inline fun TextCondition.combine(values: List<String>, test: (String) -> Boolean) =
    if (matchAll) values.all(test) else values.any(test)

private fun textMatches(type: MatchType, text: String, rawValue: String): Boolean {
  if (type == MatchType.REGEX) {
    // Invalid patterns cannot be saved; one that slips through never matches.
    if (rawValue.length > MAX_REGEX_LENGTH) return false
    val regex = runCatching { Regex(rawValue, RegexOption.IGNORE_CASE) }.getOrNull() ?: return false
    return regex.containsMatchIn(text)
  }
  val value = normalizeText(rawValue)
  return when (type) {
    MatchType.CONTAINS -> text.contains(value, ignoreCase = true)
    MatchType.IS_EXACTLY -> text.equals(value, ignoreCase = true)
    MatchType.STARTS_WITH -> text.startsWith(value, ignoreCase = true)
    MatchType.CONTAINS_WORD ->
        Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(value) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
            .containsMatchIn(text)
    MatchType.REGEX -> false
  }
}

private fun normalizeText(text: String) = text.trim().replace(WHITESPACE, " ")

private val WHITESPACE = Regex("\\s+")

// Phone numbers: spaces, dashes, brackets, a leading + or 00 and a trunk 0 are ignored, so
// "+91 98765 43210", "098765 43210" and "9876543210" are the same number.
private val PHONE_CHARS = Regex("^\\+?[0-9 ()\\-.]+$")

// A sender that is a real number, and a value that is a number or part of one, such as "98765".
private fun isPhoneNumber(text: String) = PHONE_CHARS.matches(text.trim()) && text.count { it.isDigit() } >= 6

private fun isNumberPart(text: String) = PHONE_CHARS.matches(text.trim()) && text.count { it.isDigit() } >= 3

private fun digits(text: String) = text.filter { it.isDigit() }.trimStart('0')

private fun phoneMatches(type: MatchType, sender: String, value: String): Boolean {
  val s = digits(sender)
  val v = digits(value)
  if (v.isEmpty()) return false
  return when (type) {
    // The shorter one may lack the country code.
    MatchType.IS_EXACTLY -> {
      val (short, long) = if (s.length <= v.length) s to v else v to s
      short.length >= 6 && long.endsWith(short)
    }
    MatchType.STARTS_WITH ->
        if (value.trim().startsWith("+")) s.startsWith(v) else s.startsWith(v) || nationalPart(s).startsWith(v)
    else -> s.contains(v)
  }
}

// A number with a country code, without it: the last 10 digits, the usual national length.
private fun nationalPart(digits: String) = if (digits.length > 10) digits.takeLast(10) else digits

// ---------------------------------------------------------------------------------------------
// A rule as a sentence, for the list and the editor preview. Emphasised parts are shown in bold.
// ---------------------------------------------------------------------------------------------

/** [emphasis]: a value, in bold. [connector]: AND between conditions, in the accent colour. */
data class Span(val text: String, val emphasis: Boolean = false, val connector: Boolean = false)

fun describeRule(rule: FilterRule, simName: (Int) -> String): List<Span> {
  val parts = buildList {
    rule.sender?.takeIf { it.isUsable() }?.let { add(describeText("Sender", it)) }
    rule.body?.takeIf { it.isUsable() }?.let { add(describeText("Message", it)) }
    rule.simSlots?.takeIf { it.isNotEmpty() }?.let { slots ->
      add(
          listOf(Span("SIM is ")) +
              joinSpans(slots.sorted().map { simName(it) }, " or "))
    }
  }
  if (parts.isEmpty()) return listOf(Span("No conditions yet"))
  return parts.flatMapIndexed { index, spans ->
    if (index == 0) spans else listOf(Span(" "), Span("AND", connector = true), Span(" ")) + spans
  }
}

fun describeRuleText(rule: FilterRule, simName: (Int) -> String) =
    describeRule(rule, simName).joinToString("") { it.text }

private fun describeText(field: String, condition: TextCondition): List<Span> {
  val values = condition.cleanValues()
  val many = values.size > 1
  val quantifier = if (condition.matchAll) "all of" else "any of"
  val verb =
      when (condition.matchType) {
        MatchType.CONTAINS -> if (many) "contains $quantifier" else "contains"
        MatchType.CONTAINS_WORD -> if (many) "has $quantifier the words" else "has the word"
        MatchType.IS_EXACTLY -> if (many) "is $quantifier" else "is"
        MatchType.STARTS_WITH -> if (many) "starts with $quantifier" else "starts with"
        MatchType.REGEX -> if (many) "matches $quantifier" else "matches"
      }
  val separator = if (condition.matchAll) " and " else " or "
  return listOf(Span("$field $verb ")) + joinSpans(values, separator)
}

private fun joinSpans(values: List<String>, separator: String): List<Span> =
    values.flatMapIndexed { index, value ->
      if (index == 0) listOf(Span(value, emphasis = true))
      else listOf(Span(separator), Span(value, emphasis = true))
    }
