package io.github.sms2email.sms2email.send

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import androidx.core.content.IntentCompat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.openintents.openpgp.IOpenPgpService2
import org.openintents.openpgp.OpenPgpError
import org.openintents.openpgp.util.OpenPgpApi
import org.openintents.openpgp.util.OpenPgpServiceConnection

/** Suggested when no OpenPGP app is installed. Any app implementing the OpenPGP API works. */
const val OPENKEYCHAIN_PACKAGE = "org.sufficientlysecure.keychain"
private const val BIND_TIMEOUT_MILLIS = 15_000L

/** An installed app that offers the OpenPGP API service, such as OpenKeychain. */
data class OpenPgpProvider(val packageName: String, val label: String)

/**
 * Lists every installed app that implements the OpenPGP API, the same discovery Thunderbird for
 * Android (K-9 Mail) uses, so the user can choose which one signs and encrypts.
 */
fun findOpenPgpProviders(context: Context): List<OpenPgpProvider> {
  val pm = context.packageManager
  val intent = Intent(OpenPgpApi.SERVICE_INTENT_2)
  val services: List<ResolveInfo> =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
      } else {
        @Suppress("DEPRECATION") pm.queryIntentServices(intent, 0)
      }
  return services
      .mapNotNull { it.serviceInfo }
      .distinctBy { it.packageName }
      .map { OpenPgpProvider(it.packageName, it.loadLabel(pm).toString()) }
      .sortedBy { it.label.lowercase() }
}

/**
 * An OpenPGP app call failed. When [pendingIntent] is set, the app needs the user (to allow this
 * app, pick a key or enter a passphrase); it can only be shown from the settings screen.
 */
class OpenPgpException(
    message: String,
    val pendingIntent: PendingIntent? = null,
) : Exception(message)

/** Result of a call that may need the user: launch [NeedsUser] and pass its result data back. */
sealed interface OpenPgpResult<out T> {
  data class Done<T>(val value: T) : OpenPgpResult<T>

  data class NeedsUser(val pendingIntent: PendingIntent) : OpenPgpResult<Nothing>
}

fun formatKeyId(keyId: Long) = "0x%016X".format(keyId)

/**
 * Shown by the PGP app in its "No keys were found for these email addresses:" list. The OpenPGP
 * API only opens the key list when an address has no key; when every address has one, it returns
 * the keys without showing anything. Adding this entry makes it open the list, with the found keys
 * ticked, so the user always sees and confirms them.
 */
private const val SHOW_KEY_LIST_ENTRY = "None. Check the ticked keys, then tap OK."

/**
 * Asks [provider] for the recipients' keys. [addresses] are the forward's recipients and its Send
 * from address: the PGP app opens its key list with the key of each address ticked, and names the
 * addresses it has no key for. Pass a launched screen's result as [previous].
 */
suspend fun selectRecipientKeys(
    context: Context,
    provider: String,
    addresses: List<String> = emptyList(),
    previous: Intent? = null,
): OpenPgpResult<List<Long>> {
  fun request(entries: List<String>) =
      (previous
              ?: Intent().apply {
                if (entries.isNotEmpty()) putExtra(OpenPgpApi.EXTRA_USER_IDS, entries.toTypedArray())
              })
          .setAction(OpenPgpApi.ACTION_GET_KEY_IDS)
  val first = call(context, provider, request(addresses), null, onSuccess = ::keyIds)
  // Every address has a key, so the PGP app returned them without opening its list.
  if (previous == null && addresses.isNotEmpty() && first is OpenPgpResult.Done) {
    val shown =
        runCatching {
              call(context, provider, request(addresses + SHOW_KEY_LIST_ENTRY), null, onSuccess = ::keyIds)
            }
            .getOrNull()
    if (shown is OpenPgpResult.NeedsUser) return shown
  }
  return first
}

private fun keyIds(result: Intent): List<Long> =
    result.getLongArrayExtra(OpenPgpApi.RESULT_KEY_IDS)?.toList()?.takeIf { it.isNotEmpty() }
        ?: throw OpenPgpException("No recipient key was selected.")

/**
 * Asks [provider], without showing anything, for the User IDs of each of [keyIds], such as
 * "Family <family@outlook.com>". A key it can't hand back maps to an empty list.
 */
suspend fun findKeyUserIds(
    context: Context,
    provider: String,
    keyIds: List<Long>,
): Map<Long, List<String>> =
    withOpenPgpApp(context, provider) { api ->
      keyIds.distinct().associateWith { keyId ->
        val output = ByteArrayOutputStream()
        val result =
            api.executeApi(
                Intent().setAction(OpenPgpApi.ACTION_GET_KEY).putExtra(OpenPgpApi.EXTRA_KEY_ID, keyId),
                null as InputStream?,
                output,
            )
        if (result.getIntExtra(OpenPgpApi.RESULT_CODE, OpenPgpApi.RESULT_CODE_ERROR) ==
            OpenPgpApi.RESULT_CODE_SUCCESS) {
          keyUserIds(output.toByteArray())
        } else {
          emptyList()
        }
      }
    }

/**
 * Looks up, without showing anything, the key [provider] has for each of [addresses]. An address
 * maps to null when the PGP app has no single key for it, or would need the user to decide.
 */
suspend fun findKeysFor(
    context: Context,
    provider: String,
    addresses: List<String>,
): Map<String, Long?> =
    withOpenPgpApp(context, provider) { api ->
      addresses.associateWith { address ->
        val result =
            api.executeApi(
                Intent()
                    .setAction(OpenPgpApi.ACTION_GET_KEY_IDS)
                    .putExtra(OpenPgpApi.EXTRA_USER_IDS, arrayOf(address)),
                null as InputStream?,
                null,
            )
        if (result.getIntExtra(OpenPgpApi.RESULT_CODE, OpenPgpApi.RESULT_CODE_ERROR) ==
            OpenPgpApi.RESULT_CODE_SUCCESS) {
          result.getLongArrayExtra(OpenPgpApi.RESULT_KEY_IDS)?.singleOrNull()
        } else {
          null
        }
      }
    }

/** Asks [provider] which of this phone's secret keys signs. Pass a screen's result as [previous]. */
suspend fun selectSigningKey(
    context: Context,
    provider: String,
    previous: Intent? = null,
): OpenPgpResult<Long> =
    call(
        context,
        provider,
        (previous ?: Intent()).setAction(OpenPgpApi.ACTION_GET_SIGN_KEY_ID),
        null,
    ) { result ->
      result.getLongExtra(OpenPgpApi.EXTRA_SIGN_KEY_ID, 0L).takeIf { it != 0L }
          ?: throw OpenPgpException("No signing key was selected.")
    }

/**
 * Signs [data] with [signKeyId] and encrypts it to [recipientKeyIds] in one OpenPGP message
 * (RFC 3156 section 6.2), returned ASCII-armored. [previous] is a launched screen's result.
 */
suspend fun signAndEncrypt(
    context: Context,
    provider: String,
    data: ByteArray,
    recipientKeyIds: List<Long>,
    signKeyId: Long,
    previous: Intent? = null,
): OpenPgpResult<String> {
  if (recipientKeyIds.isEmpty()) throw OpenPgpException("No recipient key selected.")
  if (signKeyId == 0L) throw OpenPgpException("No signing key selected.")
  val request =
      (previous ?: Intent())
          .setAction(OpenPgpApi.ACTION_SIGN_AND_ENCRYPT)
          .putExtra(OpenPgpApi.EXTRA_KEY_IDS, recipientKeyIds.toLongArray())
          .putExtra(OpenPgpApi.EXTRA_SIGN_KEY_ID, signKeyId)
          .putExtra(OpenPgpApi.EXTRA_REQUEST_ASCII_ARMOR, true)
  val output = ByteArrayOutputStream()
  return call(context, provider, request, ByteArrayInputStream(data), output) {
    val armored = output.toString("US-ASCII")
    if (!armored.contains("-----BEGIN PGP MESSAGE-----")) {
      throw OpenPgpException("The OpenPGP app returned no encrypted message.")
    }
    armored
  }
}

/** For background sending: anything that needs the user is a failure, so nothing is sent. */
suspend fun signAndEncryptInBackground(
    context: Context,
    provider: String,
    data: ByteArray,
    recipientKeyIds: List<Long>,
    signKeyId: Long,
): String =
    when (val result = signAndEncrypt(context, provider, data, recipientKeyIds, signKeyId)) {
      is OpenPgpResult.Done -> result.value
      is OpenPgpResult.NeedsUser ->
          throw OpenPgpException(
              "The OpenPGP app needs you (passphrase or permission). Open SMS2Email+ and tap " +
                  "\"Check encryption\".",
              result.pendingIntent,
          )
    }

private suspend fun <T> call(
    context: Context,
    provider: String,
    request: Intent,
    input: InputStream?,
    output: ByteArrayOutputStream? = null,
    onSuccess: (Intent) -> T,
): OpenPgpResult<T> =
    withOpenPgpApp(context, provider) { api ->
      val result = api.executeApi(request, input, output)
      when (result.getIntExtra(OpenPgpApi.RESULT_CODE, OpenPgpApi.RESULT_CODE_ERROR)) {
        OpenPgpApi.RESULT_CODE_SUCCESS -> OpenPgpResult.Done(onSuccess(result))
        OpenPgpApi.RESULT_CODE_USER_INTERACTION_REQUIRED ->
            OpenPgpResult.NeedsUser(
                IntentCompat.getParcelableExtra(
                    result, OpenPgpApi.RESULT_INTENT, PendingIntent::class.java)
                    ?: throw OpenPgpException("The OpenPGP app asked for input but sent no screen."))
        else -> throw OpenPgpException("OpenPGP app error: ${errorMessage(result)}")
      }
    }

/**
 * Binds to the OpenPGP app [provider], runs [block] on an IO thread, and always unbinds. Binding
 * completes asynchronously, so this waits for [OpenPgpServiceConnection.OnBound] first.
 */
private suspend fun <T> withOpenPgpApp(
    context: Context,
    provider: String,
    block: (OpenPgpApi) -> T,
): T {
  val appContext = context.applicationContext
  if (provider.isBlank()) throw OpenPgpException("No OpenPGP app chosen.")
  if (findOpenPgpProviders(appContext).none { it.packageName == provider }) {
    throw OpenPgpException("The chosen OpenPGP app ($provider) is not installed.")
  }
  val bound = CompletableDeferred<IOpenPgpService2>()
  val connection =
      OpenPgpServiceConnection(
          appContext,
          provider,
          object : OpenPgpServiceConnection.OnBound {
            override fun onBound(service: IOpenPgpService2) {
              bound.complete(service)
            }

            override fun onError(e: Exception) {
              bound.completeExceptionally(
                  OpenPgpException("Could not connect to the OpenPGP app: ${e.message}"))
            }
          },
      )
  try {
    connection.bindToService()
    val service = withTimeout(BIND_TIMEOUT_MILLIS) { bound.await() }
    return withContext(Dispatchers.IO) { block(OpenPgpApi(appContext, service)) }
  } finally {
    // unbindService throws when the bind never succeeded.
    runCatching { connection.unbindFromService() }
  }
}

private fun errorMessage(result: Intent): String =
    IntentCompat.getParcelableExtra(result, OpenPgpApi.RESULT_ERROR, OpenPgpError::class.java)
        ?.message ?: "unknown error"
