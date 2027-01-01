package io.github.sms2email.sms2email.log

import io.github.eternalbuilds.kit.ui.timeInRange
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.send.SmsEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit

// ---------------------------------------------------------------------------------------------
// The message log: SMS kept on the phone after they were forwarded, skipped by every forward, or
// failed, so they can be looked at and sent again. Which ones it keeps, and for how long, is in
// LogSettings. One entry per SMS, with one result per forward, because a single SMS can be sent
// by one forward, skipped by another and fail on a third.
//
// This file holds the rules, with no Android in them, so they can be unit tested; LogStore.kt
// keeps the entries in an encrypted file.
// ---------------------------------------------------------------------------------------------

enum class Outcome {
  SENT,
  SKIPPED,
  FAILED,
}

/** What one forward did with one SMS. */
data class ForwardResult(
    val forwardId: String,
    /** The forward's recipients when it ran, such as "family@outlook.com, dad@yahoo.com". */
    val label: String,
    val outcome: Outcome,
    /** Why it was skipped, or the error it failed with; empty when sent. */
    val detail: String = "",
    val at: Long = 0L,
)

data class LoggedSms(
    val id: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val subscriptionId: Int? = null,
    val slotIndex: Int? = null,
    val results: List<ForwardResult> = emptyList(),
    /** When it was last resent; 0 if never. */
    val resentAt: Long = 0L,
) {
  /** Failed if any forward failed, otherwise sent if any sent, otherwise skipped. */
  val state: Outcome
    get() =
        when {
          results.any { it.outcome == Outcome.FAILED } -> Outcome.FAILED
          results.any { it.outcome == Outcome.SENT } -> Outcome.SENT
          else -> Outcome.SKIPPED
        }

  fun forwardsWith(outcome: Outcome): List<String> = results.filter { it.outcome == outcome }.map { it.forwardId }

  fun toEvent() = SmsEvent(id, sender, body, receivedAt, subscriptionId, slotIndex)

  companion object {
    fun from(event: SmsEvent, results: List<ForwardResult>) =
        LoggedSms(event.id, event.sender, event.body, event.receivedAt, event.subscriptionId, event.slotIndex, results)
  }
}

/** Whether the log keeps an SMS in [state]. */
fun LogSettings.keeps(state: Outcome): Boolean =
    when (state) {
      Outcome.SENT -> keepSent
      Outcome.SKIPPED -> keepSkipped
      Outcome.FAILED -> keepFailed
    }

/** Entries old enough to drop: received more than keepDays ago. None when kept forever. */
fun LogSettings.expired(entries: List<LoggedSms>, now: Long): Set<String> {
  if (keepDays <= 0) return emptySet()
  val cutoff = now - TimeUnit.DAYS.toMillis(keepDays.toLong())
  return entries.filter { it.receivedAt < cutoff }.map { it.id }.toSet()
}

/**
 * The results after a resend: each forward that ran again gets its new result, in place; forwards
 * that weren't resent keep the old one.
 */
fun mergeResults(old: List<ForwardResult>, new: List<ForwardResult>): List<ForwardResult> {
  val byId = new.associateBy { it.forwardId }
  val kept = old.map { byId[it.forwardId] ?: it }
  return kept + new.filter { n -> old.none { it.forwardId == n.forwardId } }
}

/**
 * What to resend to. Each part adds forwards: [failed] the ones each SMS failed on, [skipped]
 * the ones that skipped it, [forwardIds] these forwards for every SMS. [applyFilters] runs each
 * forward's SIM choice and filter rules again, as for a new SMS; without it they are ignored.
 */
data class ResendOptions(
    val failed: Boolean = false,
    val skipped: Boolean = false,
    val forwardIds: Set<String> = emptySet(),
    val applyFilters: Boolean = true,
) {
  val isEmpty: Boolean
    get() = !failed && !skipped && forwardIds.isEmpty()
}

/**
 * The forwards [entry] is resent to with [options], from the current [forwards], in their
 * order. A forward that was removed or isn't fully set up any more is left out.
 */
fun resendTargets(entry: LoggedSms, options: ResendOptions, forwards: List<EmailPreference>): List<EmailPreference> {
  val ids = buildSet {
    if (options.failed) addAll(entry.forwardsWith(Outcome.FAILED))
    if (options.skipped) addAll(entry.forwardsWith(Outcome.SKIPPED))
    addAll(options.forwardIds)
  }
  return forwards.filter { it.id in ids && it.isConfigured() }
}

/**
 * How a resend went, for the short message shown afterwards. An SMS counts as failed when any
 * forward failed on it; which ones and why is on its page in the SMS log.
 */
data class ResendSummary(val sms: Int = 0, val failedSms: Int = 0, val noTarget: Int = 0) {
  operator fun plus(o: ResendSummary) = ResendSummary(sms + o.sms, failedSms + o.failedSms, noTarget + o.noTarget)

  val ok: Boolean
    get() = failedSms == 0 && noTarget == 0

  /** "SMS resent", "3 SMS resent", "Resend failed" or "1 of 3 SMS failed". */
  fun describe(): String =
      when {
        sms == 0 || noTarget == sms -> "Nothing to resend"
        failedSms == 0 -> if (sms == 1) "SMS resent" else "$sms SMS resent"
        failedSms == sms -> "Resend failed"
        else -> "$failedSms of $sms SMS failed"
      }
}

/** How the SMS log is ordered. By sender, the list is grouped by sender instead of by day. */
enum class LogSort {
  NEWEST,
  OLDEST,
  SENDER_AZ,
  SENDER_ZA,
}

/** The SMS log's filters; the default shows everything. */
data class LogFilter(
    val text: String = "",
    /** Inclusive; either end may be open. */
    val fromDate: LocalDate? = null,
    val toDate: LocalDate? = null,
    /** A time of day, inclusive; past midnight when [fromTime] is after [toTime]. */
    val fromTime: LocalTime? = null,
    val toTime: LocalTime? = null,
    /** SIM slots to show; empty means all. */
    val sims: Set<Int> = emptySet(),
    /** Only SMS in this state; null means all. */
    val state: Outcome? = null,
) {
  /** True when only the state chip, or nothing, narrows the list. */
  val isEmpty: Boolean
    get() = text.isBlank() && fromDate == null && toDate == null && (fromTime == null || toTime == null) && sims.isEmpty()
}

/** Whether [entry] passes every filter but the state chip, which [LogFilter.state] adds on top. */
fun LogFilter.matchesExceptState(entry: LoggedSms, zone: ZoneId = ZoneId.systemDefault()): Boolean {
  val at = Instant.ofEpochMilli(entry.receivedAt).atZone(zone)
  val date = at.toLocalDate()
  if (fromDate != null && date < fromDate) return false
  if (toDate != null && date > toDate) return false
  if (fromTime != null && toTime != null && !timeInRange(at.toLocalTime(), fromTime, toTime)) return false
  if (sims.isNotEmpty() && entry.slotIndex !in sims) return false
  val words = text.trim().lowercase(Locale.getDefault()).split(Regex("\\s+")).filter { it.isNotEmpty() }
  if (words.isNotEmpty()) {
    val haystack = (entry.sender + " " + entry.body).lowercase(Locale.getDefault())
    if (words.any { it !in haystack }) return false
  }
  return true
}

fun LogFilter.matches(entry: LoggedSms, zone: ZoneId = ZoneId.systemDefault()) =
    (state == null || entry.state == state) && matchesExceptState(entry, zone)

fun List<LoggedSms>.sortedBy(sort: LogSort): List<LoggedSms> =
    when (sort) {
      LogSort.NEWEST -> sortedByDescending { it.receivedAt }
      LogSort.OLDEST -> sortedBy { it.receivedAt }
      LogSort.SENDER_AZ -> sortedWith(compareBy<LoggedSms, String>(String.CASE_INSENSITIVE_ORDER) { it.sender }.thenByDescending { it.receivedAt })
      LogSort.SENDER_ZA ->
          sortedWith(compareByDescending<LoggedSms, String>(String.CASE_INSENSITIVE_ORDER) { it.sender }.thenByDescending { it.receivedAt })
    }

/** Counts by state, for the log's filter chips and the home page. */
data class LogCounts(val all: Int = 0, val sent: Int = 0, val skipped: Int = 0, val failed: Int = 0) {
  fun of(state: Outcome?) =
      when (state) {
        null -> all
        Outcome.SENT -> sent
        Outcome.SKIPPED -> skipped
        Outcome.FAILED -> failed
      }
}

/**
 * The failed SMS the home page tells about: those received after [readAt], when the user last
 * marked them as read. A resend doesn't bring one back; it is the same SMS.
 */
fun List<LoggedSms>.newFailed(readAt: Long) = count { it.state == Outcome.FAILED && it.receivedAt > readAt }

fun List<LoggedSms>.counts() =
    LogCounts(size, count { it.state == Outcome.SENT }, count { it.state == Outcome.SKIPPED }, count { it.state == Outcome.FAILED })

/** The forward's recipients, as results remember it. */
fun EmailPreference.logLabel(): String = recipients.joinToString(", ")
