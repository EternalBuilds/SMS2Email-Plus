package io.github.sms2email.sms2email

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.sms2email.sms2email.log.ResendOptions
import io.github.sms2email.sms2email.send.resend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The failure notification's Resend button. Sends the logged SMS again to the forwards it failed
 * on, with their current settings and filters, then shows how it went in the same notification.
 * Not exported: only this app's own notification can start it.
 */
class ResendReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION) return
    val id = intent.getStringExtra(EXTRA_ID) ?: return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val summary = resend(context.applicationContext, listOf(id), ResendOptions(failed = true, applyFilters = true))
        notifyResent(context.applicationContext, id, summary)
      } catch (e: Throwable) {
        notify(
            context.applicationContext,
            id.hashCode() and 0x3fffffff,
            "Resending failed",
            e.message ?: "Open SMS2Email+ to try again.",
            android.R.drawable.ic_dialog_alert,
        )
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION = "io.github.sms2emailplus.action.RESEND"
    const val EXTRA_ID = "sms_id"
  }
}
