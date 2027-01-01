package com.aburas.musify

import android.app.DownloadManager
import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.AssetDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.delay
import org.json.JSONObject

private val QuranFont = FontFamily(Font(R.font.noto_kufi_arabic))
private val T = Typography()
private val QuranTypography = Typography(
 displayLarge=T.displayLarge.copy(fontFamily=QuranFont),displayMedium=T.displayMedium.copy(fontFamily=QuranFont),displaySmall=T.displaySmall.copy(fontFamily=QuranFont),
 headlineLarge=T.headlineLarge.copy(fontFamily=QuranFont),headlineMedium=T.headlineMedium.copy(fontFamily=QuranFont),headlineSmall=T.headlineSmall.copy(fontFamily=QuranFont),
 titleLarge=T.titleLarge.copy(fontFamily=QuranFont),titleMedium=T.titleMedium.copy(fontFamily=QuranFont),titleSmall=T.titleSmall.copy(fontFamily=QuranFont),
 bodyLarge=T.bodyLarge.copy(fontFamily=QuranFont),bodyMedium=T.bodyMedium.copy(fontFamily=QuranFont),bodySmall=T.bodySmall.copy(fontFamily=QuranFont),
 labelLarge=T.labelLarge.copy(fontFamily=QuranFont),labelMedium=T.labelMedium.copy(fontFamily=QuranFont),labelSmall=T.labelSmall.copy(fontFamily=QuranFont))
private val Light = lightColorScheme(primary=Color(0xFF176B4D),background=Color.White,surface=Color.White,onSurface=Color(0xFF18211C))
private val Dark = darkColorScheme(primary=Color(0xFF73C6A2),background=Color(0xFF101512),surface=Color(0xFF19211C),onSurface=Color(0xFFEAF2ED))
private data class Surah(val id:String,val number:Int,val name:String,val reader:String,val url:String) {
 val fileName:String get() = "%03d - %s - %s.mp3".format(number,name,reader)
}
private fun loadSurahs(c:Context):List<Surah> = try {
 val a=JSONObject(c.assets.open("quran_catalog.json").bufferedReader().use { it.readText() }).optJSONArray("surahs") ?: org.json.JSONArray()
 (0 until a.length()).mapNotNull { i -> val o=a.optJSONObject(i) ?: return@mapNotNull null
 val u=o.optString("url"); if(u.isBlank()) null else Surah(o.optString("id",o.optInt("number").toString()),o.optInt("number"),o.optString("name"),o.optString("reader","إسلام صبحي"),u) }
} catch (_:Exception) { emptyList() }

class MainActivity:ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); setContent { QuranApp() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun QuranApp() {
 val c= LocalContext.current
 val p= remember { c.getSharedPreferences("quran_preferences",Context.MODE_PRIVATE) }
 val surahs= remember { loadSurahs(c) }
 var dark by remember { mutableStateOf(p.getBoolean("dark_mode",false)) }
 var tab by remember { mutableIntStateOf(0) }
 var search by remember { mutableStateOf("") }
 var favorites by remember { mutableStateOf(p.getStringSet("favorites",emptySet())?.toSet() ?: emptySet()) }
 var current by remember { mutableStateOf<Surah?>(null) }
 var player by remember { mutableStateOf<MediaController?>(null) }
 var playing by remember { mutableStateOf(false) }
 var pos by remember { mutableLongStateOf(p.getLong("last_position",0L)) }
 var dur by remember { mutableLongStateOf(0L) }
 var playerExpanded by remember { mutableStateOf(false) }
 var settings by remember { mutableStateOf(false) }
 var downloaded by remember { mutableStateOf(downloadedIds(c)) }
 val future= remember { MediaController.Builder(c,SessionToken(c,android.content.ComponentName(c,PlaybackService::class.java))).buildAsync() }
 DisposableEffect(future) {
  val cb=object:com.google.common.util.concurrent.FutureCallback<MediaController> {
   override fun onSuccess(v:MediaController?) { player=v; v?.addListener(object:Player.Listener {
    override fun onIsPlayingChanged(value:Boolean) { playing=value }
    override fun onMediaItemTransition(item:MediaItem?,reason:Int) { current=surahs.firstOrNull { it.id==item?.mediaId }; current?.let { p.edit().putString("last_surah",it.id).apply() } }
   }); current=surahs.firstOrNull { it.id==p.getString("last_surah",null) } }
   override fun onFailure(t:Throwable) {}
  }
  Futures.addCallback(future,cb,ContextCompat.getMainExecutor(c))
  onDispose { player?.release(); MediaController.releaseFuture(future) }
 }
 LaunchedEffect(player) { val x=player ?: return@LaunchedEffect; while(true) { pos=x.currentPosition.coerceAtLeast(0); dur=x.duration.coerceAtLeast(0); playing=x.isPlaying; if(current!=null && pos>0) p.edit().putLong("last_position",pos).apply(); delay(650) } }
 LaunchedEffect(Unit) { while(true) { downloaded=downloadedIds(c); delay(1800) } }
 fun play(s:Surah,resume:Boolean=false) {
  val x=player ?: return; current=s
  val mediaUri = if (s.url.startsWith("http://") || s.url.startsWith("https://") || s.url.startsWith("content://") || s.url.startsWith("file://")) Uri.parse(s.url) else Uri.parse("asset:///" + s.url.trimStart('/'))
  val item = MediaItem.Builder().setMediaId(s.id).setUri(mediaUri).setMediaMetadata(MediaMetadata.Builder().setTitle(s.name).setArtist(s.reader).build()).build()
  if (mediaUri.scheme == "asset") {
   val factory = DataSource.Factory { AssetDataSource(c) }
   x.setMediaSource(ProgressiveMediaSource.Factory(factory).createMediaSource(item))
  } else x.setMediaItem(item)
  x.prepare(); if(resume) x.seekTo(p.getLong("last_position",0L)); x.play()
  p.edit().putString("last_surah",s.id).apply(); playerExpanded=false
 }
 fun favorite(s:Surah) { favorites=if(s.id in favorites) favorites-s.id else favorites+s.id; p.edit().putStringSet("favorites",favorites).apply() }
 fun download(s:Surah) {
  if(s.id in downloaded) return
  try {
   if (s.url.startsWith("http://") || s.url.startsWith("https://")) {
    val req=DownloadManager.Request(Uri.parse(s.url)).setTitle(s.fileName).setDescription("القرآن الكريم بصوت "+s.reader)
     .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
     .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"القرآن الكريم بصوت "+s.reader+"/"+s.fileName)
    val id=(c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
    p.edit().putLong("download_"+s.id,id).apply()
   } else {
    val path=s.url.removePrefix("assets/").trimStart('/')
    if (Build.VERSION.SDK_INT >= 29) {
     val values=ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME,s.fileName)
      put(MediaStore.Downloads.MIME_TYPE,"audio/mpeg")
      put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/القرآن الكريم بصوت "+s.reader)
      put(MediaStore.Downloads.IS_PENDING,1)
     }
     val uri=c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values) ?: return
     c.contentResolver.openOutputStream(uri)?.use { out -> c.assets.open(path).use { input -> input.copyTo(out) } }
     values.clear(); values.put(MediaStore.Downloads.IS_PENDING,0); c.contentResolver.update(uri,values,null,null)
     val ids=p.getStringSet("downloaded_local_ids",emptySet())?.toMutableSet() ?: mutableSetOf()
     ids.add(s.id); p.edit().putStringSet("downloaded_local_ids",ids).apply()
    } else {
     val dir=java.io.File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"القرآن الكريم بصوت "+s.reader).apply { mkdirs() }
     c.assets.open(path).use { input -> java.io.File(dir,s.fileName).outputStream().use { input.copyTo(it) } }
     val ids=p.getStringSet("downloaded_local_ids",emptySet())?.toMutableSet() ?: mutableSetOf()
     ids.add(s.id); p.edit().putStringSet("downloaded_local_ids",ids).apply()
    }
    downloaded=downloadedIds(c)
   }
  } catch (_:Exception) {}
 }
 MaterialTheme(colorScheme=if(dark) Dark else Light,typography=QuranTypography) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
   Scaffold(containerColor=MaterialTheme.colorScheme.background,
    topBar={ TopAppBar(title={ Column { Text("القرآن الكريم",fontWeight=FontWeight.Bold,fontSize=18.sp); Text("بصوت الشيخ إسلام صبحي",fontSize=10.sp,color=MaterialTheme.colorScheme.primary) } },
     actions={ IconButton(onClick={settings=true}) { Icon(Icons.Default.Settings,"الإعدادات") } },
     colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background)) },
    bottomBar={ Column {
     if (current != null) {
      Card(Modifier.fillMaxWidth().padding(horizontal=10.dp, vertical=4.dp), shape=RoundedCornerShape(15.dp),
       colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)) {
       Column(Modifier.fillMaxWidth().clickable { playerExpanded=!playerExpanded }.padding(horizontal=12.dp, vertical=8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
         Icon(Icons.Default.MenuBook,null,tint=MaterialTheme.colorScheme.primary)
         Column(Modifier.weight(1f).padding(horizontal=9.dp)) {
          Text("سورة "+current?.name.orEmpty(),fontWeight=FontWeight.SemiBold,fontSize=12.sp)
          Text("إسلام صبحي",fontSize=10.sp,color=MaterialTheme.colorScheme.primary)
         }
         IconButton(onClick={ if(playing) player?.pause() else player?.play() }) {
          Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,null)
         }
         IconButton(onClick={ player?.seekTo(0); player?.play() }) { Icon(Icons.Default.Replay,null) }
        }
        if (playerExpanded) {
         Slider(value=if(dur>0) pos.toFloat().coerceIn(0f,dur.toFloat()) else 0f,
          onValueChange={pos=it.toLong()},onValueChangeFinished={player?.seekTo(pos)},
          valueRange=0f..dur.coerceAtLeast(1).toFloat())
         Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
          Text(clock(pos),fontSize=10.sp); Text(clock(dur),fontSize=10.sp)
         }
        }
       }
      }
     }
     NavigationBar(containerColor=MaterialTheme.colorScheme.surface) {
      NavigationBarItem(selected=tab==0,onClick={tab=0},icon={Icon(Icons.Default.Home,null)},label={Text("الرئيسية")})
      NavigationBarItem(selected=tab==1,onClick={tab=1},icon={Icon(Icons.Default.Favorite,null)},label={Text("المفضلة")})
     }
    } }) { pad ->
    Column(Modifier.fillMaxSize().padding(pad).padding(horizontal=13.dp)) {
     if(tab==0) Card(Modifier.fillMaxWidth().padding(top=5.dp),shape=RoundedCornerShape(16.dp),
      colors=CardDefaults.cardColors(containerColor=if(dark) Color(0xFF20392D) else Color(0xFFF2F8F4))) {
      Column(Modifier.padding(14.dp)) {
       Text("وَرَتِّلِ الْقُرْآنَ تَرْتِيلًا",fontWeight=FontWeight.Bold,fontSize=18.sp,color=MaterialTheme.colorScheme.primary)
       Text("تلاوات قرآنية بصوت الشيخ إسلام صبحي",fontSize=11.sp)
       current?.let { TextButton(onClick={play(it,true)}) { Icon(Icons.Default.PlayArrow,null); Text("متابعة سورة "+it.name) } }
      }
     }
     Spacer(Modifier.height(9.dp))
     OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth(),singleLine=true,
      placeholder={Text("البحث عن سورة")},leadingIcon={Icon(Icons.Default.Search,null)},shape=RoundedCornerShape(12.dp))
     Text(if(tab==0) "السور" else "السور المفضلة",fontWeight=FontWeight.Bold,fontSize=15.sp,modifier=Modifier.padding(vertical=8.dp))
     val list=(if(tab==0) surahs else surahs.filter { it.id in favorites }).filter { search.isBlank() || it.name.contains(search.trim(),true) || it.number.toString()==search.trim() }
     if(list.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
      Column(horizontalAlignment=Alignment.CenterHorizontally) {
       Icon(Icons.Default.MenuBook,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(46.dp))
       Spacer(Modifier.height(10.dp))
       Text(if(search.isBlank()) "لا توجد سور مضافة حالياً" else "لا توجد نتائج",fontWeight=FontWeight.Bold)
       Text(if(search.isBlank()) "ستظهر السور هنا بعد إضافتها إلى مكتبة التطبيق." else "تحقق من اسم السورة وحاول مجدداً.",fontSize=11.sp)
      }
     } else LazyColumn(verticalArrangement=Arrangement.spacedBy(5.dp)) {
      items(list,key={it.id}) { s ->
       Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).clickable { play(s) }.padding(7.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(if(dark) Color(0xFF263A30) else Color(0xFFEAF4ED)),contentAlignment=Alignment.Center) { Text(s.number.toString(),fontSize=11.sp,color=MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f).padding(horizontal=8.dp)) { Text(s.name,fontSize=13.sp,fontWeight=FontWeight.SemiBold); Text("القارئ: "+s.reader,fontSize=10.sp) }
        IconButton(onClick={favorite(s)}) { Icon(Icons.Default.Favorite,null,tint=if(s.id in favorites) Color(0xFFD94A65) else MaterialTheme.colorScheme.onSurface.copy(alpha=.35f),modifier=Modifier.size(18.dp)) }
        IconButton(onClick={download(s)}) { if(s.id in downloaded) Icon(Icons.Default.CheckCircle,null,tint=Color(0xFF159447)) else Icon(Icons.Default.Download,null,tint=MaterialTheme.colorScheme.primary) }
       }
      }
     }
    }
   }
  }
 }
 if(settings) AlertDialog(onDismissRequest={settings=false},title={Text("الإعدادات",fontWeight=FontWeight.Bold)},
  text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
   Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("الوضع الداكن"); Text("تغيير مظهر التطبيق",fontSize=11.sp) }; Switch(checked=dark,onCheckedChange={dark=it;p.edit().putBoolean("dark_mode",it).apply()}) }
   HorizontalDivider()
   Row(verticalAlignment=Alignment.CenterVertically) {
    Icon(Icons.Default.Share,null); Spacer(Modifier.width(8.dp)); Text("مشاركة التطبيق",Modifier.weight(1f))
    TextButton(onClick={ val i=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"القرآن الكريم بصوت الشيخ إسلام صبحي\nرابط التطبيق: [يضاف لاحقاً]"); c.startActivity(Intent.createChooser(i,"مشاركة التطبيق")) }) { Text("مشاركة") }
   }
   HorizontalDivider()
   Text("الإصدار 1.4.0",fontSize=11.sp)
   Text("إعدادات إضافية قابلة للإضافة لاحقاً.",fontSize=11.sp)
  } },confirmButton={TextButton(onClick={settings=false}) { Text("إغلاق") }})

}
private fun clock(ms:Long):String { val n=(ms/1000).toInt().coerceAtLeast(0); return "%d:%02d".format(n/60,n%60) }
private fun downloadedIds(c:Context):Set<String> {
 val p=c.getSharedPreferences("quran_preferences",Context.MODE_PRIVATE)
 val dm=c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
 return (p.getStringSet("downloaded_local_ids",emptySet())?.toSet() ?: emptySet()) + p.all.mapNotNull { (key,value) ->
  if(!key.startsWith("download_")) return@mapNotNull null
  val id=value as? Long ?: return@mapNotNull null
  try { dm.query(DownloadManager.Query().setFilterById(id)).use { cur ->
   if(cur.moveToFirst() && cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))==DownloadManager.STATUS_SUCCESSFUL) key.removePrefix("download_") else null
  } } catch (_:Exception) { null }
 }.toSet()
}
