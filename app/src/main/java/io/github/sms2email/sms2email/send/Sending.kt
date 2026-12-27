package io.github.sms2email.sms2email.send

import android.content.Context
import io.github.sms2email.sms2email.notifySmsForwarding
import io.github.sms2email.sms2email.preferences.SimInput
import io.github.sms2email.sms2email.preferences.getConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

suspend fun sendSms(
    context: Context,
    event: SmsEvent,
    bypassInputFilter: Boolean = false,
): Int {
  val appContext = context.applicationContext
  val config = getConfig(appContext)
  // Only outputs that are on, fully set up and accept this SIM count.
  val emails =
      config.emails.filter {
        it.enabled && it.isConfigured() && (bypassInputFilter || acceptsInput(it.inputs, event))
      }
  val results =
      coroutineScope {
        emails
            .map { email -> async { runCatching { sendEmail(appContext, event, email) }.isSuccess } }
            .awaitAll()
      }
  val successful = results.count { it }
  notifySmsForwarding(appContext, event, successful, emails.size)
  return successful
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
