package io.github.sms2email.sms2email.log

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import com.google.protobuf.ByteString
import com.google.protobuf.InvalidProtocolBufferException
import io.github.sms2email.sms2email.ForwardOutcomeProto
import io.github.sms2email.sms2email.ForwardResultProto
import io.github.sms2email.sms2email.LoggedSmsProto
import io.github.sms2email.sms2email.MessageLogFile
import io.github.sms2email.sms2email.preferences.LogSettings
import io.github.sms2email.sms2email.preferences.decryptPassword
import io.github.sms2email.sms2email.preferences.encryptPassword
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

// ---------------------------------------------------------------------------------------------
// The message log's file, message_log.pb in the app's private storage. It is left out of
// Android's cloud backup and device transfer like the settings (see data_extraction_rules.xml),
// and each SMS's sender and text are encrypted with the Android Keystore key, so the file alone
// shows only when SMS came and how each forward did.
// ---------------------------------------------------------------------------------------------

private val Context.messageLogStore: DataStore<MessageLogFile> by
    dataStore(fileName = "message_log.pb", serializer = MessageLogSerializer)

private object MessageLogSerializer : Serializer<MessageLogFile> {
  override val defaultValue: MessageLogFile = MessageLogFile.getDefaultInstance()

  override suspend fun readFrom(input: InputStream): MessageLogFile =
      try {
        MessageLogFile.parseFrom(input)
      } catch (e: InvalidProtocolBufferException) {
        throw CorruptionException("Cannot read the message log.", e)
      }

  override suspend fun writeTo(t: MessageLogFile, output: OutputStream) = t.writeTo(output)
}

/** Every logged SMS, newest first. One that can't be decrypted any more is left out. */
fun logFlow(context: Context): Flow<List<LoggedSms>> =
    context.applicationContext.messageLogStore.data.map { file ->
      file.entriesList.mapNotNull { it.toModel() }.sortedByDescending { it.receivedAt }
    }

suspend fun logEntries(context: Context): List<LoggedSms> = logFlow(context).first()

/**
 * Saves [entry] when [settings] keep SMS in its state, and otherwise removes it, so an SMS that
 * was resent and is now sent leaves a log that keeps only failed ones. Also drops expired entries.
 */
suspend fun saveToLog(context: Context, entry: LoggedSms, settings: LogSettings, now: Long = System.currentTimeMillis()) =
    edit(context) { entries ->
      val others = entries.filter { it.id != entry.id }
      val kept = if (settings.keeps(entry.state)) others + entry else others
      val expired = settings.expired(kept, now)
      kept.filter { it.id !in expired }
    }

suspend fun removeFromLog(context: Context, ids: Set<String>) = edit(context) { it.filter { e -> e.id !in ids } }

suspend fun clearLog(context: Context) = edit(context) { emptyList() }

/** Drops entries older than the settings keep. */
suspend fun pruneLog(context: Context, settings: LogSettings, now: Long = System.currentTimeMillis()) =
    edit(context) { entries ->
      val expired = settings.expired(entries, now)
      if (expired.isEmpty()) entries else entries.filter { it.id !in expired }
    }

/** Adds imported entries; an SMS already in the log keeps its own entry. Returns how many came in. */
suspend fun mergeIntoLog(context: Context, imported: List<LoggedSms>): Int {
  var added = 0
  edit(context) { entries ->
    val known = entries.map { it.id }.toSet()
    val new = imported.filter { it.id !in known }.distinctBy { it.id }
    added = new.size
    entries + new
  }
  return added
}

private suspend fun edit(context: Context, transform: (List<LoggedSms>) -> List<LoggedSms>) {
  context.applicationContext.messageLogStore.updateData { file ->
    // Entries that can't be decrypted are dropped here too: nothing can show or resend them.
    val entries = file.entriesList.mapNotNull { it.toModel() }
    // toBuilder keeps the file's other fields, such as when the home page was marked as read.
    file.toBuilder().clearEntries().addAllEntries(transform(entries).map { it.toProto() }).build()
  }
}

/** When the home page's failed SMS were last marked as read; 0 before the first time. */
fun homeReadAtFlow(context: Context): Flow<Long> = context.applicationContext.messageLogStore.data.map { it.homeReadAt }

/**
 * The home page stops counting the failed SMS received up to the newest failed one now in the
 * log. Its own time is used, not the phone's clock, since an SMS's time can come from the network.
 */
suspend fun markFailedReadOnHome(context: Context) {
  context.applicationContext.messageLogStore.updateData { file ->
    val newest =
        file.entriesList.mapNotNull { it.toModel() }.filter { it.state == Outcome.FAILED }.maxOfOrNull { it.receivedAt }
            ?: return@updateData file
    file.toBuilder().setHomeReadAt(maxOf(file.homeReadAt, newest)).build()
  }
}

// --- Proto ------------------------------------------------------------------------------------

/** The encryption is bound to the SMS's id, so content copied to another entry won't decrypt. */
private fun contentContext(id: String) = "sms:$id"

private fun LoggedSms.toProto(): LoggedSmsProto =
    LoggedSmsProto.newBuilder()
        .setId(id)
        .setContentEncrypted(
            ByteString.copyFrom(
                encryptPassword(JSONObject().put("sender", sender).put("body", body).toString(), contentContext(id))))
        .setReceivedAt(receivedAt)
        .setSubscriptionId(subscriptionId ?: -1)
        .setSlotIndex(slotIndex ?: -1)
        .addAllResults(results.map { it.toProto() })
        .setResentAt(resentAt)
        .build()

private fun LoggedSmsProto.toModel(): LoggedSms? {
  val json = decryptPassword(contentEncrypted.toByteArray(), contentContext(id))
  if (json.isEmpty()) return null
  val content = runCatching { JSONObject(json) }.getOrNull() ?: return null
  return LoggedSms(
      id = id,
      sender = content.optString("sender"),
      body = content.optString("body"),
      receivedAt = receivedAt,
      subscriptionId = subscriptionId.takeIf { it >= 0 },
      slotIndex = slotIndex.takeIf { it >= 0 },
      results = resultsList.mapNotNull { it.toModel() },
      resentAt = resentAt,
  )
}

private fun ForwardResult.toProto(): ForwardResultProto =
    ForwardResultProto.newBuilder()
        .setForwardId(forwardId)
        .setLabel(label)
        .setOutcome(
            when (outcome) {
              Outcome.SENT -> ForwardOutcomeProto.FORWARD_OUTCOME_SENT
              Outcome.SKIPPED -> ForwardOutcomeProto.FORWARD_OUTCOME_SKIPPED
              Outcome.FAILED -> ForwardOutcomeProto.FORWARD_OUTCOME_FAILED
            })
        .setDetail(detail)
        .setAt(at)
        .build()

private fun ForwardResultProto.toModel(): ForwardResult? =
    ForwardResult(
        forwardId = forwardId,
        label = label,
        outcome =
            when (outcome) {
              ForwardOutcomeProto.FORWARD_OUTCOME_SENT -> Outcome.SENT
              ForwardOutcomeProto.FORWARD_OUTCOME_SKIPPED -> Outcome.SKIPPED
              ForwardOutcomeProto.FORWARD_OUTCOME_FAILED -> Outcome.FAILED
              // Written by a newer version: shown as failed, so it can be resent.
              else -> Outcome.FAILED
            },
        detail = detail,
        at = at,
    )
