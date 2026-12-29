package io.github.sms2email.sms2email.backup

import io.github.sms2email.sms2email.preferences.BackupFrequency
import io.github.sms2email.sms2email.preferences.BackupSettings
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** The next time after [now] that [settings] asks for a backup, in [now]'s time zone. */
fun nextBackupTime(now: ZonedDateTime, settings: BackupSettings): ZonedDateTime {
  val time = LocalTime.of(settings.hour.coerceIn(0, 23), settings.minute.coerceIn(0, 59))
  val today = now.toLocalDate()
  return when (settings.frequency) {
    BackupFrequency.DAILY -> {
      val candidate = today.atTime(time).atZone(now.zone)
      if (candidate.isAfter(now)) candidate else today.plusDays(1).atTime(time).atZone(now.zone)
    }
    BackupFrequency.WEEKLY -> {
      val day = DayOfWeek.of(settings.dayOfWeek.coerceIn(1, 7))
      val candidate = today.with(TemporalAdjusters.nextOrSame(day)).atTime(time).atZone(now.zone)
      if (candidate.isAfter(now)) candidate
      else today.with(TemporalAdjusters.next(day)).atTime(time).atZone(now.zone)
    }
    BackupFrequency.MONTHLY -> {
      val day = settings.dayOfMonth.coerceIn(1, 28)
      val candidate = today.withDayOfMonth(day).atTime(time).atZone(now.zone)
      if (candidate.isAfter(now)) candidate
      else today.plusMonths(1).withDayOfMonth(day).atTime(time).atZone(now.zone)
    }
  }
}

private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

fun dayName(dayOfWeek: Int) = DAY_NAMES[(dayOfWeek - 1).coerceIn(0, 6)]

/** 12-hour time, for example "2:00 AM". */
fun formatTime12(hour: Int, minute: Int): String {
  val h = hour.coerceIn(0, 23)
  val shown = if (h % 12 == 0) 12 else h % 12
  return "%d:%02d %s".format(shown, minute.coerceIn(0, 59), if (h < 12) "AM" else "PM")
}

/** "Daily at 2:00 AM", "Every Sunday at 2:00 AM" or "Monthly on day 1 at 2:00 AM". */
fun scheduleSummary(s: BackupSettings): String {
  val time = formatTime12(s.hour, s.minute)
  return when (s.frequency) {
    BackupFrequency.DAILY -> "Daily at $time"
    BackupFrequency.WEEKLY -> "Every ${dayName(s.dayOfWeek)} at $time"
    BackupFrequency.MONTHLY -> "Monthly on day ${s.dayOfMonth} at $time"
  }
}
