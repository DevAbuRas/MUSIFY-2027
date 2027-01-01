package com.aburas.musify

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.media.AudioAttributes
import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import kotlinx.coroutines.delay
import org.json.JSONObject

private val QuranFont = FontFamily(Font(R.font.noto_kufi_arabic))
private val BaseTypography = Typography()
private val QuranTypography = Typography(
 displayLarge=BaseTypography.displayLarge.copy(fontFamily=QuranFont),displayMedium=BaseTypography.displayMedium.copy(fontFamily=QuranFont),displaySmall=BaseTypography.displaySmall.copy(fontFamily=QuranFont),
 headlineLarge=BaseTypography.headlineLarge.copy(fontFamily=QuranFont),headlineMedium=BaseTypography.headlineMedium.copy(fontFamily=QuranFont),headlineSmall=BaseTypography.headlineSmall.copy(fontFamily=QuranFont),
 titleLarge=BaseTypography.titleLarge.copy(fontFamily=QuranFont),titleMedium=BaseTypography.titleMedium.copy(fontFamily=QuranFont),titleSmall=BaseTypography.titleSmall.copy(fontFamily=QuranFont),
 bodyLarge=BaseTypography.bodyLarge.copy(fontFamily=QuranFont),bodyMedium=BaseTypography.bodyMedium.copy(fontFamily=QuranFont),bodySmall=BaseTypography.bodySmall.copy(fontFamily=QuranFont),
 labelLarge=BaseTypography.labelLarge.copy(fontFamily=QuranFont),labelMedium=BaseTypography.labelMedium.copy(fontFamily=QuranFont),labelSmall=BaseTypography.labelSmall.copy(fontFamily=QuranFont))
private val Light = lightColorScheme(primary=Color(0xFF176B4D),onPrimary=Color.White,secondary=Color(0xFFB18A45),background=Color(0xFFF7F9F7),surface=Color.White,surfaceVariant=Color(0xFFEDF2EE),onSurface=Color(0xFF17221B),onSurfaceVariant=Color(0xFF637168),outline=Color(0xFFDCE5DE))
private val Dark = darkColorScheme(primary=Color(0xFF83D2AD),onPrimary=Color(0xFF073D29),secondary=Color(0xFFE0BD79),background=Color(0xFF101713),surface=Color(0xFF18221C),surfaceVariant=Color(0xFF222E26),onSurface=Color(0xFFEAF2EC),onSurfaceVariant=Color(0xFFB1BEB5),outline=Color(0xFF35453A))
private data class Surah(val id:String,val number:Int,val name:String,val reader:String,val url:String) {
 val fileName:String get() = String.format(Locale.US,"%03d - سورة %s - %s.mp3",number,name,reader)
}
private fun loadSurahs(c:Context):List<Surah> = try {
 val a=JSONObject(c.assets.open("quran_catalog.json").bufferedReader().use { it.readText() }).optJSONArray("surahs") ?: org.json.JSONArray()
 (0 until a.length()).mapNotNull { i -> val o=a.optJSONObject(i) ?: return@mapNotNull null
 val u=o.optString("url"); if(u.isBlank()) null else Surah(o.optString("id",o.optInt("number").toString()),o.optInt("number"),o.optString("name"),o.optString("reader","إسلام صبحي"),u) }
} catch (_:Exception) { emptyList() }
private fun mediaItem(s:Surah):MediaItem {
 val uri=if(s.url.startsWith("http://")||s.url.startsWith("https://")||s.url.startsWith("content://")||s.url.startsWith("file://")) Uri.parse(s.url) else Uri.parse("asset:///"+s.url.trimStart('/'))
 return MediaItem.Builder().setMediaId(s.id).setUri(uri).setMediaMetadata(MediaMetadata.Builder().setTitle("سورة "+s.name).setDisplayTitle("سورة "+s.name).setArtist(s.reader).build()).build()
}
private fun clock(ms:Long):String { val n=(ms/1000).toInt().coerceAtLeast(0); return String.format(Locale.US,"%d:%02d",n/60,n%60) }

class MainActivity:ComponentActivity() {
 private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
 @Suppress("DEPRECATION")
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
  setContent { QuranApp() }
 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun QuranApp() {
 val c=LocalContext.current
 val prefs=remember { c.getSharedPreferences("quran_preferences",Context.MODE_PRIVATE) }
 val surahs=remember { loadSurahs(c) }
 var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", if(prefs.contains("dark_mode")) { if(prefs.getBoolean("dark_mode",false)) 2 else 1 } else 0)) }
 val systemDark = isSystemInDarkTheme()
 val dark = when(themeMode) { 1 -> false; 2 -> true; else -> systemDark }
 SideEffect {
  val window=(c as? android.app.Activity)?.window
  if(window!=null) {
   val barColor=if(dark) android.graphics.Color.rgb(16,23,19) else android.graphics.Color.rgb(247,249,247)
   window.statusBarColor=barColor
   window.navigationBarColor=barColor
   window.decorView.systemUiVisibility=if(dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
  }
 }
 var tab by remember { mutableIntStateOf(0) }
 var search by remember { mutableStateOf("") }
 var favorites by remember { mutableStateOf(prefs.getStringSet("favorites",emptySet())?.toSet()?:emptySet()) }
 var current by remember { mutableStateOf<Surah?>(null) }
 var player by remember { mutableStateOf<MediaController?>(null) }
 var playing by remember { mutableStateOf(false) }
 var pos by remember { mutableLongStateOf(prefs.getLong("last_position",0L)) }
 var dur by remember { mutableLongStateOf(0L) }
 var settings by remember { mutableStateOf(false) }
 var downloaded by remember { mutableStateOf(downloadedIds(c)) }
 var inlineMessageId by remember { mutableStateOf<String?>(null) }
 var inlineMessage by remember { mutableStateOf("") }
 var repeatMode by remember { mutableIntStateOf(0) } // 0 off, 1 one, 2 all
 var sleepMinutes by remember { mutableIntStateOf(prefs.getInt("sleep_minutes",30).coerceIn(1,600)) }
 var sleepActive by remember { mutableStateOf(false) }
 var sleepInput by remember { mutableStateOf(sleepMinutes.toString()) }
 var splash by remember { mutableStateOf(true) }
 LaunchedEffect(Unit) { delay(2000); splash=false }
 val future=remember { MediaController.Builder(c,SessionToken(c,android.content.ComponentName(c,PlaybackService::class.java))).buildAsync() }
 DisposableEffect(future) {
  val callback=object:com.google.common.util.concurrent.FutureCallback<MediaController> {
   override fun onSuccess(v:MediaController?) {
    player=v
    v?.addListener(object:Player.Listener {
     override fun onIsPlayingChanged(value:Boolean) { playing=value }
     override fun onMediaItemTransition(item:MediaItem?,reason:Int) {
      current=surahs.firstOrNull { it.id==item?.mediaId }
      current?.let { prefs.edit().putString("last_surah",it.id).apply() }
     }
     override fun onPlaybackStateChanged(state:Int) {
      if(state==Player.STATE_ENDED && repeatMode!=1) {
       val index=surahs.indexOfFirst { it.id==current?.id }
       val nextIndex=if(repeatMode==2 && surahs.isNotEmpty()) (index+1).mod(surahs.size) else index+1
       if(nextIndex in surahs.indices) {
        val next=surahs[nextIndex]; current=next
        v.setMediaItem(mediaItem(next)); v.prepare(); v.play()
       }
      }
     }
    })
    current=surahs.firstOrNull { it.id==prefs.getString("last_surah",null) }
   }
   override fun onFailure(t:Throwable) {}
  }
  Futures.addCallback(future,callback,ContextCompat.getMainExecutor(c))
  onDispose { player?.release(); MediaController.releaseFuture(future) }
 }
 LaunchedEffect(player) {
  val p=player?:return@LaunchedEffect
  while(true) {
   pos=p.currentPosition.coerceAtLeast(0); dur=p.duration.coerceAtLeast(0); playing=p.isPlaying
   if(current!=null && pos>0) prefs.edit().putLong("last_position",pos).apply()
   delay(500)
  }
 }
 LaunchedEffect(Unit) { while(true) { downloaded=downloadedIds(c); delay(2000) } }
 LaunchedEffect(sleepActive,sleepMinutes) {
  if(sleepActive) { delay(sleepMinutes*60_000L); player?.pause(); sleepActive=false }
 }
 LaunchedEffect(repeatMode,player) { player?.repeatMode=if(repeatMode==1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }
 fun play(s:Surah,resume:Boolean=false) {
  val p=player?:return
  current=s; p.setMediaItem(mediaItem(s)); p.prepare()
  if(resume) p.seekTo(prefs.getLong("last_position",0L))
  p.play(); prefs.edit().putString("last_surah",s.id).apply()
 }
 fun move(delta:Int) {
  val index=surahs.indexOfFirst { it.id==current?.id }
  if(index<0 || surahs.isEmpty()) return
  var target=index+delta
  if(target !in surahs.indices && repeatMode==2) target=(target+surahs.size)%surahs.size
  if(target in surahs.indices) play(surahs[target])
 }
 fun favorite(s:Surah) {
  if(s.id in favorites) { inlineMessageId=s.id; inlineMessage="مضافة للمفضلة مسبقاً" } else { favorites=favorites+s.id; prefs.edit().putStringSet("favorites",favorites).apply(); inlineMessageId=s.id; inlineMessage="أُضيفت إلى المفضلة" }
 }
 fun download(s:Surah) {
  if(s.id in downloaded) { inlineMessageId=s.id; inlineMessage="تم الحفظ مسبقاً"; return }
  try {
   val path=s.url.removePrefix("assets/").trimStart('/')
   if(s.url.startsWith("http://")||s.url.startsWith("https://")) {
    val req=android.app.DownloadManager.Request(Uri.parse(s.url)).setTitle(s.fileName).setDescription("القرآن الكريم بصوت "+s.reader).setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"القرآن الكريم بصوت "+s.reader+"/"+s.fileName)
    val id=(c.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager).enqueue(req)
    prefs.edit().putLong("download_"+s.id,id).apply()
   } else if(Build.VERSION.SDK_INT>=29) {
    val values=ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME,s.fileName); put(MediaStore.Downloads.MIME_TYPE,"audio/mpeg"); put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/القرآن الكريم بصوت "+s.reader); put(MediaStore.Downloads.IS_PENDING,1) }
    val uri=c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values)?:return
    c.contentResolver.openOutputStream(uri)?.use { out->c.assets.open(path).use { it.copyTo(out) } }
    values.clear(); values.put(MediaStore.Downloads.IS_PENDING,0); c.contentResolver.update(uri,values,null,null)
    val ids=prefs.getStringSet("downloaded_local_ids",emptySet())?.toMutableSet()?:mutableSetOf(); ids.add(s.id); prefs.edit().putStringSet("downloaded_local_ids",ids).apply()
   } else {
    val dir=java.io.File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"القرآن الكريم بصوت "+s.reader).apply { mkdirs() }
    c.assets.open(path).use { input->java.io.File(dir,s.fileName).outputStream().use { input.copyTo(it) } }
    val ids=prefs.getStringSet("downloaded_local_ids",emptySet())?.toMutableSet()?:mutableSetOf(); ids.add(s.id); prefs.edit().putStringSet("downloaded_local_ids",ids).apply()
   }
   downloaded=downloadedIds(c)
   inlineMessageId=s.id; inlineMessage="تم الحفظ بنجاح"
  } catch (_:Exception) { inlineMessageId=s.id; inlineMessage="تعذر الحفظ، تحقق من توفر الملف" }
 }
 MaterialTheme(colorScheme=if(dark) Dark else Light,typography=QuranTypography) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
   Scaffold(containerColor=MaterialTheme.colorScheme.background,
    topBar={ TopAppBar(title={ Column { Text("القرآن الكريم",fontWeight=FontWeight.Bold,fontSize=18.sp); Text("تلاوات إسلام صبحي",fontSize=10.sp,color=MaterialTheme.colorScheme.primary) } },actions={ IconButton(onClick={settings=true}) { Icon(Icons.Default.Settings,"الإعدادات") } },colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background)) },
    bottomBar={
     Column {
      if(current!=null) {
       Card(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp),shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),elevation=CardDefaults.cardElevation(defaultElevation=3.dp)) {
        Column(Modifier.padding(horizontal=14.dp,vertical=9.dp)) {
         Row(verticalAlignment=Alignment.CenterVertically) {
          Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha=.12f)),contentAlignment=Alignment.Center) { Icon(Icons.Default.GraphicEq,null,tint=MaterialTheme.colorScheme.primary) }
          Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
           Text(current!!.name.let { "سورة $it" },fontWeight=FontWeight.Bold,fontSize=13.sp)
           Text(if(playing) "تُتلى الآن" else "متوقفة مؤقتاً",fontSize=10.sp,color=MaterialTheme.colorScheme.primary)
          }
          IconButton(onClick={ sleepActive=!sleepActive }) {
           Icon(if(sleepActive) Icons.Default.Timer else Icons.Default.TimerOff,"مؤقت النوم",tint=if(sleepActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
          }
          IconButton(onClick={ repeatMode=(repeatMode+1)%3 }) {
           Icon(when(repeatMode){1->Icons.Default.RepeatOne;2->Icons.Default.Repeat;else->Icons.Default.Repeat},null,tint=if(repeatMode==0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
          }
         }
         Slider(value=if(dur>0) pos.toFloat().coerceIn(0f,dur.toFloat()) else 0f,onValueChange={pos=it.toLong()},onValueChangeFinished={player?.seekTo(pos)},valueRange=0f..dur.coerceAtLeast(1).toFloat(),modifier=Modifier.fillMaxWidth().height(28.dp))
         Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(clock(pos),fontSize=9.sp,color=MaterialTheme.colorScheme.onSurfaceVariant); Text(clock(dur),fontSize=9.sp,color=MaterialTheme.colorScheme.onSurfaceVariant) }
         CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
           IconButton(onClick={move(-1)}) { Icon(Icons.Default.SkipPrevious,"السابق",modifier=Modifier.size(27.dp)) }
           FilledIconButton(onClick={if(playing) player?.pause() else player?.play()},modifier=Modifier.size(48.dp),shape=CircleShape) { Icon(if(playing) Icons.Default.Pause else Icons.Default.PlayArrow,null,modifier=Modifier.size(28.dp)) }
           IconButton(onClick={move(1)}) { Icon(Icons.Default.SkipNext,"التالي",modifier=Modifier.size(27.dp)) }
          }
         }
        }
       }
      }
      NavigationBar(containerColor=MaterialTheme.colorScheme.surface,tonalElevation=2.dp) {
       NavigationBarItem(selected=tab==0,onClick={tab=0},icon={Icon(Icons.Default.Home,null)},label={Text("الرئيسية")})
       NavigationBarItem(selected=tab==1,onClick={tab=1},icon={Icon(Icons.Default.Favorite,null)},label={Text("المفضلة")})
      }
     }
    }) { padding->
    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=14.dp)) {
     Spacer(Modifier.height(2.dp))
     OutlinedTextField(value=search,onValueChange={search=it},modifier=Modifier.fillMaxWidth().height(50.dp),singleLine=true,textStyle=MaterialTheme.typography.bodySmall,placeholder={Text("البحث عن سورة",fontSize=12.sp)},leadingIcon={Icon(Icons.Default.Search,null,modifier=Modifier.size(19.dp))},shape=RoundedCornerShape(13.dp),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=MaterialTheme.colorScheme.onSurface,unfocusedTextColor=MaterialTheme.colorScheme.onSurface,focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface,focusedBorderColor=MaterialTheme.colorScheme.primary,unfocusedBorderColor=MaterialTheme.colorScheme.outline,focusedPlaceholderColor=MaterialTheme.colorScheme.onSurfaceVariant,unfocusedPlaceholderColor=MaterialTheme.colorScheme.onSurfaceVariant,cursorColor=MaterialTheme.colorScheme.primary))
     val list=(if(tab==0) surahs else surahs.filter { it.id in favorites }).filter { search.isBlank()||it.name.contains(search.trim(),true)||it.number.toString()==search.trim() }
     if(list.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Column(horizontalAlignment=Alignment.CenterHorizontally) { Icon(Icons.Default.MenuBook,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(44.dp)); Spacer(Modifier.height(9.dp)); Text(if(search.isBlank()) "لا توجد سور مضافة" else "لا توجد نتائج",fontWeight=FontWeight.Bold) } }
     else LazyColumn(contentPadding=PaddingValues(top=5.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
      items(list,key={it.id}) { s->
       val active=current?.id==s.id
       Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(if(active) MaterialTheme.colorScheme.primary.copy(alpha=.12f) else MaterialTheme.colorScheme.surface).clickable { play(s) }.padding(horizontal=8.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center) {
         if(active && playing) Icon(Icons.Default.GraphicEq,null,tint=MaterialTheme.colorScheme.onPrimary,modifier=Modifier.size(21.dp)) else if(active) Icon(Icons.Default.Pause,null,tint=MaterialTheme.colorScheme.onPrimary) else Text(s.number.toString(),fontSize=11.sp,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).padding(horizontal=10.dp)) {
         Text("سورة "+s.name,fontSize=13.sp,fontWeight=FontWeight.Bold,color=if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
         Text(if(active) "تعمل الآن • إسلام صبحي" else "إسلام صبحي",fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
         IconButton(onClick={favorite(s)}) { Icon(if(s.id in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,null,tint=if(s.id in favorites) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(19.dp)) }
         if(inlineMessageId==s.id && inlineMessage.contains("المفضلة")) Text(inlineMessage,fontSize=8.sp,color=MaterialTheme.colorScheme.primary,maxLines=1)
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
         IconButton(onClick={download(s)}) { Icon(if(s.id in downloaded) Icons.Default.CheckCircle else Icons.Default.Download,null,tint=if(s.id in downloaded) Color(0xFF24965D) else MaterialTheme.colorScheme.primary,modifier=Modifier.size(19.dp)) }
         if(inlineMessageId==s.id && !inlineMessage.contains("المفضلة")) Text(inlineMessage,fontSize=8.sp,color=if(inlineMessage.startsWith("تعذر")) MaterialTheme.colorScheme.error else Color(0xFF24965D),maxLines=1)
        }
       }
      }
     }
    }
   }
  }
 }
 if(settings) MaterialTheme(colorScheme=if(dark) Dark else Light,typography=QuranTypography) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
   AlertDialog(onDismissRequest={settings=false},title={Text("الإعدادات",fontWeight=FontWeight.Bold)},text={
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
     Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
      Icon(Icons.Default.Contrast,null,tint=MaterialTheme.colorScheme.primary)
      Spacer(Modifier.width(9.dp))
      Text("المظهر",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
     }
     SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
      listOf("النظام","فاتح","داكن").forEachIndexed { index,label ->
       SegmentedButton(selected=themeMode==index,onClick={themeMode=index;prefs.edit().putInt("theme_mode",index).apply()},shape=SegmentedButtonDefaults.itemShape(index,count=3)) { Text(label,fontSize=11.sp) }
      }
     }
     HorizontalDivider()
     Text("مؤقت النوم",fontWeight=FontWeight.Bold,fontSize=14.sp)
     Text("حدد المدة بالدقائق، ثم فعّل المؤقت من زر الساعة في المشغل.",fontSize=11.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
     OutlinedTextField(value=sleepInput,onValueChange={v->
      val clean=v.filter{it.isDigit()}.take(3); sleepInput=clean
      clean.toIntOrNull()?.takeIf{it in 1..600}?.let { sleepMinutes=it; prefs.edit().putInt("sleep_minutes",it).apply() }
     },modifier=Modifier.fillMaxWidth(),singleLine=true,label={Text("المدة بالدقائق")},placeholder={Text("مثال: 30")},colors=OutlinedTextFieldDefaults.colors(focusedTextColor=MaterialTheme.colorScheme.onSurface,unfocusedTextColor=MaterialTheme.colorScheme.onSurface,focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface,focusedBorderColor=MaterialTheme.colorScheme.primary,unfocusedBorderColor=MaterialTheme.colorScheme.outline,cursorColor=MaterialTheme.colorScheme.primary))
     Text("تُحفظ المدة تلقائياً • $sleepMinutes دقيقة${if(sleepActive) " • المؤقت يعمل" else " • المؤقت متوقف"}",fontSize=10.sp,color=MaterialTheme.colorScheme.primary)
     HorizontalDivider()
     Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
      val shareText="القرآن الكريم بصوت إسلام صبحي\\nhttps://abu-ras.blogspot.com\\nhttps://t.me/abu_ras"
      val intent=Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,shareText)
      c.startActivity(Intent.createChooser(intent,"مشاركة التطبيق"))
     }.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
      Icon(Icons.Default.Share,null,tint=MaterialTheme.colorScheme.primary)
      Spacer(Modifier.width(9.dp))
      Column(Modifier.weight(1f)) { Text("مشاركة التطبيق",fontSize=12.sp,fontWeight=FontWeight.SemiBold); Text("مشاركة رابط التطبيق",fontSize=10.sp,color=MaterialTheme.colorScheme.primary) }
     }
     HorizontalDivider()
     Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://abu-ras.blogspot.com"))) }.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Language,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(9.dp)); Column { Text("الموقع الإلكتروني",fontSize=12.sp,fontWeight=FontWeight.SemiBold); Text("abu-ras.blogspot.com",fontSize=10.sp,color=MaterialTheme.colorScheme.primary) } }
     Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://t.me/abu_ras"))) }.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Send,null,tint=MaterialTheme.colorScheme.primary); Spacer(Modifier.width(9.dp)); Column { Text("قناة تيليجرام",fontSize=12.sp,fontWeight=FontWeight.SemiBold); Text("t.me/abu_ras",fontSize=10.sp,color=MaterialTheme.colorScheme.primary) } }
     HorizontalDivider()
     Text("الإصدار 1.6.3",fontSize=10.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
   },confirmButton={ TextButton(onClick={settings=false}) { Text("إغلاق") } })
  }
 }
 if(splash) MaterialTheme(colorScheme=if(dark) Dark else Light,typography=QuranTypography) {
  Box(Modifier.fillMaxSize().background(if(dark) Dark.background else Color(0xFFF6F8F5)),contentAlignment=Alignment.Center) {
   Column(horizontalAlignment=Alignment.CenterHorizontally) {
    Box(Modifier.size(124.dp).clip(RoundedCornerShape(36.dp)).background(Color(0xFF104D3B)),contentAlignment=Alignment.Center) {
     Icon(Icons.Default.GraphicEq,null,tint=Color.White,modifier=Modifier.size(57.dp))
    }
    Spacer(Modifier.height(24.dp))
    Text("القرآن الكريم",fontSize=25.sp,fontWeight=FontWeight.Bold,color=if(dark) Dark.onSurface else Color(0xFF153B2D),letterSpacing=.2.sp)
    Spacer(Modifier.height(7.dp))
    Text("تلاوات إسلام صبحي",fontSize=13.sp,color=if(dark) Dark.onSurfaceVariant else Color(0xFF65776B))
    Spacer(Modifier.height(30.dp))
    CircularProgressIndicator(modifier=Modifier.size(24.dp),strokeWidth=2.dp,color=if(dark) Dark.primary else Color(0xFF176B4D))
   }
  }
 }
}
private fun downloadedIds(c:Context):Set<String> {
 val prefs=c.getSharedPreferences("quran_preferences",Context.MODE_PRIVATE)
 val dm=c.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
 return (prefs.getStringSet("downloaded_local_ids",emptySet())?.toSet()?:emptySet())+prefs.all.mapNotNull { (key,value)->
  if(!key.startsWith("download_")) return@mapNotNull null
  val id=value as? Long?:return@mapNotNull null
  try { dm.query(android.app.DownloadManager.Query().setFilterById(id)).use { cur->if(cur.moveToFirst()&&cur.getInt(cur.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))==android.app.DownloadManager.STATUS_SUCCESSFUL) key.removePrefix("download_") else null } } catch (_:Exception) { null }
 }.toSet()
}
