package com.aburas.musify

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BG = Color(0xFF090B12)
private val CARD = Color(0xFF171B29)
private val ACCENT = Color(0xFFB99AFF)
private val MUTED = Color(0xFF9AA0B2)
data class Track(val id: Long, val title: String, val artist: String, val album: String, val duration: Long, val uri: Uri)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MusifyApp() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusifyApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ExoPlayer.Builder(context).build() }
    var songs by remember { mutableStateOf(emptyList<Track>()) }
    var current by remember { mutableStateOf<Track?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(readFavorites(context)) }
    var allowed by remember { mutableStateOf(checkPermission(context)) }
    var loading by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) { isPlaying = value }
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                current = songs.firstOrNull { it.uri == item?.localConfiguration?.uri }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    fun refresh() {
        scope.launch {
            loading = true
            songs = withContext(Dispatchers.IO) { querySongs(context) }
            loading = false
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        if (it) refresh()
    }
    LaunchedEffect(allowed) { if (allowed) refresh() }
    fun play(track: Track) {
        val index = songs.indexOf(track).coerceAtLeast(0)
        player.setMediaItems(songs.map { MediaItem.fromUri(it.uri) }, index, 0L)
        player.prepare()
        player.play()
        current = track
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT, background = BG, surface = CARD)) {
        Scaffold(
            containerColor = BG,
            topBar = {
                TopAppBar(
                    title = { Column { Text("MUSIFY", fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp); Text("موسيقاك. عالمك.", fontSize = 11.sp, color = MUTED) } },
                    actions = { IconButton(onClick = { if (allowed) refresh() else permission.launch(audioPermission()) }) { Icon(Icons.Default.Refresh, "تحديث", tint = ACCENT) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BG, titleContentColor = Color.White)
                )
            },
            bottomBar = {
                Column {
                    current?.let { track ->
                        Row(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF282039)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Album, null, tint = ACCENT, modifier = Modifier.size(32.dp))
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = MUTED, fontSize = 11.sp)
                            }
                            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = ACCENT) }
                            IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
                        }
                    }
                    NavigationBar(containerColor = Color(0xFF10131D)) {
                        listOf("الرئيسية", "الأغاني", "المفضلة").forEachIndexed { i, label ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(listOf(Icons.Default.Home, Icons.Default.MusicNote, Icons.Default.Favorite)[i], label) }, label = { Text(label) })
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 17.dp)) {
                if (tab == 0) {
                    Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(158.dp).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFF503879), Color(0xFF1A2039)))).padding(19.dp)) {
                        Column(Modifier.align(Alignment.CenterStart)) {
                            Text("YOUR OFFLINE MUSIC", color = Color(0xFFD9C7FF), fontSize = 10.sp, letterSpacing = 2.sp)
                            Text("كل نغماتك،\nفي مكان واحد", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 31.sp)
                            Text("${songs.size} أغنية  •  ${favorites.size} مفضلة", color = Color(0xFFD2C9E4), fontSize = 12.sp)
                        }
                        Icon(Icons.Default.GraphicEq, null, Modifier.align(Alignment.CenterEnd).size(66.dp), tint = ACCENT)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(when(tab) { 1 -> "كل الأغاني"; 2 -> "المفضلة"; else -> "مكتبتك الموسيقية" }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${songs.size} ملف", color = MUTED, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("ابحث عن أغنية أو فنان...", color = MUTED) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MUTED) }, shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ACCENT, unfocusedBorderColor = Color(0xFF303547), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                Spacer(Modifier.height(10.dp))
                when {
                    !allowed -> EmptyPanel("اسمح بالوصول إلى الصوتيات", "يحتاج التطبيق إلى إذن قراءة ملفات الموسيقى.", "منح الإذن") { permission.launch(audioPermission()) }
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ACCENT) }
                    else -> {
                        val visible = songs.filter { (tab != 2 || it.id in favorites) && (search.isBlank() || it.title.contains(search, true) || it.artist.contains(search, true) || it.album.contains(search, true)) }
                        if (visible.isEmpty()) EmptyPanel(if (tab == 2) "لا توجد مفضلات بعد" else "لا توجد ملفات صوتية", "أضف ملفات موسيقى إلى جهازك ثم حدّث المكتبة.", "إعادة الفحص", ::refresh)
                        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(visible, key = { it.id }) { song ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (current?.id == song.id) Color(0xFF29213B) else CARD).clickable { play(song) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(45.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF302744)), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = ACCENT) }
                                    Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                                        Text(song.title, color = if (current?.id == song.id) ACCENT else Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(duration(song.duration), color = MUTED, fontSize = 11.sp)
                                    IconButton(onClick = {
                                        favorites = if (song.id in favorites) favorites - song.id else favorites + song.id
                                        writeFavorites(context, favorites)
                                    }) { Icon(Icons.Default.Favorite, null, tint = if (song.id in favorites) Color(0xFFFF7195) else MUTED, modifier = Modifier.size(19.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPanel(title: String, message: String, button: String, action: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(22.dp)) {
            Icon(Icons.Default.LibraryMusic, null, tint = ACCENT, modifier = Modifier.size(58.dp))
            Spacer(Modifier.height(14.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(message, color = MUTED, fontSize = 13.sp)
            Spacer(Modifier.height(14.dp))
            Button(onClick = action, colors = ButtonDefaults.buttonColors(containerColor = ACCENT, contentColor = BG)) { Text(button) }
        }
    }
}
private fun audioPermission() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
private fun checkPermission(context: Context) = ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED
private fun querySongs(context: Context): List<Track> {
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION)
    val result = mutableListOf<Track>()
    context.contentResolver.query(base, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC")?.use { c ->
        val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (c.moveToNext()) {
            val songId = c.getLong(id)
            result.add(Track(songId, c.getString(title) ?: "Unknown", c.getString(artist)?.takeUnless { it == "<unknown>" } ?: "فنان غير معروف", c.getString(album) ?: "ألبوم", c.getLong(duration), ContentUris.withAppendedId(base, songId)))
        }
    }
    return result
}
private fun duration(ms: Long): String { val sec = (ms / 1000).toInt(); return "%d:%02d".format(sec / 60, sec % 60) }
private fun readFavorites(context: Context): Set<Long> = context.getSharedPreferences("musify", Context.MODE_PRIVATE).getStringSet("favorites", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
private fun writeFavorites(context: Context, values: Set<Long>) { context.getSharedPreferences("musify", Context.MODE_PRIVATE).edit().putStringSet("favorites", values.map { it.toString() }.toSet()).apply() }
