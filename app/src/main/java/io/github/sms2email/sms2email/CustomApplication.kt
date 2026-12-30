package io.github.sms2email.sms2email

import io.github.sms2email.sms2email.data.PgpKeyRepository
import io.github.sms2email.sms2email.data.OpenPgpKeyRepository
import android.app.Application
import android.content.Intent
import androidx.work.Configuration
import io.github.sms2email.sms2email.backup.scheduleAutoBackup
import io.github.sms2email.sms2email.data.DataStoreSettingsRepository
import io.github.sms2email.sms2email.data.SettingsRepository
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// WorkManager's automatic start-up is removed in the manifest (inherited from upstream), so the
// Application provides its configuration and WorkManager starts the first time it is used.
class CustomApplication : Application(), Configuration.Provider {
  /** The app's settings, shared by every screen's ViewModel. */
  val settings: SettingsRepository by lazy { DataStoreSettingsRepository(this) }

  /** What the PGP app knows about keys. */
  val pgpKeys: PgpKeyRepository by lazy { OpenPgpKeyRepository(this) }

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().build()

  override fun onCreate() {
    super.onCreate()
    val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      try {
        startActivity(
            Intent(this, CrashActivity::class.java).apply {
              putExtra("crash_message", throwable.toString())
              putExtra("stack_trace", throwable.stackTraceToString())
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
      } catch (_: Exception) {
        defaultHandler?.uncaughtException(thread, throwable)
      }
      exitProcess(1)
    }
    // Re-arms the automatic backup if its scheduled run was lost, for example after an update.
    CoroutineScope(Dispatchers.IO).launch { runCatching { scheduleAutoBackup(this@CustomApplication, keepPending = true) } }
  }
}
