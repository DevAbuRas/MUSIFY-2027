package com.aburas.musify

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MusifyApp() }
    }
}

@Composable
private fun MusifyApp() {
    val bg = Color(0xFF090B12)
    val accent = Color(0xFFB58CFF)
    var selected by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = bg, surface = Color(0xFF151824))) {
        Scaffold(containerColor = bg, bottomBar = {
            NavigationBar(containerColor = Color(0xFF11141E)) {
                listOf("الرئيسية", "المكتبة", "المفضلة").forEachIndexed { i, label ->
                    NavigationBarItem(selected = selected == i, onClick = { selected = i },
                        icon = { Icon(listOf(Icons.Default.Home, Icons.Default.LibraryMusic, Icons.Default.Favorite)[i], null) },
                        label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(22.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("MUSIFY", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("موسيقاك. عالمك.", color = Color.LightGray, fontSize = 13.sp)
                    }
                    IconButton(onClick = {}) { Icon(Icons.Default.Settings, "الإعدادات", tint = Color.White) }
                }
                Spacer(Modifier.height(30.dp))
                Text("مرحباً بك", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("استمتع بمكتبتك الموسيقية دون إنترنت", color = Color.Gray)
                Spacer(Modifier.height(24.dp))
                Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.linearGradient(listOf(Color(0xFF39265D), Color(0xFF171D36))), RoundedCornerShape(24.dp)).padding(20.dp)) {
                    Column(Modifier.align(Alignment.CenterStart)) {
                        Text("YOUR MUSIC", color = Color(0xFFD8C5FF), fontSize = 12.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("كل أغانيك
في مكان واحد", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Text("مشغل موسيقى محلي", color = Color.LightGray)
                    }
                    Icon(Icons.Default.GraphicEq, null, Modifier.align(Alignment.CenterEnd).size(74.dp), tint = Color(0xFFD1B7FF))
                }
                Spacer(Modifier.height(24.dp))
                Text(when(selected) { 1 -> "مكتبتك"; 2 -> "الأغاني المفضلة"; else -> "تم تشغيلها مؤخراً" }, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.MusicNote, null, Modifier.size(54.dp), tint = Color.Gray)
                        Spacer(Modifier.height(8.dp))
                        Text("لم تتم إضافة أغانٍ بعد", color = Color.Gray)
                        Text("سيتم فهرسة ملفات الصوت من جهازك", color = Color.DarkGray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
