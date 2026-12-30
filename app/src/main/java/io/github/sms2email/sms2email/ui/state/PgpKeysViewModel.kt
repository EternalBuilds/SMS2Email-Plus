package io.github.sms2email.sms2email.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.sms2email.sms2email.data.PgpKeyRepository
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.senderAddress
import io.github.sms2email.sms2email.send.findPgpKeyGaps
import io.github.sms2email.sms2email.send.keyEmails
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** The addresses whose keys a forward's emails are encrypted to: its recipients and Send from. */
fun keyAddresses(email: EmailPreference): List<String> =
    (email.recipients + email.senderAddress())
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }

/** What the PGP rows show besides the keys themselves. */
data class PgpKeysUiState(
    /** Who won't be able to read the emails with the chosen keys. */
    val warnings: List<String> = emptyList(),
    /** The emails of each chosen key that belong to this forward, shown instead of its ID. */
    val labels: Map<Long, List<String>> = emptyMap(),
)

/**
 * Asks the PGP app, in the background, which key belongs to each address and which emails each
 * chosen key has, and turns that into the PGP rows' warnings and labels.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PgpKeysViewModel(private val pgp: PgpKeyRepository) : ViewModel() {
  private val forward = MutableStateFlow<EmailPreference?>(null)
  private val installed = MutableStateFlow(false)
  private val refreshes = MutableStateFlow(0)

  /** The forward (or draft) the rows show. Call again whenever it changes. */
  fun show(forward: EmailPreference, pgpAppInstalled: Boolean) {
    this.forward.value = forward
    installed.value = pgpAppInstalled
  }

  /** Asks the PGP app again, for example when the screen comes back after a key was imported. */
  fun refresh() {
    refreshes.value++
  }

  /** What one question to the PGP app depends on; it is only asked again when this changes. */
  private data class Query(
      val provider: String,
      val addresses: List<String>,
      val keyIds: List<Long>,
      val refresh: Int,
  )

  private fun queries(keyIds: (EmailPreference) -> List<Long>) =
      combine(forward, installed, refreshes) { f, isInstalled, r ->
            f?.takeIf { isInstalled && it.pgpProvider.isNotBlank() }
                ?.let { Query(it.pgpProvider, keyAddresses(it), keyIds(it), r) }
          }
          .distinctUntilChanged()

  // The key of each address; which keys are ticked doesn't change the answer.
  private val found =
      queries { emptyList() }
          .mapLatest { q -> q?.let { runCatching { pgp.keysFor(it.provider, it.addresses) }.getOrNull() } }

  private val labels =
      queries { f -> (f.pgpKeyIds + f.pgpSignKeyId).filter { it != 0L } }
          .mapLatest { q ->
            if (q == null || q.keyIds.isEmpty()) emptyMap()
            else
                runCatching { pgp.userIds(q.provider, q.keyIds) }
                    .getOrDefault(emptyMap())
                    .mapValues { (_, userIds) -> keyEmails(userIds, q.addresses) }
                    .filterValues { it.isNotEmpty() }
          }

  val state: StateFlow<PgpKeysUiState> =
      combine(forward, found, labels) { f, k, l ->
            PgpKeysUiState(warnings = f?.let { keyWarnings(it, k) }.orEmpty(), labels = l)
          }
          .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PgpKeysUiState())
}

/**
 * Who won't be able to read [email]'s messages, given the key the PGP app has for each address
 * ([found]; null when it couldn't be asked).
 */
fun keyWarnings(email: EmailPreference, found: Map<String, Long?>?): List<String> {
  if (email.pgpKeyIds.isEmpty()) return emptyList()
  if (found == null) {
    // The PGP app couldn't be asked: fall back to counting keys.
    val keys = email.pgpKeyIds.size
    val people = email.recipients.size
    return if (keys < people)
        listOf(
            "$people recipients but ${if (keys == 1) "only 1 key" else "only $keys keys"}. " +
                "Some of them won't be able to read the SMS.")
    else emptyList()
  }
  val gaps = findPgpKeyGaps(email.recipients, email.senderAddress(), email.pgpKeyIds, found)
  return buildList {
    if (gaps.recipients.isNotEmpty()) {
      val names = gaps.recipients.joinToString(", ")
      add(
          "$names won't be able to read the SMS. Tap to tick " +
              (if (gaps.recipients.size == 1) "their key." else "their keys."))
    }
    gaps.sender?.let {
      add("You won't be able to read these in the Sent folder of $it. Tap to tick your key.")
    }
  }
}
