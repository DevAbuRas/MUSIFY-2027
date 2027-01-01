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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private val BG = Color(0xFF090B12)
private val CARD = Color(0xFF171B29)
private val ACCENT = Color(0xFFB99AFF)
private val MUTED = Color(0xFF9AA0B2)
private val MusifyArabicFont = FontFamily(Font(R.font.noto_kufi_arabic, FontWeight.Normal))
private val BaseTypography = Typography()
private val MusifyTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = MusifyArabicFont),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = MusifyArabicFont),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = MusifyArabicFont),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = MusifyArabicFont),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = MusifyArabicFont),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = MusifyArabicFont),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = MusifyArabicFont),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = MusifyArabicFont),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = MusifyArabicFont),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = MusifyArabicFont),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = MusifyArabicFont),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = MusifyArabicFont),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = MusifyArabicFont),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = MusifyArabicFont),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = MusifyArabicFont)
)

data class Track(val id: Long, val title: String, val artist: String, val album: String, val duration: Long, val uri: Uri)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusifyApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusifyApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var songs by remember { mutableStateOf(emptyList<Track>()) }
    var favorites by remember { mutableStateOf(readLongSet(context, "favorites")) }
    var history by remember { mutableStateOf(readLongList(context, "history")) }
    var playlists by remember { mutableStateOf(readPlaylists(context)) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var permission by remember { mutableStateOf(hasAudioPermission(context)) }
    var loading by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var current by remember { mutableStateOf<Track?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var showPlayer by remember { mutableStateOf(false) }
    var showPlaylists by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableIntStateOf(30) }
    var sleepEnd by remember { mutableLongStateOf(0L) }
    var playlistName by remember { mutableStateOf("") }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }

    val serviceToken = remember { SessionToken(context, android.content.ComponentName(context, PlaybackService::class.java)) }
    val controllerFuture = remember { MediaController.Builder(context, serviceToken).buildAsync() }
    DisposableEffect(controllerFuture) {
        val listener = object : com.google.common.util.concurrent.FutureCallback<MediaController> {
            override fun onSuccess(value: MediaController?) {
                if (value == null) return
                controller = value
                value.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId?.toLongOrNull()
                        current = songs.firstOrNull { it.id == id }
                        current?.let {
                            history = (listOf(it.id) + history.filterNot { old -> old == it.id }).take(100)
                            writeLongList(context, "history", history)
                        }
                        duration = value.duration.coerceAtLeast(0L)
                    }
                })
            }
            override fun onFailure(t: Throwable) { }
        }
        com.google.common.util.concurrent.Futures.addCallback(controllerFuture, listener, androidx.core.content.ContextCompat.getMainExecutor(context))
        onDispose {
            controller?.release()
            MediaController.releaseFuture(controllerFuture)
        }
    }

    fun refresh() {
        scope.launch {
            loading = true
            songs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { querySongs(context) }
            current = songs.firstOrNull { it.id == controller?.currentMediaItem?.mediaId?.toLongOrNull() }
            loading = false
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission = it
        if (it) refresh()
    }
    LaunchedEffect(permission) { refresh() }
    LaunchedEffect(controller, songs) {
        val c = controller ?: return@LaunchedEffect
        while (true) {
            position = c.currentPosition.coerceAtLeast(0L)
            duration = c.duration.coerceAtLeast(0L)
            playing = c.isPlaying
            delay(500)
        }
    }
    LaunchedEffect(sleepEnd) {
        if (sleepEnd > 0L) {
            while (System.currentTimeMillis() < sleepEnd) delay(1000)
            controller?.pause()
            sleepEnd = 0L
        }
    }

    fun play(track: Track) {
        val c = controller ?: return
        val queue = songs
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        c.setMediaItems(queue.map { item ->
            MediaItem.Builder().setMediaId(item.id.toString()).setUri(item.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).build()).build()
        }, index, 0L)
        c.prepare()
        c.play()
        current = track
        showPlayer = true
    }
    fun toggleFavorite(track: Track) {
        favorites = if (track.id in favorites) favorites - track.id else favorites + track.id
        writeLongSet(context, "favorites", favorites)
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = ACCENT, background = BG, surface = CARD), typography = MusifyTypography) {
        Scaffold(
            containerColor = BG,
            topBar = {
                TopAppBar(
                    title = { Column {
                        Text("MUSIFY", fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("موسيقاك. عالمك.", fontSize = 11.sp, color = MUTED)
                    } },
                    actions = {
                        IconButton(onClick = { showPlaylists = true }) { Icon(Icons.Default.QueueMusic, "قوائم التشغيل", tint = ACCENT) }
                        IconButton(onClick = { showEqualizer = true }) { Icon(Icons.Default.Equalizer, "معادل الصوت", tint = ACCENT) }
                        IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, "تحديث", tint = ACCENT) }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = BG, titleContentColor = Color.White)
                )
            },
            bottomBar = {
                Column {
                    current?.let { track ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Color(0xFF282039))
                            .clickable { showPlayer = true }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Album, null, tint = ACCENT, modifier = Modifier.size(34.dp))
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, color = MUTED, fontSize = 11.sp)
                            }
                            IconButton(onClick = { if (controller?.isPlaying == true) controller?.pause() else controller?.play() }) {
                                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = ACCENT)
                            }
                            IconButton(onClick = { controller?.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, null, tint = Color.White) }
                        }
                    }
                    NavigationBar(containerColor = Color(0xFF10131D)) {
                        val labels = listOf("الرئيسية", "الأغاني", "المفضلة", "السجل")
                        val icons = listOf(Icons.Default.Home, Icons.Default.MusicNote, Icons.Default.Favorite, Icons.Default.History)
                        labels.forEachIndexed { i, label ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i },
                                icon = { Icon(icons[i], label) }, label = { Text(label) })
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                if (tab == 0) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(150.dp).clip(RoundedCornerShape(25.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF503879), Color(0xFF1A2039)))).padding(18.dp)) {
                        Column(Modifier.align(Alignment.CenterStart)) {
                            Text("YOUR OFFLINE MUSIC", color = Color(0xFFD9C7FF), fontSize = 10.sp, letterSpacing = 2.sp)
                            Text("كل نغماتك،\nفي مكان واحد", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 31.sp)
                            Text("${songs.size} أغنية  •  ${favorites.size} مفضلة", color = Color(0xFFD2C9E4), fontSize = 12.sp)
                        }
                        Icon(Icons.Default.GraphicEq, null, Modifier.align(Alignment.CenterEnd).size(66.dp), tint = ACCENT)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(when(tab) { 1 -> "كل الأغاني"; 2 -> "المفضلة"; 3 -> "آخر ما استمعت إليه"; else -> "مكتبتك الموسيقية" },
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${songs.size} ملف", color = MUTED, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, placeholder = { Text("ابحث عن أغنية أو فنان...", color = MUTED) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MUTED) }, shape = RoundedCornerShape(15.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ACCENT, unfocusedBorderColor = Color(0xFF303547),
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                Spacer(Modifier.height(8.dp))
                when {
                    !permission && songs.isEmpty() -> EmptyPanel("مكتبتك المحلية جاهزة", "يمكنك تشغيل الموسيقى المرفقة بالتطبيق، أو منح الإذن لإضافة ملفات جهازك.", "منح إذن ملفات الجهاز") { permissionLauncher.launch(audioPermission()) }
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ACCENT) }
                    else -> {
                        val base = when(tab) {
                            2 -> songs.filter { it.id in favorites }
                            3 -> history.mapNotNull { id -> songs.firstOrNull { it.id == id } }
                            else -> songs
                        }
                        val visible = base.filter { search.isBlank() || it.title.contains(search, true) || it.artist.contains(search, true) || it.album.contains(search, true) }
                        if (visible.isEmpty()) EmptyPanel("لا توجد أغنيات هنا", "أضف ملفات صوتية إلى جهازك ثم حدّث المكتبة.", "إعادة الفحص", ::refresh)
                        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(visible, key = { it.id }) { song ->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                                    .background(if (current?.id == song.id) Color(0xFF29213B) else CARD)
                                    .clickable { play(song) }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF302744)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.MusicNote, null, tint = ACCENT)
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(song.title, color = if (current?.id == song.id) ACCENT else Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, color = MUTED, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(formatTime(song.duration), color = MUTED, fontSize = 11.sp)
                                    IconButton(onClick = { toggleFavorite(song) }) {
                                        Icon(Icons.Default.Favorite, null, tint = if (song.id in favorites) Color(0xFFFF7195) else MUTED, modifier = Modifier.size(19.dp))
                                    }
                                    IconButton(onClick = { selectedPlaylist = song.id.toString(); showPlaylists = true }) {
                                        Icon(Icons.Default.PlaylistAdd, "إضافة لقائمة", tint = MUTED, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlayer && current != null) {
        ModalBottomSheet(onDismissRequest = { showPlayer = false }, containerColor = CARD) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(210.dp).clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(Color(0xFF5A3D80), Color(0xFF211B32)))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Album, null, tint = ACCENT, modifier = Modifier.size(100.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text(current?.title.orEmpty(), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(current?.artist.orEmpty(), color = MUTED)
                Spacer(Modifier.height(18.dp))
                Slider(value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
                    onValueChange = { position = it.toLong() }, onValueChangeFinished = { controller?.seekTo(position) },
                    valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()), colors = SliderDefaults.colors(thumbColor = ACCENT, activeTrackColor = ACCENT))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(position), color = MUTED, fontSize = 12.sp)
                    Text(formatTime(duration), color = MUTED, fontSize = 12.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    IconButton(onClick = { controller?.shuffleModeEnabled = !(controller?.shuffleModeEnabled ?: false) }) { Icon(Icons.Default.Shuffle, null, tint = ACCENT) }
                    IconButton(onClick = { controller?.seekToPreviousMediaItem() }, modifier = Modifier.size(58.dp)) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                    FilledIconButton(onClick = { if (controller?.isPlaying == true) controller?.pause() else controller?.play() },
                        modifier = Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = ACCENT, contentColor = BG)) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(38.dp))
                    }
                    IconButton(onClick = { controller?.seekToNextMediaItem() }, modifier = Modifier.size(58.dp)) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                    IconButton(onClick = { current?.let { toggleFavorite(it) } }) { Icon(Icons.Default.Favorite, null, tint = if (current?.id in favorites) Color(0xFFFF7195) else MUTED) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { showSleep = true }) { Icon(Icons.Default.Bedtime, null); Spacer(Modifier.width(5.dp)); Text(if (sleepEnd > 0) "مؤقت النوم مفعل" else "مؤقت النوم") }
                    TextButton(onClick = { showEqualizer = true }) { Icon(Icons.Default.Equalizer, null); Spacer(Modifier.width(5.dp)); Text("المعادل") }
                }
            }
        }
    }

    if (showPlaylists) {
        AlertDialog(onDismissRequest = { showPlaylists = false; selectedPlaylist = null },
            title = { Text("قوائم التشغيل", color = Color.White) },
            text = {
                Column {
                    OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("اسم قائمة جديدة") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    playlists.forEach { (name, ids) ->
                        TextButton(onClick = {
                            val chosen = selectedPlaylist?.toLongOrNull()
                            if (chosen != null) {
                                playlists = playlists + (name to (ids + chosen).distinct())
                                writePlaylists(context, playlists)
                                selectedPlaylist = null
                            } else {
                                val tracks = ids.mapNotNull { id -> songs.firstOrNull { it.id == id } }
                                val c = controller
                                if (tracks.isNotEmpty() && c != null) {
                                    val queue = tracks.map { track ->
                                        MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                                            .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album).build()).build()
                                    }
                                    c.setMediaItems(queue, 0, 0L)
                                    c.prepare()
                                    c.play()
                                    current = tracks.first()
                                    showPlayer = true
                                }
                                showPlaylists = false
                            }
                        }) { Text("$name  •  ${ids.size} أغنية") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (playlistName.isNotBlank()) {
                        playlists = playlists + (playlistName.trim() to emptyList())
                        writePlaylists(context, playlists)
                        playlistName = ""
                    } else showPlaylists = false
                }) { Text(if (playlistName.isNotBlank()) "إنشاء" else "إغلاق") }
            },
            containerColor = CARD)
    }

    if (showSleep) {
        AlertDialog(onDismissRequest = { showSleep = false }, containerColor = CARD,
            title = { Text("مؤقت إيقاف التشغيل", color = Color.White) },
            text = {
                Column {
                    Text("إيقاف الموسيقى بعد $sleepMinutes دقيقة", color = Color.White)
                    Slider(value = sleepMinutes.toFloat(), onValueChange = { sleepMinutes = it.toInt() }, valueRange = 5f..120f, steps = 22)
                    TextButton(onClick = { sleepEnd = 0L; showSleep = false }) { Text("إلغاء المؤقت") }
                }
            },
            confirmButton = { TextButton(onClick = { sleepEnd = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(sleepMinutes.toLong()); showSleep = false }) { Text("تفعيل") } })
    }

    if (showEqualizer) {
        AlertDialog(onDismissRequest = { showEqualizer = false }, containerColor = CARD,
            title = { Text("معادل الصوت", color = Color.White) },
            text = {
                Column {
                    Text("التأثير يعتمد على دعم جهازك.", color = MUTED, fontSize = 12.sp)
                    val presets = listOf("عادي", "كلاسيكي", "جاز", "بوب", "روك")
                    presets.forEachIndexed { index, name ->
                        TextButton(onClick = {
                            try {
                                PlaybackService.applyPreset(index)
                            } catch (_: Exception) { }
                        }) { Text(name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEqualizer = false }) { Text("تم") } })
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
private fun hasAudioPermission(context: Context) = ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED
private fun querySongs(context: Context): List<Track> {
    val bundled = queryBundledSongs(context)
    if (!hasAudioPermission(context)) return bundled
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION)
    val result = mutableListOf<Track>()
    context.contentResolver.query(base, projection, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")?.use { c ->
        val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val title = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val duration = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (c.moveToNext()) {
            val songId = c.getLong(id)
            result.add(Track(songId, c.getString(title) ?: "بدون عنوان", c.getString(artist)?.takeUnless { it == "<unknown>" } ?: "فنان غير معروف",
                c.getString(album) ?: "ألبوم", c.getLong(duration), ContentUris.withAppendedId(base, songId)))
        }
    }
    return bundled + result
}
private fun queryBundledSongs(context: Context): List<Track> {
    return try {
        val root = org.json.JSONObject(context.assets.open("catalog.json").bufferedReader().use { it.readText() })
        val tracks = root.getJSONArray("tracks")
        (0 until tracks.length()).map { index ->
            val item = tracks.getJSONObject(index)
            val file = item.getString("file").removePrefix("/")
            val stableId = -(kotlin.math.abs(item.optString("id", "bundled-" + index).hashCode().toLong()).coerceAtLeast(1L))
            Track(
                id = stableId,
                title = item.getString("title"),
                artist = item.optString("artist", "MUSIFY"),
                album = item.optString("album", "الموسيقى المرفقة"),
                duration = item.optLong("durationMs", 0L),
                uri = Uri.parse("asset:///$file")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}
private fun formatTime(ms: Long): String { val s = (ms / 1000).toInt().coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }
private fun readLongSet(c: Context, key: String): Set<Long> = c.getSharedPreferences("musify", Context.MODE_PRIVATE).getStringSet(key, emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
private fun writeLongSet(c: Context, key: String, values: Set<Long>) { c.getSharedPreferences("musify", Context.MODE_PRIVATE).edit().putStringSet(key, values.map { it.toString() }.toSet()).apply() }
private fun readLongList(c: Context, key: String): List<Long> = c.getSharedPreferences("musify", Context.MODE_PRIVATE).getString(key, "")?.split(",")?.mapNotNull { it.toLongOrNull() } ?: emptyList()
private fun writeLongList(c: Context, key: String, values: List<Long>) { c.getSharedPreferences("musify", Context.MODE_PRIVATE).edit().putString(key, values.joinToString(",")).apply() }
private fun readPlaylists(c: Context): Map<String, List<Long>> {
    val raw = c.getSharedPreferences("musify", Context.MODE_PRIVATE).getString("playlists", null) ?: return emptyMap()
    return try {
        val json = org.json.JSONObject(raw)
        json.keys().asSequence().associateWith { name -> json.getJSONArray(name).let { a -> (0 until a.length()).map { a.getLong(it) } } }
    } catch (_: Exception) { emptyMap() }
}
private fun writePlaylists(c: Context, values: Map<String, List<Long>>) {
    val json = org.json.JSONObject()
    values.forEach { (name, ids) -> json.put(name, org.json.JSONArray(ids)) }
    c.getSharedPreferences("musify", Context.MODE_PRIVATE).edit().putString("playlists", json.toString()).apply()
}
