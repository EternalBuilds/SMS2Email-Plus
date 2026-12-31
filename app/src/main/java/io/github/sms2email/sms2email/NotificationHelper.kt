package io.github.sms2email.sms2email

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

const val NOTIFICATION_CHANNEL_ID = "sms2email_notifications"

fun createNotificationChannel(context: Context) {
  val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  val channel =
      NotificationChannel(
          NOTIFICATION_CHANNEL_ID,
          "SMS2Email+",
          NotificationManager.IMPORTANCE_LOW,
      )
  channel.description = "SMS forwarding status"
  notificationManager.createNotificationChannel(channel)
}

/**
 * How a new SMS went, in plain words: "SMS from HDFCBK forwarded", or "Couldn't forward SMS from
 * HDFCBK" with the forwards it failed on, named only when there is more than one forward.
 * [failedOn] are those names, such as "Forward 2"; empty with [forwardCount] 0 means no forward
 * was on.
 */
fun notifySmsForwarding(
    context: Context,
    event: io.github.sms2email.sms2email.send.SmsEvent,
    failedOn: List<String>,
    forwardCount: Int,
    /** Shows a Resend button, for an SMS the SMS log kept because a forward failed. */
    canResend: Boolean = false,
) {
  val failed = failedOn.isNotEmpty()
  notify(
      context,
      notificationId(event.id),
      when {
        forwardCount == 0 -> "SMS from ${event.sender} not forwarded"
        failed -> "Couldn't forward SMS from ${event.sender}"
        else -> "SMS from ${event.sender} forwarded"
      },
      when {
        forwardCount == 0 -> "No forward is on."
        failed && forwardCount > 1 -> "Failed on " + failedOn.joinToString(", ")
        failed -> if (canResend) "You can resend it from the SMS log." else "Check the account's settings."
        else -> event.body.take(120)
      },
      when {
        forwardCount == 0 -> android.R.drawable.ic_dialog_info
        failed -> android.R.drawable.ic_dialog_alert
        else -> android.R.drawable.ic_dialog_email
      },
      action = if (canResend && failed) resendAction(context, event.id) else null,
  )
}

/** After the notification's Resend: how it went, in the same notification. */
fun notifyResent(context: Context, eventId: String, summary: io.github.sms2email.sms2email.log.ResendSummary) {
  // Just the outcome; which forward failed and why is on the SMS's page in the SMS log.
  notify(
      context,
      notificationId(eventId),
      summary.describe(),
      if (summary.ok) "The SMS log has the details." else "Open the SMS log to see why.",
      if (summary.ok) android.R.drawable.ic_dialog_email else android.R.drawable.ic_dialog_alert,
      action = if (summary.failedSms > 0) resendAction(context, eventId) else null,
  )
}

/**
 * Resend, on the failure notification: sends the SMS again to the forwards it failed on, with
 * their current settings. The intent goes to this app's own receiver only, which isn't exported.
 */
private fun resendAction(context: Context, eventId: String): NotificationCompat.Action {
  val intent =
      Intent(context, ResendReceiver::class.java).setAction(ResendReceiver.ACTION).putExtra(ResendReceiver.EXTRA_ID, eventId)
  val pending =
      PendingIntent.getBroadcast(
          context, notificationId(eventId), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  return NotificationCompat.Action.Builder(0, "Resend", pending).build()
}

internal fun notify(
    context: Context,
    id: Int,
    title: String,
    text: String,
    icon: Int,
    contentIntent: PendingIntent? = null,
    action: NotificationCompat.Action? = null,
) {
  runCatching {
    createNotificationChannel(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    // The full text can contain the sender and the SMS itself (often a verification code), so
    // the lock screen only shows a generic version.
    val lockScreenVersion =
        NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("SMS2Email+")
            .setContentText("Unlock to see details.")
            .setSmallIcon(icon)
            .build()
    manager.notify(
        id,
        NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(icon)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockScreenVersion)
            .apply { contentIntent?.let(::setContentIntent) }
            .apply { action?.let(::addAction) }
            .build(),
    )
  }
}

private fun notificationId(eventId: String): Int = eventId.hashCode() and 0x3fffffff
