package com.kingdom.browser
import android.net.Uri
object UrlValidator {
 fun normalize(input: String): String? {
  val value=input.trim()
  if(value.isEmpty() || value.any { it.isWhitespace() }) return null
  val candidate=if(value.startsWith("https://",true)||value.startsWith("http://",true)) value else "https://$value"
  val uri=runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
  val scheme=uri.scheme?.lowercase()
  val host=uri.host
  if(scheme !in setOf("http","https") || host.isNullOrBlank() || (!host.contains('.') && host!="localhost")) return null
  return uri.toString()
 }
}
