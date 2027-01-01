package io.github.sms2email.sms2email.send

import android.content.Context
import io.github.sms2email.sms2email.log.ForwardResult
import io.github.sms2email.sms2email.log.LoggedSms
import io.github.sms2email.sms2email.log.Outcome
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.log.ResendSummary
import io.github.sms2email.sms2email.log.keeps
import io.github.sms2email.sms2email.log.logEntries
import io.github.sms2email.sms2email.log.logLabel
import io.github.sms2email.sms2email.log.mergeResults
import io.github.sms2email.sms2email.log.resendTargets
import io.github.sms2email.sms2email.log.saveToLog
import io.github.sms2email.sms2email.notifySmsForwarding
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.getConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Forwards a new SMS through every forward that is on and set up, keeps it in the message log
 * when the log settings say so, and tells the user how it went. Returns how many forwards sent it.
 */
suspend fun sendSms(context: Context, event: SmsEvent): Int {
  val appContext = context.applicationContext
  val config = getConfig(appContext)
  val results = deliver(appContext, event, config.emails.filter { it.enabled && it.isConfigured() }, applyFilters = true, allForwards = config.emails)
  val entry = LoggedSms.from(event, results)
  val logged = runCatching { saveToLog(appContext, entry, config.log) }.isSuccess && config.log.keeps(entry.state)
  val attempted = results.count { it.outcome != Outcome.SKIPPED }
  val successful = results.count { it.outcome == Outcome.SENT }
  // Skipped on purpose by every forward's SIM choice or filters: no notification.
  if (attempted == 0 && results.isNotEmpty()) return 0
  // "Forward 2", by its place on the home page, the same as in the SMS log.
  val failedOn =
      results.filter { it.outcome == Outcome.FAILED }.map { forwardName(config.emails, it.forwardId) }
  notifySmsForwarding(appContext, event, failedOn, results.size, canResend = logged && entry.state == Outcome.FAILED)
  return successful
}

/**
 * Sends [event] through each of [forwards] at the same time, and says what each one did. With
 * [applyFilters], a forward whose SIM choice or filter rules don't take the SMS skips it.
 */
suspend fun deliver(
    context: Context,
    event: SmsEvent,
    forwards: List<EmailPreference>,
    applyFilters: Boolean,
    // Every forward, so {forward} names each by its place on the home page.
    allForwards: List<EmailPreference> = forwards,
    now: () -> Long = System::currentTimeMillis,
): List<ForwardResult> = coroutineScope {
  forwards
      .map { forward ->
        async {
          val skipped = if (applyFilters) skipReason(forward, event) else null
          val label = forward.logLabel()
          if (skipped != null) {
            ForwardResult(forward.id, label, Outcome.SKIPPED, skipped, now())
          } else {
            runCatching { sendEmail(context, event, forward, forwardName(allForwards, forward.id)) }
                .fold(
                    { ForwardResult(forward.id, label, Outcome.SENT, "", now()) },
                    { ForwardResult(forward.id, label, Outcome.FAILED, it.message ?: it.javaClass.simpleName, now()) })
          }
        }
      }
      .awaitAll()
}

/** "Forward 2", by its place among [all] on the home page. */
fun forwardName(all: List<EmailPreference>, id: String): String =
    "Forward ${all.indexOfFirst { it.id == id }.let { if (it < 0) all.size + 1 else it + 1 }}"

/** Why [forward] wouldn't take [event], or null when it would. */
fun skipReason(forward: EmailPreference, event: SmsEvent): String? {
  if (!acceptsInput(forward.inputs, event)) return "Not one of its SIM cards"
  val decision = evaluateFilters(forward.filters, event)
  if (decision.forward) return null
  return when (decision.list) {
    FilterList.EXCLUDE -> "Exclude rule ${(decision.ruleIndex ?: 0) + 1} matched"
    else -> "No include rule matched"
  }
}

/**
 * Sends the logged SMS [ids] again with the current forwards, as [options] say, and updates
 * their entries. An entry whose new state the log doesn't keep is removed, so resending failed
 * SMS that now go through clears them from a log that keeps only failed ones.
 */
suspend fun resend(context: Context, ids: Collection<String>, options: ResendOptions): ResendSummary {
  val appContext = context.applicationContext
  val config = getConfig(appContext)
  val entries = logEntries(appContext).filter { it.id in ids }
  var summary = ResendSummary()
  for (entry in entries) {
    val targets = resendTargets(entry, options, config.emails)
    if (targets.isEmpty()) {
      summary += ResendSummary(sms = 1, noTarget = 1)
      continue
    }
    val results = deliver(appContext, entry.toEvent(), targets, options.applyFilters, allForwards = config.emails)
    val updated = entry.copy(results = mergeResults(entry.results, results), resentAt = System.currentTimeMillis())
    saveToLog(appContext, updated, config.log)
    summary += ResendSummary(sms = 1, failedSms = if (results.any { it.outcome == Outcome.FAILED }) 1 else 0)
  }
  return summary
}

fun acceptsInput(inputs: List<SimInput>, event: SmsEvent): Boolean =
    inputs.isEmpty() ||
        inputs.any { input ->
          input.enabled &&
              when {
                event.slotIndex != null -> event.slotIndex == input.slotIndex
                event.subscriptionId != null -> event.subscriptionId == input.subscriptionId
                else -> false
              }
        }
