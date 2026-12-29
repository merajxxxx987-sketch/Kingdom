package com.kingdom.browser

import android.app.DownloadManager
import android.graphics.BitmapFactory
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.webkit.*
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private data class KingdomPalette(
 val background: Color,
 val panel: Color,
 val accent: Color,
 val muted: Color,
 val text: Color
)
private val LocalKingdomPalette=staticCompositionLocalOf {
 KingdomPalette(Color(0xFF0B1220),Color(0xFF111B2B),Color(0xFF4D9DFF),Color(0xFF91A0B4),Color.White)
}
private val Ink: Color @Composable get() = LocalKingdomPalette.current.background
private val Panel: Color @Composable get() = LocalKingdomPalette.current.panel
private val Amber: Color @Composable get() = LocalKingdomPalette.current.accent
private val Muted: Color @Composable get() = LocalKingdomPalette.current.muted
private val TextPrimary: Color @Composable get() = LocalKingdomPalette.current.text

private fun Context.findMainActivity():MainActivity? {
 var current:Context=this
 while(current is android.content.ContextWrapper) {
  if(current is MainActivity) return current
  current=current.baseContext
 }
 return current as? MainActivity
}

private object BrowserCrashDiagnostics {
 private const val FILE_NAME="browser_diagnostics.log"
 private const val MAX_BYTES=64*1024
 @Synchronized fun record(context:Context,event:String,details:String){
  val line="${System.currentTimeMillis()} | ${event.take(80)} | ${details.take(1200)}\n"
  runCatching{
   val file=java.io.File(context.filesDir,FILE_NAME)
   if(file.exists() && file.length()+line.length>MAX_BYTES){
    val old=file.readText(Charsets.UTF_8).takeLast(MAX_BYTES/2)
    file.writeText(old,Charsets.UTF_8)
   }
   file.appendText(line,Charsets.UTF_8)
  }
  android.util.Log.e("KingdomBrowser", "$event: $details")
 }
}
 
private suspend fun <T> runDownloadOperation(
 context:Context,
 event:String,
 fallback:T,
 operation:suspend ()->T
):T {
 return try {
  operation()
 } catch(cancelled:kotlinx.coroutines.CancellationException) {
  throw cancelled
 } catch(error:Exception) {
  BrowserCrashDiagnostics.record(context,event,error.message?:error.javaClass.simpleName)
  fallback
 }
}

private object BrowserWebViewMemoryManager {
 // Keep only the foreground and one recently used WebView alive. Tab metadata
 // remains in BrowserTabStore, so older tabs are recreated from their saved URL.
 private const val MAX_RETAINED_WEBVIEWS=2
 val views=LinkedHashMap<String,WebView>(8,0.75f,true)
 var activeTabId:String?=null
 var onTrimmed:((Set<String>)->Unit)?=null
 private fun destroy(view:WebView){
  runCatching{
   view.stopLoading()
   view.webChromeClient=null
   view.webViewClient=WebViewClient()
   view.removeAllViews()
   (view.parent as? ViewGroup)?.removeView(view)
   view.destroy()
  }
 }
 fun register(id:String,view:WebView){
  views[id]=view
  val removed=mutableSetOf<String>()
  while(views.size>MAX_RETAINED_WEBVIEWS){
   val victim=views.keys.firstOrNull{it!=activeTabId && it!=id}?:break
   views.remove(victim)?.let{destroy(it);removed.add(victim)}
  }
  if(removed.isNotEmpty())onTrimmed?.invoke(removed)
 }
 fun unregister(id:String){views.remove(id)}
 fun destroyAll(){
  val retained=views.values.toList()
  views.clear()
  activeTabId=null
  retained.forEach(::destroy)
 }
 fun pauseAll(){views.values.toList().forEach{view->runCatching{view.onPause()}}}
 fun resumeAll(){views.values.toList().forEach{view->runCatching{view.onResume()}}}
 fun setActive(id:String){
  activeTabId=id
  // Access updates the LRU order without changing the active tab's contents.
  views[id]
 }
 fun trimBackgroundTabs():Set<String>{
  val removed=views.keys.filter{it!=activeTabId}.toSet()
  removed.forEach{id->views.remove(id)?.let(::destroy)}
  if(removed.isNotEmpty())onTrimmed?.invoke(removed)
  return removed
 }
}
 
private data class DownloadUiStatus(val label:String, val percent:Int?, val successful:Boolean, val active:Boolean)

private fun readDownloadStatuses(context:Context, ids:LongArray):Map<Long,DownloadUiStatus>{
 if(ids.isEmpty()) return emptyMap()
 val manager=context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return emptyMap()
 // OEM DownloadManager providers can fail transiently or omit columns. A
 // status refresh is optional UI work and must never crash the browser.
 return runCatching{
  val result=mutableMapOf<Long,DownloadUiStatus>()
  manager.query(DownloadManager.Query().setFilterById(*ids))?.use{c->
   val idCol=c.getColumnIndex(DownloadManager.COLUMN_ID)
   val statusCol=c.getColumnIndex(DownloadManager.COLUMN_STATUS)
   val totalCol=c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
   val soFarCol=c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
   if(idCol>=0 && statusCol>=0){
    while(c.moveToNext()){
     val id=c.getLong(idCol)
     val status=c.getInt(statusCol)
     val total=if(totalCol>=0)c.getLong(totalCol) else -1L
     val soFar=if(soFarCol>=0)c.getLong(soFarCol) else 0L
     val percent=com.kingdom.browser.downloads.DownloadProgress.percent(soFar,total)
     result[id]=when(status){
      DownloadManager.STATUS_PENDING->DownloadUiStatus("Waiting",percent,false,true)
      DownloadManager.STATUS_RUNNING->DownloadUiStatus("Downloading",percent,false,true)
      DownloadManager.STATUS_PAUSED->DownloadUiStatus("Paused",percent,false,true)
      DownloadManager.STATUS_SUCCESSFUL->DownloadUiStatus("Completed",100,true,false)
      DownloadManager.STATUS_FAILED->DownloadUiStatus("Failed",percent,false,false)
      else->DownloadUiStatus("Unknown",percent,false,false)
     }
    }
   }
  }
  result
 }.getOrDefault(emptyMap())
}

class MainActivity:ComponentActivity(){
 private var pendingFileCallback:ValueCallback<Array<Uri>>?=null
 private var fullscreenView:View?=null
 private var fullscreenCallback:WebChromeClient.CustomViewCallback?=null
 private var previousSystemUiVisibility:Int?=null
 private var previouslyKeptScreenOn=false
 private val filePicker=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
  val callback=pendingFileCallback
  pendingFileCallback=null
  val data=result.data
  val uris=if(result.resultCode==RESULT_OK && data!=null){
   val clip=data.clipData
   if(clip!=null) Array(clip.itemCount){i->clip.getItemAt(i).uri}
   else data.data?.let{arrayOf(it)}
  }else null
  callback?.onReceiveValue(uris)
 }
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{KingdomApp()}}
 override fun onPause(){
  BrowserWebViewMemoryManager.pauseAll()
  super.onPause()
 }
 override fun onResume(){
  super.onResume()
  BrowserWebViewMemoryManager.resumeAll()
 }
 override fun onUserLeaveHint(){
  super.onUserLeaveHint()
  if(fullscreenView!=null && android.os.Build.VERSION.SDK_INT>=26){
   runCatching{
    val params=android.app.PictureInPictureParams.Builder()
     .setAspectRatio(android.util.Rational(16,9))
     .build()
    enterPictureInPictureMode(params)
   }.onFailure{error->
    BrowserCrashDiagnostics.record(this,"pip_entry_failed",error.message?:error.javaClass.simpleName)
   }
  }
 }
 fun openFileChooser(callback:ValueCallback<Array<Uri>>,params:WebChromeClient.FileChooserParams):Boolean{
  pendingFileCallback?.onReceiveValue(null)
  pendingFileCallback=callback
  return try{filePicker.launch(params.createIntent());true}catch(_:Exception){pendingFileCallback=null;callback.onReceiveValue(null);false}
 }
 fun showVideoFullscreen(view:View,callback:WebChromeClient.CustomViewCallback){
  if(fullscreenView!=null){callback.onCustomViewHidden();return}
  val decor=window.decorView as? ViewGroup
  if(decor==null){callback.onCustomViewHidden();return}
  fullscreenView=view
  fullscreenCallback=callback
  previousSystemUiVisibility=decor.systemUiVisibility
  previouslyKeptScreenOn=(window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0
  decor.addView(view,FrameLayout.LayoutParams(-1,-1))
  decor.systemUiVisibility=(View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
  window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
 }
 fun isVideoFullscreen():Boolean = fullscreenView != null
 fun hideVideoFullscreen(){
  val view=fullscreenView?:return
  val callback=fullscreenCallback
  fullscreenView=null
  fullscreenCallback=null
  val decor=window.decorView
  (decor as? ViewGroup)?.removeView(view)
  decor.systemUiVisibility=previousSystemUiVisibility?:View.SYSTEM_UI_FLAG_VISIBLE
  previousSystemUiVisibility=null
  if(!previouslyKeptScreenOn)window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  previouslyKeptScreenOn=false
  callback?.onCustomViewHidden()
 }
 override fun onTrimMemory(level:Int){
  super.onTrimMemory(level)
  if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) BrowserWebViewMemoryManager.trimBackgroundTabs()
 }
 override fun onLowMemory(){super.onLowMemory();BrowserWebViewMemoryManager.trimBackgroundTabs()}
 override fun onDestroy(){
  pendingFileCallback?.onReceiveValue(null);pendingFileCallback=null
  if(fullscreenView!=null)hideVideoFullscreen()
  super.onDestroy()
 }
}

@Composable
private fun KingdomApp(){
 val context= LocalContext.current
 val prefs=remember{context.getSharedPreferences("kingdom_sites",Context.MODE_PRIVATE)}
 val savedSites=remember{mutableStateListOf<String>().apply{addAll(prefs.getStringSet("sites",emptySet()).orEmpty().toList().sorted())}}
 val legacyShortcuts=remember{LegacyBrowserAssets.loadShortcuts(context)}
 val legacySearchEngines=remember{LegacyBrowserAssets.loadSearchEngines(context)}
 val siteIcons=remember{mutableStateMapOf<String,android.graphics.Bitmap>()}
 val faviconScope=rememberCoroutineScope()
 val interruptedNavigation=remember{prefs.getString("inflight_navigation",null)?.takeIf{it.isNotBlank()}}
 val interruptedNavigationTabId=remember{prefs.getString("inflight_navigation_tab",null)?.takeIf{it.isNotBlank()}}
 val restoredSession=remember{
  val decoded=BrowserSessionCodec.decode(prefs.getString("session_v1",null))
  if(interruptedNavigation==null) decoded
  else{
   // A process may die while a background tab is loading. Recover only that
   // tab; never discard the selected tab merely because another tab was busy.
   val interruptedTabId=interruptedNavigationTabId ?: decoded?.selectedTabId
   prefs.edit().remove("inflight_navigation").remove("inflight_navigation_tab").apply()
   BrowserSessionRecovery.recover(decoded,interruptedTabId)
  }
 }
 val interruptedNavigationForSelectedTab=remember{
  interruptedNavigation?.takeIf{interruptedNavigationTabId==null || interruptedNavigationTabId==restoredSession?.selectedTabId}
 }
 LaunchedEffect(Unit){
  // Keep favicon decoding bounded on low-memory devices; remaining bookmarks
  // still work and simply use the generic site icon.
  val sitesToLoad=savedSites.toList().take(64)
  withContext(Dispatchers.IO){
   sitesToLoad.forEach{site->
    val key="favicon_"+java.security.MessageDigest.getInstance("SHA-256").digest(site.toByteArray()).joinToString(""){"%02x".format(it)}
    val name=prefs.getString(key,null)
    val file=name?.let{java.io.File(java.io.File(context.filesDir,"favicons"),it)}
    val bitmap=file?.takeIf{it.isFile}?.let{faviconFile->
     val bounds=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
     android.graphics.BitmapFactory.decodeFile(faviconFile.absolutePath,bounds)
     var sample=1
     val maxSide=maxOf(bounds.outWidth,bounds.outHeight)
     while(maxSide>0 && maxSide/sample>128 && sample<64)sample*=2
     android.graphics.BitmapFactory.decodeFile(faviconFile.absolutePath,android.graphics.BitmapFactory.Options().apply{inSampleSize=sample})
    }
    if(bitmap!=null) withContext(Dispatchers.Main){siteIcons[site]=bitmap}
   }
  }
 }
 var lightTheme by remember{mutableStateOf(prefs.getBoolean("light_theme",false))}
 var selectedSearchEngineId by remember{mutableStateOf(prefs.getString("search_engine","google") ?: "google")}
 var address by remember{mutableStateOf("")}
 var currentUrl by remember{mutableStateOf<String?>(null)}
 var sslErrorTabId by remember{mutableStateOf<String?>(null)}
 var pageProgress by remember{mutableIntStateOf(0)}
 var pageError by remember{mutableStateOf<String?>(if(interruptedNavigationForSelectedTab!=null)"আগেরবার ওয়েবপেজ লোড হওয়ার সময় অ্যাপ বন্ধ হয়ে গিয়েছিল। চাইলে আবার চেষ্টা করুন।" else null)}
 var failedPageUrl by remember{mutableStateOf(interruptedNavigationForSelectedTab)}
 var navigationRevision by remember{mutableIntStateOf(0)}
 var renderProcessGeneration by remember{mutableIntStateOf(0)}
 var blockedCount by remember{mutableIntStateOf(0)}
 var showShield by remember{mutableStateOf(false)}
 var showClearDataConfirm by remember{mutableStateOf(false)}
 var showReader by remember{mutableStateOf(false)}
 var readerTitle by remember{mutableStateOf("")}
 var readerText by remember{mutableStateOf("")}
 var readerStatus by remember{mutableStateOf("")}
 var showDownloads by remember{mutableStateOf(false)}
 var showDetectedMedia by remember{mutableStateOf(false)}
 var detectedMedia by remember{mutableStateOf(emptyList<com.kingdom.browser.downloads.DetectedPageMedia>())}
 var downloadSearch by remember{mutableStateOf("")}
 var editingDownload by remember{mutableStateOf<com.kingdom.browser.downloads.StoredDownload?>(null)}
 var editSeries by remember{mutableStateOf("")}
 var editSeason by remember{mutableStateOf("")}
 var editEpisode by remember{mutableStateOf("")}
 var metadataCandidates by remember{mutableStateOf<List<com.kingdom.browser.downloads.RankedMetadataCandidate>>(emptyList())}
 var selectedMetadataCandidate by remember{mutableStateOf<com.kingdom.browser.downloads.MediaMetadataCandidate?>(null)}
 var metadataStatus by remember{mutableStateOf("")}
 var metadataLoading by remember{mutableStateOf(false)}
 val metadataRepository=remember{com.kingdom.browser.downloads.MediaMetadataRepository()}
 val metadataScope=rememberCoroutineScope()
 val downloadStore=remember{com.kingdom.browser.downloads.DownloadLibraryStore(context)}
 val artworkCache=remember{com.kingdom.browser.downloads.ArtworkCache(context)}
 var downloadItems by remember{mutableStateOf(emptyList<com.kingdom.browser.downloads.StoredDownload>())}
 val downloadScope=rememberCoroutineScope()
 LaunchedEffect(Unit){
  try {
   downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
  } catch(cancelled:kotlinx.coroutines.CancellationException) {
   throw cancelled
  } catch(error:Exception) {
   BrowserCrashDiagnostics.record(context,"downloads_library_load_failed",error.message?:error.javaClass.simpleName)
   downloadItems=emptyList()
  }
 }
 val downloadStatuses=remember{mutableStateMapOf<Long,DownloadUiStatus>()}
 var blockerEnabled by remember{mutableStateOf(prefs.getBoolean("blocker_enabled",true))}
 var customRuleInput by remember{mutableStateOf("")}
 var filterUpdating by remember{mutableStateOf(false)}
 var filterUpdateStatus by remember{mutableStateOf("Filter lists not updated yet")}
 val filterScope=rememberCoroutineScope()
 val filterRepository=remember{FilterListRepository(context)}
 val savedBlockRules=remember{mutableStateListOf<String>().apply{addAll(prefs.getStringSet("custom_block_rules",emptySet()).orEmpty())}}
 val allowedSites=remember{mutableStateListOf<String>().apply{addAll(prefs.getStringSet("allowed_sites",emptySet()).orEmpty())}}
 var webView by remember{mutableStateOf<WebView?>(null)}
 val tabStore=remember{BrowserTabStore(maxTabs=8,initialTabs=restoredSession?.tabs.orEmpty(),initialSelectedId=restoredSession?.selectedTabId)}
 var tabList by remember{mutableStateOf(tabStore.tabs)}
 var selectedTabId by remember{mutableStateOf(tabStore.selected.id)}
 val tabWebViews=BrowserWebViewMemoryManager.views
 DisposableEffect(Unit){BrowserWebViewMemoryManager.onTrimmed={ids->ids.forEach{tabWebViews.remove(it)}};onDispose{BrowserWebViewMemoryManager.onTrimmed=null}}
 var showTabSwitcher by remember{mutableStateOf(false)}
 var showHistory by remember{mutableStateOf(false)}
 var showSearchEnginePicker by remember{mutableStateOf(false)}
 val historyItems=remember{mutableStateListOf<String>().apply{
  val stored=runCatching{org.json.JSONArray(prefs.getString("history_v1","[]"))}.getOrNull()
  if(stored!=null)for(i in 0 until stored.length()){val value=stored.optString(i);if(value.startsWith("https://")||value.startsWith("http://"))add(value)}
 }}
 var showBrowserMenu by remember{mutableStateOf(false)}
 val activeTabId=selectedTabId
 SideEffect{BrowserWebViewMemoryManager.setActive(activeTabId)}
 LaunchedEffect(tabList,selectedTabId) {
  val snapshot=tabStore.snapshot()
  prefs.edit().putString("session_v1",BrowserSessionCodec.encode(snapshot)).apply()
 }
 LaunchedEffect(selectedTabId) {
  val selected=tabStore.tabs.firstOrNull{it.id==selectedTabId}
  currentUrl=selected?.url
  address=selected?.url.orEmpty()
  pageProgress=0
  webView=tabWebViews[selectedTabId]
 }
 DisposableEffect(Unit) {
  onDispose {
   BrowserWebViewMemoryManager.onTrimmed=null
   // Detach and release retained WebViews through one lifecycle-safe path.
   BrowserWebViewMemoryManager.destroyAll()
  }
 }
 val blocker=remember{BasicBlocker()}.also{it.enabled=blockerEnabled}
 val backupScope=rememberCoroutineScope()
 val exportBackupLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->
  if(uri!=null) backupScope.launch{
   try{val snapshot=com.kingdom.browser.backup.BrowserBackup(savedSites.toList(),lightTheme,blockerEnabled,savedBlockRules.toList(),allowedSites.toList());val json=com.kingdom.browser.backup.BrowserBackupCodec.encode(snapshot);withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri,"w")?.use{it.write(json.toByteArray(Charsets.UTF_8))}?:error("Backup file could not be opened")};Toast.makeText(context,"Backup সংরক্ষণ হয়েছে",Toast.LENGTH_SHORT).show()}
   catch(cancelled:kotlinx.coroutines.CancellationException){throw cancelled}
   catch(error:Exception){BrowserCrashDiagnostics.record(context,"backup_export_failed",error.message?:error.javaClass.simpleName);Toast.makeText(context,"Backup করা যায়নি: ${error.message}",Toast.LENGTH_LONG).show()}
  }
 }
 val importBackupLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
  if(uri!=null) backupScope.launch{
   try{
    val json=withContext(Dispatchers.IO){val input=context.contentResolver.openInputStream(uri)?:error("Backup file could not be opened");input.use{stream->val output=ByteArrayOutputStream();val buffer=ByteArray(8192);var total=0;while(true){val count=stream.read(buffer);if(count<0)break;total+=count;require(total<=com.kingdom.browser.backup.BrowserBackupCodec.MAX_BYTES){"Backup is too large"};output.write(buffer,0,count)};output.toString(Charsets.UTF_8.name())}}
    val backup=com.kingdom.browser.backup.BrowserBackupCodec.decode(json)
    val cachedRules=withContext(Dispatchers.IO){filterRepository.cachedRules()}
    allowedSites.toList().forEach{blocker.disallowSite(it)}
    savedSites.clear();savedSites.addAll(backup.savedSites.distinct());savedBlockRules.clear();savedBlockRules.addAll(backup.customRules.distinct());allowedSites.clear();allowedSites.addAll(backup.allowedSites.distinct())
    lightTheme=backup.lightTheme;blockerEnabled=backup.blockerEnabled;blocker.enabled=backup.blockerEnabled;blocker.replaceCustomRules(savedBlockRules+cachedRules);allowedSites.forEach{blocker.allowSite(it)}
    prefs.edit().putStringSet("sites",savedSites.toSet()).putBoolean("light_theme",lightTheme).putBoolean("blocker_enabled",blockerEnabled).putStringSet("custom_block_rules",savedBlockRules.toSet()).putStringSet("allowed_sites",allowedSites.toSet()).apply()
    Toast.makeText(context,"Backup Restore সম্পন্ন হয়েছে",Toast.LENGTH_LONG).show()
   }catch(cancelled:kotlinx.coroutines.CancellationException){throw cancelled}
   catch(error:Exception){BrowserCrashDiagnostics.record(context,"backup_import_failed",error.message?:error.javaClass.simpleName);Toast.makeText(context,"Restore করা যায়নি: ${error.message}",Toast.LENGTH_LONG).show()}
  }
 }
 LaunchedEffect(Unit){
  // Snapshot Compose state on the UI thread, then fetch and compile large
  // subscription lists away from it so startup remains responsive.
  val customRules=savedBlockRules.toList()
  val allowedSiteSnapshot=allowedSites.toList()
  val cachedRules=withContext(Dispatchers.IO){filterRepository.cachedRules()}
  withContext(Dispatchers.Default){
   blocker.addRules(customRules+cachedRules)
  }
  allowedSiteSnapshot.forEach { blocker.allowSite(it) }
 }
 LaunchedEffect(showDownloads,downloadItems){
  while(showDownloads){
   val snapshot=downloadItems
   val fresh=withContext(Dispatchers.IO){readDownloadStatuses(context,snapshot.map{it.downloadManagerId}.toLongArray())}
   // Update only changed rows. Clearing and repopulating this state map on
   // every poll invalidates every visible download row, even when nothing changed.
   downloadStatuses.keys.toList().filterNot{it in fresh}.forEach{downloadStatuses.remove(it)}
   fresh.forEach{(id,status)->
    if(downloadStatuses[id]!=status)downloadStatuses[id]=status
   }
   delay(2000)
  }
 }
 val palette=if(lightTheme) KingdomPalette(
  background=Color(0xFFF5F7FA),panel=Color.White,accent=Color(0xFF245FC4),
  muted=Color(0xFF64748B),text=Color(0xFF172033)
 ) else KingdomPalette(
  background=Color(0xFF0B1220),panel=Color(0xFF111B2B),accent=Color(0xFF4D9DFF),
  muted=Color(0xFF91A0B4),text=Color.White
 )
 CompositionLocalProvider(LocalKingdomPalette provides palette) {
 MaterialTheme(colorScheme=if(lightTheme) lightColorScheme(
  primary=palette.accent,onPrimary=Color.White,background=palette.background,
  surface=palette.panel,onSurface=palette.text,secondary=palette.accent
 ) else darkColorScheme(
  primary=palette.accent,onPrimary=Color.Black,background=palette.background,
  surface=palette.panel,onSurface=palette.text,secondary=palette.accent
 )){
  Surface(Modifier.fillMaxSize(),color=Ink){
   Column(Modifier.fillMaxSize()){
    if(currentUrl!=null){
     Row(modifier=Modifier.fillMaxWidth().background(Panel).padding(horizontal=8.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
      IconButton(onClick={webView?.stopLoading();webView?.clearHistory();tabStore.update(activeTabId,null,"New tab");tabList=tabStore.tabs;currentUrl=null;address="";pageProgress=0},modifier=Modifier.size(42.dp)){Icon(Icons.Default.Home,contentDescription="Home",tint=TextPrimary)}
      val connectionSecurity=BrowserConnectionSecurity.classify(currentUrl,sslErrorTabId==activeTabId)
      OutlinedTextField(value=address,onValueChange={address=it},modifier=Modifier.weight(1f).heightIn(min=48.dp),singleLine=true,placeholder={Text("Search or enter address",maxLines=1)},leadingIcon={Icon(when(connectionSecurity){ConnectionSecurity.SECURE->Icons.Default.Lock;ConnectionSecurity.INSECURE,ConnectionSecurity.CERTIFICATE_ERROR->Icons.Default.Warning;ConnectionSecurity.UNKNOWN->Icons.Default.Search},contentDescription=when(connectionSecurity){ConnectionSecurity.SECURE->"HTTPS connection";ConnectionSecurity.INSECURE->"Unencrypted HTTP connection";ConnectionSecurity.CERTIFICATE_ERROR->"Certificate error";ConnectionSecurity.UNKNOWN->"Search or address"},tint=when(connectionSecurity){ConnectionSecurity.SECURE->Color(0xFF63C98B);ConnectionSecurity.INSECURE,ConnectionSecurity.CERTIFICATE_ERROR->Color(0xFFE5A84B);ConnectionSecurity.UNKNOWN->Muted},modifier=Modifier.size(17.dp))},trailingIcon={IconButton(onClick={openAddress(context,address,webView,selectedSearchEngineId,legacySearchEngines)}){Icon(Icons.Default.ArrowForward,contentDescription="Go")}},shape=RoundedCornerShape(24.dp),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Go),keyboardActions=KeyboardActions(onGo={openAddress(context,address,webView,selectedSearchEngineId,legacySearchEngines)}))
      IconButton(onClick={if(pageProgress in 1..99)webView?.stopLoading() else webView?.reload()},modifier=Modifier.size(42.dp)){Icon(if(pageProgress in 1..99)Icons.Default.Close else Icons.Default.Refresh,contentDescription=if(pageProgress in 1..99)"Stop" else "Reload",tint=TextPrimary)}
     }
     if(pageProgress in 1..99) LinearProgressIndicator(progress={pageProgress/100f},modifier=Modifier.fillMaxWidth())
     pageError?.let{message->
      Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
       Text(message,color=Muted,modifier=Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
       TextButton(onClick={pageError=null;webView?.reload()}){Text("Retry")}
      }
     }
     key(activeTabId,renderProcessGeneration) {
     AndroidView(modifier=Modifier.weight(1f).fillMaxWidth(),factory={ctx->
      val shouldLoadInitialUrl = tabWebViews[activeTabId] == null
      (tabWebViews[activeTabId] ?: WebView(ctx).also { tabWebViews[activeTabId]=it;BrowserWebViewMemoryManager.register(activeTabId,it) }).apply{
       webView=this
       settings.javaScriptEnabled=true
       settings.domStorageEnabled=true
       settings.loadsImagesAutomatically=true
       settings.javaScriptCanOpenWindowsAutomatically=false
       settings.setSupportMultipleWindows(false)
       settings.allowFileAccess=false
       settings.allowContentAccess=false
       settings.allowFileAccessFromFileURLs=false
       settings.allowUniversalAccessFromFileURLs=false
       settings.mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
       settings.safeBrowsingEnabled=true
       CookieManager.getInstance().setAcceptCookie(true)
       CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
       val firstPartyUrl=AtomicReference(this.url)
       webViewClient=object:WebViewClient(){
        override fun shouldOverrideUrlLoading(view:WebView?,request:WebResourceRequest?):Boolean{
         val target=request?.url?:return true
         return when(BrowserNavigationPolicy.classify(target.toString())){
          NavigationDecision.INTERNAL_WEB -> false
          NavigationDecision.EXTERNAL_HANDLER -> {
           if(request.isForMainFrame){
            runCatching{context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW,target),"Open with"))}
             .onFailure{Toast.makeText(context,"এই লিংক খোলার কোনো অ্যাপ পাওয়া যায়নি",Toast.LENGTH_SHORT).show()}
           }
           true
          }
          NavigationDecision.BLOCK -> true
         }
        }
        override fun shouldInterceptRequest(view:WebView?,request:WebResourceRequest?):WebResourceResponse?{
         val resourceRequest=request?:return null
         val url=resourceRequest.url?.toString()?:return null
         // Android invokes this callback on a WebView background thread.
         // Never read view.url or call any WebView API from this callback.
         val headers=resourceRequest.requestHeaders
         val requestReferer=headers.entries.firstOrNull{it.key.equals("Referer",ignoreCase=true)}?.value
         val firstParty=requestReferer?.takeIf{it.isNotBlank()} ?: firstPartyUrl.get()
         val accept=headers.entries.firstOrNull{it.key.equals("Accept",ignoreCase=true)}?.value.orEmpty()
         val blocked=blocker.shouldBlock(url,firstParty,resourceRequest.isForMainFrame,accept)
         return if(blocked) WebResourceResponse("text/plain","UTF-8",204,"Blocked",emptyMap(),java.io.ByteArrayInputStream(ByteArray(0))) else null
        }
        override fun doUpdateVisitedHistory(view:WebView?,url:String?,isReload:Boolean){
         if(view==null || tabWebViews[activeTabId]!==view)return
         firstPartyUrl.set(url)
         if(activeTabId==selectedTabId){
          navigationRevision++
          currentUrl=url
          address=url.orEmpty()
         }
         tabStore.update(activeTabId,url,view.title?:url.orEmpty())
         tabList=tabStore.tabs
        }
        override fun onRenderProcessGone(view:WebView?,detail:RenderProcessGoneDetail?):Boolean{
         val failedView=view?:return true
         val failedUrl=runCatching{failedView.url}.getOrNull()
         BrowserCrashDiagnostics.record(context,"webview_renderer_gone","didCrash=${detail?.didCrash()} priority=${detail?.rendererPriorityAtExit()} url=${failedUrl.orEmpty()}")
         val wasRegistered=tabWebViews[activeTabId]===failedView
         if(wasRegistered){
          tabWebViews.remove(activeTabId)
          BrowserWebViewMemoryManager.unregister(activeTabId)
         }
         // Even a stale renderer callback owns a dead WebView that must be
         // detached and destroyed; only the currently registered instance may
         // clear or recreate the tab's foreground UI state.
         runCatching{
          failedView.stopLoading()
          failedView.removeAllViews()
          (failedView.parent as? ViewGroup)?.removeView(failedView)
          failedView.destroy()
         }
         if(wasRegistered){
          // Never persist a URL whose renderer just died, including background tabs.
          tabStore.update(activeTabId,null,"New tab")
          tabList=tabStore.tabs
          if(activeTabId==selectedTabId){
           failedPageUrl=currentUrl ?: failedUrl
           if(prefs.getString("inflight_navigation_tab",null)==activeTabId){
            prefs.edit().remove("inflight_navigation").remove("inflight_navigation_tab").apply()
           }
           webView=null
           currentUrl=null
           pageProgress=0
           navigationRevision++
           renderProcessGeneration++
           pageError="ওয়েবপেজের ইঞ্জিন বন্ধ হয়ে গেছে। নিরাপদভাবে আবার চেষ্টা করতে Retry চাপুন।"
           Toast.makeText(context,"ওয়েবপেজ বন্ধ হয়েছে। Retry না চাপা পর্যন্ত এটি আবার খুলবে না।",Toast.LENGTH_LONG).show()
          }
         }
         return true
        }
        override fun onPageStarted(view:WebView?,url:String?,favicon:android.graphics.Bitmap?){
         if(view==null || tabWebViews[activeTabId]!==view)return
         firstPartyUrl.set(url)
         if(url?.let{runCatching{Uri.parse(it).host.equals("m.youtube.com",ignoreCase=true)}.getOrDefault(false)}==true){
          // Adapted from Mozilla's MPL-2.0 YouTube mobile PiP compatibility fix.
          view.evaluateJavascript(YouTubePipCompat.SCRIPT,null)
         }
         if(activeTabId==selectedTabId){
          sslErrorTabId=null
          currentUrl=url
          address=url.orEmpty()
          pageProgress=0
          pageError=null
          prefs.edit().putString("inflight_navigation",url.orEmpty()).putString("inflight_navigation_tab",activeTabId).apply()
         }
         tabStore.update(activeTabId,url,view.title?:url.orEmpty())
         tabList=tabStore.tabs
        }
        override fun onReceivedError(view:WebView?,request:WebResourceRequest?,error:WebResourceError?){
         super.onReceivedError(view,request,error)
         if(request?.isForMainFrame==true){
          BrowserCrashDiagnostics.record(context,"main_frame_load_error","code=${error?.errorCode} description=${error?.description} url=${request.url}")
          if(prefs.getString("inflight_navigation_tab",null)==activeTabId){
           prefs.edit().remove("inflight_navigation").remove("inflight_navigation_tab").apply()
          }
         }
         if(request?.isForMainFrame==true && view!=null && tabWebViews[activeTabId]===view && activeTabId==selectedTabId){
          pageError="পৃষ্ঠাটি লোড করা যায়নি। ইন্টারনেট বা ওয়েবসাইটের ঠিকানা পরীক্ষা করে Retry চাপুন।"
          pageProgress=0
         }
        }
        override fun onReceivedSslError(view:WebView?,handler:SslErrorHandler?,error:SslError?){
         // Cancel every certificate failure, but only label the main document URL.
         if(view!=null && error?.url?.equals(view.url,ignoreCase=true)==true &&
            view===tabWebViews[activeTabId] && activeTabId==selectedTabId){
          sslErrorTabId=activeTabId
          pageError="এই ওয়েবসাইটের নিরাপত্তা সার্টিফিকেট যাচাই করা যায়নি। সংযোগ বাতিল করা হয়েছে।"
          pageProgress=0
         }
         handler?.cancel()
        }
        override fun onPageFinished(view:WebView?,url:String?){
         if(view==null || tabWebViews[activeTabId]!==view)return
         if(activeTabId==selectedTabId){
          currentUrl=url
          address=url.orEmpty()
         }
         // A tab may finish after the user has switched away. Clear its own
         // recovery marker regardless of which tab is currently visible.
         if(prefs.getString("inflight_navigation_tab",null)==activeTabId){
          prefs.edit().remove("inflight_navigation").remove("inflight_navigation_tab").apply()
         }
         tabStore.update(activeTabId,url,view.title?:url.orEmpty())
         tabList=tabStore.tabs
         if(activeTabId==selectedTabId){
          blockedCount=blocker.blockedCount()
          if(!url.isNullOrBlank() && (url.startsWith("https://")||url.startsWith("http://"))){
           historyItems.remove(url);historyItems.add(0,url)
           while(historyItems.size>100)historyItems.removeAt(historyItems.lastIndex)
           prefs.edit().putString("history_v1",org.json.JSONArray(historyItems.toList()).toString()).apply()
          }
         }
        }
       }
       webChromeClient=object:WebChromeClient(){
        // No website can silently obtain camera, microphone or location access.
        // A future permission UI must add user consent and Android runtime permission checks.
        override fun onPermissionRequest(request:PermissionRequest){request.deny()}
        override fun onGeolocationPermissionsShowPrompt(origin:String?,callback:GeolocationPermissions.Callback?){
         callback?.invoke(origin.orEmpty(),false,false)
        }
        override fun onReceivedIcon(view:WebView?,icon:android.graphics.Bitmap?){
         val pageUrl=view?.url?.takeIf{it.startsWith("https://",true)||it.startsWith("http://",true)}?:return
         val source=icon?:return
         // WebView owns the callback bitmap. Copy a bounded thumbnail before
         // leaving the callback so background encoding never races WebView reuse.
         val scale=minOf(1f,128f/maxOf(source.width,source.height).coerceAtLeast(1))
         val iconCopy=runCatching{
          val scaled=android.graphics.Bitmap.createScaledBitmap(
           source,
           (source.width*scale).toInt().coerceAtLeast(1),
           (source.height*scale).toInt().coerceAtLeast(1),
           true
          )
          val copy=scaled.copy(android.graphics.Bitmap.Config.ARGB_8888,false)
          if(scaled!==source && scaled!==copy && !scaled.isRecycled)scaled.recycle()
          copy
         }.getOrNull()?:return
         faviconScope.launch(Dispatchers.IO){
          try{
           val dir=java.io.File(context.filesDir,"favicons").apply{mkdirs()}
           val hash=java.security.MessageDigest.getInstance("SHA-256").digest(pageUrl.toByteArray()).joinToString(""){"%02x".format(it)}
           val file=java.io.File(dir,"$hash.png")
           java.io.FileOutputStream(file).use{stream->
            check(iconCopy.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream))
           }
           prefs.edit().putString("favicon_$hash",file.name).apply()
           dir.listFiles()?.sortedByDescending{it.lastModified()}?.drop(64)?.forEach{it.delete()}
           val decoded=android.graphics.BitmapFactory.decodeFile(file.absolutePath)
           if(decoded!=null){
            withContext(Dispatchers.Main){
             if(savedSites.contains(pageUrl)){
              if(pageUrl !in siteIcons && siteIcons.size>=64)siteIcons.remove(siteIcons.keys.first())
              siteIcons[pageUrl]=decoded
             }else decoded.recycle()
            }
           }
          }catch(cancelled:kotlinx.coroutines.CancellationException){
           throw cancelled
          }catch(_:Exception){
           // A favicon is optional; a failed cache write must never affect navigation.
          }finally{
           if(!iconCopy.isRecycled)iconCopy.recycle()
          }
         }
        }
        override fun onProgressChanged(view:WebView?,newProgress:Int){
         if(view!=null && tabWebViews[activeTabId]===view && activeTabId==selectedTabId && view===webView){
          pageProgress=newProgress
         }
        }
        override fun onShowFileChooser(view:WebView?,filePathCallback:ValueCallback<Array<Uri>>?,fileChooserParams:FileChooserParams?):Boolean{
         if(filePathCallback==null || fileChooserParams==null)return false
         val activity=context.findMainActivity()
         if(activity==null){
          filePathCallback.onReceiveValue(null)
          return true
         }
         return activity.openFileChooser(filePathCallback,fileChooserParams)
        }
        override fun onShowCustomView(view:View?,callback:CustomViewCallback?){
         if(view==null || callback==null)return
         val activity=context.findMainActivity()
         if(activity==null){callback.onCustomViewHidden();return}
         activity.showVideoFullscreen(view,callback)
        }
        override fun onHideCustomView(){context.findMainActivity()?.hideVideoFullscreen()}
       }
       setDownloadListener{url,userAgent,contentDisposition,mimeType,_->
        runCatching{
         require(BrowserNavigationPolicy.isSafeDownloadUrl(url)) { "Unsupported download URL" }
         val uri=Uri.parse(url)
         val suggested=URLUtil.guessFileName(url,contentDisposition,mimeType).substringAfterLast('/').ifBlank{"download"}
         val plan=com.kingdom.browser.downloads.DownloadOrganizer.plan(suggested)
         val relativePath=plan.relativeFolder+"/"+plan.fileName
         val req=DownloadManager.Request(uri).setMimeType(mimeType).addRequestHeader("User-Agent",userAgent)
         CookieManager.getInstance().getCookie(url)?.takeIf{it.isNotBlank()}?.let{req.addRequestHeader("Cookie",it)}
         req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
          .setTitle(plan.fileName).setDescription(if(plan.episode!=null) "Series: "+(plan.seriesName?:"Unsorted Series") else "Kingdom file")
          .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,relativePath)
         val manager=ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
         val dmId=manager.enqueue(req)
         downloadScope.launch {
          val storedId=try {
           withContext(Dispatchers.IO) {
            downloadStore.insert(dmId,plan.fileName,mimeType,url,plan.seriesName,plan.episode?.season,plan.episode?.episode,plan.relativeFolder)
           }
          } catch(cancelled:kotlinx.coroutines.CancellationException) {
           throw cancelled
          } catch(error:Exception) {
           BrowserCrashDiagnostics.record(context,"downloads_library_insert_failed",error.message?:error.javaClass.simpleName)
           -1L
          }
          if(storedId<0L) {
           runCatching { manager.remove(dmId) }.onFailure { error ->
            BrowserCrashDiagnostics.record(context,"downloads_untracked_item_cleanup_failed",error.message?:error.javaClass.simpleName)
           }
           Toast.makeText(context,"ডাউনলোড লাইব্রেরিতে যোগ করা যায়নি",Toast.LENGTH_SHORT).show()
          } else {
           try {
            downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
           } catch(cancelled:kotlinx.coroutines.CancellationException) {
            throw cancelled
           } catch(error:Exception) {
            // The download was accepted and saved; a refresh failure must not
            // cancel or remove the actual download.
            BrowserCrashDiagnostics.record(context,"downloads_library_refresh_failed",error.message?:error.javaClass.simpleName)
            Toast.makeText(context,"ডাউনলোড হয়েছে, তবে তালিকা রিফ্রেশ করা যায়নি",Toast.LENGTH_SHORT).show()
           }
          }
         }
         val folderMessage=if(plan.episode!=null) "Series folder: "+plan.relativeFolder else "সাধারণ ফাইল: "+plan.relativeFolder
         Toast.makeText(ctx,"ডাউনলোড শুরু হয়েছে • "+folderMessage,Toast.LENGTH_LONG).show()
        }.onFailure{Toast.makeText(ctx,"ডাউনলোড শুরু করা যায়নি",Toast.LENGTH_SHORT).show()}
       }
       // Retained tabs keep their current page and back/forward history when selected again.
       // A new WebView (including one recreated after memory trimming) loads the saved tab URL once.
       val initialUrl=tabStore.tabs.firstOrNull{it.id==activeTabId}?.url
       if(shouldLoadInitialUrl && !initialUrl.isNullOrBlank()) loadUrl(initialUrl)
      }
     },update={if(webView!==it)webView=it})
     }
    }else{
     HomeScreen(
      address=address,
      onAddressChange={address=it},
      savedSites=savedSites,
      legacyShortcuts=legacyShortcuts,
      siteIcons=siteIcons,
      blockerEnabled=blockerEnabled,
      onPrivacyClick={showShield=true},
      pageError=pageError,
      onRetryFailedPage={
       val retryUrl=failedPageUrl
       if(retryUrl!=null){
        failedPageUrl=null
        pageError=null
        tabStore.update(activeTabId,retryUrl,retryUrl)
        tabList=tabStore.tabs
        currentUrl=retryUrl
        address=retryUrl
       }
      },
      onOpen={raw->
       val url=resolveAddressOrSearch(raw,selectedSearchEngineId,legacySearchEngines)
       if(url==null)Toast.makeText(context,"Search বা website address লিখুন",Toast.LENGTH_SHORT).show()
       else{
        failedPageUrl=null
        pageError=null
        tabStore.update(activeTabId,url,url);tabList=tabStore.tabs
        val retained=tabWebViews[activeTabId]
        if(retained!=null){webView=retained;retained.loadUrl(url)}
        currentUrl=url;address=url
       }
      }
     )
    }
    val backCanNavigate = navigationRevision.let { webView?.canGoBack() == true }
    val activity = context.findMainActivity()
    val backAction = BrowserBackPolicy.resolve(
     fullscreen=activity?.isVideoFullscreen()==true,
     editingDownload=editingDownload!=null,
     clearDataConfirm=showClearDataConfirm,
     privacyShield=showShield,
     reader=showReader,
     downloads=showDownloads,
     tabSwitcher=showTabSwitcher,
     canGoBack=backCanNavigate,
     hasCurrentPage=currentUrl!=null
    )
    BackHandler(enabled=backAction!=BrowserBackAction.NONE) {
     when(backAction) {
      BrowserBackAction.EXIT_FULLSCREEN -> activity?.hideVideoFullscreen()
      BrowserBackAction.CLOSE_METADATA_EDITOR -> editingDownload=null
      BrowserBackAction.CLOSE_CLEAR_DATA_CONFIRM -> showClearDataConfirm=false
      BrowserBackAction.CLOSE_PRIVACY_SHIELD -> showShield=false
      BrowserBackAction.CLOSE_READER -> showReader=false
      BrowserBackAction.CLOSE_DOWNLOADS -> showDownloads=false
      BrowserBackAction.CLOSE_TAB_SWITCHER -> showTabSwitcher=false
      BrowserBackAction.WEB_BACK -> webView?.goBack()
      BrowserBackAction.RETURN_HOME -> {
       webView?.stopLoading()
       webView?.clearHistory()
       tabStore.update(activeTabId,null,"New tab")
       tabList=tabStore.tabs
       currentUrl=null
       address=""
       pageProgress=0
      }
      BrowserBackAction.NONE -> Unit
     }
    }
    Row(Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().padding(horizontal=6.dp,vertical=4.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
     BrowserBottomAction("Back",Icons.Default.ArrowBack,enabled=webView?.canGoBack()==true,modifier=Modifier.weight(1f)){webView?.goBack()}
     BrowserBottomAction("Forward",Icons.Default.ArrowForward,enabled=webView?.canGoForward()==true,modifier=Modifier.weight(1f)){webView?.goForward()}
     BrowserBottomAction("Save",Icons.Default.BookmarkBorder,enabled=currentUrl!=null,modifier=Modifier.weight(1f)){
      currentUrl?.let{url->
       if(url !in savedSites){savedSites.add(url);prefs.edit().putStringSet("sites",savedSites.toSet()).apply();Toast.makeText(context,"Bookmark saved",Toast.LENGTH_SHORT).show()}
       else Toast.makeText(context,"Already bookmarked",Toast.LENGTH_SHORT).show()
      }
     }
     Box(modifier=Modifier.weight(1f),contentAlignment=Alignment.Center){
      BrowserBottomAction("Tabs",Icons.Default.Tab,modifier=Modifier.fillMaxWidth()){showTabSwitcher=true}
      Text(tabList.size.toString(),modifier=Modifier.align(Alignment.TopEnd).padding(top=1.dp,end=12.dp),color=Amber,style=MaterialTheme.typography.labelSmall)
     }
     Box(modifier=Modifier.weight(1f),contentAlignment=Alignment.Center){
      BrowserBottomAction("Menu",Icons.Default.MoreVert,modifier=Modifier.fillMaxWidth()){showBrowserMenu=true}

      DropdownMenu(expanded=showBrowserMenu,onDismissRequest={showBrowserMenu=false}){
       DropdownMenuItem(text={Text("New tab / Home")},leadingIcon={Icon(Icons.Default.Home,null)},onClick={
        showBrowserMenu=false
        webView?.stopLoading()
        webView?.clearHistory()
        tabStore.update(activeTabId,null,"New tab")
        tabList=tabStore.tabs
        currentUrl=null
        address=""
        pageProgress=0
       })
       DropdownMenuItem(text={Text("New private tab")},leadingIcon={Icon(Icons.Default.VisibilityOff,null)},onClick={
        showBrowserMenu=false
        if(android.os.Build.VERSION.SDK_INT>=28) {
         runCatching{context.startActivity(Intent(context,IncognitoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
          .onFailure{Toast.makeText(context,"Incognito window খোলা যায়নি",Toast.LENGTH_SHORT).show()}
        } else Toast.makeText(context,"এই Android সংস্করণে isolated Incognito সমর্থিত নয়",Toast.LENGTH_LONG).show()
       })
       DropdownMenuItem(text={Text("Save bookmark")},leadingIcon={Icon(Icons.Default.BookmarkBorder,null)},onClick={
        showBrowserMenu=false
        currentUrl?.let{url->
         if(url !in savedSites){savedSites.add(url);prefs.edit().putStringSet("sites",savedSites.toSet()).apply();Toast.makeText(context,"Bookmark saved",Toast.LENGTH_SHORT).show()}
         else Toast.makeText(context,"Already bookmarked",Toast.LENGTH_SHORT).show()
        } ?: Toast.makeText(context,"আগে একটি ওয়েবপেজ খুলুন",Toast.LENGTH_SHORT).show()
       })
       DropdownMenuItem(
        text={Text("Reader mode")},
        leadingIcon={Icon(Icons.Default.MenuBook,null)},
        onClick={
         showBrowserMenu=false
         val page=webView
         if(page==null){
          Toast.makeText(context,"আগে একটি ওয়েবপেজ খুলুন",Toast.LENGTH_SHORT).show()
         }else{
          readerStatus="পৃষ্ঠার লেখা সংগ্রহ হচ্ছে…"
          readerText=""
          readerTitle=""
          showReader=true
          page.evaluateJavascript("(function(){var t=document.title||location.hostname;var b=document.body?document.body.innerText:'';return JSON.stringify({title:t,text:b.slice(0,30000)});})()"){raw->
           runCatching{
            val decoded=org.json.JSONTokener(raw).nextValue() as? String ?: error("No page text")
            val data=org.json.JSONObject(decoded)
            readerTitle=data.optString("title","Reader")
            readerText=data.optString("text","").trim()
            readerStatus=if(readerText.isBlank()) "এই পৃষ্ঠায় পড়ার মতো লেখা পাওয়া যায়নি।" else ""
           }.onFailure{readerStatus="পৃষ্ঠার লেখা পড়া যায়নি।"}
          }
         }
        }
       )
       DropdownMenuItem(text={Text("Share page")},leadingIcon={Icon(Icons.Default.Share,null)},onClick={
        showBrowserMenu=false
        val url=currentUrl
        if(!url.isNullOrBlank()) runCatching{context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Share page"))}.onFailure{Toast.makeText(context,"লিংক শেয়ার করা যাচ্ছে না",Toast.LENGTH_SHORT).show()}
       })
       DropdownMenuItem(text={Text("History")},leadingIcon={Icon(Icons.Default.History,null)},onClick={showBrowserMenu=false;showHistory=true})
        DropdownMenuItem(text={Text("Search engine")},leadingIcon={Icon(Icons.Default.Search,null)},onClick={showBrowserMenu=false;showSearchEnginePicker=true})
       DropdownMenuItem(text={Text("Downloads")},leadingIcon={Icon(Icons.Default.Download,null)},onClick={showBrowserMenu=false;downloadScope.launch{downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}};showDownloads=true}})
        DropdownMenuItem(text={Text("Find media on page")},leadingIcon={Icon(Icons.Default.VideoLibrary,null)},enabled=webView!=null,onClick={showBrowserMenu=false;val activeView=webView;if(activeView==null){detectedMedia=emptyList();showDetectedMedia=true}else{activeView.evaluateJavascript(com.kingdom.browser.downloads.PageMediaDetector.SCRIPT){raw->detectedMedia=com.kingdom.browser.downloads.PageMediaDetector.parseJavascriptResult(raw);showDetectedMedia=true}}})
       DropdownMenuItem(text={Text("Privacy & settings")},leadingIcon={Icon(Icons.Default.Shield,null)},onClick={showBrowserMenu=false;showShield=true})
      }
     }
    }
   }
  }
 }

  }

 if(showSearchEnginePicker) AlertDialog(
  onDismissRequest={showSearchEnginePicker=false},
  title={Text("Choose search engine")},
  text={
   Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
    legacySearchEngines.forEach{engine->
     Row(Modifier.fillMaxWidth().clickable{
      selectedSearchEngineId=engine.id
      prefs.edit().putString("search_engine",engine.id).apply()
     }.padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically){
      RadioButton(selected=selectedSearchEngineId==engine.id,onClick={
       selectedSearchEngineId=engine.id
       prefs.edit().putString("search_engine",engine.id).apply()
      })
      Text(engine.name,color=TextPrimary)
     }
    }
   }
  },
  confirmButton={TextButton(onClick={showSearchEnginePicker=false}){Text("Done")}}
 )

 if(showHistory) AlertDialog(
  onDismissRequest={showHistory=false},
  title={Text("Browsing history")},
  text={
   val screenHeightDp=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
   Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
    if(historyItems.isEmpty())Text("No browsing history yet.",color=Muted)
    else LazyColumn(modifier=Modifier.heightIn(max=(screenHeightDp*0.45f).coerceAtLeast(120f).dp)){
     items(historyItems.toList(),key={it}){url->
      TextButton(onClick={
       showHistory=false
       val target=tabWebViews[activeTabId]
       if(target!=null){target.loadUrl(url);currentUrl=url;address=url}
       else{tabStore.update(activeTabId,url,url);tabList=tabStore.tabs;currentUrl=url;address=url}
      },modifier=Modifier.fillMaxWidth()){
       Text(url,color=TextPrimary,maxLines=2)
      }
     }
    }
   }
  },
  confirmButton={TextButton(onClick={historyItems.clear();prefs.edit().putString("history_v1","[]").apply()}){Text("Clear history")}},
  dismissButton={TextButton(onClick={showHistory=false}){Text("Close")}}
 )
 if(showTabSwitcher) AlertDialog(
  onDismissRequest={showTabSwitcher=false},
  title={Text("Tabs • ${tabList.size}/8")},
  text={
   val screenHeightDp=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
   val tabListMaxHeight=(screenHeightDp * 0.55f).coerceAtLeast(160f).dp
   LazyColumn(
    modifier=Modifier.fillMaxWidth().heightIn(max=tabListMaxHeight),
    verticalArrangement=Arrangement.spacedBy(8.dp)
   ) {
    item {
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
      TextButton(
       onClick={
        showTabSwitcher=false
        if(android.os.Build.VERSION.SDK_INT>=28) {
         runCatching{context.startActivity(Intent(context,IncognitoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
          .onFailure{Toast.makeText(context,"Incognito window খোলা যায়নি",Toast.LENGTH_SHORT).show()}
        } else Toast.makeText(context,"এই Android সংস্করণে isolated Incognito সমর্থিত নয়",Toast.LENGTH_LONG).show()
       },
       modifier=Modifier.weight(1f)
      ) { Text("Incognito",maxLines=1) }
      TextButton(
       onClick={
        val created=tabStore.create()
        if(created==null) Toast.makeText(context,"সর্বোচ্চ ৮টি Tab খোলা যাবে",Toast.LENGTH_SHORT).show()
        else {
         tabList=tabStore.tabs;selectedTabId=created.id;currentUrl=null;address="";webView=null
        }
        showTabSwitcher=false
       },
       modifier=Modifier.weight(1f)
      ) { Icon(Icons.Default.Add,contentDescription=null);Text("New tab",maxLines=1) }
     }
    }
    items(tabList,key={it.id}) { tab ->
     Card(
      modifier=Modifier.fillMaxWidth(),
      colors=CardDefaults.cardColors(
       containerColor=if(tab.id==selectedTabId) Amber.copy(alpha=0.13f) else Panel
      )
     ) {
      Row(
       Modifier.fillMaxWidth().padding(start=10.dp,end=4.dp,top=4.dp,bottom=4.dp),
       verticalAlignment=Alignment.CenterVertically
      ) {
       TextButton(
        onClick={
         tabStore.select(tab.id);selectedTabId=tab.id;tabList=tabStore.tabs
         showTabSwitcher=false
        },
        modifier=Modifier.weight(1f)
       ) {
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)) {
         Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
          if(tab.id==selectedTabId) Icon(Icons.Default.CheckCircle,contentDescription="Active tab",tint=Amber,modifier=Modifier.size(16.dp))
          Text(
           if(tab.title.isBlank()) "New tab" else tab.title,
           maxLines=1,
           overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
           color=TextPrimary
          )
         }
         Text(
          tab.url?: "Blank tab",
          color=Muted,
          style=MaterialTheme.typography.labelSmall,
          maxLines=2,
          overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis
         )
        }
       }
       IconButton(
        onClick={
         val removed=tabStore.close(tab.id)
         if(removed!=null) {BrowserWebViewMemoryManager.unregister(tab.id);tabWebViews.remove(tab.id)?.let { view ->
          runCatching {
           view.stopLoading()
           view.webChromeClient=null
           view.webViewClient=WebViewClient()
           view.removeAllViews()
           (view.parent as? ViewGroup)?.removeView(view)
           view.destroy()
          }
         }}
         tabList=tabStore.tabs
         selectedTabId=tabStore.selected.id
         currentUrl=tabStore.selected.url
         address=tabStore.selected.url.orEmpty()
         webView=tabWebViews[selectedTabId]
        },
        modifier=Modifier.size(40.dp)
       ) { Icon(Icons.Default.Close,contentDescription="Close tab",tint=Muted) }
      }
     }
    }
   }
  },
  confirmButton={TextButton(onClick={showTabSwitcher=false}){Text("Done")}}
 )

 if(showShield)AlertDialog(
  onDismissRequest={showShield=false},
  title={Text("Privacy Shield")},
  text={
   Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
    Text("এই সেশনে $blockedCount টি request ব্লক হয়েছে। Common Adblock rules, exception এবং third-party filtering সমর্থিত; সব EasyList option নয়।")
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
     Text("Light theme")
     Switch(checked=lightTheme,onCheckedChange={
      lightTheme=it
      prefs.edit().putBoolean("light_theme",it).apply()
     })
    }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
     Text("Ad blocking")
     Switch(checked=blockerEnabled,onCheckedChange={
      blockerEnabled=it
      blocker.enabled=it
      prefs.edit().putBoolean("blocker_enabled",it).apply()
     })
    }
    OutlinedTextField(value=customRuleInput,onValueChange={customRuleInput=it},singleLine=true,label={Text("Custom filter rule")},placeholder={Text("||ads.example.com^")})
    Button(onClick={val rule=customRuleInput.trim();if(rule.isNotEmpty() && blocker.addRule(rule)){savedBlockRules.add(rule);prefs.edit().putStringSet("custom_block_rules",savedBlockRules.toSet()).apply();customRuleInput="";Toast.makeText(context,"Rule যোগ হয়েছে",Toast.LENGTH_SHORT).show()}else Toast.makeText(context,"Rule গ্রহণ করা যায়নি",Toast.LENGTH_SHORT).show()}){Text("Rule যোগ করুন")}
    Button(enabled=!filterUpdating,onClick={
     filterScope.launch {
      filterUpdating=true
      filterUpdateStatus="Downloading EasyList + EasyPrivacy…"
      try {
       val result=withContext(Dispatchers.IO){filterRepository.update()}
       val downloadedRules=withContext(Dispatchers.IO){filterRepository.cachedRules()}
       blocker.replaceCustomRules(savedBlockRules + downloadedRules)
       filterUpdateStatus="Updated ${result.downloadedLists} lists; ${result.acceptedRules} raw lines cached"
      } catch(cancelled:kotlinx.coroutines.CancellationException) {
       throw cancelled
      } catch(error:Exception) {
       BrowserCrashDiagnostics.record(context,"filter_list_update_failed",error.message?:error.javaClass.simpleName)
       filterUpdateStatus="Update failed: ${error.message ?: "network error"}"
      } finally { filterUpdating=false }
     }
    }){Text(if(filterUpdating) "Updating…" else "Update filter lists")}
    Text(filterUpdateStatus,color=Muted,style=MaterialTheme.typography.bodySmall)
    Text("Custom rules: ${savedBlockRules.size}",color=Muted,style=MaterialTheme.typography.bodySmall)
     Text("Backup-এ saved websites, theme ও blocker settings থাকবে। Cookies, passwords এবং downloaded files থাকবে না।",color=Muted,style=MaterialTheme.typography.bodySmall)
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
      OutlinedButton(onClick={exportBackupLauncher.launch("Kingdom-Backup.json")},modifier=Modifier.weight(1f)){
       Icon(Icons.Default.FileUpload,contentDescription=null)
       Spacer(Modifier.width(5.dp))
       Text("Export")
      }
      OutlinedButton(onClick={importBackupLauncher.launch(arrayOf("application/json","text/json"))},modifier=Modifier.weight(1f)){
       Icon(Icons.Default.FileDownload,contentDescription=null)
       Spacer(Modifier.width(5.dp))
       Text("Import")
      }
     }
    TextButton(onClick={
     val host=currentUrl?.let{url->runCatching{java.net.URI(url).host?.lowercase()}.getOrNull()}
     if(host.isNullOrBlank()) Toast.makeText(context,"আগে একটি ওয়েবসাইট খুলুন",Toast.LENGTH_SHORT).show()
     else if(blocker.isSiteAllowed(host)) {
      val allowedEntry=allowedSites.firstOrNull{host==it || host.endsWith(".$it")} ?: host
      blocker.disallowSite(allowedEntry);allowedSites.remove(allowedEntry)
      prefs.edit().putStringSet("allowed_sites",allowedSites.toSet()).apply()
      Toast.makeText(context,"এই সাইটে Ad blocking আবার চালু",Toast.LENGTH_SHORT).show()
     } else {
      blocker.allowSite(host);if(host !in allowedSites)allowedSites.add(host)
      prefs.edit().putStringSet("allowed_sites",allowedSites.toSet()).apply()
      Toast.makeText(context,"এই সাইটে Ad blocking বন্ধ",Toast.LENGTH_SHORT).show()
     }
    }){Text(if(currentUrl?.let{url->runCatching{java.net.URI(url).host}.getOrNull()}?.let{blocker.isSiteAllowed(it)}==true) "এই সাইটে Blocker আবার চালু করুন" else "এই ওয়েবসাইটে Blocker বন্ধ করুন")}
    Text("স্থায়ীভাবে অনুমোদিত সাইট: ${allowedSites.size}",color=Muted,style=MaterialTheme.typography.labelSmall)
    TextButton(onClick={showClearDataConfirm=true}){Text("Browsing data মুছুন")}
   }
  },
  confirmButton={TextButton(onClick={showShield=false}){Text("বন্ধ করুন")}}
 )

 if(showReader) AlertDialog(
  onDismissRequest={showReader=false},
  title={Text(if(readerTitle.isBlank())"Reader Mode" else readerTitle,maxLines=2)},
  text={
   val screenHeightDp=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
   Column(Modifier.heightIn(max=(screenHeightDp*0.58f).coerceAtLeast(180f).dp).verticalScroll(rememberScrollState())){
    if(readerStatus.isNotBlank()) Text(readerStatus,color=Muted)
    else Text(readerText,color=TextPrimary,style=MaterialTheme.typography.bodyLarge)
   }
  },
  confirmButton={TextButton(onClick={showReader=false}){Text("বন্ধ করুন")}}
 )

 if(showClearDataConfirm) AlertDialog(
  onDismissRequest={showClearDataConfirm=false},
  title={Text("Browsing data মুছবেন?")},
  text={Text("সব Tab-এর cache, browsing history, cookies, website storage ও form data মুছে যাবে। কিছু ওয়েবসাইট থেকে আপনাকে sign out করা হতে পারে।")},
  confirmButton={TextButton(onClick={
   tabWebViews.values.toList().forEach{view->runCatching{view.stopLoading();view.clearHistory();view.clearCache(true);view.clearFormData()}}
   CookieManager.getInstance().removeAllCookies(null)
   CookieManager.getInstance().flush()
   WebStorage.getInstance().deleteAllData()
   showClearDataConfirm=false;showShield=false
   Toast.makeText(context,"Browsing data মুছে ফেলা হয়েছে",Toast.LENGTH_SHORT).show()
  }){Text("মুছে ফেলুন")}},
  dismissButton={TextButton(onClick={showClearDataConfirm=false}){Text("বাতিল")}}
 )

 if(showDownloads)AlertDialog(
  onDismissRequest={showDownloads=false},
  title={Text("Download Library")},
  text={
   val screenHeightDp=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
   Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
     value=downloadSearch,
     onValueChange={downloadSearch=it},
     modifier=Modifier.fillMaxWidth(),
     singleLine=true,
     label={Text("Search downloads")},
     placeholder={Text("File name or series")}
    )
    val visibleDownloads=downloadItems.filter { item ->
     val query=downloadSearch.trim().lowercase()
     query.isBlank() || item.fileName.lowercase().contains(query) ||
      item.seriesName.orEmpty().lowercase().contains(query) ||
      item.relativeFolder.lowercase().contains(query)
    }
    if(visibleDownloads.isEmpty()) Text(if(downloadItems.isEmpty()) "এখনো কোনো ডাউনলোড নেই।" else "কোনো মিল পাওয়া যায়নি।")
    else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.heightIn(max=(screenHeightDp*0.40f).coerceAtLeast(140f).dp)){
    items(visibleDownloads, key={it.id}){item->
     Card(colors=CardDefaults.cardColors(containerColor=Panel)){
      Column(Modifier.fillMaxWidth().padding(10.dp)){
       if (!item.artworkUrl.isNullOrBlank()) ArtworkThumbnail(item.artworkUrl,artworkCache)
       Text(item.fileName,color=TextPrimary,maxLines=2)
       Text(item.seriesName?.let{series->"$series • "+(item.season?.let{"Season $it • "}?: "")+(item.episode?.let{"Episode $it"}?:"")} ?: "সাধারণ ফাইল",color=Amber,style=MaterialTheme.typography.labelSmall)
       Text(item.relativeFolder,color=Muted,style=MaterialTheme.typography.labelSmall)
       TextButton(onClick={
        editingDownload=item
        editSeries=item.seriesName.orEmpty()
        editSeason=item.season?.toString().orEmpty()
        editEpisode=item.episode?.toString().orEmpty()
        metadataCandidates=emptyList()
        selectedMetadataCandidate=null
        metadataStatus=""
       }){Text("Edit media info")}
       val status=downloadStatuses[item.downloadManagerId]
       Text(status?.let{it.label+(it.percent?.let{" • "+it+"%"}?:"")}?:"Checking status…",color=if(status?.successful==true) Color(0xFF7BD88F) else Muted,style=MaterialTheme.typography.labelSmall)
       if(status?.percent!=null && status.active) LinearProgressIndicator(progress={status.percent/100f},modifier=Modifier.fillMaxWidth())
       if(status?.active==true) TextButton(onClick={
        runCatching{
         val manager=context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
         val removed=manager.remove(item.downloadManagerId)
         downloadScope.launch {
          if(removed>0) {
           val deleted=runDownloadOperation(context,"downloads_library_delete_failed",0){withContext(Dispatchers.IO){downloadStore.delete(item.id)}}
           if(deleted<=0) Toast.makeText(context,"ডাউনলোড বাতিল হয়েছে, কিন্তু লাইব্রেরির তথ্য মুছতে পারেনি",Toast.LENGTH_LONG).show()
           else Toast.makeText(context,"ডাউনলোড বাতিল করা হয়েছে",Toast.LENGTH_SHORT).show()
          } else {
           // The item may have completed between the last status poll and this tap.
           Toast.makeText(context,"ডাউনলোডটি ইতিমধ্যে শেষ বা সরানো হয়েছে; তালিকা আপডেট করা হচ্ছে",Toast.LENGTH_LONG).show()
          }
          downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
         }
        }.onFailure{Toast.makeText(context,"ডাউনলোড বাতিল করা যায়নি",Toast.LENGTH_SHORT).show()}
       }){Text("Cancel")}
       if(status?.successful==true) {
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
         TextButton(onClick={
          runCatching{
           val uri=(context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(item.downloadManagerId)
            ?: throw IllegalStateException("File URI unavailable")
           val intent=Intent(Intent.ACTION_VIEW).setDataAndType(uri,item.mimeType?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
           context.startActivity(intent)
          }.onFailure{Toast.makeText(context,"ফাইলটি খোলা যাচ্ছে না",Toast.LENGTH_SHORT).show()}
         }){Text("Open")}
         TextButton(onClick={
          runCatching{
           val uri=(context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(item.downloadManagerId)
            ?: throw IllegalStateException("File URI unavailable")
           val intent=Intent(Intent.ACTION_SEND).setType(item.mimeType?: "*/*").putExtra(Intent.EXTRA_STREAM,uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
           context.startActivity(Intent.createChooser(intent,"Share download"))
          }.onFailure{Toast.makeText(context,"শেয়ার করা যাচ্ছে না",Toast.LENGTH_SHORT).show()}
         }){Text("Share")}
        }
       }
       if(status?.label=="Failed" && !item.sourceUrl.isNullOrBlank()) TextButton(onClick={
        runCatching{
         val retryUrl=item.sourceUrl
         require(BrowserNavigationPolicy.isSafeDownloadUrl(retryUrl)) { "Unsafe or unsupported retry URL" }
         val request=DownloadManager.Request(Uri.parse(retryUrl))
          .setMimeType(item.mimeType)
          .addRequestHeader("User-Agent",WebSettings.getDefaultUserAgent(context))
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
          .setTitle(item.fileName)
          .setDescription("Kingdom download retry")
          .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,item.relativeFolder+"/"+item.fileName)
         CookieManager.getInstance().getCookie(retryUrl)?.takeIf{it.isNotBlank()}?.let{request.addRequestHeader("Cookie",it)}
         val manager=context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
         val newId=manager.enqueue(request)
         downloadScope.launch {
          val updated=runDownloadOperation(context,"downloads_library_retry_update_failed",0){withContext(Dispatchers.IO){downloadStore.replaceDownloadManagerId(item.id,newId)}}
          if(updated<=0) {
           runCatching { manager.remove(newId) }.onFailure { error ->
            BrowserCrashDiagnostics.record(context,"downloads_retry_cleanup_failed",error.message?:error.javaClass.simpleName)
           }
           Toast.makeText(context,"Retry লাইব্রেরিতে সংরক্ষণ করা যায়নি",Toast.LENGTH_SHORT).show()
          } else {
           downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
           Toast.makeText(context,"আবার ডাউনলোড শুরু হয়েছে",Toast.LENGTH_SHORT).show()
          }
         }
        }.onFailure{Toast.makeText(context,"আবার ডাউনলোড শুরু করা যায়নি",Toast.LENGTH_SHORT).show()}
       }){Text("Retry")}
      }
     }
    }
    }
   }
  },
  confirmButton={TextButton(onClick={downloadScope.launch{downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}}}){Text("Refresh")}},
  dismissButton={TextButton(onClick={showDownloads=false}){Text("Close")}}
 )

 
  if(showDetectedMedia) AlertDialog(
   onDismissRequest={showDetectedMedia=false},
   title={Text("Media found on this page")},
   text={
    Column(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())){
     if(detectedMedia.isEmpty()) Text("কোনো সরাসরি ডাউনলোডযোগ্য মিডিয়া পাওয়া যায়নি। HLS/DASH, blob বা সুরক্ষিত স্ট্রিম এখানে সরাসরি ডাউনলোড হিসেবে দেখানো হয় না।",color=Muted)
     detectedMedia.forEach { media ->
      Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(14.dp)) {
       Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(media.title,color=TextPrimary,style=MaterialTheme.typography.titleSmall,maxLines=2)
        Text(media.kind+(media.mimeType?.let{" • "+it}.orEmpty()),color=Muted,style=MaterialTheme.typography.labelSmall)
        Text(media.url,color=Muted,style=MaterialTheme.typography.bodySmall,maxLines=2)
        TextButton(onClick={
         val mediaUrl=media.url
         val sourcePage=currentUrl
         val ua=webView?.settings?.userAgentString.orEmpty()
         downloadScope.launch {
          val queued=runDownloadOperation(context,"page_media_download_failed",false) {
           withContext(Dispatchers.IO) {
            require(BrowserNavigationPolicy.isSafeDownloadUrl(mediaUrl)){"Unsafe media URL"}
            val manager=context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val suggested=android.webkit.URLUtil.guessFileName(mediaUrl,null,media.mimeType)
            val plan=com.kingdom.browser.downloads.DownloadOrganizer.plan(suggested)
            val request=DownloadManager.Request(Uri.parse(mediaUrl)).setMimeType(media.mimeType)
             .addRequestHeader("User-Agent",ua)
            sourcePage?.takeIf{BrowserNavigationPolicy.isSafeDownloadUrl(it)}?.let{request.addRequestHeader("Referer",it)}
            CookieManager.getInstance().getCookie(mediaUrl)?.takeIf{it.isNotBlank()}?.let{request.addRequestHeader("Cookie",it)}
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
             .setTitle(plan.fileName).setDescription("Kingdom media download")
             .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,plan.relativeFolder+"/"+plan.fileName)
            val dmId=manager.enqueue(request)
            val stored=downloadStore.insert(dmId,plan.fileName,media.mimeType,mediaUrl,plan.seriesName,plan.episode?.season,plan.episode?.episode,plan.relativeFolder)
            if(stored<0L){manager.remove(dmId);false}else true
           }
          }
          if(queued){
           downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
           Toast.makeText(context,"ডাউনলোড শুরু হয়েছে",Toast.LENGTH_SHORT).show()
           showDetectedMedia=false
          } else Toast.makeText(context,"এই মিডিয়া ডাউনলোড করা যায়নি",Toast.LENGTH_SHORT).show()
         }
        }) { Text("Download") }
       }
      }
     }
    }
   },
   confirmButton={TextButton(onClick={showDetectedMedia=false}){Text("Close")}}
  )

if(editingDownload!=null) {
  val item=editingDownload!!
  AlertDialog(
   onDismissRequest={editingDownload=null},
   title={Text("Edit media information")},
   text={
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
     Text("Original file: "+item.fileName,color=Muted,style=MaterialTheme.typography.labelSmall)
     OutlinedTextField(value=editSeries,onValueChange={editSeries=it.take(100);selectedMetadataCandidate=null},label={Text("Series / Anime title")},singleLine=true)
     OutlinedTextField(value=editSeason,onValueChange={editSeason=it.filter(Char::isDigit).take(2)},label={Text("Season (optional)")},singleLine=true)
     OutlinedTextField(value=editEpisode,onValueChange={editEpisode=it.filter(Char::isDigit).take(3)},label={Text("Episode (optional)")},singleLine=true)
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
      TextButton(enabled=!metadataLoading,onClick={
       val query=editSeries.trim().ifBlank{com.kingdom.browser.downloads.MediaFilenameAnalyzer.analyze(item.fileName).probableTitle}
       metadataLoading=true
       metadataStatus="AniList-এ খোঁজা হচ্ছে…"
       metadataCandidates=emptyList()
       metadataScope.launch {
        try {
         val result=metadataRepository.search(query,com.kingdom.browser.downloads.MediaSearchKind.ANIME)
         val analysis=com.kingdom.browser.downloads.MediaFilenameAnalyzer.analyze(item.fileName)
         metadataCandidates=com.kingdom.browser.downloads.MetadataCandidateMatcher.rank(analysis,result.candidates)
         metadataStatus=if(result.candidates.isEmpty()) "কোনো ফল পাওয়া যায়নি। "+result.warnings.joinToString() else "ফলাফল বেছে নাও — এটি শুধু প্রস্তাব, নিশ্চিত পরিচয় নয়।"
        } catch(cancelled:kotlinx.coroutines.CancellationException) {
         throw cancelled
        } catch(e:Exception) {
         BrowserCrashDiagnostics.record(context,"downloads_metadata_search_failed",e.message?:e.javaClass.simpleName)
         metadataStatus="খোঁজা যায়নি: "+(e.message?: "Network error")
        } finally { metadataLoading=false }
       }
      }){Text("Search Anime")}
      TextButton(enabled=!metadataLoading,onClick={
       val query=editSeries.trim().ifBlank{com.kingdom.browser.downloads.MediaFilenameAnalyzer.analyze(item.fileName).probableTitle}
       metadataLoading=true
       metadataStatus="TVmaze-এ খোঁজা হচ্ছে…"
       metadataCandidates=emptyList()
       metadataScope.launch {
        try {
         val result=metadataRepository.search(query,com.kingdom.browser.downloads.MediaSearchKind.TV_SERIES)
         val analysis=com.kingdom.browser.downloads.MediaFilenameAnalyzer.analyze(item.fileName)
         metadataCandidates=com.kingdom.browser.downloads.MetadataCandidateMatcher.rank(analysis,result.candidates)
         metadataStatus=if(result.candidates.isEmpty()) "কোনো ফল পাওয়া যায়নি। "+result.warnings.joinToString() else "ফলাফল বেছে নাও — এটি শুধু প্রস্তাব, নিশ্চিত পরিচয় নয়।"
        } catch(cancelled:kotlinx.coroutines.CancellationException) {
         throw cancelled
        } catch(e:Exception) {
         BrowserCrashDiagnostics.record(context,"downloads_metadata_search_failed",e.message?:e.javaClass.simpleName)
         metadataStatus="খোঁজা যায়নি: "+(e.message?: "Network error")
        } finally { metadataLoading=false }
       }
      }){Text("Search TV")}
     }
     if(metadataLoading) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
     if(metadataStatus.isNotBlank()) Text(metadataStatus,color=Muted,style=MaterialTheme.typography.bodySmall)
     if(metadataCandidates.isNotEmpty()) LazyColumn(modifier=Modifier.heightIn(max=180.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
      items(metadataCandidates) { ranked ->
       TextButton(onClick={
        editSeries=ranked.candidate.canonicalTitle
        selectedMetadataCandidate=ranked.candidate
        metadataStatus="শিরোনাম নির্বাচন করা হয়েছে। Save চাপলে লাইব্রেরিতে রাখা হবে।"
        metadataCandidates=emptyList()
       },modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
         Text(ranked.candidate.canonicalTitle,maxLines=2)
         Text(ranked.candidate.provider.name+" • "+ranked.confidence.name+" • "+ranked.score+"%",color=Muted,style=MaterialTheme.typography.labelSmall)
        }
       }
      }
     }
     Text(if(selectedMetadataCandidate!=null) "নির্বাচিত provider ID ও artwork reference Save-এর সঙ্গে সংরক্ষিত হবে।" else "এটি লাইব্রেরির সাজানোর তথ্য বদলাবে; আসল ফাইলের নাম বা ফোল্ডার সরাবে না।",color=Muted,style=MaterialTheme.typography.bodySmall)
    }
   },
   confirmButton={
    TextButton(onClick={
     val season=editSeason.toIntOrNull()
     val episode=editEpisode.toIntOrNull()
     val series=editSeries.trim().ifBlank{null}
     if ((editSeason.isNotBlank() && (season==null || season<1)) ||
         (editEpisode.isNotBlank() && (episode==null || episode<1)) ||
         (series==null && (season!=null || episode!=null))) {
      Toast.makeText(context,"Season/Episode দিতে হলে Series title দিন এবং সংখ্যা ১ বা বেশি হতে হবে",Toast.LENGTH_LONG).show()
      return@TextButton
     }
     val folder=if(series==null) com.kingdom.browser.downloads.DownloadOrganizer.ordinaryFolder()
      else com.kingdom.browser.downloads.DownloadOrganizer.seriesFolder(series,season)
     metadataScope.launch {
      val updated=runDownloadOperation(context,"downloads_library_metadata_update_failed",0) {
       withContext(Dispatchers.IO) {
        downloadStore.updateMediaMetadata(item.id,series,season,episode,folder,selectedMetadataCandidate)
       }
      }
      if(updated>0) {
       downloadItems=runDownloadOperation(context,"downloads_library_read_failed",emptyList()){withContext(Dispatchers.IO){downloadStore.all()}}
       Toast.makeText(context,"তথ্য সংরক্ষণ হয়েছে",Toast.LENGTH_SHORT).show()
       editingDownload=null
      } else {
       metadataStatus="তথ্য সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন; আপনার লেখা তথ্য রাখা হয়েছে।"
       Toast.makeText(context,"তথ্য সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন",Toast.LENGTH_SHORT).show()
      }
     }
    }){Text("Save")}
   },
   dismissButton={TextButton(onClick={editingDownload=null}){Text("Cancel")}}
  )
 }

}

private fun resolveAddressOrSearch(
 value:String,
 searchEngineId:String,
 engines:List<LegacySearchEngine>
):String? {
 val normalized=UrlValidator.normalize(value)
 if(normalized!=null)return normalized
 val query=value.trim()
 if(query.isBlank())return null
 val engine=engines.firstOrNull{it.id==searchEngineId}
  ?: engines.firstOrNull{it.id=="google"}
  ?: return null
 return engine.searchUrl(query)
}

private fun openAddress(
 context:Context,
 value:String,
 view:WebView?,
 searchEngineId:String,
 engines:List<LegacySearchEngine>
){
 val url=resolveAddressOrSearch(value,searchEngineId,engines)?:return
 view?.loadUrl(url)
}


@Composable
private fun ArtworkThumbnail(
 url:String?,
 cache:com.kingdom.browser.downloads.ArtworkCache
) {
 var bitmap by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
 LaunchedEffect(url) {
  bitmap=withContext(Dispatchers.IO) {
   val file=cache.get(url) ?: return@withContext null
   runCatching {
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeFile(file.absolutePath,bounds)
    val maxSide=maxOf(bounds.outWidth,bounds.outHeight)
    var sample=1
    while(maxSide>0 && maxSide/sample>720 && sample<64) sample*=2
    BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})
     ?.asImageBitmap()
   }.getOrNull()
  }
 }
 if(bitmap!=null) {
  Image(bitmap=bitmap!!,contentDescription="Series artwork",
   modifier=Modifier.fillMaxWidth().heightIn(max=180.dp),
   contentScale=ContentScale.Crop)
 }
}


@Composable
private fun HomeScreen(
 address:String,
 onAddressChange:(String)->Unit,
 savedSites:List<String>,
 legacyShortcuts:List<LegacyBrowserShortcut>,
 siteIcons:Map<String,android.graphics.Bitmap>,
 blockerEnabled:Boolean,
 onPrivacyClick:()->Unit,
 pageError:String?,
 onRetryFailedPage:()->Unit,
 onOpen:(String)->Unit
){
 Column(Modifier.fillMaxSize().background(Ink).padding(horizontal=18.dp).imePadding()) {
  Spacer(Modifier.height(18.dp))
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
   Surface(shape=RoundedCornerShape(16.dp),color=Panel,modifier=Modifier.size(46.dp)) {
    Box(contentAlignment=Alignment.Center) {
     Icon(Icons.Default.Shield,contentDescription=null,tint=Amber,modifier=Modifier.size(27.dp))
    }
   }
   Spacer(Modifier.width(12.dp))
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(1.dp)) {
    Text("Kingdom",style=MaterialTheme.typography.headlineSmall,color=TextPrimary)
    Text("A calmer way to explore the web",color=Muted,style=MaterialTheme.typography.labelSmall)
   }
   Surface(shape=RoundedCornerShape(50),color=Panel,modifier=Modifier.clickable(role=Role.Button,onClick=onPrivacyClick)) {
    Row(Modifier.padding(horizontal=11.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
     Icon(Icons.Default.Shield,contentDescription=null,tint=if(blockerEnabled)Color(0xFF63C98B) else Muted,modifier=Modifier.size(16.dp))
     Text("Privacy",color=TextPrimary,style=MaterialTheme.typography.labelMedium)
    }
   }
  }
  Spacer(Modifier.height(24.dp))
  Text("What would you like to find?",color=TextPrimary,style=MaterialTheme.typography.titleMedium)
  Spacer(Modifier.height(10.dp))
  OutlinedTextField(
   value=address,onValueChange=onAddressChange,modifier=Modifier.fillMaxWidth(),
   singleLine=true,shape=RoundedCornerShape(22.dp),
   placeholder={Text("Search or enter website address")},
   leadingIcon={Icon(Icons.Default.Search,contentDescription="Search",tint=Muted)},
   trailingIcon={IconButton(onClick={onOpen(address)}){Icon(Icons.Default.ArrowForward,contentDescription="Go",tint=Amber)}},
   keyboardOptions=KeyboardOptions(imeAction=ImeAction.Go),
   keyboardActions=KeyboardActions(onGo={onOpen(address)}),
   colors=OutlinedTextFieldDefaults.colors(
    focusedBorderColor=Amber,unfocusedBorderColor=Muted.copy(alpha=0.35f),
    focusedContainerColor=Panel,unfocusedContainerColor=Panel
   )
  )
  Spacer(Modifier.height(16.dp))
  Card(
   Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onPrivacyClick),
   colors=CardDefaults.cardColors(containerColor=Panel),
   shape=RoundedCornerShape(20.dp)
  ) {
   Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
    Surface(shape=RoundedCornerShape(13.dp),color=Ink,modifier=Modifier.size(42.dp)) {
     Box(contentAlignment=Alignment.Center) {
      Icon(Icons.Default.Shield,contentDescription=null,tint=Amber,modifier=Modifier.size(23.dp))
     }
    }
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
     Text("Privacy protection",color=TextPrimary,style=MaterialTheme.typography.titleSmall)
     Text(if(blockerEnabled) "Ads and trackers are being blocked" else "Ad and tracker blocking is paused",color=Muted,style=MaterialTheme.typography.bodySmall)
    }
    Surface(shape=RoundedCornerShape(50),color=if(blockerEnabled)Color(0xFF173B32) else Ink) {
     Text(if(blockerEnabled)"ON" else "OFF",modifier=Modifier.padding(horizontal=10.dp,vertical=5.dp),color=if(blockerEnabled)Color(0xFF83E0B1) else Muted,style=MaterialTheme.typography.labelSmall)
    }
   }
  }
  pageError?.let{message->
   Spacer(Modifier.height(12.dp))
   Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(16.dp)){
    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
     Text("Page stopped unexpectedly",color=TextPrimary,style=MaterialTheme.typography.titleSmall)
     Text(message,color=Muted,style=MaterialTheme.typography.bodySmall)
     Button(onClick=onRetryFailedPage){Text("Retry page")}
    }
   }
  }
  Spacer(Modifier.height(22.dp))
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
   Text("Your shortcuts",color=TextPrimary,style=MaterialTheme.typography.titleMedium)
   Text("${savedSites.size + legacyShortcuts.size} available",color=Muted,style=MaterialTheme.typography.labelSmall)
  }
  Spacer(Modifier.height(10.dp))
  if(savedSites.isEmpty() && legacyShortcuts.isEmpty()) {
   Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(18.dp)) {
    Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
     Surface(shape=RoundedCornerShape(14.dp),color=Ink,modifier=Modifier.size(46.dp)) {
      Box(contentAlignment=Alignment.Center){Icon(Icons.Default.Language,contentDescription=null,tint=Amber,modifier=Modifier.size(24.dp))}
     }
     Spacer(Modifier.width(12.dp))
     Column {
      Text("Your favourite sites live here",color=TextPrimary,style=MaterialTheme.typography.titleSmall)
      Text("Open a website and tap Save to add a shortcut.",color=Muted,style=MaterialTheme.typography.bodySmall)
     }
    }
   }
  } else {
   LazyVerticalGrid(
    columns=GridCells.Fixed(4),
    horizontalArrangement=Arrangement.spacedBy(9.dp),
    verticalArrangement=Arrangement.spacedBy(10.dp),
    modifier=Modifier.weight(1f)
   ) {
    items(legacyShortcuts, key={"legacy-"+it.url}) { shortcut ->
     Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.fillMaxWidth().clickable(role=Role.Button){onOpen(shortcut.url)}.padding(vertical=5.dp)) {
      Surface(shape=RoundedCornerShape(17.dp),color=Panel,modifier=Modifier.size(54.dp)) {
       Box(contentAlignment=Alignment.Center){Text(shortcut.title.take(1).uppercase(),color=Amber,style=MaterialTheme.typography.titleLarge)}
      }
      Spacer(Modifier.height(6.dp))
      Text(shortcut.title,color=TextPrimary,maxLines=1,style=MaterialTheme.typography.labelSmall)
     }
    }
    items(savedSites, key={"saved-"+it}) { site ->
     Column(
      horizontalAlignment=Alignment.CenterHorizontally,
      modifier=Modifier.fillMaxWidth().clickable(role=Role.Button){onOpen(site)}.padding(vertical=5.dp)
     ) {
      Surface(shape=RoundedCornerShape(17.dp),color=Panel,modifier=Modifier.size(54.dp)) {
       Box(contentAlignment=Alignment.Center) {
        siteIcons[site]?.let{Image(bitmap=it.asImageBitmap(),contentDescription=null,modifier=Modifier.size(30.dp),contentScale=ContentScale.Fit)}
         ?: Icon(Icons.Default.Language,contentDescription=null,tint=Amber,modifier=Modifier.size(26.dp))
       }
      }
      Spacer(Modifier.height(6.dp))
      Text(site.removePrefix("https://").removePrefix("http://").removePrefix("www.").take(13),color=TextPrimary,maxLines=1,style=MaterialTheme.typography.labelSmall)
     }
    }
   }
  }
 }
}
@Composable
private fun BrowserBottomAction(
 label:String,
 icon:ImageVector,
 enabled:Boolean=true,
 modifier:Modifier=Modifier,
 onClick:()->Unit
){
 Column(
  modifier=modifier.heightIn(min=48.dp).clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(horizontal=2.dp,vertical=3.dp),
  horizontalAlignment=Alignment.CenterHorizontally,
  verticalArrangement=Arrangement.Center
 ){
  Icon(icon,contentDescription=label,tint=if(enabled)TextPrimary else Muted,modifier=Modifier.size(21.dp))
  Text(label,color=if(enabled)TextPrimary else Muted,style=MaterialTheme.typography.labelSmall,maxLines=1)
 }
}

@Composable
private fun NavAction(label:String,icon:ImageVector,onClick:()->Unit){
 Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).clickable(role=Role.Button,onClick=onClick).padding(horizontal=5.dp,vertical=4.dp)){
  Icon(icon,contentDescription=label,tint=Amber)
  Text(label,color=Muted,style=MaterialTheme.typography.labelSmall)
 }
}
