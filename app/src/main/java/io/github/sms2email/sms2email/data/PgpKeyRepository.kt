package io.github.sms2email.sms2email.data

import android.content.Context
import io.github.sms2email.sms2email.send.findKeyUserIds
import io.github.sms2email.sms2email.send.findKeysFor

/**
 * What the PGP app knows about keys, asked without showing anything. Choosing keys needs the PGP
 * app's own screens, so that stays with the screen that launches them.
 */
interface PgpKeyRepository {
  /** The key the PGP app has for each address, or null for an address it has no single key for. */
  suspend fun keysFor(provider: String, addresses: List<String>): Map<String, Long?>

  /** The User IDs of each key, such as "Family <family@outlook.com>". */
  suspend fun userIds(provider: String, keyIds: List<Long>): Map<Long, List<String>>
}

class OpenPgpKeyRepository(context: Context) : PgpKeyRepository {
  private val context = context.applicationContext

  override suspend fun keysFor(provider: String, addresses: List<String>) =
      findKeysFor(context, provider, addresses)

  override suspend fun userIds(provider: String, keyIds: List<Long>) =
      findKeyUserIds(context, provider, keyIds)
}
