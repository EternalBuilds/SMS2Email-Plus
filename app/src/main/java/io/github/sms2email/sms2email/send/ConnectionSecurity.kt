package io.github.sms2email.sms2email.send

import io.github.sms2email.sms2email.SmtpEncryptionMode
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Properties

/**
 * The TLS version the app accepts: only TLS 1.3, which Gmail, Outlook, Yahoo and iCloud all
 * support, and which every Android version this app runs on (10 and later) has. Without this,
 * some Android versions still offer the broken TLS 1.0 and 1.1. A server that only speaks TLS 1.2
 * fails with a handshake error.
 */
internal const val TLS_PROTOCOLS = "TLSv1.3"

/**
 * Whether [host] is on this phone or the home network, the only place mail without encryption is
 * allowed: a relay on the same Wi-Fi, for example. Only names that can't be on the internet count
 * (`localhost`, `.local`, `.lan`, `.home.arpa`) and private, loopback or link-local addresses. It
 * never looks the name up, so it can't be tricked by DNS.
 */
fun isLocalNetworkHost(host: String): Boolean {
  val h = host.trim().trimEnd('.').lowercase().removePrefix("[").removeSuffix("]")
  if (h.isEmpty()) return false
  if (h == "localhost" || LOCAL_SUFFIXES.any { h.endsWith(it) }) return true
  ipv4(h)?.let { (a, b) ->
    return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
  }
  // An IPv6 literal; InetAddress parses literals without a DNS lookup.
  if (':' in h && h.all { it.isDigit() || it in 'a'..'f' || it == ':' || it == '.' }) {
    val address = runCatching { InetAddress.getByName(h) }.getOrNull() as? Inet6Address ?: return false
    val first = address.address[0].toInt() and 0xff
    return address.isLoopbackAddress || address.isLinkLocalAddress || (first and 0xfe) == 0xfc
  }
  return false
}

private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".home.arpa", ".localhost")

/** The first two numbers of a dotted IPv4 address, or null when [h] isn't one. */
private fun ipv4(h: String): Pair<Int, Int>? {
  val parts = h.split('.')
  if (parts.size != 4) return null
  val n = parts.map { p -> p.toIntOrNull()?.takeIf { p.isNotEmpty() && p.length <= 3 && it in 0..255 } ?: return null }
  return n[0] to n[1]
}

/** Thrown instead of sending when a connection without encryption would leave the home network. */
class UnencryptedConnectionException(host: String) :
    IllegalStateException(
        "$host is not on your home network, so it needs SSL/TLS or STARTTLS. Change Connection security in the account's server settings.")

/**
 * The JavaMail settings for connecting to [host]. SSL/TLS and STARTTLS both check the server's
 * certificate against Android's trusted authorities and its name against [host], and accept only
 * [TLS_PROTOCOLS]. STARTTLS is required, so a server or network that hides it can't make the app
 * fall back to plain text. No encryption is allowed only for [isLocalNetworkHost].
 */
fun smtpProperties(host: String, port: Int, mode: SmtpEncryptionMode): Properties =
    Properties().apply {
      setProperty("mail.smtp.host", host)
      setProperty("mail.smtp.port", port.toString())
      setProperty("mail.smtp.auth", "true")
      setProperty("mail.smtp.connectiontimeout", "15000")
      setProperty("mail.smtp.timeout", "15000")
      setProperty("mail.smtp.writetimeout", "15000")
      when (mode) {
        SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_NONE -> {
          if (!isLocalNetworkHost(host)) throw UnencryptedConnectionException(host)
          setProperty("mail.smtp.starttls.enable", "false")
          setProperty("mail.smtp.ssl.enable", "false")
        }
        SmtpEncryptionMode.SMTP_ENCRYPTION_MODE_SMTPS -> {
          setProperty("mail.smtp.ssl.enable", "true")
          setProperty("mail.smtp.starttls.enable", "false")
          setProperty("mail.smtp.ssl.checkserveridentity", "true")
          setProperty("mail.smtp.ssl.protocols", TLS_PROTOCOLS)
        }
        else -> {
          setProperty("mail.smtp.starttls.enable", "true")
          setProperty("mail.smtp.starttls.required", "true")
          setProperty("mail.smtp.ssl.checkserveridentity", "true")
          setProperty("mail.smtp.ssl.protocols", TLS_PROTOCOLS)
        }
      }
    }
