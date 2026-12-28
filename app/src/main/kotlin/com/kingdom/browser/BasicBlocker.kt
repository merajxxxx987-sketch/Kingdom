package com.kingdom.browser
import java.util.concurrent.atomic.AtomicInteger
/** MVP starter blocklist, not full filter-list protection. */
class BasicBlocker {
 private val blocked=AtomicInteger(0)
 private val domains=setOf("doubleclick.net","googlesyndication.com","googleadservices.com","adservice.google.com","adnxs.com","taboola.com","outbrain.com")
 fun shouldBlock(url:String):Boolean {
  val host=runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
  val match=domains.any { host==it || host.endsWith(".$it") }
  if(match) blocked.incrementAndGet()
  return match
 }
 fun blockedCount()=blocked.get()
}
